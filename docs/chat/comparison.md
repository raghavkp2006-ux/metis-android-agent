# 20 chat conversations on the phone

Both runs used the isolated dev.metis.agent.phone.test app. The probe submitted each turn to the activity’s request model and read the displayed reply from Compose. Each numbered conversation started with a fresh chat. Follow-ups stayed in that chat.

Mira is a test profile with three open tasks, two timetable blocks today and a three-day streak. The choices shown below fill an editable draft. The existing proposal cards still require explicit acceptance. No proposal was accepted. Card details are omitted from this comparison.

## Greetings and local context

| # | You | Before | After |
| --- | --- | --- | --- |
| 1 | Hi | I cannot safely read the saved records for this request: Hi<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | Hi, Mira. You have 2 blocks today and 3 open tasks. Where would you like to start?<br><br>**Show timetable for today** · **Show my tasks** · **What's my streak?** |
| 2 | Thanks! | I cannot safely read the saved records for this request: Thanks!<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | You’re welcome. What else can I help with?<br><br>**Show my tasks** · **Show timetable for today** |
| 3 | How are you? | I cannot safely read the saved records for this request: How are you?<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | Thanks for asking. I’m ready to help. What’s on your mind?<br><br>**Show timetable for today** · **Show my tasks** · **What's my streak?** |
| 4 | What can you do? | I cannot safely read the saved records for this request: What can you do?<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | I can check your schedule, show tasks and prepare reminders. What would you like to try?<br><br>**Show my tasks** · **Show timetable for today** · **Remind me tomorrow to take a break** |
| 5 | What's my streak? | I cannot safely read the saved records for this request: What's my streak?<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | Your current streak is 3 days. Open Progress to see your history.<br><br>**Show my tasks** · **Show timetable for today** |
| 6 | Show my tasks | Matching saved tasks (OPEN):<br>• OPEN: laundry; due date: unavailable; completion date: unavailable; record 0d2b145d-a9a9-424b-99c4-f81de6f04206<br>• OPEN: reading; due date: unavailable; completion date: unavailable; record 71372b40-a758-407f-9b6e-9d8763a892e9<br>• OPEN: lab report; due date: unavailable; completion date: unavailable; record dcedcb6a-ba52-4fd0-ac94-06fd497750d5 | I found 3 open tasks.<br>• laundry<br>• reading<br>• lab report<br>To update one, include its title in your request.<br><br>**Show timetable for today** · **What's my streak?** |
| 7 | Show timetable for today | Tuesday schedule:<br>• 09:00 – 10:00: Circuits lab (LAB)<br>• 18:00 – 19:00: Study group (CLASS) | Tuesday schedule:<br>• 09:00 – 10:00: Circuits lab (LAB)<br>• 18:00 – 19:00: Study group (CLASS)<br>Would you like to check today’s remaining blocks?<br><br>**What's left today?** · **Show my tasks** |

## Unavailable and unclear requests

| # | You | Before | After |
| --- | --- | --- | --- |
| 8 | Play music | Command understanding is not available yet. No action was taken. | I can’t play media here. Try one of these or rephrase your request.<br><br>**Show my tasks** · **Show timetable for today** · **What can you do?** |
| 9 | Open Spotify | Command understanding is not available yet. No action was taken. | I can’t open that app here. Try one of these or rephrase your request.<br><br>**Show my tasks** · **Show timetable for today** · **What can you do?** |
| 10 | What's the weather? | I cannot safely read the saved records for this request: What's the weather?<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | I can’t look up the weather offline. Try one of these or rephrase your request.<br><br>**Show my tasks** · **Show timetable for today** · **What can you do?** |
| 11 | do it | I cannot safely read the saved records for this request: do it<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | Which request did you mean? Choose a starting point.<br><br>**Show my tasks** · **Show timetable for today** · **What can you do?** |
| 12 | tomorrow | I cannot safely read the saved records for this request: tomorrow<br>Specify one supported read with a named person or a concrete memory topic. Date, age, subject, priority and other filters need clarification before searching. | What would you like to check for tomorrow?<br><br>**Show timetable for tomorrow** · **Show my tasks** · **What can you do?** |

## Negations

| # | You | Before | After |
| --- | --- | --- | --- |
| 13 | Don't delete the lab report | No action was proposed for a negated request. | I won’t delete anything. You can send a different request.<br><br>**Show my tasks** · **Show timetable for today** |
| 14 | Don't remind me at 8 | No action was proposed for a negated request. | I won’t set a reminder. You can send a different request.<br><br>**Show my tasks** · **Show timetable for today** |

## Actions and follow-ups

| # | You | Before | After |
| --- | --- | --- | --- |
| 15 | Add task review notes | Review the task action. Nothing changes until you accept. | Add “review notes” to your tasks? Review the details, then accept or cancel. |
| 16 | Remind me tomorrow to pack lunch | What time? | What time should I remind you?<br><br>**9 AM** · **6 PM** · **9 PM** |
| 16 | 9 | AM or PM? | For the reminder, did you mean AM or PM?<br><br>**AM** · **PM** |
| 16 | PM | Review this approximate reminder. Nothing is scheduled until you accept. | Set a reminder for “pack lunch” on 30 Dec 2026 at 9:00 PM? Review the details, then accept or cancel. |
| 17 | Move the lab report to tomorrow | What time? | What time should the task be due?<br><br>**9 AM** · **6 PM** · **9 PM** |
| 17 | 8:30 | AM or PM? | For the new deadline, did you mean AM or PM?<br><br>**AM** · **PM** |
| 17 | AM | Review the task action. Nothing changes until you accept. | Move the deadline to 30 Dec 2026 at 8:30 AM? Review the details, then accept or cancel. |
| 18 | Set an alarm for 7 | AM or PM? | For the alarm, did you mean AM or PM?<br><br>**AM** · **PM** |
| 18 | PM | Review this alarm request. Nothing is set until you accept. | Set an alarm for 29 Dec 2026 at 7:00 PM? Review the details, then accept or cancel. |
| 19 | Set a timer for 15 minutes | Review this timer request. Nothing is started until you accept. | Start a 15-minute timer? Review the details, then accept or cancel. |
| 20 | Remind me tomorrow to read | What time? | What time should I remind you?<br><br>**9 AM** · **6 PM** · **9 PM** |
| 20 | cancel | Clarification cancelled. Nothing was saved. | I’ve stopped that request. You can start another whenever you’re ready.<br><br>**Show my tasks** · **Show timetable for today** |
