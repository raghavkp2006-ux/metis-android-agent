"""Local generation only. Send author-written scenarios to loopback llama.cpp."""
import concurrent.futures
import json
import os
import urllib.request
from .schema import LABELS, LOCAL

MODEL = "unsloth/Qwen3-1.7B-GGUF"
REVISION = "d7f544eead698dbd1f15126ef60b45a1e1933222"
SHA256 = "b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897"

# Topic + examples are authored from scratch. No user or evaluation inputs.
SCENARIOS = {
    "CALL_PERSON": ("call a contact named Zynix by phone right now", "could you get Zynix on the phone?", "Zynix ko call laga do"),
    "CHECK_CALENDAR": ("ask which meetings or free time I have on Friday", "anything on my calendar Friday?", "Friday ko meri kya meetings hain?"),
    "CHECK_MEMORY": ("find my old notes or memories about the book fair", "what did I save about the book fair?", "book fair ke baare mein kuch yaad hai?"),
    "CHECK_TASKS": ("ask to see pending tasks or to-do list for Friday", "what's still on my list for Friday?", "Friday ke kaunse kaam baaki hain?"),
    "COMPLETE_TASK": ("mark the existing task named 'rent' as done", "tick off rent, I've paid it", "rent wala task done kar do"),
    "CREATE_ALARM": ("set a wake up alarm for 7 am", "wake me at 7 am", "7 am ka alarm laga dena"),
    "CREATE_PROMISE": ("record my promise to Zynix that I would bring the notes", "I promised Zynix I'd bring the notes", "Zynix se promise kiya tha notes laane ka"),
    "CREATE_REMINDER": ("set a reminder to buy milk at 6 pm", "remind me at 6 pm to buy milk", "6 pm pe doodh lene ki yaad dilana"),
    "CREATE_TASK": ("add buying milk to my task list without a reminder", "put buy milk on my list", "doodh lena hai, list mein daal do"),
    "CREATE_TIMER": ("start a timer for 10 minutes", "count down 10 minutes", "10 minute ka timer chala do"),
    "DELETE_TASK": ("delete the task called 'rent' from my list", "get rent off my task list", "list se rent hata do"),
    "PERSON_COMMITMENTS": ("ask what commitments or promises I made to Zynix", "what did I say I'd do for Zynix?", "maine Zynix ko kya promise kiya tha?"),
    "PLAN_DAY": ("ask for a plan to organize my day tomorrow", "help me plan tomorrow around class", "kal ka din plan kar do"),
    "POSTPONE_TASK": ("move the existing task 'rent' to Friday instead of today", "push rent back to Friday", "rent wala task Friday tak taal do"),
    "PRIORITIZE_TASK": ("set the priority of my existing task 'rent' to high", "make rent a high priority", "rent ko high priority pe rakho"),
    "PROJECT_STATUS": ("ask how far along my project Orion is", "how's project Orion coming along?", "Orion project ka kya haal hai?"),
    "REFLECTION": ("log a personal reflection about how my day went", "journal this, I felt exhausted after class", "diary mein likho aaj padhai achhi hui"),
    "RENAME_TASK": ("rename a task from 'rent' to 'April rent'", "change the task name from rent to April rent", "rent ka naam badal ke April rent kar do"),
    "SEND_MESSAGE": ("send Zynix a short text saying I'm running late", "text Zynix that I'm running late", "Zynix ko message kar do main late hoon"),
    "UNKNOWN": ("talk about past actions or negate a command without asking for any action", "I already called, don't call again", "maine pehle hi kar liya, ab mat karna"),
    "WHAT_SHOULD_I_DO": ("ask which task I should work on next with 10 minutes free", "what can I get done in 10 minutes?", "10 minute hain, kaunsa kaam karun?"),
}


def request(spec):
    intent, lang, attempt = spec
    goal, en, hi = SCENARIOS[intent]
    style = ["short voice commands", "casual typed phrases", "polite conversational requests",
             "quick informal chat messages", "spoken requests with everyday context",
             "terse assistant inputs"][attempt % 6]
    language = ("Romanized Hinglish (every line must mix natural spoken Hindi with English, "
                "like people in Delhi text. Latin script only)" if lang == "hinglish" else "English")
    prompt = (f"Write 12 different {style} in {language}. The user wants to {goal}. "
              f"Every line must convey that same intent. Example: {hi if lang=='hinglish' else en}. "
              "Keep the names and details intact. Vary wording and sentence structure. "
              "No replies, no translations, no numbering. Output only one user utterance per line.")
    anchors = {
        "rent": ["rent","laundry","taxes","homework","groceries"],
        "April rent": ["April rent","wash clothes","file taxes","math homework","shopping list"],
        "Friday": ["Friday","Monday","Saturday","Sunday","Thursday"],
        "Zynix": ["Zynix","Quvox","Drubot","Plonix","Nexzip"],
        "7 am": ["7 am","6:30 am","8 am","5 am","7:15 am"],
        "10 minute": ["10 minute","15 minute","25 minute","5 minute","20 minute"],
        "book fair": ["book fair","college trip","lab test","workshop","budget"],
        "Orion": ["Orion","Green Roof","Campus Map","Solar Cart","Pocket Lab"],
        "6 pm": ["6 pm","8 am","5 pm","4 pm","9 am"],
        "buy milk": ["buy milk","pay rent","order lunch","buy bread","wash clothes"],
        "doodh lene": ["doodh lene","rent bharne","lunch order karne","bread lene","kapde dhone"],
        "doodh lena": ["doodh lena","rent bharna","lunch order karna","bread lena","kapde dhona"],
    }
    for key in sorted(anchors, key=len, reverse=True):
        prompt = prompt.replace(key, anchors[key][attempt])
    if os.getenv("MORE"):
        cue = {
            "UNKNOWN": ["an incomplete vague fragment like 'the other one' or 'maybe later'", "a question about how a feature works, not a command", "a negated command such as don't delete my work", "something you already did in the past", "small talk or jokes"][attempt],
            "REFLECTION": ["a productive day", "a distracted day", "a frustrating day at work","an enjoyable day at college","a lesson learned from a mistake"][attempt],
            "SEND_MESSAGE": "a command to text Zynix, including the message body",
        }.get(intent, goal)
        prompt = (f"Give 12 brief examples of {cue}. Each should be a different real user input "
                  f"to a phone assistant, written in {language}. Use ordinary simple language. "
                  f"Example: {hi if lang == 'hinglish' else en}. "
                  "Vary first words, phrasing, context, word order. One line each, no explanations.")
    body = dict(messages=[dict(role="user", content=prompt + " /no_think")],
                max_tokens=390, temperature=.82, top_p=.88, seed=2029+attempt,
                chat_template_kwargs={"enable_thinking": False})
    req = urllib.request.Request("http://127.0.0.1:18655/v1/chat/completions",
                                 json.dumps(body).encode(), {"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=360) as resp:
        text = json.load(resp)["choices"][0]["message"]["content"]
    return dict(intent=intent, language=lang, attempt=attempt, text=text)


def main():
    assert set(LABELS) == set(SCENARIOS)
    path = LOCAL / "instruct" / "generations.jsonl"
    if os.getenv("MORE"):
        path = path.with_name("more.jsonl")
    done = set()
    if path.exists():
        for line in path.read_text(encoding="utf8").splitlines():
            r = json.loads(line)
            done.add((r["intent"], r["language"], r["attempt"]))
    specs = [(label, lang, n) for n in range(5) for lang in ["english","hinglish"]
             for label in LABELS if (label, lang, n) not in done]
    if os.getenv("MORE"):
        specs = [s for s in specs if s[1]=="english" and s[0] in {
            "UNKNOWN","REFLECTION","SEND_MESSAGE","CREATE_TASK","CREATE_PROMISE","COMPLETE_TASK",
            "RENAME_TASK","PRIORITIZE_TASK","POSTPONE_TASK","CHECK_CALENDAR","CALL_PERSON"}]
    with concurrent.futures.ThreadPoolExecutor(12) as executor, path.open("a",encoding="utf8") as f:
        for i, row in enumerate(executor.map(request, specs)):
            f.write(json.dumps(row) + "\n")
            f.flush()
            if i % 12 == 0:
                print(i+1, len(specs), flush=True)


if __name__ == "__main__":
    main()
