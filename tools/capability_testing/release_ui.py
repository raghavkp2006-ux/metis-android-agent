"""Run the five release UI regressions on an explicitly selected emulator."""
import argparse
import os
from pathlib import Path
import re
import tempfile

from harness import Device, POLICY, run, verify

TESTS = (
    "ActionContactPermissionScreenTest#rationaleIsVisibleBeforePermissionCallbackAndSkipDoesNotPrompt",
    "PlannerScreenTest#realComposerAcceptsConflictFreePlanThenSeparatelyReviewsAcceptsAndCancelsReminder",
    "ReminderScreenTest#proposalDisclosesPrecisionAndOnlyAcceptedReminderCanBeCancelled",
    "TaskActionScreenTest#reviewingCancellingAcceptingAndUndoingUseOneVisibleTaskFlow",
    "TaskActionScreenTest#taskCompletionShowsExactTitleAndChangesStatusOnlyAfterAcceptance",
)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    serial = parser.parse_args().serial
    if not re.fullmatch(r"emulator-\d+", serial):
        parser.error("An emulator serial is required")
    sdk = Path(os.environ["ANDROID_HOME"])
    device = Device(sdk, serial)
    if device.read("shell", "getprop", "ro.kernel.qemu").strip() != "1":
        raise RuntimeError("Refusing a non-emulator target")
    root = Path("app/build/outputs/apk")
    app = root / "capabilityTest/app-capabilityTest.apk"
    test = root / "androidTest/capabilityTest/app-capabilityTest-androidTest.apk"
    verified = verify(sdk, app, test)
    device.install(app, POLICY["target_package"], verified["app_sha256"])
    device.install(test, POLICY["test_package"], verified["test_sha256"])
    with tempfile.TemporaryDirectory() as temp:
        device.installed_target(verified["app_sha256"], verified["test_sha256"], Path(temp))
    # These tests exercise proposal review, acceptance and undo. The Android permission
    # dialog belongs to the separate fresh-install release checks. Only grant this on
    # the verified emulator to the isolated app whose installed hash we just checked.
    run([device.adb, "-s", serial, "shell", "pm", "grant", POLICY["target_package"],
         "android.permission.POST_NOTIFICATIONS"])
    logs = Path("app/build/reports/release-ui")
    logs.mkdir(parents=True, exist_ok=True)
    failures = []
    for case in TESTS:
        try:
            result = device.instrument(logs, "dev.metis.agent." + case, case.split("#")[1] + ".log")
            if result["tests"] != 1 or result["skipped_statuses"]:
                raise RuntimeError("Expected exactly one executed test")
            print("PASS", case, flush=True)
        except RuntimeError as error:
            failures.append(case)
            print("FAIL", case, error, flush=True)
    if failures:
        raise SystemExit(f"{len(failures)} UI regressions failed. See {logs}")


if __name__ == "__main__":
    main()
