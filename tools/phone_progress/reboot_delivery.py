"""Reboot a dedicated emulator after accepting one METIS TEST emulator reminder.

Use a fresh dev.metis.agent.releasetest install with notifications already allowed.
On a new AVD, open the test app and do an orderly Android restart first to persist
its usage history. Verify the standby bucket is active without overriding it.
Prepare the proposal in the UI, accept it, then immediately run this script with
the emulator serial, AVD name and due Unix timestamp. No post-boot app launches.
"""
import argparse
import re
import subprocess
import time

PACKAGE = "dev.metis.agent.releasetest"
TITLE = "METIS TEST emulator"


def require(ok, message):
    if not ok:
        raise RuntimeError(message)


def run(serial, avd, due):
    def adb(*args):
        return subprocess.check_output(["adb", "-s", serial, *args], timeout=90).decode(
            "utf-8", "replace").strip()

    def shell(*args):
        return adb("shell", *args)

    def now():
        return int(shell("date", "+%s"))

    def snapshot():
        receivers = shell("cmd", "package", "query-receivers", "--components",
                          "-a", "android.intent.action.BOOT_COMPLETED", "-p", PACKAGE)
        jobs = [line for line in shell("dumpsys", "jobscheduler").splitlines()
                if line.strip().startswith("JOB ") and PACKAGE + "/" in line]
        print(now(), receivers, jobs, shell("am", "get-standby-bucket", PACKAGE), flush=True)
        return jobs

    def delivered():
        records = shell("dumpsys", "notification", "--noredact").split("NotificationRecord(")
        return any("pkg=" + PACKAGE + " " in r.splitlines()[0] and
                   "android.text=String (" + TITLE + ")" in r for r in records if r.strip())

    require(re.fullmatch(r"emulator-\d+", serial) and shell("getprop", "ro.kernel.qemu") == "1"
            and adb("emu", "avd", "name").splitlines()[0] == avd, "Wrong emulator")
    require("POST_NOTIFICATIONS: granted=true" in shell("dumpsys", "package", PACKAGE),
            "Notification permission missing")
    require(not delivered(), "Old notification present")
    boot = shell("cat", "/proc/sys/kernel/random/boot_id")
    require(PACKAGE + "/dev.metis.agent.platform.ReminderBootReceiver" in shell(
        "cmd", "package", "query-receivers", "--components", "-a",
        "android.intent.action.BOOT_COMPLETED", "-p", PACKAGE), "Boot receiver unavailable")
    require(len(snapshot()) == 1 and 300 <= due - now() <= 900, "Expected one pending job 5-15 min out")
    adb("reboot")
    time.sleep(3)
    adb("wait-for-device")
    deadline = time.monotonic() + 240
    while shell("getprop", "sys.boot_completed") != "1":
        require(time.monotonic() < deadline, "Boot timeout")
        time.sleep(2)
    require(shell("cat", "/proc/sys/kernel/random/boot_id") != boot, "No reboot")
    snapshot()
    while now() <= due + 900:
        if delivered():
            require(now() >= due, "Premature delivery")
            print("PASS, observed at", now(), "due", due)
            return
        time.sleep(max(2, min(30, due - now())))
    snapshot()
    require(delivered(), "No matching notification by due + 15 min")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("avd")
    parser.add_argument("due", type=int)
    run(**vars(parser.parse_args()))
