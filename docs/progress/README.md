# Progress phone verification

The physical phone ran Android API 37. The installed app was upgraded in place with the same signing certificate. Room moved from schema 9 to 10. Before and after fingerprints matched for all 88 timetable blocks, 15 routine rules and both corresponding backups. Tasks, saved schedule blocks, habit ticks and daily check-ins were empty. The migration test also exercised a populated timetable and two distinct check-in dates.

On the real app, marking a block Skipped left the daily completion count at zero. Changing it to Done raised the count to one. The mark survived process restart. The heatmap showed one completion today and zero yesterday. Current and best streaks were both one day. Weekly review showed one active day and one more completion than the preceding week. Clearing the temporary mark returned the check-in count to zero. The original records still matched.

## Proposal audit

The [model-only output](model.txt) includes all 23 wrong non-abstaining classifications. The model got 156 of 230 labels right. Model labels alone do not indicate that a user was offered an action.

The [phone results](phone-proposals.csv) contain all 230 rows in input order, with a fresh conversation and an empty synthetic database. The first run produced 17 proposals. Row 32, “list everything on my to do list”, requested a task read and incorrectly proposed task creation. Extending the existing read-verb check to all model-predicted writes changed that row to a follow-up. The model was unchanged.

The final run proposed nine task creations, four timers and three alarms. All 16 action types matched their labels. All eight negations and seven vague inputs produced no proposals. The other outcomes were 153 follow-ups, 32 unsupported, 15 answers and 14 denials. The audit checks proposal type, not the correctness of extracted arguments, answers or follow-up questions. No CSV action was accepted.

## Timing

The [before](before.txt) build used origin/main at 45e1d25 and the [after](after.txt) build used the Progress changes. Both were isolated debug builds on the same phone. The first line gives Android Window frame durations in nanoseconds during three rounds of character-by-character Compose input and clearing the field. Subsequent lines give synchronous ViewModel submit time and time to a result in milliseconds, then status and proposal. The first send is cold. The remaining 11 alternate a task request and an advice request.

| Measurement | Before | After |
|---|---:|---:|
| Cold submit | 715.52 ms | 6.72 ms |
| Cold result | 728.38 ms | 727.53 ms |
| Warm median submit | 19.82 ms | 2.14 ms |
| Warm median result | 25.04 ms | 30.72 ms |
| Frames over 16.67 ms | 63/101 | 83/107 |
| Typing frame p95 | 45.74 ms | 50.53 ms |

Submit returned sooner. The first reply still took about 0.73 seconds. Typing and warm reply latency regressed in this sample. The fixed 60 Hz frame budget is a comparison proxy. This single debug run does not measure hardware keyboard latency or display-specific missed deadlines.

## Instrumentation

The initial physical run discovered 271 tests and ran 268 in 639.745 seconds. Four current-schema assertions still expected version 9. Five notification tests could not grant permissions directly on the phone. One planner test lost its Compose hierarchy and the microphone disclosure test timed out waiting for continuous animation. After updating the version assertions, using the synthetic app's standard permission dialog and marking the continuous animation for Compose's infinite-animation policy, all 11 passed together in 19.957 seconds.

Three existing ignored cases are outside the ordinary suite. Those cover notification app-op denial and the two stages of a host-controlled reminder restart. The phone was not rebooted and no global animation settings were changed.
