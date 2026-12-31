"""Pinned upstream train splits. No public validation or test utterances."""
import csv
import hashlib
import json
import re
import tarfile
import zipfile
from itertools import islice
from urllib.request import urlopen
from shutil import copyfileobj

from .schema import LOCAL
from .templates import VALUES

FILES = {
    "amazon.tar.gz": ("https://amazon-massive-nlu-dataset.s3.amazonaws.com/amazon-massive-dataset-1.0.tar.gz",
                      "7df623fd2d300a4d235d6ee5bd396c9a28258d3a0ccb29abdb054506eba153f8"),
    "presto_v1.zip": ("https://storage.googleapis.com/gresearch/presto/presto_v1.zip",
                      "1fc671692cceb31fbda17e351e47f2cc52ee8779042f92dc26674cc0cca2167f"),
    "top.tsv": ("https://raw.githubusercontent.com/google-research-datasets/Hinglish-TOP-Dataset/fdd3998a6573130659bfa1ce4b1ebe698df2bf3a/Dataset/Human%20Annotated%20Data/train.tsv",
                "8bcf9a01e467a97195631f1ec9983af27ef9a752b6d8f8537764e81814102360"),
    "clinc.json": ("https://raw.githubusercontent.com/clinc/oos-eval/828f8093932c8fe6ca7936c3d2e52903b1c523de/data/data_full.json",
                   "36923c3705a59e08fe9c3883d8bc2dd966ef93e22cb78ac41171782a698d56e0"),
}


def path(name):
    dest = LOCAL / "public" / name
    dest.parent.mkdir(parents=True, exist_ok=True)
    url, sha = FILES[name]
    if not dest.exists():
        tmp = dest.with_suffix(".part-download")
        with urlopen(url, timeout=180) as src, tmp.open("wb") as out:
            copyfileobj(src, out)
        tmp.replace(dest)
    with dest.open("rb") as src:
        if hashlib.file_digest(src, "sha256").hexdigest() != sha:
            raise ValueError(f"Upstream checksum mismatch: {name}")
    return dest


def massive():
    with tarfile.open(path("amazon.tar.gz")) as tar:
        for i, line in enumerate(tar.extractfile("1.0/data/en-US.jsonl")):
            r = json.loads(line)
            if r["partition"] != "train":
                continue
            t = r["utt"]
            if r["intent"] == "alarm_set" and re.search(r"\d|wake|o'clock|morning|noon", t):
                yield i, t, "CREATE_ALARM"
            if r["intent"] == "calendar_query" and re.search(r"schedule|appointment|meeting|calendar", t):
                yield i, t, "CHECK_CALENDAR"


def top():
    with path("top.tsv").open(encoding="utf-8-sig") as f:
        for i, r in enumerate(csv.DictReader(f, delimiter="\t")):
            label = r["cs_parse"].split()[0][4:]
            if label in {"CREATE_TIMER", "CREATE_ALARM"} and "PERSON" not in r["cs_parse"]:
                yield i, r["cs_query"], label


def clinc():
    for i, (t, key) in enumerate(json.loads(path("clinc.json").read_text(encoding="utf8"))["train"]):
        if key in {"tell_joke", "thank_you", "goodbye", "what_are_your_hobbies", "greeting"}:
            yield i, t, "UNKNOWN"
        if key == "timer" and re.search(r"\b(seconds?|minutes?|hours?)\b", t):
            yield i, t, "CREATE_TIMER"


def presto():
    with zipfile.ZipFile(path("presto_v1.zip")) as z, z.open("presto_train.jsonl") as f:
        for i, line in enumerate(f):
            r = json.loads(line)
            if r["metadata"]["locale"] != "en-US" or r["metadata"]["split"] != "train":
                continue
            if not r["targets"].startswith("Initiate_call "):
                continue
            m = re.search(r"(?:callee|person) « ([^»]+) »", r["targets"])
            if not m:
                continue
            t = r["inputs"]
            if re.fullmatch(r"(?:please |can you |could you )?(?:call|dial|phone|ring) "
                            + re.escape(m[1]) + r"(?: please| now| for me)?[.?!]?", t, re.I):
                yield i, re.sub(re.escape(m[1]), VALUES["person"][i % len(VALUES["person"])], t, flags=re.I), "CALL_PERSON"


def candidates():
    for name, source in [("MASSIVE", massive), ("CLINC150", clinc), ("Hinglish-TOP", top), ("PRESTO", presto)]:
        for i, text, label in islice(source(), 80):
            yield dict(source=name, reference=i, text=text, intent=label, slots=None,
                       language="hinglish" if name == "Hinglish-TOP" else "english", style="public")
