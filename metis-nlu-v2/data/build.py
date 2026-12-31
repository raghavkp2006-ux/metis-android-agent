"""Deterministic synthesis. No test text or test labels cross the checker boundary."""
import argparse
import csv
import json
import random
import re
from collections import Counter

from .check import Index, norm, protected, review_rows, review_table, verify
from .schema import LABELS, LOCAL, OLD, save
from .templates import FAMILIES, TASKS, VALUES, render

# Reject free-form names, contact-bearing categories, long numbers and private identifiers.
SAFE = set("""
kar de um pm so uh tell wala around ho right finished karne baje still tsk tak wale ek
shaam raha top mein gaya paper we super hostel highest wht update club ping name dlete
remnd daal raat subah saare was tick placement really tmrw kaunsa pehle old system nahi
fix dopahar which server fest new submission buying test seminar rakh gym hafte poora
baaki khatam put sensor yeah off out organize completed thesis entire got viva pcb layout
ad mrk mess priorty gate psh chck pln shuld tsks if s while ahead liye standup koi zara
taaki november through evaluation get systems meri microeconomics tutorial nikalne main
heading algebra group one item linear na board checklist cracks slips bhai yaar second
dikkat jaane bhi queue office suno renewal title department networks karke dekho note
could under closes class hackathon jaldi items run fatafat log sone zero down problem
operating backlog docker gpu machine learning
what whats when am i is are my do have any can you show me the for today tomorrow
this week weekend next monday tuesday wednesday thursday friday saturday sunday
morning evening night afternoon tonight now later please pls a an some more all list
open due pending unfinished tasks task to todos todo plan day schedule calendar
meetings events free busy left on at in of from by before after with and or about
need should work start first suggest recommend pick time available minutes mins hours
hour minute seconds timer alarm set wake up countdown remind reminder add create
delete remove mark done complete postpone move push back change priority high low
medium rename make as check status project progress how much going memory notes
remember find search did already not dont no never cancel stop hello hi thanks okay
ok hey there help good fine yes nothing just it that something for metis
kal aaj ka ki ke kya hai hain mera mere mujhe ko se pe par din kaam karna karo
batao dikhao bacha kitna kitne aur list lagao laga do dena yaad dila dilana abhi
""".split())
SAFE.update(str(i) for i in range(61))
for phrase in TASKS + VALUES["action"]:
    SAFE.update(norm(phrase).split())


def imported(index, seen, reject):
    for path in (OLD / "data.csv", OLD / "generated/train_pool_clean.csv"):
        with path.open(encoding="utf-8-sig", newline="") as f:
            for row in csv.DictReader(f):
                text = (row.get("text") or row["utterance"]).strip()
                if index.matches(text):
                    reject["source_overlap"] += 1
                    continue
                key = norm(text)
                label = row.get("intent") or row["intended_intent"]
                if (key in seen or label not in LABELS or
                        label in {"CALL_PERSON", "SEND_MESSAGE", "CREATE_PROMISE", "PERSON_COMMITMENTS"}
                        or row.get("contains_real_pii", "no") != "no" or
                        not set(key.split()) <= SAFE or re.search(r"[@+/]|\d{3}", text)):
                    reject["source_privacy_label_or_duplicate"] += 1
                    continue
                seen.add(key)
                style = row.get("style") or row.get("style_tags") or "unmarked"
                lang = "hinglish" if "hinglish" in style.lower() else "unmarked"
                yield dict(text=text, intent=label, source=path.name, language=lang, style=style,
                           family="legacy/" + label, slots=None)


def generate(split, index, seen, initial=()):
    rng = random.Random("metis-2026-" + split)
    counts = Counter(r["intent"] for r in initial)
    for label in LABELS:
        n = len(FAMILIES[label])
        if split == "review":
            if label == "UNKNOWN":
                continue
            families, goal = [n-1], 5
        elif split == "dev":
            families, goal = [n-3, n-2], 50
        else:
            families, goal = list(range(n-3)), 800 if label == "UNKNOWN" else 400
        for _ in range(30000):
            if counts[label] >= goal:
                break
            style = "plain" if split == "review" else rng.choice(["plain", "plain", "casual", "typo", "voice", "short"])
            family = rng.choice(families)
            if split == "review":
                family = -1 if counts[label] in (1, 3) else n-1
                style = ["plain", "voice", "typo", "plain", "casual"][counts[label]]
            row = render(label, family, rng, style)
            key = norm(row["text"])
            if key in seen or any(idx.matches(key) for idx in index):
                continue
            seen.add(key)
            counts[label] += 1
            yield row
        else:
            raise RuntimeError(f"Exhausted {label} {split} at {counts[label]}")


def build(preview=False):
    LOCAL.mkdir(exist_ok=True)
    (LOCAL / "ready").unlink(missing_ok=True)
    draft = LOCAL / "slot_review.jsonl"
    if not draft.exists():
        save(draft, generate("review", [protected(preview, draft=False)], set()))
    review = review_rows()
    idx = protected(preview)
    seen = set()
    dev = list(generate("dev", [idx], seen))
    dev_idx = Index(r["text"] for r in dev)
    reject = Counter()
    train = []
    for row in imported(idx, seen, reject):
        if dev_idx.matches(row["text"]):
            reject["source_dev_overlap"] += 1
        else:
            train.append(row)
    train.extend(list(generate("train", [idx, dev_idx], seen, train)))
    for split, rows in [("train", train), ("dev", dev)]:
        save(LOCAL / f"{split}.jsonl", rows)
    digest = verify(preview)
    report = {"preview": preview, "rejected": reject, "sha256": digest}
    for name, rows in [("train", train), ("dev", dev), ("review", review)]:
        report[name] = {k: Counter(r[k] for r in rows) for k in ("intent", "language", "source", "style")}
    (LOCAL / "data_report.json").write_text(json.dumps(report, indent=2))
    sample = random.Random(2026).sample(train, 50)
    save(LOCAL / "sample50.jsonl", sample)
    for name, items in [("slot_review", review), ("sample50", sample)]:
        (LOCAL / f"{name}.md").write_text(review_table(items, name), encoding="utf8")
    if not preview:
        (LOCAL / "ready").write_text(digest)
    print("Preview" if preview else "Verified", len(train), len(dev), len(review), digest)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview", action="store_true")
    build(parser.parse_args().preview)
