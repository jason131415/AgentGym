"""P4-03A partial full-course acceptance gates."""

import hashlib
import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools/content_pipeline"))

from pipeline import load  # noqa: E402
from producer_validator import validate  # noqa: E402
from provenance import _heading_scopes, all_refs, verify_source  # noqa: E402

AUTHOR = ROOT / "content-src/hello-agents"
SOURCE = ROOT / "build/source/hello-agents"
CH1_SHA = "7e55664bd8fcb3a006e0b382ef8cfa208f5a9d58d7fdc7595d3824af4d5ef227"
FULL_SHA = "afe3fa816984f4be826c5019fec53c1c097edb403c145d24c9c8714c1501b444"


class BatchATests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(AUTHOR / "manifest-p4-03a.json")

    def test_ch1_fragment_byte_frozen(self):
        self.assertEqual(CH1_SHA, hashlib.sha256((AUTHOR / "chapters/ch01.json").read_bytes()).hexdigest())
        golden = json.loads((AUTHOR / "chapters/ch01.json").read_text(encoding="utf-8"))
        self.assertEqual(golden["chapter"], self.package["chapters"][0])
        self.assertEqual(golden["questions"], self.package["questions"][:21])

    def test_manifest_identity_order_and_canonical(self):
        self.assertEqual("hello-agents.zh-cn.chapter01.sample", self.manifest["packageId"])
        self.assertEqual("3.0+5caceca4e4c9", self.manifest["contentVersion"])
        self.assertEqual([f"chapters/ch{i:02d}.json" for i in range(1, 5)], self.manifest["chapterFiles"])
        self.assertEqual(FULL_SHA, self.package["integrity"]["payloadSha256"])
        self.assertEqual([], self.errors)
        self.assertEqual([], self.warnings)

    def test_exact_counts_and_local_coverage(self):
        chapters = self.package["chapters"]
        sections = [s for c in chapters for s in c["sections"]]
        kps = [kp for s in sections for kp in s["knowledgePoints"]]
        cards = [card for kp in kps for card in kp["cards"]]
        questions = self.package["questions"]
        self.assertEqual((4, 14, 34, 34, 83),
                         tuple(map(len, (chapters, sections, kps, cards, questions))))
        by_id = {q["id"]: q for q in questions}
        self.assertEqual(83, len(by_id))
        checkpoint = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = [qid for chapter in chapters for qid in chapter["chapterTestQuestionIds"]]
        self.assertEqual((43, 40), (len(checkpoint), len(tests)))
        self.assertFalse(set(checkpoint) & set(tests))
        self.assertEqual([10, 10, 12], [sum(len(card["checkpointQuestionIds"])
                         for section in c["sections"] for kp in section["knowledgePoints"]
                         for card in kp["cards"]) for c in chapters[1:]])
        for chapter in chapters[1:]:
            local = {kp["id"] for section in chapter["sections"] for kp in section["knowledgePoints"]}
            self.assertEqual(10, len(chapter["chapterTestQuestionIds"]))
            covered = set()
            for qid in chapter["chapterTestQuestionIds"]:
                ids = by_id[qid]["knowledgePointIds"]
                self.assertGreaterEqual(len(ids), 2)
                self.assertTrue(set(ids) <= local)
                covered.update(ids)
            self.assertEqual(local, covered)
            for section in chapter["sections"]:
                for kp in section["knowledgePoints"]:
                    self.assertEqual(1, len(kp["cards"]))
                    self.assertTrue(4 <= kp["estimatedMinutes"] <= 10)
                    self.assertTrue(2 <= len(kp["cards"][0]["blocks"]) <= 6)
                    self.assertGreaterEqual(len(kp["cards"][0]["checkpointQuestionIds"]), 1)

    def test_questions_reviewed_and_options_valid(self):
        for q in self.package["questions"]:
            self.assertEqual("reviewed", q["reviewStatus"], q["id"])
            self.assertTrue(q["reviewedBy"].strip(), q["id"])
            options = [o["id"] for o in q["options"]]
            self.assertEqual(len(options), len(set(options)), q["id"])
            self.assertTrue(set(q["correctOptionIds"]) <= set(options), q["id"])
            self.assertTrue(q["explanation"].strip(), q["id"])
        for chapter in self.package["chapters"][1:]:
            for qid in chapter["chapterTestQuestionIds"]:
                q = next(q for q in self.package["questions"] if q["id"] == qid)
                self.assertTrue(q["reviewedBy"] == "AgentGym-P4-03-QA")

    def test_full_source_refs_and_actual_ch3_heading(self):
        if not (SOURCE / ".git").exists():
            self.skipTest("pinned local Hello-Agents checkout unavailable")
        errors, head = verify_source(self.package, self.lock, SOURCE)
        self.assertEqual(self.lock["commitSha"], head)
        self.assertEqual([], errors)
        self.assertGreater(len(list(all_refs(self.package))), 200)
        ch3 = self.package["chapters"][2]
        refs = [r for section in ch3["sections"] for kp in section["knowledgePoints"]
                for r in kp["sourceRefs"]]
        # The named, locked blob currently has an actual H1 at line 1.
        source = SOURCE / self.lock["files"][2]["path"]
        self.assertEqual("# 第三章 大语言模型基础", source.read_text(encoding="utf-8-sig").splitlines()[0])
        self.assertTrue(all(r["headingPath"][0] == "第三章 大语言模型基础" for r in refs))

    def test_no_h1_heading_parser_regression(self):
        scopes = _heading_scopes(["intro", "## 3.1 语言模型", "text", "### 3.1.1 N-gram", "details"])
        self.assertIn((2, 5, ["3.1 语言模型"]), scopes)
        self.assertIn((4, 5, ["3.1 语言模型", "3.1.1 N-gram"]), scopes)
        self.assertFalse(any("第三章 大语言模型基础" in path for _, _, path in scopes))

    def test_unsupported_blocks_remain_hard_errors(self):
        for kind in ("image", "quote"):
            package = json.loads(json.dumps(self.package))
            block = package["chapters"][1]["sections"][0]["knowledgePoints"][0]["cards"][0]["blocks"][0]
            block["type"] = kind
            errors, _ = validate(package, self.lock)
            self.assertTrue(any("unsupported Reader block" in e for e in errors), errors)


if __name__ == "__main__":
    unittest.main()
