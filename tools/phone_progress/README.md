# Physical phone verification

Look for **METIS TEST** with a cobalt blue icon background on the phone. The personal app is **METIS** with a plum background. If Android themed icons override the colours, use the label.

Use an unlocked phone and keep the screen on. These commands are for a disposable synthetic test app. Its fixtures clear its own database. Never point instrumentation at the production package or run the legacy dev.metis.agent.test runner, which can target production.

From a checkout with the Android SDK, JDK 17, Python 3.12 and ANDROID_HOME configured, run the following in PowerShell.

```powershell
$tree = python tools/phone_progress/prepare.py
Push-Location $tree
.\gradlew.bat :app:assembleCapabilityTest :app:assembleCapabilityTestAndroidTest
Pop-Location
python tools/phone_progress/run.py --serial PHONE_SERIAL --tree $tree --output build/phone-run
```

The preparation step copies tracked build inputs to a fresh temporary directory. The copy sets a phone-specific application ID base and the .test suffix. The test application is dev.metis.agent.phone.test and its runner is dev.metis.agent.phone.test.test. The runner guard checks the target, build flag and process UID before fixtures run. The host verifies the APK manifests and installed target and UID separation. It leaves both test APKs installed. Only run APKs you built yourself.

Use a fresh output directory per run. With no case filter the runner executes the full suite, including synthetic acceptance and notification tests. Use `--case proposalsOnly` for just the 230 independent requests or `--case timing` for the typing and send probe. The proposal probe resets the conversation between rows, uses the activity's actual request model, checks that ML loaded, and never calls accept. Timings and proposals are written to the test application's private files. The CSV is packaged only in the temporary test build as a JSON list of inputs without expected labels.

## Chat replies

For the [20 paired conversations](../../docs/chat/comparison.md), use --case chatVoice. The probe submits scripted turns through the activity’s request model and reads the actual Compose text and suggestion labels. It verifies a suggestion tap by checking the editable draft and unchanged turn count. It never accepts a proposal. The test profile, timetable, tasks and check-ins are synthetic.

To compare with a8d6243, prepare both trees with the same phone probe. Build each APK pair using the instructions above and run chatVoice with separate output folders. Generate the report with the command below.

```sh
python tools/phone_progress/compare_voice.py before/voice.jsonl after/voice.jsonl comparison.md
```

The [routing comparison](../../docs/chat/routing.csv) pairs proposalsOnly results by the one-based corpus row. Compare status, proposal type and follow-up fields. Local clocks and dates can affect scheduling, so run the builds close together.
