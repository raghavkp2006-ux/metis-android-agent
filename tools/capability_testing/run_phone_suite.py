"""Build, verify isolation, then run the instrumented suite on one physical phone."""
import argparse
import os
from pathlib import Path
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[2]
APP = "app/build/outputs/apk/capabilityTest/app-capabilityTest.apk"
TEST = "app/build/outputs/apk/androidTest/capabilityTest/app-capabilityTest-androidTest.apk"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="phone serial from `adb devices`")
    parser.add_argument("--sdk", default=os.environ.get("ANDROID_HOME"), help="default: ANDROID_HOME")
    parser.add_argument("--test-class", help="run one test class or method instead of the full suite")
    args = parser.parse_args()
    if not args.sdk:
        parser.error("set ANDROID_HOME or pass --sdk")
    if args.serial.startswith("emulator-"):
        parser.error("use a physical phone, not an emulator")

    gradlew = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    subprocess.run([gradlew, ":app:assembleCapabilityTest", ":app:assembleCapabilityTestAndroidTest"],
                   cwd=ROOT, check=True)
    reports = "app/build/reports/capability-testing/" + time.strftime("%Y%m%d-%H%M%S")
    harness = [sys.executable, "tools/capability_testing/harness.py"]
    common = ["--sdk", args.sdk, "--app", APP, "--test", TEST, "--serial", args.serial]
    subprocess.run(harness + ["proof", *common, "--output", reports + "/proof"], cwd=ROOT, check=True)
    suite = ["suite", *common, "--proof", reports + "/proof/result.json", "--output", reports + "/suite"]
    if args.test_class:
        suite += ["--test-class", args.test_class]
    subprocess.run(harness + suite, cwd=ROOT, check=True)
    print("Reports: " + reports)


if __name__ == "__main__":
    main()
