"""Instantiate individually reviewed whole utterances. Never join clause banks."""
import json
import re
from collections import defaultdict
from pathlib import Path

from .localization import spoken
from .schema import LABELS
from .templates import VALUES
from .patterns import TITLES, TASKS, TITLE_GROUPS

HERE = Path(__file__).parent
SLOT = dict(P="person", A="task", V="task", G="task", H="task", J="task", O="task",
            N="new_name", D="date", T="time", U="duration", M="message", R="priority")
MARK = re.compile(r"\{([a-z_]+):([^{}]+)\}|\b([PAVGHJONDTUMRB])\b")
DAY = "Monday Tuesday Wednesday Thursday Friday Saturday Sunday".split()
TOPICS = "book fair|college trip|workshop|science exhibition|internship|debate|budget|library visit|design review|lab test|career fair|seminar|field trip|hackathon|interview|project demo|course registration|campus tour|study group|lab setup".split("|")
PROJECTS = "Campus Map|Orion|Green Roof|Pocket Lab|Solar Cart|Library Search|Study Buddy|Rain Gauge|Book Swap|Water Monitor|Air Tracker|Garden Planner|Campus Shuttle|Bike Share|Meal Planner|Solar Dryer|Lab Monitor|Study Timer|Note Scanner|Paper Trail|Smart Irrigation|Book Finder|Food Rescue|Recycling App".split("|")
HINDI = "doodh lena|fees bharna|file bhejna|bread laana|kapde dhona|slides banana|notes share karna|bill bharna|form jama karna|report likhna|parcel lena|ticket book karna|daal laana|assignment karna|laptop charge karna|samaan pack karna|printout lena|lunch order karna|books lautana|room saaf karna|cycle theek karna|email bhejna|notes laana|project dikhana|chai banana|dinner banana|photo bhejna|meeting rakhna|presentation banana|documents laana".split("|")
MESSAGES = "I'm running late|I'm on my way|the room is locked|I'm at the gate|I got your notes|the meeting moved upstairs|I'm waiting outside|I'll be there soon|my train got delayed|the library is closed|I found the keys|I'll bring the books|I'm free now|I left the file at home|lunch is ready|I made it home|I'll send the link|I need a lift|the bus just left|we're meeting in the lab".split("|")
HIMSG = "main late hoon|main gate pe hoon|file mil gayi|bus nikal gayi|main aa raha hoon|class cancel ho gayi|lunch ready hai|abhi busy hoon|notes bhej dena|main bahar hoon|ghar pahunch gaya|kal milte hain|main raste mein hoon|mujhe thoda time lagega|call kar lena|main library mein hoon|meeting khatam ho gayi|train late hai".split("|")
DELIVERY = "notes|lab manual|project files|signed form|presentation slides|receipts|tickets|draft|photos|spreadsheet|meeting minutes|book|cables|documents|schedule|invoice|report|assignment|printouts|charger".split("|")


SHORT = TASKS + "library renewal|cab booking|assignment upload|water filter repair|room booking|fee payment|groceries|passport photos|train tickets|grocery run|birthday shopping|college forms|office paperwork|presentation prep|maths practice|WiFi recharge|electricity bill|course registration|room inspection|budget planning|movie tickets|bike service|phone repair|coffee break|report submission|lab test|data backup|project review|ticket booking|printer setup|flight booking|team practice|school fees|gym membership|travel claim|paper submission|history revision|dentist appointment|internship application|project demo|lab report|loan payment|library visit|group study|final draft|tax filing|gym fees|mess bill|coding practice|lunch order|trip planning|class notes".split("|")
ARTICLE = set()
for line in TITLE_GROUPS.strip().splitlines():
    verbs, objects = line.split(" :: ")
    objects = objects.replace('history readings', 'history chapters').replace('economics lectures', 'economics notes')
    if verbs.startswith(("buy|","wash|")):
        continue
    for v in verbs.split("|"):
        for o in objects.split("|"):
            ARTICLE.add((v+" "+o, v+" the "+o))
ARTICLE = dict(ARTICLE)
RENAME = [
    ("rent", "flat rent"), ("grocery run", "weekly groceries"), ("flight", "book flight tickets"),
    ("college fees", "semester fees"), ("notes", "chemistry notes"), ("demo", "client demo"),
    ("project", "project report"), ("homework", "maths homework"), ("gym", "leg day"),
    ("backup", "photo backup"), ("meeting", "design meeting"), ("revision", "exam revision"),
    ("books", "return library books"), ("bills", "electricity bill"), ("assignment", "physics assignment"),
    ("interview", "mock interview"), ("slides", "final slides"), ("tickets", "train tickets"),
    ("call", "support call"), ("presentation", "practice presentation"), ("test", "unit test"),
    ("feedback", "design feedback"), ("packing", "trip packing"), ("forms", "scholarship forms"),
    ("laundry", "wash uniforms"), ("practice", "guitar practice"), ("review", "code review"),
    ("application", "internship application"), ("workout", "strength training"), ("photos", "passport photos"),
    ("shopping", "book shopping"), ("budget", "trip budget"), ("plan", "business plan"),
    ("repairs", "bike repairs"), ("results", "lab results"), ("errands", "bank errands"),
    ("delivery", "parcel delivery"), ("printing", "print receipts"), ("fees", "tuition fees"),
    ("report", "progress report"), ("training", "team training"), ("pickup", "station pickup"),
    ("reading", "chapter four"), ("setup", "printer setup"), ("quiz", "economics quiz"),
    ("draft", "proposal draft"), ("coffee", "coffee with team"), ("travel", "travel bookings"),
    ("submission", "thesis submission"), ("registration", "exam registration"),
    ("plan dinner", "plan team dinner"), ("resume", "resume update"), ("tax", "tax return"),
    ("recharge", "phone recharge"), ("cleaning", "room cleaning"), ("groceries", "market run"),
    ("booking", "hotel booking"), ("video", "edit video"), ("email", "reply to email"),
    ("database", "database migration"), ("math", "algebra practice"), ("sports", "cricket practice"),
    ("dentist", "dental checkup"), ("music", "piano lesson"), ("checklist", "travel checklist"),
    ("workshop", "robotics workshop"), ("garden", "water plants"), ("client", "client follow up"),
    ("calendar", "update calendar"), ("visit", "library visit"), ("appointment", "eye exam"),
    ("portfolio", "design portfolio"), ("lab", "finish lab record"), ("exam", "mock exam"),
    ("project review", "capstone review"), ("bike", "bike service"), ("course", "finish online course"),
]


def sentences():
    items = defaultdict(dict)
    for label, lang, text, attempt, line in json.loads((HERE/"qwen_review.json").read_text()):
        items[label,lang].setdefault(text, ("Qwen3", f"{attempt}.{line}"))
    for name, lang in [("english", "english"), ("romanised", "hinglish")]:
        lines = (HERE/(name+".txt")).read_text(encoding="utf8").splitlines()
        assert lines[::2] == LABELS
        for label, group in zip(lines[::2], lines[1::2]):
            for i, text in enumerate(group.split("|")):
                items[label,lang].setdefault(text, ("authored", f"{name}.{i}"))
    return items


def draw(label, lang, template, origin, rng, titles):
    text, spans, last = "", [], 0
    hi = lang == "hinglish"
    pair = rng.choice(RENAME) if label=="RENAME_TASK" else None
    def connector(words):
        if hi and text.endswith(" baje"):
            return re.sub(r"^ pe\b", "", words)
        if hi and text.endswith(("kal", "parso")):
            return re.sub(r"^ ko\b", "", words)
        return words

    for match in MARK.finditer(template):
        prefix = template[last:match.start()]
        last = match.end()
        tag, value, code = match.groups()
        if code:
            tag = SLOT.get(code)
            if code == "B":
                value = rng.choice(TOPICS)
            elif code == "O":
                value = rng.choice(PROJECTS)
            elif code == "P":
                value = rng.choice(VALUES["person"])
            elif code == "D":
                value = rng.choice(DAY + (["kal","parso"] if hi else []))
            elif code == "T" and hi:
                value = spoken(rng, label == "CREATE_ALARM")
            elif code == "T":
                hours = range(5,11) if label=="CREATE_ALARM" else range(7,12)
                value = str(rng.choice(hours)) + rng.choice(["",":15",":30",":45"]) + rng.choice(
                    [" am"] if label=="CREATE_ALARM" else [" am"," pm"])
            elif code == "U":
                n = rng.choice([5,10,15,20,25,30,40,45,50,60])
                if label=="CREATE_TIMER" and template[match.end():].startswith((" timer"," countdown")):
                    value = f"{n} minute"
                elif label=="POSTPONE_TASK":
                    value = rng.choice(["two days","a week","three hours","an hour","a day"])
                else:
                    value = f"{n} " + rng.choice(["minute","minutes","min"] if hi else ["minutes","mins"])
            elif code == "R":
                value = rng.choice(["high","medium","low","top"])
            elif code == "M":
                value = rng.choice(HIMSG if hi else MESSAGES)
            elif code in ("H","J"):
                value = rng.choice(HINDI)
                if code=="H":
                    value = value[:-1]+"e"
            elif code=="G" or (code=="V" and template[match.end():].startswith(" to P")):
                verb = rng.choice(["bring","send","deliver","return"])
                value = verb + ("ing" if code=="G" else "") + " the " + rng.choice(DELIVERY)
            elif code == "N":
                value = pair[1]
            elif code in ("V","A"):
                if pair:
                    value = pair[0]
                elif label=="UNKNOWN" or hi:
                    value = rng.choice(SHORT)
                else:
                    value = titles.pop() if titles else rng.choice(TITLES[len(TASKS):])
                value = value.replace("history readings", "history chapters").replace("economics lectures", "economics notes")
                if code=="V":
                    value = ARTICLE.get(value, value)
        quote = code in ("A","N") and not hi and label not in ("UNKNOWN",)
        text += connector(prefix) + ('"' if quote else "")
        if label != "UNKNOWN" and tag:
            spans.append(dict(slot=tag, start=len(text), end=len(text)+len(value), value=value))
        text += value + ('"' if quote else "")
    text += connector(template[last:])
    return dict(text=text, intent=label, slots=spans, language=lang, source=origin[0],
                reference=f"{label}.{lang}.{origin[1]}", style="casual")
