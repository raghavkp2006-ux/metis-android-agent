"""Score frozen policies. No text is included in the metrics or error ledger."""
import argparse
import json
import re

import torch
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score

from data.check import Index, files, records
from data.schema import LABELS, LOCAL, READ, STRICT, load
from train.calibrate import classify, restore
from train.fit import ready
from train.model import decode, tokenizer
from . import baseline


def parse(path):
    for i, (text, row) in enumerate(records(path), 1):
        gold = next((row[k].strip() for k in ("intent", "intended_intent", "expected_intent",
                                             "gold_intent", "label", "expected", "gold") if row.get(k)), "")
        if gold not in LABELS:
            raise ValueError(f"{path.name} row {i} needs a shipped intent label")
        style = row.get("style") or row.get("style_tags") or row.get("category") or "unmarked"
        yield dict(text=text, intent=gold, style=style, language=row.get("language", "unmarked"), slots=None)


def subset(row, key):
    hint = row["style"].lower()
    if key == "negation":
        return "negat" in hint or bool(re.search(
            r"\b(no|never|not|don['’]?t|didn['’]?t|cannot|mat|nahi|nhi|nahin)\b", row["text"].lower()))
    return "vague" in hint or "ambig" in hint or (
        row["intent"] == "UNKNOWN" and len(row["text"].split()) <= 3)


def basic(truth, pred):
    return dict(n=len(truth), accuracy=float(accuracy_score(truth, pred)),
                macro_f1=float(f1_score(truth, pred, labels=sorted(set(truth)),
                                        average="macro", zero_division=0)))


def metrics(rows, pred, slots=None):
    truth = [r["intent"] for r in rows]
    if not (len(pred) == len(rows) and rows):
        raise ValueError("Missing predictions")
    result = basic(truth, pred)
    result["confusion"] = confusion_matrix(truth, pred, labels=LABELS).tolist()
    errors = [dict(record=i, expected=y, predicted=p)
              for i, (y, p) in enumerate(zip(truth, pred), 1) if y != p]
    wrong = [e["predicted"] for e in errors if e["predicted"] != "UNKNOWN"]
    result.update(errors=errors, wrong_actions=len(wrong),
                  wrong_writes=sum(p not in READ for p in wrong),
                  destructive=sum(p in STRICT for p in wrong))
    for group in ("negation", "vague"):
        actions = [p != "UNKNOWN" for p, r in zip(pred, rows) if subset(r, group)]
        result[group] = dict(n=len(actions), actions=sum(actions))
    for key in ("style", "language"):
        groups = {}
        for i, row in enumerate(rows):
            for tag in row[key].split("|"):
                groups.setdefault(tag, []).append(i)
        result[key] = {k: basic([truth[i] for i in ix], [pred[i] for i in ix]) for k, ix in groups.items()}
    tp = fp = fn = 0
    if slots is not None:
        for r, p, guesses in zip(rows, pred, slots):
            if r["slots"] is None:
                continue
            expected = {(s["slot"], s["start"], s["end"]) for s in r["slots"]}
            got = set(map(tuple, guesses))
            tp += len(got & expected)
            fp += len(got - expected)
            fn += len(expected - got)
            if p == r["intent"] and p in STRICT and got != expected:
                result["destructive"] += 1
    result["slot_f1"] = 2*tp/(2*tp+fp+fn) if tp+fp+fn else None
    return result


def passes(reports):
    comparable = [r for r in reports.values() if "tfidf" in r]
    if not comparable or any(r["joint"]["destructive"] for r in reports.values()):
        return False
    if any(not any(r["joint"][key]["n"] for r in comparable) for key in ("negation", "vague")):
        return False
    for r in comparable:
        a, b = r["joint"], r["tfidf"]
        if a["macro_f1"] <= b["macro_f1"]:
            return False
        if any(a[k]["actions"] > b[k]["actions"] for k in ("negation", "vague")):
            return False
    return True


@torch.inference_mode()
def infer(rows, tok, model, calibration):
    labels, spans = [], []
    for start in range(0, len(rows), 16):
        batch = tok([r["text"] for r in rows[start:start+16]], max_length=64,
                    padding=True, truncation=True, return_offsets_mapping=True, return_tensors="pt")
        logits, tags = model(batch.input_ids.cuda(), batch.attention_mask.cuda())
        pred, _ = classify(logits.cpu(), calibration)
        labels.extend(pred)
        for p, off, ids in zip(pred, batch.offset_mapping.tolist(), tags.argmax(-1).tolist()):
            spans.append([] if p == "UNKNOWN" else decode(off, ids))
    return metrics(rows, labels, spans)


def main(reviewed):
    if all((LOCAL / f"attempt-{n}.json").exists() for n in range(1, 4)):
        raise RuntimeError("Attempt limit reached")
    folder = LOCAL / ready()
    cal = json.loads((folder / "calibration.json").read_text())
    audit = baseline.audit()
    if not audit["consistent"]:
        raise RuntimeError("Unverified baseline training corpus")
    index = Index(baseline.candidate())
    tok, model = tokenizer(), restore(cal["run"])
    results = {}
    for path in files():
        rows = list(parse(path))
        seen = sum(index.matches(r["text"]) for r in rows)
        entry = dict(joint=infer(rows, tok, model, cal), baseline_overlaps=seen)
        if not seen:
            entry["tfidf"] = metrics(rows, [baseline.predict(r["text"]) for r in rows])
        results[path.name] = entry
    if reviewed:
        results["slot_review"] = dict(joint=infer(load(LOCAL / "slot_review.jsonl"), tok, model, cal))
    outcome = dict(labels=LABELS, audit=audit, calibration=cal, sets=results,
                   gate=passes(results), reviewed=reviewed)
    for number in range(1, 4):
        target = LOCAL / f"attempt-{number}.json"
        if not target.exists():
            with target.open("x") as f:
                json.dump(outcome, f, indent=2)
            print(target, "PASS" if outcome["gate"] else "FAIL / incomplete")
            return
    raise RuntimeError("Attempt limit reached")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--reviewed", action="store_true", help="Only after manual slot verification")
    main(parser.parse_args().reviewed)
