"""Black-box version-resolution tests; real APK validation runs after packaging."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


VERIFIER = Path(__file__).resolve().parents[1] / "verify-rc-artifacts.ps1"


class RcVersionExpectationsTest(unittest.TestCase):
    def run_verifier(self, build_config, *arguments):
        with tempfile.TemporaryDirectory(prefix="agentgym-rc-version-") as directory:
            root = Path(directory)
            (root / "scripts").mkdir()
            shutil.copyfile(VERIFIER, root / "scripts" / VERIFIER.name)
            if build_config is not None:
                (root / "app").mkdir()
                (root / "app" / "build.gradle.kts").write_text(
                    build_config, encoding="utf-8"
                )
            # Stop after version resolution at an intentionally empty SDK. This
            # isolates configuration behavior without pretending to verify APKs.
            sdk = root / "empty-sdk"
            sdk.mkdir()
            environment = dict(os.environ, ANDROID_HOME=str(sdk), ANDROID_SDK_ROOT=str(sdk))
            return subprocess.run(
                ["pwsh", "-NoProfile", "-File", str(root / "scripts" / VERIFIER.name), *arguments],
                env=environment,
                capture_output=True,
                text=True,
                encoding="utf-8",
                timeout=30,
            )

    def assert_resolved(self, result, version, code):
        self.assertEqual(result.returncode, 1, result.stdout + result.stderr)
        self.assertIn(f"Expected version: {version} / code{code}", result.stdout)
        self.assertIn("build-tools", result.stdout)

    def test_current_source_version(self):
        self.assert_resolved(
            self.run_verifier('versionName = "1.4.1"\nversionCode = 11\n'), "1.4.1", 11
        )

    def test_previous_source_version(self):
        self.assert_resolved(
            self.run_verifier('versionName = "1.1.0"\nversionCode = 5\n'), "1.1.0", 5
        )

    def test_historical_explicit_expectations_need_no_source_config(self):
        self.assert_resolved(
            self.run_verifier(None, "-ExpectedVersionName", "1.0.0", "-ExpectedVersionCode", "4"),
            "1.0.0", 4,
        )

    def test_explicit_version_code_is_preserved(self):
        self.assert_resolved(
            self.run_verifier('versionName = "1.1.1"\n', "-ExpectedVersionCode", "5"),
            "1.1.1", 5,
        )

    def test_explicit_version_name_is_preserved(self):
        self.assert_resolved(
            self.run_verifier('versionCode = 6\n', "-ExpectedVersionName", "1.1.0"),
            "1.1.0", 6,
        )

    def test_missing_version_name_fails_before_sdk_or_apk_checks(self):
        result = self.run_verifier('versionCode = 6\n')
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Cannot read versionName", result.stderr)
        self.assertNotIn("Expected version:", result.stdout)

    def test_missing_version_code_fails_before_sdk_or_apk_checks(self):
        result = self.run_verifier('versionName = "1.1.1"\n')
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("Cannot read versionCode", result.stderr)
        self.assertNotIn("Expected version:", result.stdout)

    def test_invalid_explicit_code_does_not_fall_back_to_source(self):
        result = self.run_verifier(
            'versionName = "1.1.1"\nversionCode = 6\n', "-ExpectedVersionCode", "0"
        )
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("versionCode must be positive", result.stderr)
        self.assertNotIn("Expected version:", result.stdout)


if __name__ == "__main__":
    unittest.main()
