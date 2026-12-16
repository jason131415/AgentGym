"""Fail-closed candidate contract tests; APK ZIP fixtures are not Android build evidence."""

import copy
import importlib.util
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("current_contract", ROOT / "scripts/verify-current-content.py")
contract = importlib.util.module_from_spec(spec)
spec.loader.exec_module(contract)


class CurrentContentContractTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory(prefix="agentgym-content-contract-")
        self.addCleanup(self.directory.cleanup)
        self.temp = Path(self.directory.name)
        self.identity = json.loads(contract.REPORT.read_bytes())

    def write(self, name, raw):
        path = self.temp / name
        path.write_bytes(raw)
        if name.endswith(".json"):
            Path(str(path) + ".sha256").write_text(f"{contract.sha(raw)}  {name}\n", encoding="utf-8")
        return path

    def test_current_build_matches_full_json_bytes_and_frozen_identity(self):
        identity, built = contract.verify_current()
        self.assertEqual(self.identity, identity)
        self.assertEqual(contract.ASSET.read_bytes(), built)

    def test_same_json_different_raw_bytes_rejected(self):
        asset = self.write("whitespace.json", contract.ASSET.read_bytes() + b"\n")
        with self.assertRaisesRegex(ValueError, "raw bytes"):
            contract.verify_current(asset)

    def test_changed_runtime_payload_rejected(self):
        package = json.loads(contract.ASSET.read_bytes())
        package["questions"][0]["explanation"] = "tampered"
        with self.assertRaisesRegex(ValueError, "full JSON"):
            contract.verify_current(self.write("tampered.json", contract.encoded(package)))

    def test_pilot_input_change_rejected(self):
        with patch.object(contract, "sha", return_value="0" * 64):
            with self.assertRaisesRegex(ValueError, "pilot identity drift"):
                contract.verify_current()

    def test_counts_and_quality_remain_hard_gates(self):
        with patch.object(contract.audit, "audit", return_value=({"total": 342}, ["controlled quality failure"])):
            with self.assertRaisesRegex(ValueError, "quality failure"):
                contract.verify_current()
        identity = copy.deepcopy(self.identity)
        identity["counts"]["sections"] = 77
        with patch.object(contract, "REPORT", self.write("identity.json", json.dumps(identity).encode())):
            with self.assertRaisesRegex(ValueError, "count drift"):
                contract.verify_current()

    def test_source_reference_identity_is_portable_across_git_line_endings(self):
        source = contract.producer.src
        original = Path(source.ORIGINAL_DIR) / "ch02.json"
        raw = original.read_bytes().replace(b"\r\n", b"\n")
        expected = source.original_chapter_sha(2)
        with patch.object(source, "ORIGINAL_DIR", str(self.temp)):
            for variant in [raw, raw.replace(b"\n", b"\r\n")]:
                self.write("ch02.json", variant)
                self.assertEqual(expected, source.original_chapter_sha(2))

    def test_historical_manifest_cannot_validate_current_asset(self):
        result = subprocess.run(
            [sys.executable, str(ROOT / "tools/content_pipeline/pipeline.py"), "verify",
             "--manifest", str(ROOT / "content-src/hello-agents/manifest-p4-03f.json"),
             "--asset", str(contract.ASSET)], capture_output=True, timeout=30,
        )
        self.assertNotEqual(0, result.returncode)
        self.assertIn(b"asset JSON differs", result.stderr)

    def test_python_optimization_cannot_disable_producer_assertions(self):
        result = subprocess.run([sys.executable, "-O", str(ROOT / "scripts/verify-current-content.py")],
                                capture_output=True, timeout=30)
        self.assertNotEqual(0, result.returncode)
        self.assertIn(b"assertions must be enabled", result.stderr)

    def metadata_fixture(self):
        config = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
        version = contract.re.search(r'versionName\s*=\s*"([^"]+)"', config).group(1)
        code = int(contract.re.search(r'versionCode\s*=\s*(\d+)', config).group(1))
        metadata = dict(versionName=version, versionCode=code, applicationId="com.jason.agentgym",
                        gitCommit=subprocess.check_output(["git", "-C", str(ROOT), "rev-parse", "HEAD"],
                                                          text=True).strip(),
                        contentVersion=self.identity["contentVersion"],
                        bundledAssetSha256=self.identity["rawSha256"],
                        contentCanonicalSha256=self.identity["canonical"], bundledAssets=self.identity["assets"])
        for key, suffix in [("debugApk", "debug"), ("releaseUnsignedApk", "release-unsigned")]:
            apk = self.temp / f"AgentGym-{version}-{suffix}.apk"
            with zipfile.ZipFile(apk, "w") as archive:
                for entry in self.identity["assets"]:
                    archive.writestr(entry, (contract.BASE / entry.removeprefix("assets/")).read_bytes())
            Path(str(apk) + ".sha256").write_text(f"{contract.sha(apk.read_bytes())}  {apk.name}\n", encoding="utf-8")
            metadata[key] = dict(file=apk.name, sizeBytes=apk.stat().st_size,
                                 sha256=contract.sha(apk.read_bytes()))
        return metadata

    def test_metadata_and_apk_entries_match_independent_identity(self):
        metadata = self.metadata_fixture()
        path = self.write("metadata.json", json.dumps(metadata).encode())
        contract.verify_metadata(path, self.identity)

    def test_wrong_metadata_rejected(self):
        metadata = self.metadata_fixture()
        for key in ["versionName", "versionCode", "applicationId", "gitCommit", "contentVersion",
                    "bundledAssetSha256", "contentCanonicalSha256", "bundledAssets"]:
            bad = dict(metadata, **{key: "wrong"})
            with self.subTest(field=key), self.assertRaisesRegex(ValueError, "Metadata mismatch"):
                contract.verify_metadata(self.write("bad.json", json.dumps(bad).encode()), self.identity)
        for field in ["sha256", "sizeBytes", "file"]:
            bad = copy.deepcopy(metadata)
            bad["debugApk"][field] = "wrong"
            with self.subTest(field=field), self.assertRaises(ValueError):
                contract.verify_metadata(self.write("bad.json", json.dumps(bad).encode()), self.identity)

    def test_metadata_and_apk_agreeing_on_wrong_content_still_rejected(self):
        metadata = self.metadata_fixture()
        apk = self.temp / metadata["debugApk"]["file"]
        with zipfile.ZipFile(apk, "w") as archive:
            archive.writestr(contract.ENTRY, b"{}")
        metadata["debugApk"].update(sizeBytes=apk.stat().st_size, sha256=contract.sha(apk.read_bytes()))
        with self.assertRaisesRegex(ValueError, "embedded asset SHA drift"):
            contract.verify_metadata(self.write("bad.json", json.dumps(metadata).encode()), self.identity)

    def test_every_associated_apk_asset_missing_duplicate_or_tampered_is_rejected(self):
        for entry in self.identity["assets"]:
            for mode in ["missing", "duplicate", "tampered"]:
                apk = self.temp / "bad.apk"
                with zipfile.ZipFile(apk, "w") as archive:
                    for name in self.identity["assets"]:
                        raw = (contract.BASE / name.removeprefix("assets/")).read_bytes()
                        if name == entry and mode == "missing":
                            continue
                        archive.writestr(name, b"{}" if name == entry and mode == "tampered" else raw)
                        if name == entry and mode == "duplicate":
                            archive.writestr(name, raw)
                with self.subTest(entry=entry, mode=mode), self.assertRaises(ValueError):
                    contract.verify_apk(apk, self.identity)

    def test_metadata_and_apk_sidecars_are_verified(self):
        metadata = self.metadata_fixture()
        path = self.write("metadata.json", json.dumps(metadata).encode())
        for target in [self.temp / metadata["debugApk"]["file"], path]:
            sidecar = Path(str(target) + ".sha256")
            original = sidecar.read_bytes()
            sidecar.write_text("tampered", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "sidecar drift"):
                contract.verify_metadata(path, self.identity)
            sidecar.write_bytes(original)


if __name__ == "__main__":
    unittest.main()
