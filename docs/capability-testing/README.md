# Synthetic Android capability-test harness

The repository-defined `capabilityTest` **build type** uses application ID `dev.metis.agent.capabilitytest`. Debug/release production IDs remain `dev.metis.agent`. This is test-infrastructure remediation, not capability implementation or ML enablement.

## Isolation boundaries

- APK target and instrumentation IDs must exactly match `tools/capability_testing/policy.json`.
- The target APK must have no shared UID and must disable backup. Its actual binary manifest is inspected with SDK `apkanalyzer` before installation.
- The test runner checks the actual target context, synthetic BuildConfig flag and process UID before Application creation and test fixtures.
- Synthetic storage uses `dev.metis.agent.capabilitytest.metis-personal.db`, a separately named Keystore alias, scoped preferences, work names and notification channels. Android also assigns separate UID/files/cache/private storage to the target package. No DataStore implementation currently exists to share.
- Production resource names and database schema remain unchanged; no production migration or reinstall is needed.
- Host destructive utilities permit only the exact two synthetic package IDs. Both installed APK hashes and the installed instrumentation declaration are rechecked before tests.
- Direct Gradle install/uninstall/connected-test tasks are deliberately disabled. Use the guarded host harness instead. The legacy `assembleDebugAndroidTest` alias builds only the synthetic test APK; it does not run it.
- Every run starts with absent synthetic packages and uses explicit synthetic test fixtures. Existing synthetic installations are refused, rather than silently cleared.

## Build and inspect, without device writes

From the repository root, using Python 3.12+ and the configured Android SDK:

```powershell
.\gradlew.bat --no-daemon :app:assembleCapabilityTest :app:assembleCapabilityTestAndroidTest
python tools/capability_testing/harness.py verify --sdk C:\Android\sdk --app app/build/outputs/apk/capabilityTest/app-capabilityTest.apk --test app/build/outputs/apk/androidTest/capabilityTest/app-capabilityTest-androidTest.apk --output app/build/reports/capability-testing/apk-verification.json
python -B -m unittest discover -s tools/capability_testing -p test_harness.py -v
```

`verify` records the final manifest identities, both APK SHA-256 values, source-content hash, build variant and Git HEAD. Git HEAD alone does not identify uncommitted changes: the source-content hash binds the actual checkout used by the harness. Keep other editors paused during builds and device attestations.

## Running the device tests

Device tests run on a physical phone only. The harness refuses emulators, and CI runs no device tests.

Before starting: enable USB debugging, keep the screen on and unlocked, set the three animation scales to off in Developer options, turn on `Disable permission monitoring` there (OPPO and OnePlus phones), and install SDK `cmdline-tools/latest` (needed for `apkanalyzer`).

```powershell
adb devices
python tools/capability_testing/run_phone_suite.py --sdk C:\Android\sdk --serial <serial>
```

Add `--test-class dev.metis.agent.<ClassName>` to run one class. The command builds the synthetic APKs, runs the isolation proof, then the suite, with a new report folder each time.

The proof seeds a fictional task, encrypted storage, preferences and delayed synthetic work, then verifies they survive a process restart. The harness never reboots the phone, so reboot persistence is not checked. Cleanup uninstalls only the synthetic packages and checks production package state before and after. Every suite run needs a passing proof for the same phone and APKs.

Instrumentation logs stream to the report folder. Failure still triggers only allowlisted synthetic cleanup. Existing `@Ignore` cases are reported as skipped, not passed.

## Historical compatibility

V16/V17 archived files, model scores and manifests are not rewritten. Source changes for test isolation necessarily invalidate V16's *current-source* certificate. `tools/capability_testing/compatibility.py` uses a separately versioned harness source binding while retaining all frozen-data hash checks and original behavior assertions. It does not recertify a model or grant fitting/adoption approval. Earlier binding attempts are retained when source drift/build corrections require a later binding.

```powershell
python -B tools/capability_testing/compatibility.py --current
python -B tools/capability_testing/compatibility.py
```

Raw direct legacy discovery can still reject obsolete current-source certificates; do not edit historical manifests to silence those failures. Final manifest inspection uses the official SDK [apkanalyzer tool](https://developer.android.com/tools/apkanalyzer).

## Incident boundary

Read [the recovery assessment](RECOVERY_ASSESSMENT.md). v001 remains FAILED with personal data not recovered. Its surviving evidence is archived under ignored `.local-evidence/`, outside Gradle clean outputs. The preservation audit also records Gradle's deletion of old generated build outputs, including the failed-run application APK; a hash alone is not a recoverable APK copy. No successful preservation claim is made for that deleted material.

Capability implementation and language dataset/model work remain stopped until the new baseline's required gates pass.
