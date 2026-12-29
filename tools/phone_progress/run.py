"""Run the prepared synthetic APK pair on one explicitly selected physical phone."""
import argparse
from datetime import date
import os
import re
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

from check_conversations import check
from prepare import TARGET

RUNNER = "dev.metis.agent.testing.IsolatedAndroidJUnitRunner"
ANDROID = "{http://schemas.android.com/apk/res/android}"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def verify(app, test):
    require(app.get("package") == TARGET and test.get("package") == TARGET + ".test", "Wrong APK pair")
    require(all(not x.get(ANDROID + "sharedUserId") for x in (app, test)), "Shared UID")
    require(app.find("application").get(ANDROID + "allowBackup") == "false", "Backup must be disabled")
    require(not app.findall("instrumentation") and len(test.findall("instrumentation")) == 1, "Wrong runner count")
    instrument = test.find("instrumentation")
    require(instrument.get(ANDROID + "name") == RUNNER and
            instrument.get(ANDROID + "targetPackage") == TARGET, "Unexpected instrumentation target")
    require(not any(e.get(ANDROID + "name") == "android.permission.READ_CONTACTS"
                    for e in app.findall("uses-permission")), "Contacts permission")


def run(args):
    sdk = Path(os.environ["ANDROID_HOME"])
    analyzer = sdk / "cmdline-tools/latest/bin" / ("apkanalyzer.bat" if os.name == "nt" else "apkanalyzer")
    root = args.tree / "app/build/outputs/apk"
    app = root / "capabilityTest/app-capabilityTest.apk"
    test = root / "androidTest/capabilityTest/app-capabilityTest-androidTest.apk"
    manifests = [ET.fromstring(subprocess.check_output([analyzer, "manifest", "print", p])) for p in (app, test)]
    verify(*manifests)
    debuggable = manifests[0].find("application").get(ANDROID + "debuggable") == "true"
    require(debuggable != (args.case == "benchmark"), "Use --benchmark builds only for frame measurements")

    def adb(*command):
        return subprocess.check_output([sdk / "platform-tools/adb", "-s", args.serial, *command],
                                       encoding="utf-8", errors="replace").strip()

    require(not args.serial.startswith("emulator-") and adb("shell", "getprop", "ro.kernel.qemu") != "1",
            "Physical phone required")
    args.output.mkdir(parents=True, exist_ok=False)
    for apk in (app, test):
        require("Success" in adb("install", "-r", "-t", apk), "Installation failed")
    runner = TARGET + ".test/" + RUNNER
    require(f"instrumentation:{runner} (target={TARGET})" in adb("shell", "pm", "list", "instrumentation").splitlines(),
            "Unexpected installed runner")
    uids = dict(line.split(" uid:") for line in adb("shell", "pm", "list", "packages", "-U").splitlines())
    for package in (TARGET, TARGET + ".test"):
        uid = uids["package:" + package]
        require(list(uids.values()).count(uid) == 1, "Synthetic UID is shared")
    if args.case == "benchmark":
        for index in range(1, 4):
            log = adb("shell", "am", "instrument", "-w", "-r", "-e", "class",
                      "dev.metis.agent.PhoneProbeTest#typingFrames", runner)
            (args.output / f"run-{index}.log").write_text(log, encoding="utf-8")
            samples = re.search(r"^INSTRUMENTATION_STATUS: frame_samples=([0-9,;-]+)", log, re.MULTILINE)
            require("OK (1 test)" in log and samples, "Missing frame samples")
            (args.output / f"run-{index}.csv").write_text(
                "total_ns,deadline_ns,dropped\n" + samples[1].replace(";", "\n") + "\n", encoding="utf-8")
        return
    selection = [] if args.case == "all" else ["-e", "class", "dev.metis.agent.PhoneProbeTest#" + args.case]
    phone_date = date.fromisoformat(adb("shell", "date", "+%Y-%m-%d"))
    log = adb("shell", "am", "instrument", "-w", "-r", *selection, runner)
    (args.output / "instrumentation.log").write_text(log, encoding="utf-8")
    require("OK (" in log and "FAILURES!!!" not in log, "Check instrumentation.log")
    for case, filename in (("chatVoice", "voice.jsonl"), ("conversations", "turns.tsv"),
                           ("timing", "timing.txt"), ("proposalsOnly", "proposals.csv")):
        if args.case in ("all", case):
            result = adb("shell", "run-as", TARGET, "cat", "files/" + filename)
            (args.output / filename).write_text(result + "\n", encoding="utf-8")
            if case == "conversations":
                check(args.output / filename, phone_date)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--tree", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--case", default="all",
                        choices=["all", "timing", "proposalsOnly", "conversations", "chatVoice", "chatVariations", "benchmark"])
    run(parser.parse_args())
