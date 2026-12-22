import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import harness


APP = '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.metis.agent.capabilitytest"><application android:debuggable="true" android:allowBackup="false"/></manifest>'
TEST = '<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.metis.agent.capabilitytest.test"><instrumentation android:name="dev.metis.agent.testing.IsolatedAndroidJUnitRunner" android:targetPackage="dev.metis.agent.capabilitytest"/></manifest>'


class HarnessSafetyTest(unittest.TestCase):
    def test_exact_app_and_instrumentation_identities(self):
        self.assertEqual(harness.validate_manifests(APP, TEST)["application_id"], harness.POLICY["target_package"])

    def test_production_app_and_target_are_refused(self):
        for app, test in ((APP.replace('package="dev.metis.agent.capabilitytest"', 'package="dev.metis.agent"'), TEST),
                          (APP, TEST.replace('targetPackage="dev.metis.agent.capabilitytest"', 'targetPackage="dev.metis.agent"'))):
            with self.assertRaises(ValueError):
                harness.validate_manifests(app, test)

    def test_swapped_roles_unknown_target_runner_and_shared_uid_are_refused(self):
        for app, test in ((TEST, APP), (APP, TEST.replace("IsolatedAndroidJUnitRunner", "AndroidJUnitRunner")),
                          (APP.replace('<application', '<application'), TEST.replace("capabilitytest\"", "other\"")),
                          (APP.replace('<application', '<application').replace('package=', 'android:sharedUserId="other" package=', 1), TEST)):
            with self.assertRaises(ValueError):
                harness.validate_manifests(app, test)

    def test_production_destructive_utilities_never_call_adb(self):
        device = harness.Device("unused", "fake")
        with patch.object(device, "_command") as command:
            for package in ("dev.metis.agent", "dev.metis.agent.test", "arbitrary.app"):
                with self.assertRaises(ValueError):
                    device.uninstall(package)
            for arguments in (("shell", "pm", "clear", "dev.metis.agent"),
                              ("shell", "am", "force-stop", "dev.metis.agent"),
                              ("uninstall", "dev.metis.agent"), ("shell", "reboot")):
                with self.assertRaises(ValueError):
                    device.read(*arguments)
            command.assert_not_called()

    def test_changed_apk_is_refused_before_install(self):
        with tempfile.TemporaryDirectory() as folder:
            apk = Path(folder) / "synthetic.apk"
            apk.write_bytes(b"changed bytes")
            device = harness.Device("unused", "fake")
            with patch.object(device, "_command") as command, self.assertRaises(ValueError):
                device.install(apk, harness.POLICY["target_package"], "incorrect")
            command.assert_not_called()

    def test_read_only_queries_reject_shell_injection_and_production_writes(self):
        device = harness.Device("unused", "fake")
        with patch.object(device, "_command") as command:
            for arguments in (("shell", "pm", "list", "packages; rm -rf /data"),
                              ("shell", "run-as", "dev.metis.agent", "sh", "-c", "rm -rf databases"),
                              ("shell", "pm", "path", "dev.metis.agent; reboot"),
                              ("shell", "run-as", harness.POLICY["target_package"], "ls", "databases; reboot")):
                with self.assertRaises(ValueError):
                    device.read(*arguments)
            command.assert_not_called()

    def test_targeted_run_uses_only_allowlisted_test_class(self):
        device = harness.Device("unused", "ed01e333")
        with tempfile.TemporaryDirectory() as folder:
            output = Path(folder)
            def fake_popen(command, stdout, stderr):
                self.assertIn("-e", command)
                self.assertIn("class", command)
                self.assertIn("dev.metis.agent.DisciplineBackupWorkspaceTest", command)
                stdout.write(b"OK (3 tests)\n")
                class Completed:
                    def wait(self, timeout): return 0
                return Completed()
            with patch("harness.subprocess.Popen", side_effect=fake_popen):
                result = device.instrument(output, "dev.metis.agent.DisciplineBackupWorkspaceTest")
            self.assertEqual(result["tests"], 3)
            with self.assertRaises(ValueError):
                device.instrument(output, "dev.other.DisallowedTest")

    def test_emulators_are_refused(self):
        for serial, qemu in (("emulator-5554", "0"), ("127.0.0.1:5555", "1")):
            device = harness.Device("unused", serial)
            with patch.object(device, "read", return_value=qemu), self.assertRaises(ValueError):
                harness.require_physical(device)

    def test_physical_phone_is_accepted(self):
        device = harness.Device("unused", "ed01e333")
        with patch.object(device, "read", return_value=""):
            harness.require_physical(device)

    def test_snapshot_ignores_volatile_dumpsys_lines_but_not_updates(self):
        first = "Package [dev.metis.agent] (1a2b):\n  versionCode=1 minSdk=26\n  lastUpdateTime=A\n"
        second = "Package [dev.metis.agent] (9f8e):\n  lastUpdateTime=A\n  versionCode=1 minSdk=26\n"
        self.assertEqual(harness.stable_metadata(first), harness.stable_metadata(second))
        self.assertNotEqual(harness.stable_metadata(first),
                            harness.stable_metadata(first.replace("Time=A", "Time=B")))

    def test_reboot_is_refused(self):
        device = harness.Device("unused", "ed01e333")
        with patch.object(harness, "run") as command:
            for arguments in (("reboot",), ("shell", "reboot")):
                with self.assertRaises(ValueError):
                    device._command(*arguments)
            command.assert_not_called()

    def test_additional_configured_production_package_is_refused(self):
        with patch.dict(harness.POLICY, production_packages=["dev.metis.agent", "another.production"]):
            with self.assertRaises(ValueError):
                harness.assert_target("another.production")


class InstalledApkReadbackTest(unittest.TestCase):
    def check_readback(self, transferred):
        device = harness.Device("unused", "ed01e333")
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "expected.apk"
            path.write_bytes(b"complete apk bytes")
            expected = harness.digest(path)
            declaration = f"instrumentation:{harness.POLICY['test_package']}/{harness.POLICY['runner']} (target={harness.POLICY['target_package']})"

            def transfer(command, **kwargs):
                self.assertEqual(command[1:4], ["-s", "ed01e333", "pull"])
                Path(command[-1]).write_bytes(transferred)
                return "1 file pulled"

            with patch.object(device, "read", side_effect=["package:/data/app/base.apk", "package:/data/app/test.apk", declaration]), patch.object(harness, "run", side_effect=transfer):
                device.installed_target(expected, expected, Path(folder))

    def test_complete_transfer_still_requires_both_exact_hashes(self):
        self.check_readback(b"complete apk bytes")

    def test_truncated_or_changed_readback_is_refused(self):
        for data in (b"complete", b"different apk bytes"):
            with self.subTest(data=data), self.assertRaisesRegex(ValueError, "installed APK is not the verified APK"):
                self.check_readback(data)


if __name__ == "__main__":
    unittest.main()
