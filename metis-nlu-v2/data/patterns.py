"""A pattern is a delexicalized clause, before style noise or slot sampling."""

from .schema import LABELS
from .templates import TASKS

# Each verb can govern every object on its line. No numbered filler.
TITLE_GROUPS = """
review|edit|proofread|submit|print :: lab report|thesis draft|conference abstract|project proposal|cover letter|application form|research paper|travel claim|progress report|budget estimate
check|pay|track|dispute|verify :: water bill|electricity bill|tuition fees|internet bill|phone bill|lab fees|insurance premium|parking fine|library fine|maintenance charges
buy|order|pick up|pack|bring :: milk|coffee beans|bread|fruit|pasta|vegetables|tea bags|rice|snacks|cereal
wash|fold|iron|pack|donate :: shirts|trousers|uniforms|bedsheets|pillowcases|curtains|tablecloths|cotton dresses|jeans|school uniforms
book|confirm|reschedule|cancel|arrange :: dental appointment|eye exam|driving lesson|guitar class|team meeting|flight|train tickets|hotel stay|campus tour|practice session
read|summarize|revise|annotate|organize :: algebra notes|biology chapters|physics notes|chemistry handouts|history readings|economics lectures|psychology notes|statistics notes|design guidelines|course materials
install|test|configure|update|uninstall :: code editor|printer driver|photo editor|VPN client|browser extension|database server|mail client|mobile app|graphics driver|backup software
charge|pack|clean|repair|test :: headphones|camera|laptop|tablet|phone|power bank|smartwatch|speaker|wireless mouse|earbuds
plan|schedule|prepare for|organize|attend :: sprint review|workshop|study session|orientation|rehearsal|demo|training session|volunteer meeting|fundraiser|book club
archive|share|download|upload|back up :: lecture slides|receipts|event photos|meeting minutes|lab data|source files|class recordings|expense sheets|scanned documents|project files
"""
TITLES = list(TASKS)
for line in TITLE_GROUPS.strip().splitlines():
    verbs, objects = line.split(" :: ")
    TITLES.extend(f"{v} {o}" for v in verbs.split("|") for o in objects.split("|"))
assert len(set(TITLES)) >= 500

# Heads and complements form full clauses. Slot values, punctuation, typos,
# greetings and disfluencies never count as new sentence patterns.
CLAUSES = """
CALL_PERSON
call|dial|ring|phone|get me on the phone with|put a call through to|place a call to|start a phone call with|connect me by phone to|make an outgoing call to
{person}|{person} right away|{person} on mobile|{person} again|{person} on the other line|{person} before I leave|my contact {person}|{person} at once|{person} for me|{person} on speaker
CHECK_CALENDAR
what's on my calendar|show me my appointments|when am I free|what meetings do I have|am I booked|check my schedule|list my calendar events|do I have any plans|when is my first meeting|pull up my agenda
{date}|the week of {date}|after {time}|before {time}|around {time}|for the rest of the week|this coming weekend|once class ends|in the afternoon|during the holidays
CHECK_MEMORY
what do my notes say about|show me what I saved about|look up my notes on|find that note about|search my memory for|what did I write about|read back my notes on|bring up what I recorded about|do you remember anything about|what did I tell you about
{task}|the cost of {task}|the deadline for {task}|my plans for {task}|the meeting about {task}|the last discussion on {task}|the steps for {task}|my ideas for {task}|the rules for {task}|the requirements for {task}
CHECK_TASKS
list my tasks|what do I have left to do|show my open items|how many tasks are due|pull up my to do list|what's still pending|which tasks are unfinished|what work is outstanding|check my task list|read me my remaining tasks
for {date}|by {time}|after lunch|before the weekend|this month|for the next few days|in the work list|from yesterday|before class|with {priority} priority
COMPLETE_TASK
mark {task} as done|tick off {task}|check off {task}|complete {task}|move {task} to done|close out {task}|set {task} to completed|mark {task} finished|show {task} as complete|cross off {task}
in my list|on my work list|in the tracker|in today's plan|under personal tasks|on the checklist|in the backlog|in the pending section|on my school list|in the errands list
CREATE_ALARM
set an alarm|wake me up|make my alarm ring|create an alarm|sound the alarm|set a wake up alarm|set my phone alarm|add another alarm|set another alarm|put an alarm on my phone
at {time}|tomorrow at {time}|at {time} on weekdays|every Monday at {time}|at {time} this weekend|at {time} sharp|at {time} for class|at {time} after my nap|at {time} daily|at {time} on exam day
CREATE_PROMISE
I promised {person} I'd|I gave {person} my word I'd|record my promise to {person} to|note my commitment to {person} to|I told {person} I'd|save the promise I made to {person} to|log that I assured {person} I'd|remember I pledged to {person} that I'd|write down my promise to {person} to|add a commitment to {person} to
{action}|{action} before class|{action} after work|{action} by {time}|{action} on the weekend|{action} before the deadline|{action} once I'm home|{action} within {duration}|{action} first thing tomorrow|{action} before dinner
CREATE_REMINDER
remind me to|give me a nudge to|send me a reminder to|notify me to|ping me to|create a reminder to|jog my memory to|drop me a reminder to|set a notification to|make sure you remind me to
{action} at {time}|{action} in {duration}|{action} before lunch|{action} after work|{action} every day|{action} when I get home|{action} on {date}|{action} before bed|{action} next week|{action} during the break
CREATE_TASK
add a task to|create a todo to|put down a task to|make a checklist item to|write down that I need to|add an item to my list to|I need a task to|make a new task to|put it on my list to|start a todo entry to
{action}|{action} by {time}|{action} after class|{action} before dinner|{action} next month|{action} during lunch|{action} before the trip|{action} on {date}|{action} when I get home|{action} by the weekend
CREATE_TIMER
start a timer|set a countdown|give me a timer|run a countdown|start counting down|put on a timer|create a countdown timer|launch a timer|set the kitchen timer|start another timer
for {duration}|for exactly {duration}|for {duration} of exercise|for {duration} while I cook|for the next {duration}|for {duration} for my break|for {duration} while I study|for {duration} to steep tea|for {duration} starting now|for {duration} for the oven
DELETE_TASK
delete {task}|remove {task}|erase {task}|drop the entry for {task}|get rid of {task}|clear the task called {task}|take out {task}|delete the item named {task}|remove the todo for {task}|discard {task}
from my list|from the work backlog|from the tracker|from today's tasks|from my personal list|from the checklist|from the project board|from pending tasks|from my school list|from the errands list
PERSON_COMMITMENTS
what did I promise {person}|what do I owe {person}|show my commitments to {person}|list my promises to {person}|read out what I promised {person}|what have I agreed to do for {person}|did I promise {person} anything|what commitments did I make to {person}|pull up my pledges to {person}|what did I tell {person} I'd do
about {task}|during our last meeting|before the trip|this week|last month|at work|in class|on our call|over the weekend|after the discussion
PLAN_DAY
plan my day|organize my day|build a day plan|arrange my schedule|make a daily routine|lay out my day|set up an agenda|block out my day|help me structure today|draft a timetable
around {task}|starting at {time}|with a break for {duration}|around my classes|with time for {task}|before my shift starts|from breakfast to dinner|with {task} first|around the meeting at {time}|keeping the evening free
POSTPONE_TASK
postpone {task}|push back {task}|defer {task}|reschedule {task}|move the deadline for {task}|delay {task}|shift {task}|move {task}|put off {task}|change the due date for {task}
to {date}|until {time}|by {duration}|to next week|until after lunch|to the weekend|until tomorrow morning|to the end of the month|to {time} on {date}|until after class
PRIORITIZE_TASK
make {task} a {priority} priority|set {task} to {priority} priority|give {task} {priority} priority|mark {task} as {priority} priority|change the priority of {task} to {priority}|assign {priority} priority to {task}|flag {task} as {priority} priority|put {task} at {priority} priority|set the priority level for {task} to {priority}|update {task} to {priority} priority
on my list|on the work board|in the tracker|for today's plan|under personal tasks|on my checklist|in the backlog|among pending tasks|on my study list|for the next sprint
PROJECT_STATUS
how far along is|what's the status of|show the progress of|what's left on|how close are we to finishing|give me an update on|what's blocking|how much have we finished on|are we on track with|check the completion percentage for
the {task} project|the first phase of project {task}|the current sprint for project {task}|our team project {task}|the launch of project {task}|the final stage of project {task}|the pilot for project {task}|the workstream for project {task}|the prototype for project {task}|the rollout of project {task}
REFLECTION
log today's reflection|save a journal entry|add this to my diary|record how today went|write this in my journal|note my reflection|put this in my daily log|make a journal note|record my thoughts on today|add a reflection
I struggled with {task}|{task} went well|I felt distracted during {task}|I finally made progress on {task}|I spent too long on {task}|I learned a lot from {task}|I enjoyed {task}|I could have handled {task} better|{task} took all my energy|I felt good after {task}
RENAME_TASK
rename {task} to {new_name}|change the title of {task} to {new_name}|call the task {task} {new_name} instead|retitle {task} as {new_name}|give {task} the name {new_name}|replace the name {task} with {new_name}|switch the task name from {task} to {new_name}|update the title of {task} to {new_name}|set the name of {task} to {new_name}|edit the task title from {task} to {new_name}
on my list|on the work board|in the tracker|in today's plan|under personal tasks|on my checklist|in the backlog|in pending tasks|on the school list|in my errands
SEND_MESSAGE
text {person}|send {person} a message|message {person}|tell {person} by text|send an SMS to {person}|write a text to {person}|send this text to {person}|drop {person} a message|compose a text to {person}|send a message to {person}
saying {message}|with the words {message}|with this message: {message}|with this update: {message}|with this reply: {message}|with the following text: {message}|with my response: {message}|with this note: {message}|using these words: {message}|with this question: {message}
WHAT_SHOULD_I_DO
what should I tackle next|pick a task for me|what should I focus on|recommend something to work on|what do you suggest I do|which task comes first|help me choose my next task|what would be a good use of my time|suggest a quick task|which item should I start with
before class|given I have {duration}|while I'm waiting|with {duration} free|after lunch|before my next call|during my break|if I feel tired|while I'm at home|before I leave
UNKNOWN
don't|please never|I didn't|I don't want you to|should I|did I|why would I|how do I|is it possible to|what happens if I
delete {task}|rename {task}|postpone {task}|mark {task} done|prioritize {task}|call {person}|message {person}|set an alarm|start a timer|add a reminder
"""
lines = CLAUSES.strip().splitlines()
BANK = {}
for label, heads, tails in zip(lines[::3], lines[1::3], lines[2::3]):
    BANK[label] = [head + (": " if label == "REFLECTION" else " ") + tail
                   for head in heads.split("|") for tail in tails.split("|")]
assert set(BANK) == set(LABELS) and min(len(set(v)) for v in BANK.values()) >= 100
