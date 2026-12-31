"""Choose the seed, temperature and operating points from dev alone."""
import json

import numpy as np
import torch
from scipy.optimize import minimize_scalar
from sklearn.metrics import f1_score

from data.schema import LABELS, LOCAL, load, tier
from .fit import predict, ready
from .model import Joint, encode, tokenizer


def restore(run):
    model = Joint()
    model.load_state_dict(torch.load(LOCAL / run["path"], map_location="cpu", weights_only=True))
    return model.eval().cuda()


def classify(logits, calibration):
    conf, ix = (logits / calibration["temperature"]).softmax(-1).max(-1)
    raw = [LABELS[i] for i in ix.tolist()]
    labels = [k if p >= calibration["thresholds"][tier(k)] else "UNKNOWN"
              for k, p in zip(raw, conf.tolist())]
    return labels, conf.tolist()


def tune(logits, gold):
    def nll(t):
        return torch.nn.functional.cross_entropy(logits.double() / t, gold).item()

    temp = float(minimize_scalar(nll, bounds=(0.05, 10), method="bounded").x)
    conf, labels = (logits / temp).softmax(-1).max(-1)
    pred, truth = labels.numpy(), gold.numpy()
    thresholds = {}
    unknown = LABELS.index("UNKNOWN")
    for name, floor, ceiling in [("read", .20, .59), ("write", .60, .84), ("strict", .85, 1.)]:
        ids = [i for i, k in enumerate(LABELS) if k != "UNKNOWN" and tier(k) == name]
        mask = np.isin(pred, ids)
        best = None
        for t in np.unique(np.r_[floor, ceiling, conf.numpy()[mask]]):
            if not floor <= t <= ceiling:
                continue
            accept = mask & (conf.numpy() >= t)
            if name == "strict" and np.any(accept & (truth != pred)):
                continue
            f1 = f1_score(truth, np.where(accept, pred, unknown), labels=ids, average="macro", zero_division=0)
            best = max(best or (-1, 0), (float(f1), float(t)))
        thresholds[name] = best[1] if best else 1.000001
    return dict(temperature=temp, thresholds=thresholds, nll_before=nll(1), nll_after=nll(temp))


def main():
    folder = LOCAL / ready()
    runs = json.loads((folder / "runs.json").read_text())
    selected = max(runs, key=lambda r: r["score"])
    dev = encode(load(LOCAL / "dev.jsonl"), tokenizer())
    logits, _ = predict(restore(selected), dev, selected["batch"])
    result = dict(run=selected, **tune(logits, dev[2]))
    (folder / "calibration.json").write_text(json.dumps(result, indent=2))
    print(result)


if __name__ == "__main__":
    main()
