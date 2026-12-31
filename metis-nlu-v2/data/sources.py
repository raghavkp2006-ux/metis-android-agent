"""Legacy eligibility and reviewed public and local-model examples."""
import csv
import hashlib
import json
import re
from pathlib import Path

from .check import norm
from .privacy import PII, substitute
from .public import candidates
from .schema import LABELS, LOCAL, OLD, load, save
from .templates import VALUES

HERE = Path(__file__).parent
PUBLIC_IDS = {
    "MASSIVE": [0,1,2,3,4,7,8,10,13,14,15,16,17,20,21,22,23,38,39,42,43,44,45,46,47,48,49,50,51,52,53,54,55,59,61],
    "CLINC150": [80,81,83,84,85,86,87,88,92,93,94,95,96,98,99,100,101,102,103,149,150,151,152,153,154,155,156,158,159],
    "Hinglish-TOP": [162,163,164,165,166,167,168,169,170,172,174,176,177,178,179,181,182,183,184,186,192,196,201,219,230,235,236,239],
    "PRESTO": [240,241,242,243,244,245,248,249,252,253,257,264,265,281,285,286,293,301,310,316],
}


def legacy(idx, counts):
    masks = json.loads((HERE / "aliases.json").read_text())
    for p in [OLD / "data.csv", OLD / "generated/train_pool_clean.csv"]:
        meta = masks[p.name]
        if hashlib.sha256(p.read_bytes().replace(b"\r\n", b"\n")).hexdigest() != meta["digest"]:
            raise ValueError("Changed source needs renewed name review")
        with p.open(encoding="utf-8-sig") as stream:
            for i, r in enumerate(csv.DictReader(stream)):
                counts["input"] += 1
                text = (r.get("text") or r.get("utterance") or "").strip()
                if not norm(text):
                    counts["empty"] += 1
                    continue
                if idx.matches(text):
                    counts["heldout_before_masking"] += 1
                    continue
                positions = meta["positions"].get(str(i), [])
                if positions:
                    text = substitute(text, positions, i)
                    counts["aliased"] += 1
                label = r.get("intent") or r.get("intended_intent")
                style = r.get("style") or r.get("style_tags") or "unmarked"
                if r.get("contains_real_pii", "no").strip().lower() in {"1","true","yes"}:
                    counts["pii_flag"] += 1
                    continue
                yield dict(text=text, intent=label, slots=None, source=p.name, reference=i,
                           style=style, language="hinglish" if "hinglish" in style else "unmarked")


def public_rows():
    cache = LOCAL / "public_indian.jsonl"
    if not cache.exists():
        save(cache, candidates())
    digest = hashlib.sha256(cache.read_bytes().replace(b"\r\n", b"\n")).hexdigest()
    if digest != "0e90ef64ea61b78b57eebe111013b36936d583e618fec5a046d5c71be473505d":
        raise ValueError("Unreviewed public candidates")
    rows = load(cache)
    for source, ids in PUBLIC_IDS.items():
        for i in ids:
            r = rows[i]
            if r["source"] != source:
                raise ValueError("Wrong public source")
            if source == "PRESTO":
                alias = VALUES["person"][r["reference"] % len(VALUES["person"])]
                pos = r["text"].index(alias)
                r["slots"] = [dict(slot="person", start=pos, end=pos+len(alias), value=alias)]
            yield r


def gpu_rows():
    for r in json.loads((HERE / "gpu_review.json").read_text()):
        yield dict(source="FLAN-T5", reference=r["index"], text=r["text"], slots=None,
                   intent=r["intent"], language="english", style="paraphrase")


def pattern(text):
    # Also group imported word-for-word repeats with different synthetic aliases,
    # numbers, politeness markers, punctuation or clock values.
    key = norm(text)
    key = re.sub(r"\b(?:" + "|".join(a.lower() for a in VALUES["person"]) + r")\b", "person", key)
    key = re.sub(r"\b(?:\d+|one|two|three|four|five|six|seven|eight|nine|ten)\b", "num", key)
    return re.sub(r"^(?:please |pls |hey |yo )| (?:please|pls)$", "", key)


def collect(idx, counts):
    seen = set()
    for group in (legacy(idx, counts["legacy"]), public_rows(), gpu_rows()):
        for row in group:
            group_key = "legacy" if row["source"].endswith(".csv") else row["source"]
            stat = counts[group_key]
            if group_key != "legacy":
                stat["input"] += 1
            key = norm(row["text"])
            if row["intent"] not in LABELS:
                stat["unsupported_intent"] += 1
            elif PII.search(row["text"]):
                stat["identifier"] += 1
            elif idx.matches(row["text"]):
                stat["heldout_after_masking"] += 1
            elif key in seen:
                stat["duplicate"] += 1
            else:
                seen.add(key)
                stat["eligible"] += 1
                row["family"] = pattern(row["text"])
                yield row
