"""Resume from the last completed epoch. Only dev metrics select checkpoints."""
import gc
import json
import random

import numpy as np
import torch
from sklearn.metrics import f1_score
from torch.nn.functional import cross_entropy
from transformers import get_linear_schedule_with_warmup

from data.check import verify
from data.schema import BIO, LABELS, LOCAL, load
from .model import BASE, REV, Joint, encode, tokenizer


def atomic(obj, path):
    tmp = path.with_suffix(".tmp")
    torch.save(obj, tmp)
    tmp.replace(path)


def ready():
    if not (LOCAL / "ready").is_file():
        raise RuntimeError("Build data with all five evaluation files first")
    digest = verify()
    if (LOCAL / "ready").read_text() != digest:
        raise ValueError("Rebuild with all held-outs")
    return digest


@torch.inference_mode()
def predict(model, tensors, batch):
    model.eval()
    outputs = [model(a.cuda(), b.cuda()) for a, b in zip(*(x.split(batch) for x in tensors[:2]))]
    return tuple(torch.cat(out).float().cpu() for out in zip(*outputs))


def train(seed, batch, digest, train_set, dev):
    torch.manual_seed(seed)
    np.random.seed(seed)
    random.seed(seed)
    folder = LOCAL / digest / str(seed) / str(batch)
    folder.mkdir(parents=True, exist_ok=True)
    cfg = dict(seed=seed, batch=batch, encoder=BASE, revision=REV, digest=digest,
               max_length=64, epochs=10, patience=2, lr=2e-5, head_lr=1e-4,
               labels=LABELS, bio=BIO, precision="bf16", warmup=0.1)
    config = folder / "config.json"
    if config.exists() and json.loads(config.read_text()) != cfg:
        raise RuntimeError("Run config changed")
    config.write_text(json.dumps(cfg, indent=2))
    last = folder / "last.pt"
    if (folder / "done.json").exists():
        return json.loads((folder / "done.json").read_text())
    model = Joint().cuda()
    opt = torch.optim.AdamW([dict(params=model.encoder.parameters(), lr=cfg["lr"]),
                            dict(params=model.intent.parameters(), lr=cfg["head_lr"]),
                            dict(params=model.bio.parameters(), lr=cfg["head_lr"])], fused=True)
    steps = ((len(train_set[0]) + batch - 1) // batch) * cfg["epochs"]
    scheduler = get_linear_schedule_with_warmup(opt, int(steps * cfg["warmup"]), steps)
    history, best, stale = [], -1, 0
    if last.exists():
        state = torch.load(last, weights_only=True, map_location="cpu")
        model.load_state_dict(state["model"])
        opt.load_state_dict(state["opt"])
        scheduler.load_state_dict(state["scheduler"])
        history, best, stale = state["history"], state["best"], state["stale"]
        del state
    for epoch in range(len(history), cfg["epochs"]):
        if stale >= cfg["patience"]:
            break
        torch.manual_seed(seed * 100 + epoch)
        model.train()
        losses = []
        for index in torch.randperm(len(train_set[0])).split(batch):
            x, m, y, z = (t[index].cuda() for t in train_set)
            opt.zero_grad(set_to_none=True)
            with torch.autocast("cuda", dtype=torch.bfloat16):
                logits, tags = model(x, m)
                bio_loss = cross_entropy(tags.flatten(0, 1), z.flatten(), reduction="sum")
                loss = cross_entropy(logits, y) + bio_loss / (z != -100).sum().clamp_min(1)
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0, error_if_nonfinite=True)
            opt.step()
            scheduler.step()
            losses.append(loss.detach())
        pred, tags = predict(model, dev, batch)
        f1 = float(f1_score(dev[2], pred.argmax(-1), average="macro", zero_division=0))
        valid = dev[3] != -100
        bio = float(f1_score(dev[3][valid], tags.argmax(-1)[valid], labels=list(range(1, len(BIO))),
                             average="micro", zero_division=0))
        score = (f1 + bio) / 2
        history.append(dict(epoch=epoch+1, loss=torch.stack(losses).mean().item(),
                            dev_macro=f1, dev_bio_token_f1=bio, score=score))
        print(seed, history[-1], flush=True)
        if score > best:
            best, stale = score, 0
            atomic(model.state_dict(), folder / f"epoch-{epoch+1}.pt")
        else:
            stale += 1
        atomic(dict(model=model.state_dict(), opt=opt.state_dict(), scheduler=scheduler.state_dict(),
                    best=best, stale=stale, history=history), last)
        (folder / "epochs.json").write_text(json.dumps(history, indent=2))
    epoch = max(history, key=lambda h: h["score"])["epoch"]
    result = dict(path=str((folder / f"epoch-{epoch}.pt").relative_to(LOCAL)), score=best,
                  seed=seed, batch=batch, epoch=epoch)
    (folder / "done.json").write_text(json.dumps(result))
    return result


def main():
    digest = ready()
    if not torch.cuda.is_available() or not torch.cuda.is_bf16_supported():
        raise RuntimeError("Run setup_gpu.py first. BF16 GPU required")
    tok = tokenizer()
    datasets = [encode(load(LOCAL / f"{part}.jsonl"), tok) for part in ("train", "dev")]
    runs = []
    for seed in (2026, 2027, 2028):
        for batch in (32, 16):
            try:
                runs.append(train(seed, batch, digest, *datasets))
                break
            except torch.cuda.OutOfMemoryError:
                if batch == 16:
                    raise
                print("OOM at 32, retrying seed at 16", seed)
            gc.collect()
            torch.cuda.empty_cache()
    (LOCAL / digest / "runs.json").write_text(json.dumps(runs, indent=2))


if __name__ == "__main__":
    main()
