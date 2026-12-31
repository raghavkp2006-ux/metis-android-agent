"""Each line has train, dev and independent review families, in that order."""
import re

from .localization import NAMES, spoken
from .schema import LABELS, SLOTS

GRAMMAR = """
CALL_PERSON|call {person}|dial {person}|ring {person}|{person} ko phone karo|{person} ko call laga|give {person} a call|phone milao {person} ko|connect me by phone with {person}
CHECK_CALENDAR|calendar {date}|am I free {date} at {time}|show meetings for {date}|{date} ka schedule dikhao|{date} ko {time} pe free hu kya|what's booked for {date}|{date} ka calendar kholo|any appointments on {date} past {time}
CHECK_MEMORY|find my notes on {task}|what do you remember about {task}|search memory for {task}|{task} ke notes dikhao|{task} ke bare me kya yaad hai|look up what I saved about {task}|memory me {task} dhundo|pull up my old note about {task}
CHECK_TASKS|tasks {date}|show pending tasks for {date}|what's due {date}|{date} ke kaam dikhao|{date} ki todo list kholo|list outstanding items for {date}|{date} ko kitne kaam baaki hain|which tasks fall on {date}
COMPLETE_TASK|mark {task} done|complete {task}|check off {task}|{task} ko done kar do|{task} complete karo|tick {task} off the list|{task} ko finished mark karo|close out the task called {task}
CREATE_ALARM|alarm {time}|wake me up {date} at {time}|set alarm for {time}|{time} ka alarm lagao|{date} {time} pe uthana|make my alarm ring at {time}|{time} pe jaga dena|I need a wake up alarm for {time}
CREATE_PROMISE|log my promise to {person} to {action}|I promised {person} I'd {action}|save commitment to {person} to {action}|{person} se promise kiya {action}|{person} ko vaada kiya hai {action}|record that I owe {person} this commitment to {action}|{person} se kiya promise likho {action}|note the pledge I made to {person} to {action}
CREATE_REMINDER|remind me to {action} at {time}|reminder {date} {task}|ping me in {duration} to {action}|{time} pe {task} yaad dilana|{date} ko {task} ka reminder laga|notify me about {task} on {date}|{task} ke liye {time} ko yaad dila dena|give me a nudge to {action} in {duration}
CREATE_TASK|add task {task}|put {task} on my list|todo {action}|{task} ko list me daal|{date} ke liye task banao {task}|create a to do for {action}|naya kaam likho {task}|put down {task} as a task due {date}
CREATE_TIMER|timer {duration}|start a countdown for {duration}|set a {duration} timer|{duration} ka timer laga|{duration} ka countdown chalu karo|count down from {duration}|timer chalao {duration} ke liye|let a timer run for {duration}
DELETE_TASK|delete task {task}|remove {task} from my list|drop {task}|{task} hata do|{task} delete karo|erase the todo called {task}|list se {task} nikaal do|take {task} off my task list permanently
PERSON_COMMITMENTS|what did I promise {person}|promises to {person}|what do I owe {person}|{person} ko kya promise kiya|{person} ke saath commitments dikhao|list my outstanding pledges to {person}|{person} se kya vaada tha|which promises to {person} are still open
PLAN_DAY|plan {date} around {task}|organize my day {date}|make a day plan for {date} starting {time}|{date} ka din plan karo|{task} ke around din set karo|build me an agenda for {date}|{date} ka routine bana do|arrange my day around {task} at {time}
POSTPONE_TASK|postpone {task} to {date}|delay {task} by {duration}|move {task} to {time}|{task} ko {date} pe shift karo|{task} ko {duration} aage karo|push back {task} until {date}|{task} reschedule kar do {time} pe|defer the task {task} until {date}
PRIORITIZE_TASK|set {task} priority to {priority}|make {task} {priority} priority|prioritize {task}|{task} ki priority {priority} karo|{task} ko priority do|change the priority of {task} to {priority}|{task} ka priority level {priority} rakho|assign {priority} priority to {task}
PROJECT_STATUS|status of project {task}|how is the {task} project going|project progress {task}|{task} project ka kya haal hai|{task} project me kya baaki hai|how far along is project {task}|project {task} ka update do|what remains unfinished on the {task} project
REFLECTION|log a reflection about {task}|journal that {task} went well|record my day felt productive after {task}|aaj {task} acha gaya journal me likho|{task} ke baad din acha tha note karo|save today's reflection I struggled with {task}|diary me likho {task} mushkil tha|add to my daily reflection that {task} took effort
RENAME_TASK|rename {task} to {new_name}|change task name from {task} to {new_name}|retitle {task} as {new_name}|{task} ka naam {new_name} karo|{task} ko {new_name} rename kar|give {task} the new title {new_name}|{task} ka naam badal ke {new_name} rakho|replace the title of {task} with {new_name}
SEND_MESSAGE|text {person} {message}|message {person} saying {message}|send {person} a text {message}|{person} ko msg bhejo {message}|{person} ko likh do {message}|send an sms to {person} reading {message}|{person} ko message karna {message}|compose a text for {person} that says {message}
UNKNOWN|don't {verb} {task}|I already called {person}|did I {verb} {task}|{task} mat karna|{person} ko call nahi karna|{task} maybe|how are you|never {verb} {task}|was {task} deleted|I finished {task} yesterday|{task} ka kya|just chatting about {task}|not asking you to {verb} {task}|{task} ho gaya tha|was I supposed to {verb} {task}
WHAT_SHOULD_I_DO|what should I do next with {duration} free|pick my next task for {date}|suggest work for {duration}|{duration} hai kya karu|{date} pehle kya karna chahiye|recommend a task I can fit in {duration}|{date} konsa kaam pehle karu|which task would you suggest for a spare {duration}
"""
FAMILIES = {k: v for k, *v in (line.split("|") for line in GRAMMAR.strip().splitlines())}
assert sorted(FAMILIES) == sorted(LABELS)

TASKS = "budget report,lab notes,rent payment,travel booking,math revision,groceries,library books,weekly review,slides,internship form,design draft,testing,laundry,packing,invoice,coursework,website,team meeting,visa application,exam prep,room cleaning,client demo,project outline,dinner,workout,fees,shopping,presentation,physics assignment,portfolio,backup,tax return,code review,quiz,proposal,reading,expense sheet,network setup,water bill,school pickup,repair,registration,delivery,training,practice,feedback".split(",")
VALUES = {
    "task": TASKS,
    "new_name": TASKS + ["final " + t for t in TASKS],
    "action": "buy milk,revise maths,pay rent,book tickets,submit the form,review notes,check email,finish slides,send the report,water plants,do laundry,order food,pick up books,study physics,print tickets,return the keys,clean my room,call home,confirm the booking,charge the phone".split(","),
    "date": "today,tomorrow,tonight,day after tomorrow,this weekend,next week,next Monday,this Friday,kal,aaj,parso,Monday,Tuesday,Wednesday,Thursday,Friday,Saturday,Sunday".split(",") + [f"{d} {m}" for m in ("March", "July", "October") for d in range(1, 29)],
    "time": [f"{h}{mm} {ap}" for h in range(1, 13) for mm in ("", ":15", ":30", ":45") for ap in ("am", "pm")],
    "duration": [f"{n} {unit}" for n in range(2, 61) for unit in ("minutes", "mins", "seconds")] + ["an hour", "half an hour", "two hours", "ten minutes"],
    "person": NAMES,
    "message": "on my way,I'm outside,see you soon,please call back,running late,where are you,reach in ten,kal milte hain,ghar aa gaya,thanks for the notes,ok,send the link,are we still meeting,bring the file,can we talk tomorrow,don't wait for me,call me at five".split(","),
    "priority": ["high", "low", "medium", "urgent", "normal", "top"],
    "verb": "delete,remove,postpone,rename,prioritize,complete,add,delay,reschedule,cancel".split(","),
}


REVIEW_HI = {
    "CALL_PERSON": "{person} ka number dial kar do",
    "CHECK_CALENDAR": "{date} ki meetings ka time batao",
    "CHECK_MEMORY": "{task} par maine kya save kiya tha",
    "CHECK_TASKS": "{date} ki pending list bata do",
    "COMPLETE_TASK": "list me {task} par tick laga do",
    "CREATE_ALARM": "mujhe {date} ko {time} par alarm se uthao",
    "CREATE_PROMISE": "{person} se kiya hua vaada save karo {action}",
    "CREATE_REMINDER": "{duration} baad {task} yaad karana",
    "CREATE_TASK": "todo me ek entry aur daalna {task}",
    "CREATE_TIMER": "{duration} ki reverse counting shuru karo",
    "DELETE_TASK": "meri list se {task} mita dena",
    "PERSON_COMMITMENTS": "{person} ko diye hue promises batao",
    "PLAN_DAY": "{date} ka plan {time} se bana do",
    "POSTPONE_TASK": "{task} ab {date} tak taal do",
    "PRIORITIZE_TASK": "{task} ki importance {priority} set kar do",
    "PROJECT_STATUS": "{task} project kitna complete hua",
    "REFLECTION": "journal entry likhna aaj {task} me dikkat aayi",
    "RENAME_TASK": "{task} ki jagah title {new_name} likho",
    "SEND_MESSAGE": "{person} ko ye sms bhej do {message}",
    "WHAT_SHOULD_I_DO": "abhi {duration} free hu kaunsa kaam uthau",
}


def render(label, i, rng, style, *, clause=None, choices=None):
    template = REVIEW_HI[label] if i == -1 else FAMILIES[label][i]
    template = clause or template
    hi = i == -1 or bool(re.search(r"\b(ko|ka|ki|ke|pe|me kya|karo|kya|hai|se|likho|lagao|laga|chalao|hata|nahi|mat|tha|dikhao|bana|dena|milao|uthana)\b", template))
    prefix = {"voice": ["hey metis um ", "okay so ", "uh ", "um actually "],
              "casual": ["pls ", "please ", "quickly ", "bro ", "yo ", "just "],
              "short": [""], "plain": [""], "typo": ["", "pls "]}[style]
    if style == "typo":
        words = list(re.finditer(r"\b[a-zA-Z]{4,}\b", re.sub(r"\{\w+\}", lambda m: " " * len(m[0]), template)))
        if words:
            w = rng.choice(words)
            pos = rng.randrange(w.start()+1, w.end()-1)
            template = template[:pos] + template[pos+1:]
        else:
            prefix = ["plese "]
    text, spans, last = rng.choice(prefix), [], 0
    for m in re.finditer(r"\{(\w+)\}", template):
        text += template[last:m.start()]
        key = m[1]
        value = choices[key] if choices and key in choices else rng.choice(VALUES[key])
        if hi and key == "time" and not choices:
            value = spoken(rng, label == "CREATE_ALARM")
        if key == "new_name" and value == spans[0]["value"]:
            value = "updated " + value
        if label != "UNKNOWN":
            slot = "task" if key == "action" else key
            assert slot in SLOTS
            spans.append(dict(slot=slot, start=len(text), end=len(text)+len(value), value=value))
        text += value
        last = m.end()
    text += template[last:]
    if style == "casual":
        text = text.strip()
    if label != "UNKNOWN":
        dates = r"tomorrow morning|every Monday|this coming weekend|this weekend|this week|last month|next month|this month|next week|the weekend|the end of the month|the rest of the week|the next few days|every day|weekdays|daily|today|tomorrow|yesterday|aaj|kal|parso"
        times = r"after lunch|before lunch|before class|after class|after work|before dinner|before bed|first thing|during lunch|during the break|the afternoon"
        for tag, words in (("date", dates), ("time", times)):
            for m in re.finditer(r"\b(?:" + words + r")\b", text, re.I):
                if not any(s["start"] < m.end() and m.start() < s["end"] for s in spans):
                    spans.append(dict(slot=tag, start=m.start(), end=m.end(), value=m[0]))
        spans.sort(key=lambda s: s["start"])
    hi |= bool(re.search(r"\b(kal|aaj|parso|ghar)\b", text))
    if style == "short" and len(text.split()) > 5:
        style = "plain"
    return dict(text=text, intent=label, slots=spans, family=f"{label}/{i}", source="synthetic",
                language="hinglish" if hi else "english", style=style)
