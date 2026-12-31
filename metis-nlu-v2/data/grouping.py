"""Group all cross-source neighbors transitively before assigning any split."""
import hashlib
from collections import Counter, defaultdict

from rapidfuzz import fuzz, process

from .annotations import skeleton
from .check import norm


def components(rows, shape=skeleton):
    parent = list(range(len(rows)))

    def root(i):
        while i != parent[i]:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    def join(i, j):
        a, b = root(i), root(j)
        if a != b:
            parent[max(a, b)] = min(a, b)

    keys = [norm(r["text"]) for r in rows]
    patterns = [shape(r) for r in rows]
    templates = {}
    for i, r in enumerate(rows):
        if r.get("template"):
            join(i, templates.setdefault(r["template"], i))
    for seq, cutoff in [(keys, 87), ([" ".join(sorted(k.split())) for k in keys], 87),
                        (patterns, 93)]:
        for i, key in enumerate(seq):
            for _, _, j in process.extract_iter(key, seq[:i], scorer=fuzz.ratio, score_cutoff=cutoff):
                join(i, j)
    groups = defaultdict(list)
    for i, row in enumerate(rows):
        groups[root(i)].append(row)
    for group in groups.values():
        name = hashlib.sha256("\n".join(sorted(norm(r["text"]) for r in group)).encode()).hexdigest()[:16]
        for r in group:
            r["family"] = name
    return list(groups.values())


def split(rows):
    groups = components(rows)
    n, human, total = Counter(), Counter(), Counter()
    dev, train = [], []
    # Whole connected components only. Prefer genuine legacy inputs, then fill
    # remaining per-class targets without using label performance.
    for src, goal in [("data.csv", 5), ("train_pool_clean.csv", 6), (None, 10)]:
        for group in sorted(groups, key=lambda g: (len(g), g[0]["family"])):
            if group[0]["family"] in total or any(r["source"] == "my_train.csv" for r in group):
                continue
            if src and not any(r["source"] == src for r in group):
                continue
            add = Counter(r["intent"] for r in group)
            if any(n[k]+v > goal for k,v in add.items()):
                continue
            dev.extend(group)
            n.update(add)
            human.update(r["intent"] for r in group if r["source"] == "data.csv")
            total[group[0]["family"]] += len(group)
    train = [r for g in groups if g[0]["family"] not in total for r in g]
    if not human or min(n.values(), default=0) < 5 or set(n) != {r["intent"] for r in rows}:
        raise ValueError(f"Insufficient grouped dev coverage: {n}")
    return train, dev
