"""Review pilot only. This entry point never authorizes training."""
import json
import random
from pathlib import Path
from collections import Counter, defaultdict

from .check import files, norm, protected, review_rows, review_table, validate, verify
from .annotations import audit, language, reviewed, skeleton
from .sentences import sentences, draw
from .grouping import split
from .localization import adapt, reserve, checks, RETIRED
from .privacy import PII
from .patterns import BANK, TITLES
from .schema import LABELS, LOCAL, save
from .sources import collect
from .templates import FAMILIES, TASKS, render

REASONS = "empty heldout_before_masking pii_flag identifier unsupported_intent heldout_after_masking duplicate".split()


def draft(index):
    rng = random.Random(71843)
    seen = set()
    for label in LABELS:
        if label == "UNKNOWN":
            continue
        for family, style in [(-1,"plain"),(-1,"casual"),(-1,"voice"),(len(FAMILIES[label])-1,"plain"),
                              (len(FAMILIES[label])-1,"typo")]:
            for _ in range(100):
                r = render(label, family, rng, style)
                key = norm(r["text"])
                if key not in seen and not index.matches(key):
                    yield r
                    seen.add(key)
                    break
            else:
                raise ValueError("Cannot fill independent review draft")


def pilot(pool, idx, stats):
    rng = random.Random(11122026)
    titles = TITLES[len(TASKS):].copy()
    rng.shuffle(titles)
    rows = []
    imported = set()
    for r in reviewed(pool):
        r = dict(r, slots=[dict(s) for s in r["slots"]])
        adapt(r)
        if idx.matches(r["text"]):
            stats["adapted_overlap"] += 1
        elif norm(r["text"]) in imported:
            stats["adapted_duplicate"] += 1
        else:
            imported.add(norm(r["text"]))
            rows.append(r)
    seen = {norm(r["text"]) for r in rows}
    patterns = Counter(map(skeleton, rows))
    inventory = sentences()
    for label in LABELS:
        # Keep source proportions visible even when some records are excluded.
        for lang, goal in [("hinglish", 40 if label=="UNKNOWN" else 33),
                           ("english", 80 if label=="UNKNOWN" else 61)]:
            group = inventory[label,lang]
            needed = goal - sum(r["intent"]==label and r["language"]==lang for r in rows)
            if needed < 0:
                raise ValueError("More imports than quota")
            phrases = list(group)
            # Sample every reviewed sentence before reusing it with new values.
            for turn in range(6):
                rng.shuffle(phrases)
                for phrase in phrases:
                    if not needed:
                        break
                    trial = titles.copy()
                    r = draw(label, lang, phrase, group[phrase], rng, trial)
                    key = norm(r["text"])
                    family = skeleton(r)
                    if key in seen:
                        stats["duplicate"] += 1
                        continue
                    if idx.matches(key):
                        stats["heldout"] += 1
                        continue
                    if patterns[family] >= 30:
                        stats["pattern_cap"] += 1
                        continue
                    titles = trial
                    patterns[family] += 1
                    seen.add(key)
                    rows.append(r)
                    needed -= 1
                if not needed:
                    break
            if needed:
                raise ValueError(f"{label} {lang} needs {needed} more reviewed sentences")
    rng.shuffle(rows)
    for r in rows:
        audit(r)
        if PII.search(r["text"]):
            raise ValueError("Identifier in pilot")
    return rows


def scale_inventory(eligible, combined):
    """Require every eligible legacy reference exactly once across future splits."""
    def refs(rows):
        return Counter((r["source"], r["reference"]) for r in rows
                       if r["source"] in ("data.csv","train_pool_clean.csv"))
    if not refs(eligible) or refs(eligible) != refs(combined):
        raise ValueError("The scaled corpus must retain every eligible legacy row exactly once")


def counts(rows):
    return {k: Counter(r[k] for r in rows) for k in ("intent", "language", "source", "style")}


def build():
    LOCAL.mkdir(exist_ok=True)
    (LOCAL / "ready").unlink(missing_ok=True)
    personal = len(files(True)) == 5
    slot_path = LOCAL / "slot_review.jsonl"
    if not slot_path.exists():
        save(slot_path, draft(protected(True, draft=False)))
    review = review_rows()
    idx = protected(True)
    sources, stats = defaultdict(Counter), Counter()
    pool = list(collect(idx, sources))
    for key in REASONS:
        sources["legacy"].setdefault(key, 0)
    for r in pool:
        r["language"] = language(r)
    rows = pilot(pool, idx, stats)
    train, dev = split(rows)
    reserve(dev, idx, train)
    quality = checks(train, dev)
    if any(RETIRED.search(r["text"]) for r in pool):
        raise ValueError("Retired alias in eligibility pool")
    validate(rows)
    titles = {s["value"] for r in rows for s in r["slots"] or [] if s["slot"] in ("task", "new_name")}
    patterns = Counter(map(skeleton, rows))
    if len(rows) != 2000 or len(titles) < 500 or max(patterns.values()) > 30:
        raise ValueError("Pilot diversity check failed")
    for name, part in [("train", train), ("dev", dev), ("pilot", rows), ("eligible", pool)]:
        save(LOCAL / f"{name}.jsonl", part)
    digest = verify(preview=not personal)
    previous = LOCAL / "previous_sample.jsonl"
    old = {norm(json.loads(line)["text"]) for line in previous.read_text(encoding="utf8").splitlines()} if previous.exists() else set()
    sample = random.Random(271828).sample([r for r in rows if norm(r["text"]) not in old], 100)
    save(LOCAL / "sample100.jsonl", sample)
    for name, items in [("slot_review", review), ("sample100", sample)]:
        (LOCAL / f"{name}.md").write_text(review_table(items, name), encoding="utf8")
    report = dict(localization=quality, personal_screened=personal, my_train_present=Path(r"C:\antigravity_projects\my_train.csv").is_file(),
                  families=len({r["family"] for r in rows}), total_spans=sum(len(r["slots"]) for r in rows),
                  language_by_intent={k: Counter(r["language"] for r in rows if r["intent"]==k) for k in LABELS}, training_authorized=False, sha256=digest,
                  sources=sources, generation_skips=stats, pilot=counts(rows), dev=counts(dev),
                  train=counts(train), review=counts(review), eligible=counts(pool),
                  pilot_patterns=len(patterns), max_reuse=max(patterns.values()), titles=len(titles),
                  archived_inventory={k: len(set(map(norm,v))) for k,v in BANK.items()},
                  used={k: len({skeleton(r) for r in rows if r["intent"]==k}) for k in LABELS})
    (LOCAL / "data_report.json").write_text(json.dumps(report, indent=2))
    print("Pilot", len(rows), "dev", len(dev), "personal screened", personal, digest)


if __name__ == "__main__":
    build()
