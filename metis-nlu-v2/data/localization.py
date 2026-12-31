"""Independent example vocabulary, spoken clock forms and pilot checks."""
import re
from collections import Counter

# Handwritten examples, unrelated to the identities in any source.
FIRST = """Rahul Priya Neha Arjun Anjali Amit Rohit Kavya Sandeep Pooja
Ravi Sneha Vikram Ananya Aditya Meera Karan Divya Varun Aditi
Rohan Swati Abhishek Nisha Akash Riya Nikhil Simran Vivek Isha
Manish Shreya Ashish Sakshi Gaurav Shruti Deepak Pallavi Rajesh Kiran
Nitin Shweta Akshay Sonal Vikas Ritu Rakesh Suman Raj Ankit
Sunil Madhuri Kartik Lakshmi Ajay Nandini Harsh Kriti Dhruv Asha
Suresh Ishita Sanjay Geeta Pranav Tanya Rajiv Rekha Anand Deepa
Prakash Preeti Arvind Namrata Imran Fatima Mohit Aparna Sameer Ayesha""".split()
KIN = "Mom Dad Amma Papa Bhaiya Didi Nana Nani Dada Dadi Chacha Chachi Mausi Mummy Appa Bua".split()
NAMES = FIRST + KIN
RESERVED = "Tanvi Siddharth Pankaj Vaishali Rishabh Aishwarya".split()
RETIRED = re.compile(r"\b(?:zy|vex|qu|xo|bli|plo|twi|kru|nex|fizz|dru|zor)"
                     r"(?:vox|puff|nix|bot|zip|quill|zo|dax)\b", re.I)
PARTS = {"subah": set(range(5,12)), "dopahar": {12,1,2,3,4},
         "shaam": {5,6,7}, "raat": {8,9,10,11,12}}
CLOCK = re.compile(r"\b(subah|subha|shaam|sham|raat|dopahar)\s+"
                   r"(?:(saade|sawa|paune)\s+)?(\d{1,2})"
                   r"(?:(?::|\s+)(\d\d))?\s*(am|pm)?\b", re.I)


def spoken(rng, alarm):
    part = rng.choice(["subah", "subah", "subah", ""] if alarm else
                      ["subah", "shaam", "raat", "dopahar", "", "shaam"])
    hours = sorted(PARTS[part]) if part else list(range(5,12))
    hour = rng.choice(hours)
    if part == "raat" and hour == 12:
        hour = 10
    prefix = rng.choice(["", "", "", "saade", "sawa"] if hour >= 3 else [""])
    return " ".join(x for x in (part, prefix, str(hour), "baje") if x)


def check_clock(text):
    if re.search(r"\b(?:baje\s+baje|(?:am|pm)\s+baje|(?:subah|shaam|raat|dopahar)\s+"
                 r"(?:subah|shaam|raat|dopahar))\b", text, re.I):
        raise ValueError("Repeated time marker")
    for m in CLOCK.finditer(text.lower()):
        part, fraction, digit, minutes, period = m.groups()
        part = {"sham": "shaam", "subha": "subah"}.get(part, part)
        h = int(digit)
        if not 1 <= h <= 12 or int(minutes or 0) >= 60:
            raise ValueError("Invalid hour or minute")
        if fraction == "paune":
            h = h-1 or 12
        want = "am" if part == "subah" or (part == "raat" and h == 12) else "pm"
        if h not in PARTS[part] or (period and period != want):
            raise ValueError("Clock conflicts with daypart")


def replace_span(row, span, value):
    start, end = span["start"], span["end"]
    delta = len(value) - (end-start)
    row["text"] = row["text"][:start] + value + row["text"][end:]
    for other in row["slots"]:
        if other["start"] >= end:
            other["start"] += delta
            other["end"] += delta
    span.update(value=value, end=start+len(value))


def adapt(row):
    # Imported slots were decoded before changing whitespace or word lengths.
    for s in row["slots"]:
        v = s["value"]
        if s["slot"] == "person" and v not in NAMES:
            title = re.match(r"^(dr|prof)\.?\s+", v, re.I)
            name = v.split()[-1]
            if name not in FIRST:
                name = FIRST[row["reference"] % len(FIRST)]
            replace_span(row, s, (title[0] if title else "") + name)
        if s["slot"] != "time" or row["language"] != "hinglish":
            continue
        before, after = row["text"][:s["start"]], row["text"][s["end"]:]
        part = re.search(r"\b(subah|shaam|raat|dopahar) $", before, re.I)
        digital = re.fullmatch(r"(\d{1,2})(?:\s*:\s*(\d\d))?\s*(am|pm)", v.lower())
        if digital and part:
            check_clock(part[0] + v)
            s["start"] = part.start()
            marker = re.match(r" (?:baje|sharp pe|pe)\b", after)
            if marker:
                s["end"] += len(marker[0])
            hour, mm, _ = digital.groups()
            frac = {"00": "", "30": "saade ", "15": "sawa "}[mm or "00"]
            replace_span(row, s, f"{part[1].lower()} {frac}{hour} baje")
        elif re.search(r"\d+ 30 baje$", v):
            replace_span(row, s, re.sub(r"(\d+) 30 baje$", r"saade \1 baje", v))
        elif " : " in v or "subha " in v or "bajhe" in v:
            replace_span(row, s, v.replace(" : ", ":").replace("subha ", "subah ").replace("bajhe","baje"))


def reserve(dev, idx, train):
    """Assign names after family selection, without changing family membership."""
    seen = {r["text"].casefold() for r in train + dev}
    assigned = 0
    for r in dev:
        for s in r["slots"]:
            if s["slot"] != "person" or s["value"] in KIN:
                continue
            old = s["value"]
            new = RESERVED[assigned % len(RESERVED)]
            replace_span(r, s, old[:-len(old.split()[-1])] + new)
            if idx.matches(r["text"]) or r["text"].casefold() in seen:
                replace_span(r, s, old)
                continue
            seen.add(r["text"].casefold())
            assigned += 1
            if assigned == 2 * len(RESERVED):
                return


def checks(train, dev):
    stats = Counter()
    held = set(RESERVED)
    used = set()
    for split, rows in (("train", train), ("dev", dev)):
        for r in rows:
            text = r["text"]
            if RETIRED.search(text):
                raise ValueError("Retired alias anywhere in utterance")
            if split == "train" and set(re.findall(r"\w+", text.casefold())) & {n.casefold() for n in held}:
                raise ValueError("Reserved name leaked into training")
            hi = r["language"] == "hinglish"
            if hi:
                check_clock(text)
            for s in r["slots"] or []:
                v = s["value"]
                if s["slot"] == "person":
                    name = re.sub(r"^(?:dr|prof)\.?\s+", "", v, flags=re.I)
                    if name not in NAMES + RESERVED:
                        raise ValueError("Unexpected person value")
                    used.add(name)
                    stats["family_words" if name in KIN else "first_names"] += 1
                if hi and s["slot"] == "time" and re.search(r"\d", v):
                    stats["clocks"] += 1
                    stats["spoken"] += int("baje" in v)
                if hi and s["slot"] == "date":
                    stats["dates"] += 1
                    stats["date_first"] += int(s["start"] == 0)
    if stats["dates"] and stats["date_first"] * 2 > stats["dates"]:
        raise ValueError("Too many date-first Hinglish requests")
    if not held <= used or not stats["family_words"]:
        raise ValueError("Missing reserved names or family terms")
    if not stats["clocks"] or stats["spoken"] < 0.75 * stats["clocks"]:
        raise ValueError("Too few spoken Hinglish clock times")
    return stats
