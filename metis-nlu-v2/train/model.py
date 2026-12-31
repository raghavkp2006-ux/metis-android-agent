import hashlib

import torch
from torch import nn
from transformers import AutoModel, AutoTokenizer

from data.schema import BIO, LABELS, LOCAL

REV = "afd9f36c7923d54e97903922ff1b260d091d202f"
BASE = "google/muril-base-cased"


def source():
    folder = LOCAL / "base"
    if not folder.is_dir():
        return BASE
    with (folder / "pytorch_model.bin").open("rb") as f:
        if hashlib.file_digest(f, "sha256").hexdigest() != "e65e3b7aaa3ce16d23fc4218783efd0417880655f8f398e6cb1a111a0de0c95f":
            raise ValueError("Incomplete or unexpected base weights")
    return str(folder)


def tokenizer():
    # MuRIL uses BertPreTokenizer. A Mistral regex rewrite would alter its input.
    tok = AutoTokenizer.from_pretrained(source(), revision=REV, use_fast=True,
                                        token=False, fix_mistral_regex=False)
    if not tok.is_fast:
        raise RuntimeError("Need character offsets")
    return tok


class Joint(nn.Module):
    def __init__(self, encoder=None):
        super().__init__()
        self.encoder = encoder if encoder is not None else AutoModel.from_pretrained(
            source(), revision=REV, token=False, add_pooling_layer=False)
        self.drop = nn.Dropout(0.1)
        self.intent = nn.Linear(self.encoder.config.hidden_size, len(LABELS))
        self.bio = nn.Linear(self.encoder.config.hidden_size, len(BIO))

    def forward(self, input_ids, attention_mask):
        x = self.drop(self.encoder(input_ids=input_ids, attention_mask=attention_mask).last_hidden_state)
        return self.intent(x[:, 0]), self.bio(x)


def align(offsets, spans):
    tags = [-100 if spans is None or a == b else 0 for a, b in offsets]
    for s in spans or []:
        left, right = s["start"], s["end"]
        indices = [i for i, (a, b) in enumerate(offsets) if b > left and a < right and a != b]
        if not indices or offsets[indices[0]][0] != left or offsets[indices[-1]][1] != right:
            raise ValueError("Truncated or unaligned slot")
        for j, i in enumerate(indices):
            if tags[i]:
                raise ValueError("Overlapping slots")
            tags[i] = BIO.index(("I-" if j else "B-") + s["slot"])
    return tags


def decode(offsets, ids):
    spans, prev = [], None
    for (a, b), i in zip(offsets, ids):
        if a == b or i == 0:
            prev = None
            continue
        prefix, slot = BIO[i].split("-")
        if prefix == "I" and spans and spans[-1][0] == slot and prev == slot:
            spans[-1][2] = b
        else:
            spans.append([slot, a, b])
        prev = slot
    return spans


def encode(rows, tok):
    batch = tok([r["text"] for r in rows], max_length=64, truncation=True, padding="max_length",
                return_offsets_mapping=True)
    targets = [align(o, r["slots"]) for o, r in zip(batch["offset_mapping"], rows)]
    return tuple(torch.tensor(x) for x in (batch["input_ids"], batch["attention_mask"],
                                          [LABELS.index(r["intent"]) for r in rows], targets))
