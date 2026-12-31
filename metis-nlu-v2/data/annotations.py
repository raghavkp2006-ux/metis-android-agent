"""Explicit annotations for reviewed legacy and public records."""
import json
import re
from collections import Counter

from .check import norm
from .schema import LABELS, SLOTS
from .sources import HERE

SLOT = dict(a="task", n="new_name", d="date", t="time", u="duration", p="person",
            m="message", r="priority")
LANG = re.compile(r"\b(?:aaj|kal|subah|raat|shaam|dopahar|kya|abhi|maine|mera|meri|mere|mujhe|"
                  r"karo|karna|karne|kar|kaam|karwa|chahiye|hoga|baje|lagao|yaad|dilana|batao|"
                  r"kaunsa|zara|yaar|bhai|suno|fatafat|nahi|nhi|chalao|dikhao|aur|kiya|bana|"
                  r"bhej|ko|wala|wali|hai|hain|tha|ka|liye|mein|hata|agle|hafte|kardo|pehle)\b", re.I)


def language(row):
    if row["language"] != "unmarked":
        return row["language"]
    return "hinglish" if LANG.search(row["text"]) else "english"


def decode(text, code):
    """One-letter types with inclusive, zero-based whitespace-token ranges."""
    if code == "-":
        return []
    words = list(re.finditer(r"\S+", text))
    spans = []
    if not re.fullmatch(r"(?:[andtuprm]\d+(?:-\d+)?)+", code):
        raise ValueError("Bad annotation syntax")
    for tag, a, b in re.findall(r"([a-z])(\d+)(?:-(\d+))?", code):
        start, end = words[int(a)].start(), words[int(b or a)].end()
        while text[start] in "'\"(":
            start += 1
        while text[end-1] in "'\".,:;?!)":
            end -= 1
        if tag in ("p", "d") and text[start:end].endswith("'s"):
            end -= 2
        spans.append(dict(slot=SLOT[tag], start=start, end=end, value=text[start:end]))
    return spans


def reviewed(pool):
    lookup = {(r["source"], r["reference"]): r for r in pool}
    for source, ref, expected, lang, code in json.loads((HERE / "reviewed.json").read_text()):
        # Rows excluded by the personal checker are never reintroduced here.
        row = lookup.get((source, ref))
        if row is None:
            continue
        if expected != row["intent"]:
            raise ValueError(f"Source label changed at {source}:{ref}")
        row["language"] = lang
        if code != "=":
            row["slots"] = decode(row["text"], code)
        yield row


def skeleton(row):
    text = row["text"]
    for s in reversed(row["slots"] or []):
        text = text[:s["start"]] + " SLOT" + s["slot"] + " " + text[s["end"]:]
    key = norm(text)
    return re.sub(r"^(?:(?:please|pls|um|yo|hey|bhai|yaar|zara|suno|abhi|fatafat|can you|could you) )+"
                  r"| (?:please|pls|plz|now|for me|right now)$", "", key)


def audit(row):
    k = row["intent"]
    if k not in LABELS or row["language"] not in ("english", "hinglish"):
        raise ValueError("Missing taxonomy label or language")
    if row["slots"] is None or any(s["slot"] not in SLOTS for s in row["slots"]):
        raise ValueError("Unreviewed slots")
    kinds = Counter(s["slot"] for s in row["slots"])
    required = {
        "CALL_PERSON": {"person"}, "COMPLETE_TASK": {"task"}, "CREATE_ALARM": {"time"},
        "CREATE_PROMISE": {"person", "task"}, "CREATE_REMINDER": {"task"},
        "CREATE_TASK": {"task"}, "CREATE_TIMER": {"duration"}, "DELETE_TASK": {"task"},
        "PERSON_COMMITMENTS": {"person"}, "POSTPONE_TASK": {"task"},
        "PRIORITIZE_TASK": {"priority","task"}, "PROJECT_STATUS": {"task"},
        "RENAME_TASK": {"task","new_name"}, "SEND_MESSAGE": {"person","message"},
    }
    if not required.get(k, set()).issubset(kinds):
        raise ValueError(f"Incomplete slots for {k} at {row.get('reference')}")
    if k == "POSTPONE_TASK" and not {"date", "time", "duration"}.intersection(kinds):
        raise ValueError("Rescheduling requires a destination")
    if k == "UNKNOWN" and kinds:
        raise ValueError("Rejected requests have no executable slots")
    if k == "RENAME_TASK" and len({norm(s["value"]) for s in row["slots"]
                                    if s["slot"] in {"task","new_name"}}) != 2:
        raise ValueError("Rename must change the title")
    if re.search(r"[\u0900-\u097f]",row["text"]):
        raise ValueError("Expected Latin script")
