# Reminder and postponement conversations

The isolated Android app ran 45 conversations (95 turns) on a physical phone on 29 December 2026 in Asia/Kolkata. Each case started with a fresh request model. Replies went through the same model as the first turn, with no dismissal between turns. All tasks and people were synthetic. The probe never accepted a proposal.

| Cases | Expected final proposals | Exact matches | Unexpected proposals on any turn |
| --- | ---: | ---: | ---: |
| 10 v1 reminders | 10 | 10 | 0 |
| 10 v1 postponements | 10 | 10 | 0 |
| 4 additional time and person cases | 4 | 4 | 0 |
| 8 v1 negations and 7 vague inputs | 0 | 0 | 0 |
| 6 additional negations and cancellations | 0 | 0 | 0 |

[Turn log](turns.tsv) · [Expected arguments and questions](../../tools/phone_progress/check_conversations.py)

The task column in each postponement action comes from looking up the target UUID in the seed map. The last two fields of each reminder action are the proposed person name and the name looked up by person UUID. Both must match, including when no person is expected. The checker compares local dates and minutes and rejects early or additional proposals.

On the merged base, none of the 20 v1 action cases reached a proposal when the probe answered recognized time questions. For example, a bare 9 after a request for tomorrow silently selected 09:00 in the extra Priya case. The new flow asks for AM or PM and produces 21:00 after PM. For “next week” the probe picks Monday in response to the date question. For “by two days” the date is two local calendar days after the request. The seeded tasks have no existing due dates.

## Reproduce

Run before 16:00 local time because the first undated reminder is for 4 PM today. The app rejects past times. Use the isolated [phone harness](../../tools/phone_progress) with notification permission already available in the test app. Run prepare.py, build :app:assembleCapabilityTest and :app:assembleCapabilityTestAndroidTest in the printed tree, then use run.py with --tree, --serial, a fresh --output and --case conversations. The runner checks the transcript against the phone date. To verify the recorded run offline, use the following command from the repo root.

```sh
python tools/phone_progress/check_conversations.py docs/seeded/turns.tsv 2026-12-29
```
