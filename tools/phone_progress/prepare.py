"""Prepare a throwaway Gradle tree for the phone-only instrumentation variant.

No ADB operations. Only tracked build inputs are copied. The legacy .test runner
targets production, so use dev.metis.agent.phone.test and its own .test runner.
"""
import csv
import json
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
TARGET = "dev.metis.agent.phone.test"


def replace_once(path, old, new):
    source = path.read_text(encoding="utf-8")
    if source.count(old) != 1:
        raise ValueError(f"Unexpected build configuration in {path.name}")
    path.write_text(source.replace(old, new), encoding="utf-8")


def prepare(benchmark=False):
    rows = list(csv.DictReader((ROOT / "metis_test_v1.csv").read_text(encoding="utf-8-sig").splitlines()))
    if len(rows) != 230:
        raise ValueError("Expected the 230-row v1 evaluation")
    tree = Path(tempfile.mkdtemp(prefix="metis-phone-"))
    files = subprocess.check_output([
        "git", "ls-files", "-z", "--", "app", "gradle", "config", "gradlew", "gradlew.bat",
        "gradle.properties", "build.gradle.kts", "settings.gradle.kts",
    ], cwd=ROOT).decode().split("\0")
    for relative in filter(None, files):
        dest = tree / relative
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(ROOT / relative, dest)
    gradle = tree / "app/build.gradle.kts"
    replace_once(gradle, 'applicationId = "dev.metis.agent"', 'applicationId = "dev.metis.agent.phone"')
    replace_once(gradle, 'applicationIdSuffix = ".capabilitytest"', 'applicationIdSuffix = ".test"')
    # Only the phone copy gets the short launcher label and cobalt adaptive icon.
    replace_once(
        tree / "app/src/capabilityTest/res/values/strings.xml",
        '<string name="app_name">METIS Synthetic Test</string>',
        '<string name="app_name">METIS TEST</string>\n'
        '    <color name="ic_launcher_background">#143BBC</color>',
    )
    if benchmark:
        # Match release flags without shrinking away the instrumentation entry points.
        replace_once(gradle, 'initWith(getByName("debug"))', """initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isMinifyEnabled = false""")
    tests = tree / "app/src/androidTest"
    package = tests / "java/dev/metis/agent"
    replace_once(package / "testing/IsolatedAndroidJUnitRunner.kt", "dev.metis.agent.capabilitytest", TARGET)
    shutil.copy2(Path(__file__).with_name("PhoneProbeTest.kt"), package)
    (tests / "assets").mkdir(exist_ok=True)
    (tests / "assets/phrases.json").write_text(json.dumps([r["text"] for r in rows]), encoding="utf-8")
    cases = [r["text"] for r in rows if r["intent"] in ("CREATE_REMINDER", "POSTPONE_TASK")
             or r["style"] in ("negation", "vague")]
    if len(cases) != 35:
        raise ValueError("Unexpected reminder, postponement or control corpus")
    scripts = [[text, "PM"] if i in (0, 2, 3, 4, 7) else
               [text, "Monday", "9", "PM"] if i == 13 else
               [text, "9", "PM"] if i < 20 else [text] for i, text in enumerate(cases)]
    scripts += [
        ["remind me tomorrow to call Priya", "9", "PM"],
        ["move the reading to Friday at 8", "PM"],
        ["don't postpone the quiz to tomorrow at 6pm"],
        ["don't remind me tomorrow at 7pm to call Sam"],
        ["remind me tomorrow at 7:15 to call Sam", "AM"],
        ["postpone the quiz to tomorrow", "at 8:30", "AM"],
        ["remind me tomorrow to call Priya", "cancel", "9pm"],
        ["move laundry to tomorrow", "cancel", "9pm"],
        ["remind me tomorrow to call Sam", "9", "not PM"],
        ["postpone gym to tomorrow", "9", "not AM"],
    ]
    (tests / "assets/conversations.json").write_text(json.dumps(scripts), encoding="utf-8")
    return tree


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("--benchmark", action="store_true")
    print(prepare(parser.parse_args().benchmark))
