"""Offline optional NER audit and reviewed position-based alias substitution."""
import hashlib
import json
import re

from .schema import LOCAL
from .templates import VALUES

TOKEN = re.compile(r"[^\W\d_]+", re.UNICODE)
PII = re.compile(r"\S+@\S+\.\S+|(?:\+?\d[\s().-]*){8,}|https?://\S+|@\w{3,}", re.I)
CACHE = LOCAL / "ner_indices.json"


def detect(texts):
    import torch
    from transformers import AutoModelForTokenClassification, AutoTokenizer

    folder = LOCAL / "ner"
    with (folder / "model.safetensors").open("rb") as f:
        if hashlib.file_digest(f, "sha256").hexdigest() != "b04492186cfb45a64908487a17a9f8d6ddec3a403ef39db5bca688f0fa702a34":
            raise ValueError("NER checksum")
    model = AutoModelForTokenClassification.from_pretrained(folder).eval().cuda()
    tok = AutoTokenizer.from_pretrained(folder, use_fast=True)
    people = {i for i, label in model.config.id2label.items() if label.endswith("PER")}
    result = []
    with torch.inference_mode():
        for i in range(0, len(texts), 64):
            chunk = texts[i:i+64]
            batch = tok(chunk, return_offsets_mapping=True, padding=True, return_tensors="pt")
            offsets = batch.pop("offset_mapping").tolist()
            predictions = model(**batch.to("cuda")).logits.argmax(-1).tolist()
            for text, off, tags in zip(chunk, offsets, predictions):
                starts = {a for (a,b), tag in zip(off,tags) if b>a and tag in people}
                result.append([j for j,m in enumerate(TOKEN.finditer(text)) if any(m.start() <= a < m.end() for a in starts)])
    return result


def indices(texts):
    keys = [hashlib.sha256(t.encode()).hexdigest() for t in texts]
    cache = json.loads(CACHE.read_text()) if CACHE.exists() else {}
    missing = {key: t for key, t in zip(keys, texts) if key not in cache}
    if missing:
        cache.update(zip(missing, detect(list(missing.values()))))
        CACHE.write_text(json.dumps(cache))
    return [cache[k] for k in keys]


def substitute(text, positions, seed):
    tokens = list(TOKEN.finditer(text))
    aliases = VALUES["person"]
    for i in sorted(positions, reverse=True):
        m = tokens[i]
        value = aliases[(seed + i) % len(aliases)]
        text = text[:m.start()] + value + text[m.end():]
    return text
