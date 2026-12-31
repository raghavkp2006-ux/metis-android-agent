"""Mirror repository run_eval.py and audit candidate TF-IDF fit corpus."""
import csv
import json
import math
import re
from collections import Counter

from data.schema import ASSET, OLD, READ, STRICT

MODEL = json.loads(ASSET.read_text(encoding="utf8"))
EXTRA = set("CREATE_ALARM CREATE_TIMER CALL_PERSON SEND_MESSAGE CHECK_MEMORY".split())


def grams(text):
    t = text.lower()
    tokens = re.findall(r"\b\w\w+\b", t)
    return {"word": tokens + [a+" "+b for a, b in zip(tokens, tokens[1:])],
            "char": [t[i:i+n] for n in range(2, 6) for i in range(len(t)-n+1)]}


def predict(text):
    scores = list(MODEL["intercepts"])
    settings = MODEL["settings"]
    for kind, terms in grams(text).items():
        f = MODEL["features"][kind]
        vocab = f["vocabulary"]
        v = {vocab[t]: count*f["idf"][vocab[t]] for t, count in Counter(terms).items() if t in vocab}
        length = math.sqrt(sum(x*x for x in v.values())) or 1
        for index, x in v.items():
            for j, weight in enumerate(f["weights"][index]):
                scores[j] += x/length*weight
    best = max(scores)
    label = MODEL["classes"][scores.index(best)]
    confidence = 1 / sum(math.exp(x-best) for x in scores)
    if label in EXTRA:
        threshold = settings["uncalibrated_threshold"]
    elif label in STRICT:
        threshold = settings.get("destructive_threshold", 0.8)
    elif label in READ:
        threshold = settings["read_threshold"]
    else:
        threshold = settings["write_threshold"]
    return label if confidence >= threshold else "UNKNOWN"


def candidate():
    # Following ml/nlu_v1/heldout/run_baseline_v2.py. Never fit a model.
    with (OLD / "generated/train_pool_clean.csv").open(encoding="utf-8-sig") as f:
        texts = [r["utterance"].strip() for r in csv.DictReader(f)]
    with (OLD / "data.csv").open(encoding="utf-8-sig") as f:
        texts.extend(r["text"].strip() for r in csv.DictReader(f)
                     if r["author"] in {"AK", "PR", "DJ", "Raghav"})
    return texts


def audit():
    texts = candidate()
    counts = {"word": Counter(), "char": Counter()}
    for text in texts:
        for kind, grams_ in grams(re.sub(r"\s\s+", " ", text)).items():
            counts[kind].update(set(grams_))
    mismatches = {}
    for k, f in MODEL["features"].items():
        vocab = f["vocabulary"]
        expected = {t for t, n in counts[k].items() if n >= MODEL["settings"][k+"_min_df"]}
        errors = sum(abs(f["idf"][i] - (1 + math.log((1+len(texts))/(1+counts[k][t])))) > 0.000006
                     for t, i in vocab.items())
        mismatches[k] = dict(vocabulary=len(expected ^ set(vocab)), idf=errors)
    return dict(rows=len(texts), mismatches=mismatches,
                consistent=not any(sum(d.values()) for d in mismatches.values()))


if __name__ == "__main__":
    print(audit())
