"""Build the 10k review corpus separately from the approved pilot. No training."""
import json
import random
import re
from collections import Counter, defaultdict
from pathlib import Path

from .annotations import audit, language, skeleton
from .build import counts, scale_inventory, REASONS
from .check import norm, protected, verify, review_table, validate
from .grouping import components
from .localization import NAMES, FIRST, KIN, RESERVED, check_clock
from .privacy import PII
from .schema import LABELS, LOCAL, load, save
from .sentences import draw, sentences, TOPICS, SHORT, DAY, MARK, SLOT
from .sources import collect

OUT = LOCAL / "scale10k"
LEGACY = ("data.csv", "train_pool_clean.csv")
HI = "hinglish"
LIMIT = 30
SEED = 8675309
DEV_WORD = re.compile(r"\b(?:"+"|".join(RESERVED)+r")\b", re.I)


def words(options):
    return re.compile(r"\b(?:"+"|".join(map(re.escape, sorted(options, key=len, reverse=True)))+r")\b", re.I)


NAME = words(NAMES + RESERVED)
TOPIC = words(TOPICS)
TASK = words(SHORT)
DATE = words(DAY + ["aaj", "kal", "parso", "today", "tomorrow", "yesterday"])
TIMESTAMP = re.compile(r"\b(?:(?:subah|shaam|dopahar|raat) )?(?:(?:saade|sawa) )?"
                       r"\d{1,2}(?: \d\d)? (?:am|pm|baje)\b")
DURATION = re.compile(r"\b\d+ (?:min|minutes?|mins|hours?|seconds?|days?)\b")
ROLE_KIN = re.compile(r"\b(Prof|Dr|Professor|Librarian|Mr|Ms)(\.?\s+)(" + "|".join(KIN) + r")\b", re.I)
DIGITAL = re.compile(r"\b(?:(?:shaam|subah|dopahar|raat|subha|sham)\s+)?"
                     r"(\d{1,2})(?::(\d\d))?\s*(am|pm)\b(?: baje)?", re.I)


def clock(m):
    h, mm, ap = int(m[1]), m[2] or "00", m[3].lower()
    if not 1 <= h <= 12 or mm not in ("00", "15", "30", "45"):
        return m[0]
    if ap == "am":
        part = "subah" if h in range(5,12) else "raat"
        if h in range(1,5):
            return m[0]
    else:
        part = "dopahar" if h == 12 or h <= 4 else "shaam" if h <= 7 else "raat"
    if mm == "45":
        return f"{part} paune {h%12 + 1} baje"
    prefix = {"00": "", "15": "sawa ", "30": "saade "}[mm]
    if h == 1 and mm == "30":
        prefix = ""
        return part + " dedh baje"
    if h == 2 and mm == "30":
        return part + " dhai baje"
    return f"{part} {prefix}{h} baje"


def prepare_legacy(r):
    text = ROLE_KIN.sub(lambda m: m[1]+m[2]+FIRST[r["reference"] % len(FIRST)], r["text"])
    if r["language"] == HI:
        text = DIGITAL.sub(clock, text)
        text = re.sub(r"\bbaje pe\b", "baje", text)
        check_clock(text)
    return dict(r, text=text)


def shape(r):
    key = NAME.sub("slotperson", skeleton(r))
    if r["intent"] in {"CHECK_MEMORY", "REFLECTION"}:
        key = TOPIC.sub("slottopic", key)
    if not r["slots"]:
        key = DATE.sub("slotdate", key)
        key = DURATION.sub("slotduration", TIMESTAMP.sub("slottime", key))
        key = TASK.sub("slottask", key)
        key = re.sub(r"\b(?:[a-z]{2,4})?\d+\b", "num", key)
    return key


def template_key(t):
    def sub(m):
        return " slot" + (m[1] or SLOT.get(m[3], "topic")) + " "
    return skeleton(dict(text=MARK.sub(sub,t), slots=[]))


def inventory():
    forms = sentences()
    lines = Path(__file__).with_name("expansion.txt").read_text(encoding="utf8").splitlines()
    if lines[::3] != LABELS or len(lines) != 3*len(LABELS):
        raise ValueError("Check expansion order")
    for i, k in enumerate(LABELS):
        for j, lang in enumerate(("english", HI)):
            for n, t in enumerate(lines[3*i+j+1].split("|")):
                forms[k,lang].setdefault(t, ("expansion", f"extra.{n}"))
    return forms


def targets(k):
    return (390,210) if k == "UNKNOWN" else (305,165) if LABELS.index(k) < 10 else (306,164)


def assemble(idx, pool, stats):
    rng = random.Random(SEED)
    forms = inventory()
    lookup = {(src, f"{k}.{lang}.{ref}"):template_key(t)
              for (k,lang), group in forms.items() for t,(src,ref) in group.items()}
    rows, seen, keys, templates, sizes = [], set(), Counter(), Counter(), Counter()

    def accept(r, required=False):
        text = norm(r["text"])
        key = shape(r)
        template = r.get("template")
        reason = None
        if text in seen:
            reason = "duplicate"
        elif keys[key] >= LIMIT or (template and templates[template] >= LIMIT):
            reason = "cap"
        elif idx.matches(text):
            reason = "overlap"
        if reason:
            if required:
                raise ValueError(f"Required record failed {reason}: {r['source']} {r['reference']}")
            stats[reason] += 1
            return False
        if PII.search(r["text"]):
            raise ValueError("Identifier detected")
        if r["slots"] is not None:
            audit(r)
        elif r["source"] not in LEGACY:
            raise ValueError("Only unannotated legacy rows may be intent-only")
        rows.append(r)
        sizes[r["intent"],r["language"]] += 1
        seen.add(text)
        keys[key] += 1
        if template:
            templates[template] += 1
        return True

    pilot = load(LOCAL/"pilot.jsonl")
    if len(pilot) != 2000:
        raise ValueError("Need approved pilot")
    legacy = {(r["source"],r["reference"]):r for r in pool if r["source"] in LEGACY}
    for r in pilot:
        ref = r["source"], r["reference"]
        if r["source"] in LEGACY:
            legacy.pop(ref)
        if r["source"] in {"Qwen3","authored"}:
            r["template"] = lookup[ref]
        accept(r, True)
    initial = set(keys)
    for r in legacy.values():
        revised = prepare_legacy(r)
        stats["legacy_reworded"] += revised["text"] != r["text"]
        accept(revised, True)
    for k in LABELS:
        for lang, goal in zip(("english", HI), targets(k)):
            choices = [(t,v) for t,v in forms[k,lang].items()
                       if v[0]=="expansion" or (MARK.search(t) and k not in ("REFLECTION","UNKNOWN"))]
            for turn in range(60):
                rng.shuffle(choices)
                for t, src in choices:
                    if sizes[k,lang] >= goal:
                        break
                    if turn < 3 and src[0] != "expansion":
                        continue
                    if templates[template_key(t)] >= LIMIT:
                        continue
                    r = draw(k,lang,t,src,rng,[])
                    r["template"] = template_key(t)
                    accept(r)
                if sizes[k,lang] >= goal:
                    break
            if sizes[k,lang] != goal:
                raise ValueError(f"{k} {lang}: {sizes[k,lang]} vs {goal}")
    stats["new_shapes"] = len(set(keys)-initial)
    stats["pilot_shapes"] = len(initial)
    stats["new_expansion_shapes"] = len({shape(r) for r in rows if r["source"]=="expansion"}-initial)
    scale_inventory(pool, rows)
    rng.shuffle(rows)
    return rows


def partition(rows):
    groups = components(rows, shape)
    used, selected = Counter(), set()
    by_lang = Counter()

    def take(g):
        selected.add(g[0]["family"])
        used.update(r["intent"] for r in g)
        by_lang.update((r["intent"],r["language"]) for r in g)

    for g in groups:
        if any(DEV_WORD.search(r["text"]) for r in g):
            take(g)
    for lang, n in [(HI, 14), ("english", 24)]:
        for g in sorted(groups, key=lambda x:(-len(x),x[0]["family"])):
            if g[0]["family"] in selected or any(r["language"] != lang for r in g):
                continue
            add = Counter(r["intent"] for r in g)
            if all(by_lang[k,lang]+v <= n for k,v in add.items()):
                take(g)
    # Reserve a mix of legacy and generated examples per intent. Whole groups only.
    for stage in ("legacy","any"):
        for g in sorted(groups, key=lambda x:(-len(x),x[0]["family"])):
            if g[0]["family"] in selected:
                continue
            if stage == "legacy" and not any(r["source"] in LEGACY for r in g):
                continue
            add = Counter(r["intent"] for r in g)
            if all(used[k]+v <= (sum(targets(k))//10) for k,v in add.items()):
                take(g)
    train = [r for r in rows if r["family"] not in selected]
    dev = [r for r in rows if r["family"] in selected]
    return train,dev


def validate_scale(train,dev):
    rows = train+dev
    shapes = Counter(map(shape,rows))
    templates = Counter(r["template"] for r in rows if r.get("template"))
    raw = Counter(map(skeleton,rows))
    if max(max(shapes.values()),max(templates.values()),max(raw.values())) > LIMIT:
        raise ValueError("Shape cap")
    if len(rows)!=10000 or sum(r["language"]==HI for r in rows)!=3500:
        raise ValueError("Size or language quota")
    for field in (shape,skeleton,lambda r:r.get("template")):
        if (set(map(field,train)) & set(map(field,dev))) - {None}:
            raise ValueError("Shared shape")
    for part in (train,dev):
        if len({(r["intent"],r["language"]) for r in part}) != 42:
            raise ValueError("Missing intent/language pair")
    new_forms = {r["template"] for r in rows if r["source"] == "expansion"}
    new_forms -= {r["template"] for r in rows if r["source"] in ("authored", "Qwen3")}
    titles = {s["value"] for r in rows for s in r["slots"] or [] if s["slot"] in ("task", "new_name")}
    if len(new_forms) < 400 or len(titles) < 500:
        raise ValueError("Insufficient new sentence forms or task titles")
    if len(dev) != 1000 or Counter(r["intent"] for r in dev) != Counter({k:sum(targets(k))//10 for k in LABELS}):
        raise ValueError("Dev quota")
    validate(rows)
    return dict(new_templates=len(new_forms), titles=len(titles), shapes=len(shapes), max_shape=max(shapes.values()), max_template=max(templates.values()),
                max_skeleton=max(raw.values()), families=len({r["family"] for r in rows}),
                annotated=sum(r["slots"] is not None for r in rows),
                spans=sum(len(r["slots"] or []) for r in rows))


def check_alignment(rows):
    from train.model import tokenizer, align
    tok = tokenizer()
    batch = tok([r["text"] for r in rows], return_offsets_mapping=True)
    longest = max(map(len,batch.input_ids))
    if longest > 64:
        raise ValueError("Input would be truncated")
    for r, offsets in zip(rows,batch.offset_mapping):
        align(offsets,r["slots"])
    return longest


def build():
    from .localization import checks
    (LOCAL/"ready").unlink(missing_ok=True)
    idx = protected()
    sources, stats, screening = defaultdict(Counter),Counter(),{}
    pool = list(collect(idx,sources))
    for key in REASONS:
        sources["legacy"].setdefault(key,0)
    for r in pool:
        r["language"] = language(r)
    rows = assemble(idx,pool,stats)
    print("Assembled",len(rows),stats,flush=True)
    train,dev = partition(rows)
    print("Dev", len(dev),counts(dev)["intent"],flush=True)
    info = validate_scale(train,dev)
    info["localization"] = checks(train,dev)
    info["max_tokens"] = check_alignment(rows)
    scale_inventory(pool,train+dev)
    OUT.mkdir(exist_ok=True)
    for name, part in [("train",train),("dev",dev)]:
        save(OUT/f"{name}.jsonl",part)
    digest = verify(directory=OUT,summary=screening)
    report = dict(**info,sha256=digest, screened=screening, sources=sources, selection=stats,
                  training_authorized=False, seed=SEED, train=counts(train),dev=counts(dev),all=counts(rows))
    (OUT/"report.json").write_text(json.dumps(report,indent=2),encoding="utf8")
    sample = random.Random(SEED+1).sample(rows,100)
    save(OUT/"sample100.jsonl",sample)
    (OUT/"sample100.md").write_text(review_table(sample,"sample100").replace("random pilot","random scaled"),
                                    encoding="utf8")
    print(len(train),len(dev),info,digest)


if __name__ == "__main__":
    build()
