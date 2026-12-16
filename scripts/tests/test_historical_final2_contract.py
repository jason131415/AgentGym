"""Frozen Final2 guards remain separate from the current runtime contract."""
import importlib.util
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("historical_final2", ROOT / "scripts/verify-historical-final2.py")
contract = importlib.util.module_from_spec(spec)
spec.loader.exec_module(contract)


class HistoricalFinal2ContractTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.temp = Path(self.directory.name)

    def write(self, name, raw):
        path = self.temp / name
        path.write_bytes(raw)
        return path

    def test_rebuild_matches_frozen_identity_without_runtime_install(self):
        identity, built = contract.verify_current()
        self.assertEqual(identity["rawSha256"], contract.sha(built))
        self.assertEqual(369, len(json.loads(built)["questions"]))

    def test_frozen_expectation_drift_rejected(self):
        report = json.loads(contract.REPORT.read_bytes())
        report["rawSha256"] = "0" * 64
        with patch.object(contract, "REPORT", self.write("report.json", json.dumps(report).encode())):
            with self.assertRaisesRegex(ValueError, "identity report drift"):
                contract.verify_current()

    def test_author_input_change_without_output_change_rejected(self):
        author = json.loads(contract.producer.AUTHOR.read_bytes())
        author["unapprovedMetadata"] = True
        with patch.object(contract.producer, "AUTHOR", self.write("author.json", json.dumps(author).encode())):
            with self.assertRaisesRegex(ValueError, "author input drift"):
                contract.verify_current()

    def test_controlled_parent_byte_drift_rejected(self):
        parent = self.write("parent.json", contract.producer.PARENT.read_bytes() + b"\n")
        with patch.object(contract.producer, "PARENT", parent):
            with self.assertRaises(AssertionError):
                contract.verify_current()

    def test_git_text_line_endings_are_portable(self):
        report = self.write("report.json", contract.REPORT.read_bytes().replace(b"\r\n", b"\n"))
        author = self.write("author.json", contract.producer.AUTHOR.read_bytes().replace(b"\r\n", b"\n"))
        with patch.object(contract, "REPORT", report), patch.object(contract.producer, "AUTHOR", author):
            contract.verify_current()

    def test_current_course_is_rejected_by_historical_identity(self):
        with self.assertRaisesRegex(ValueError, "full JSON"):
            contract.verify_current(ROOT / "app/src/main/assets/content/hello-agents/beginner-full-v1.0.json")
