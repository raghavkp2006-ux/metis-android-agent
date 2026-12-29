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
    return tree


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("--benchmark", action="store_true")
    print(prepare(parser.parse_args().benchmark))
