"""Review pilot only. This entry point never authorizes training."""
import json
import random
from collections import Counter, defaultdict

from .check import Index, files, norm, protected, review_rows, review_table, validate, verify
from .patterns import BANK, TITLES
from .schema import LABELS, LOCAL, save
from .sources import collect
from .templates import FAMILIES, TASKS, VALUES, render

TITLE_LABELS = set("COMPLETE_TASK CREATE_PROMISE CREATE_REMINDER CREATE_TASK DELETE_TASK POSTPONE_TASK PRIORITIZE_TASK RENAME_TASK".split())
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


def expand(label, raw, rng, deck):
    # Titles are quoted so a verb phrase
    # remains distinguishable from the operation being requested.
    choices = {}
    if label == "SEND_MESSAGE" and "this question" in raw:
        choices["message"] = rng.choice(["are you outside?", "did you get the file?", "can we talk later?"])
    if label == "REFLECTION":
        choices["task"] = rng.choice(["the team meeting", "my presentation", "the demo", "exam prep",
                                      "revision", "the workshop", "the training session", "my workout"])
    if label in TITLE_LABELS:
        for key in ("task", "action", "new_name"):
            if "{"+key+"}" in raw:
                choices[key] = deck.pop() if deck else rng.choice(TITLES[len(TASKS):])
                if key == "new_name":
                    old = choices["task"]
                    choices[key] = rng.choice(["urgent: ", "weekend: ", "office: ", "personal: "]) + old
                if key != "action":
                    raw = raw.replace("{"+key+"}", "'{"+key+"}'")
    if label == "CREATE_ALARM" and "nap" in raw:
        choices["time"] = rng.choice(["2 pm","3 pm","4:30 pm"])
    if label == "CHECK_CALENDAR" and "week of" in raw:
        choices["date"] = rng.choice(VALUES["date"][18:])
    if label in {"CREATE_REMINDER", "CREATE_TASK", "POSTPONE_TASK"} and "on {date}" in raw:
        choices["date"] = rng.choice(VALUES["date"][11:])
    if label == "PROJECT_STATUS":
        choices["task"] = rng.choice(["Campus Map", "Blue Kite", "Rain Gauge", "Solar Cart",
                                      "Green Roof", "Study Buddy", "Pocket Lab", "Book Swap"])
    if label == "CHECK_CALENDAR" and raw.endswith(" {date}") and "week of" not in raw:
        choices["date"] = rng.choice(["today", "tomorrow", "this weekend", "next Monday", "this Friday"])
    style = rng.choice(["plain"]*7 + ["voice", "typo", "casual"])
    if label in ("UNKNOWN","SEND_MESSAGE","REFLECTION","CREATE_PROMISE") or raw.startswith(("what","how","am ","which ","when ","do ","did ","is ")):
        style = "plain"
    row = render(label, 0, rng, style, clause=raw, choices=choices)
    row["family"] = label + "/" + norm(raw)
    return row


def pilot(pool, idx, stats):
    rng = random.Random(7192026)
    seen, usage, rows = set(), Counter(), []
    by_label = defaultdict(list)
    for r in pool:
        by_label[r["intent"]].append(r)
    deck = list(TITLES[len(TASKS):])
    rng.shuffle(deck)
    for label in LABELS:
        quota = 120 if label == "UNKNOWN" else 94
        count = 0
        group = by_label[label]
        rng.shuffle(group)
        group.sort(key=lambda r: (r["source"].endswith(".csv"), "multi_intent" in r["style"]))
        imported_target = 34 if label in TITLE_LABELS else 64
        if label == "UNKNOWN":
            imported_target = 70
        for r in group:
            if count >= imported_target:
                break
            if usage[r["family"]] >= 30:
                stats["pattern_cap"] += 1
                continue
            seen.add(norm(r["text"]))
            usage[r["family"]] += 1
            rows.append(r)
            count += 1
        clauses = BANK[label].copy()
        rng.shuffle(clauses)
        # Include compact and code-switched commands from distinct earlier families.
        base = FAMILIES[label][:-3]
        clauses = base + clauses
        for clause in clauses:
            if count == quota:
                break
            for _ in range(4):
                trial = deck.copy()
                r = expand(label, clause, rng, trial)
                key = norm(r["text"])
                if key in seen:
                    stats["duplicate"] += 1
                    continue
                if idx.matches(key):
                    stats["heldout"] += 1
                    continue
                deck = trial
                rows.append(r)
                seen.add(key)
                usage[r["family"]] += 1
                count += 1
                break
        if count != quota:
            raise ValueError(f"Insufficient unique examples for {label}")
    rng.shuffle(rows)
    return rows


def split(rows):
    # Reserve full families, using synthetic patterns for this pilot.
    grouped = defaultdict(list)
    for r in rows:
        grouped[r["family"]].append(r)
    dev, n = [], Counter()
    for family, group in grouped.items():
        r = group[0]
        if r["source"] != "synthetic" or n[r["intent"]] >= 10:
            continue
        other = Index(x["text"] for x in rows if x["family"] != family)
        if any(other.matches(item["text"]) for item in group):
            continue
        dev.extend(group)
        n[r["intent"]] += len(group)
    if any(n[label] < 10 for label in LABELS):
        raise ValueError(f"Insufficient isolated families: {n}")
    families = {r["family"] for r in dev}
    return [r for r in rows if r["family"] not in families], dev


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
    rows = pilot(pool, idx, stats)
    train, dev = split(rows)
    validate(rows)
    titles = {s["value"] for r in rows for s in r["slots"] or [] if s["slot"] in ("task", "new_name")}
    patterns = Counter(r["family"] for r in rows)
    if len(rows) != 2000 or len(titles) < 500 or max(patterns.values()) > 30:
        raise ValueError("Pilot diversity check failed")
    for name, part in [("train", train), ("dev", dev), ("pilot", rows), ("eligible", pool)]:
        save(LOCAL / f"{name}.jsonl", part)
    digest = verify(preview=not personal)
    sample = random.Random(2026).sample(rows, 100)
    save(LOCAL / "sample100.jsonl", sample)
    for name, items in [("slot_review", review), ("sample100", sample)]:
        (LOCAL / f"{name}.md").write_text(review_table(items, name), encoding="utf8")
    report = dict(personal_screened=personal, training_authorized=False, sha256=digest,
                  sources=sources, generation_skips=stats, pilot=counts(rows), dev=counts(dev),
                  train=counts(train), review=counts(review), eligible=counts(pool),
                  pilot_patterns=len(patterns), max_reuse=max(patterns.values()), titles=len(titles),
                  inventory={k: len(set(map(norm,v))) for k,v in BANK.items()},
                  used={k: len({r["family"] for r in rows if r["intent"]==k}) for k in LABELS})
    (LOCAL / "data_report.json").write_text(json.dumps(report, indent=2))
    print("Pilot", len(rows), "dev", len(dev), "personal screened", personal, digest)


if __name__ == "__main__":
    build()
