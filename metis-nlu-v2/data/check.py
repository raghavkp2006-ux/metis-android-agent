"""Private boundary. The generator receives only a match predicate."""
import csv
import hashlib
import os
import unicodedata
from pathlib import Path

from rapidfuzz import fuzz, process

from .localization import checks
from .schema import LABELS, LOCAL, OLD, SLOTS, load


def norm(s):
    s = unicodedata.normalize("NFKC", s).casefold()
    return " ".join("".join(c if c.isalnum() or unicodedata.category(c)[0] == "M"
                            else " " for c in s).split())


def files(preview=False):
    paths = [OLD / "test.csv", OLD / "heldout/raghav_test_100.csv",
             OLD.parent / "data/device_test_60.csv", OLD.parents[1] / "metis_test_v1.csv"]
    personal = Path(os.getenv("METIS_PHRASES", LOCAL / "my_phrases.csv"))
    if personal.is_file() or not preview:
        paths.append(personal)
    return paths


def records(path):
    with path.open(encoding="utf-8-sig", newline="") as f:
        reader = csv.DictReader(f)
        key = next((k for k in ("text", "utterance", "phrase", "input", "command", "query", "user_input")
                    if k in reader.fieldnames), None)
        if not key:
            raise ValueError(f"Unsupported text column in {path.name}")
        n = 0
        for n, row in enumerate(reader, 1):
            if None in row or not norm(row[key] or ""):
                raise ValueError(f"Malformed {path.name} record {n}")
            yield row[key].strip(), row
        if not n:
            raise ValueError("Empty evaluation set")


class Index:
    def __init__(self, texts):
        self.keys = {norm(s) for s in texts}
        self.sorted = {" ".join(sorted(s.split())) for s in self.keys}

    def matches(self, text):
        key = norm(text)
        if not key or key in self.keys:
            return True
        ordered = " ".join(sorted(key.split()))
        return (ordered in self.sorted or
                process.extractOne(key, self.keys, scorer=fuzz.ratio, score_cutoff=87) is not None or
                process.extractOne(ordered, self.sorted, scorer=fuzz.ratio, score_cutoff=87) is not None)


def review_rows():
    rows = load(LOCAL / "slot_review.jsonl")
    if len(rows) != 100 or len({norm(r["text"]) for r in rows}) != 100:
        raise ValueError("Need 100 distinct review rows")
    validate(rows)
    return rows


def validate(rows):
    for row in rows:
        if row["intent"] not in LABELS:
            raise ValueError("Unknown intent")
        if row["slots"] is None:
            if row["source"] not in ("data.csv", "train_pool_clean.csv", "MASSIVE", "PRESTO", "CLINC150", "Hinglish-TOP", "FLAN-T5"):
                raise ValueError("Synthetic rows require annotations")
            continue
        end = 0
        for slot in row["slots"]:
            if not (slot["slot"] in SLOTS and end <= slot["start"] < slot["end"] <= len(row["text"])
                    and row["text"][slot["start"]:slot["end"]] == slot["value"]):
                raise ValueError("Invalid span")
            end = slot["end"]


def review_table(rows, name):
    heading = "100 random pilot rows" if name == "sample100" else "100 independent slot review rows"
    lines = ["# " + heading, "", "Offsets count Unicode characters, starting at zero and excluding the end.",
             "", "| # | Text | Intent | Language | Source | Slot, range and value |", "|---|---|---|---|---|---|"]
    for i, r in enumerate(rows, 1):
        values = " / ".join(f"{s['slot']} [{s['start']}, {s['end']}) {s['value']}"
                            for s in r["slots"] or [])
        desc = values or ("unlabelled" if r["slots"] is None else "none")
        text = r["text"].replace("|", "&#124;").replace("\n", " ")
        lines.append(f"| {i} | {text} | {r['intent']} | {r['language']} | {r['source']} | {desc} |")
    if name == "sample100":
        lines += ["", "See data/SOURCES.md for attribution and transformations."]
    return "\n".join(lines) + "\n"


def protected(preview=False, draft=True, summary=None):
    texts = []
    for i, path in enumerate(files(preview)):
        part = []
        ai_count = 0
        for text, meta in records(path):
            part.append(text)
            if i == 4 and (meta.get("author") or "").strip().casefold() == "ai_claude":
                ai_count += 1
        if summary is not None:
            summary[path.name] = {"rows": len(part)}
            if i == 4:
                summary[path.name]["ai_claude"] = ai_count
        if i == 4 and not 30 <= len(part) <= 50:
            raise ValueError("Expected 30–50 personal phrases")
        texts.extend(part)
    if draft:
        texts.extend(r["text"] for r in review_rows())
    return Index(texts)


def verify(preview=False, *, directory=LOCAL, summary=None):
    idx = protected(preview, summary=summary)
    train, dev = [load(directory / (name + ".jsonl")) for name in ("train", "dev")]
    if not train or not dev or any(idx.matches(r["text"]) for r in train + dev):
        raise ValueError("Empty split or held-out overlap")
    validate(train + dev)
    checks(train, dev)
    if {r["family"] for r in train} & {r["family"] for r in dev}:
        raise ValueError("Shared family")
    if len({norm(r["text"]) for r in train + dev}) != len(train + dev):
        raise ValueError("Duplicate row")
    dev_index = Index(r["text"] for r in dev)
    if any(dev_index.matches(r["text"]) for r in train):
        raise ValueError("Near duplicate across splits")
    return hashlib.sha256(b"".join(((LOCAL if name == "slot_review" else directory) / f"{name}.jsonl").read_bytes()
                                   for name in ("train", "dev", "slot_review"))).hexdigest()


if __name__ == "__main__":
    print(verify())
