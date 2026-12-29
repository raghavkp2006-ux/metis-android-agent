# Seeded phone evaluation

On one physical phone, each of the 230 rows in [the corpus](../../metis_test_v1.csv) ran through the request model, rules and bundled ML fallback. The baseline uses b7c394b with the same probe and contact injection as the branch. Each row starts with fresh conversation state. The isolated app has 20 open tasks and 11 fake contacts, with no system contacts permission. No proposal was accepted. No model weights changed.

[Row results](results.csv) use one-based data row numbers, excluding the CSV header. A proposal counts when its action type matches the intent, distinguishing rename and priority updates. Counts measure intent, not the correctness of every argument, answer or follow-up. The read, reflection and unknown rows are included for false positives.

| Intent | Rows | Main | Branch |
| --- | ---: | ---: | ---: |
| CALL_PERSON | 10 | 40% | 40% |
| CHECK_CALENDAR | 10 | 0% | 0% |
| CHECK_MEMORY | 10 | 0% | 0% |
| CHECK_TASKS | 10 | 0% | 0% |
| COMPLETE_TASK | 10 | 0% | 30% |
| CREATE_ALARM | 10 | 40% | 40% |
| CREATE_PROMISE | 10 | 20% | 20% |
| CREATE_REMINDER | 10 | 0% | 0% |
| CREATE_TASK | 10 | 90% | 90% |
| CREATE_TIMER | 10 | 40% | 80% |
| DELETE_TASK | 10 | 10% | 50% |
| PERSON_COMMITMENTS | 10 | 0% | 0% |
| PLAN_DAY | 10 | 10% | 60% |
| POSTPONE_TASK | 10 | 0% | 0% |
| PRIORITIZE_TASK | 10 | 0% | 30% |
| PROJECT_STATUS | 10 | 0% | 0% |
| REFLECTION | 10 | 0% | 0% |
| RENAME_TASK | 10 | 0% | 40% |
| SEND_MESSAGE | 10 | 20% | 40% |
| WHAT_SHOULD_I_DO | 10 | 0% | 0% |
| UNKNOWN | 30 | 0% | 0% |

Across all rows, 27 proposals became 52 (11.7% to 22.6%). On the 130 action rows including planning, the rate rose from 20.8% to 40.0%. No proposal had the wrong intent, and none of the 8 negations or 7 vague requests proposed anything. All 27 baseline proposals remained.

## Action requests without a proposal

The groups below use the returned missing fields or unsupported status. They exclude read requests, reflection, denials and answers. These are observable outcomes. Several grammars can lead to the same outcome.

| Baseline group | Main | Branch | What changed |
| --- | ---: | ---: | --- |
| Read scope question | 40 | 35 | Recognize explicit title changes, task completions, message boundaries and schedule requests before fallback. |
| Fuzzy task confirmation | 19 | 9 | Extract the title separately from the command and edit value. Only a unique exact open nonrecurring task qualifies for a proposal. |
| Unsupported | 15 | 11 | Route explicit English and Hindi day planning to the existing local planner with its normal time checks. |
| Missing date, time or title, including AM/PM | 13 | 13 | Preserve ambiguity checks. |
| Missing timer duration | 5 | 1 | Parse duration before the timer noun, including number words and Hindi units. |
| Missing recipient or body | 3 | 2 | Separate the recipient from an explicitly introduced body. |
| Missing task | 2 | 1 | Recognize explicit priority levels. |
| Missing person | 1 | 1 | Preserve person lookup checks. |

Spelling errors, indirect promises and incomplete times still cause misses. All reminder and postponement rows still lack proposals. These rules do not infer a clock time from a date or assume AM or PM.

## Typing

Three fresh instrumentation runs per build after a warm-up. Each run types a 23-character question one character at a time and clears it, three times. The release-derived target uses debug signing, no debugger and no shrinking. Each run measures app window frames, including clears, using Android FrameMetrics. A miss means total duration exceeded that frame's deadline. No samples were dropped. This measures an automated Compose workload, not human keyboard latency.

| Build | Run | Misses / frames | Miss rate | p95 ms |
| --- | ---: | ---: | ---: | ---: |
| Main | 1 | 56 / 84 | 66.7% | 28.73 |
| Main | 2 | 70 / 78 | 89.7% | 34.70 |
| Main | 3 | 68 / 78 | 87.2% | 36.69 |
| Branch | 1 | 52 / 78 | 66.7% | 28.81 |
| Branch | 2 | 56 / 78 | 71.8% | 29.82 |
| Branch | 3 | 67 / 78 | 85.9% | 31.84 |

Median missed-frame rate was 87.2% on main and 71.8% on the branch. The samples vary and overlap. There is no observed regression to justify changing typing. An initial locked-screen launch failed before recording samples and was excluded.

## Intermittent Trends failure

The Android event log for the failing run showed the test activity resume at 14:54:37.549, pause for sleep at 14:54:39.172 and stop at 14:54:39.209 during the screenshot sequence. The display turned off for timeout. The next scroll had no Compose hierarchy. The isolated runner now keeps the foreground test window awake without changing system settings. Both Trends tests passed in three consecutive runs. Start with the phone unlocked, since a window flag cannot unlock it.

## Reproduction

Use the [phone harness](../../tools/phone_progress). Run prepare.py, then build :app:assembleCapabilityTest and :app:assembleCapabilityTestAndroidTest in the printed temporary tree. Run run.py with --tree, --serial, a new --output directory and --case proposalsOnly. For frames, prepare a separate tree with --benchmark and use --case benchmark. The runner verifies the isolated APK identities before installation. To compare a different revision, carry over the probe, runner and requestModelFor injection unchanged.
