"""P4-03C current Ch1-Ch9 content and frozen Batch C gates."""

import json
import re
import sys
import unittest
import unicodedata
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools/content_pipeline"))
from pipeline import load  # noqa: E402
from producer_validator import validate  # noqa: E402
from provenance import all_refs, verify_source  # noqa: E402

AUTHOR = ROOT / "content-src/hello-agents"
SOURCE = ROOT / "build/source/hello-agents"
CANONICAL = "4c02b39392b99c45d4d68afb31f411db69104b0a766d463e291f4e52c22229b1"
DOUBLE_PUNCTUATION = re.compile(r"。。|；。|。；|！！|？？|!!|\?\?|！？|？！|，。|,\.")


def normalize_explanation_text(value):
    return "".join(char for char in value if not char.isspace()
                   and not unicodedata.category(char).startswith("P"))


def explanation_quality_counts(questions):
    repeated = sum(normalize_explanation_text(q["explanation"]) ==
                   normalize_explanation_text("".join(o["text"] for o in q["options"]
                                                      if o["id"] in q["correctOptionIds"]))
                   for q in questions)
    doubled = sum(bool(DOUBLE_PUNCTUATION.search(q["explanation"])) for q in questions)
    normalized = [normalize_explanation_text(q["explanation"]) for q in questions]
    duplicates = sum(count - 1 for count in Counter(normalized).values() if count > 1)
    return len(questions), repeated, doubled, duplicates


class BatchCTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(AUTHOR / "manifest-p4-03c.json")
        cls.chapters = cls.package["chapters"]
        cls.questions = cls.package["questions"]
        cls.by_id = {q["id"]: q for q in cls.questions}
        cls.new = [q for q in cls.questions if q["id"].startswith(("ha.q.ch08.", "ha.qt.ch08.",
                                                                    "ha.q.ch09.", "ha.qt.ch09."))]

    def test_batch_c_manifest_and_canonical(self):
        self.assertEqual([f"chapters/ch{i:02d}.json" for i in range(1, 10)], self.manifest["chapterFiles"])
        self.assertEqual("hello-agents.zh-cn.chapter01.sample", self.manifest["packageId"])
        self.assertEqual("3.0+5caceca4e4c9", self.manifest["contentVersion"])
        self.assertEqual("hello-agents.zh-cn", self.package["course"]["id"])
        self.assertEqual(CANONICAL, self.package["integrity"]["payloadSha256"])
        self.assertEqual([], self.errors)
        self.assertEqual([], self.warnings)

    def test_batch_c_snapshot_is_independent(self):
        manifest, lock, package, errors, warnings = load(AUTHOR / "manifest-p4-03c.json")
        self.assertEqual("source-lock-p4-03c.json", manifest["sourceLockFile"])
        self.assertEqual(self.lock, lock)
        self.assertEqual(self.package, package)
        self.assertEqual([], errors)
        self.assertEqual([], warnings)

    def test_exact_cumulative_counts(self):
        sections = [s for c in self.chapters for s in c["sections"]]
        kps = [kp for s in sections for kp in s["knowledgePoints"]]
        cards = [card for kp in kps for card in kp["cards"]]
        self.assertEqual((9, 39, 88, 88, 197), tuple(map(len, (self.chapters, sections, kps, cards, self.questions))))
        checkpoint = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = [qid for c in self.chapters for qid in c["chapterTestQuestionIds"]]
        self.assertEqual((107, 90), (len(checkpoint), len(tests)))
        self.assertFalse(set(checkpoint) & set(tests))
        self.assertEqual(set(self.by_id), set(checkpoint) | set(tests))

    def test_new_chapter_counts(self):
        for n, expected in ((8, (4, 10, 10, 12, 10, 22)), (9, (6, 12, 12, 14, 10, 24))):
            chapter = self.chapters[n - 1]
            sections = chapter["sections"]
            kps = [kp for section in sections for kp in section["knowledgePoints"]]
            cards = [card for kp in kps for card in kp["cards"]]
            checkpoints = [qid for card in cards for qid in card["checkpointQuestionIds"]]
            questions = [q for q in self.questions if q["id"].startswith((f"ha.q.ch{n:02d}.", f"ha.qt.ch{n:02d}."))]
            self.assertEqual(expected, (len(sections), len(kps), len(cards), len(checkpoints),
                                        len(chapter["chapterTestQuestionIds"]), len(questions)))

    def test_all_chapter_tests_multi_kp_and_coverage(self):
        total = 0
        for chapter in self.chapters:
            local = {kp["id"] for section in chapter["sections"] for kp in section["knowledgePoints"]}
            covered = set()
            for qid in chapter["chapterTestQuestionIds"]:
                ids = self.by_id[qid]["knowledgePointIds"]
                self.assertGreaterEqual(len(set(ids)), 2, qid)
                self.assertTrue(set(ids) <= local, qid)
                covered.update(ids)
                total += 1
            self.assertEqual(local, covered, chapter["id"])
        self.assertEqual(90, total)

    def test_new_chapter_tests_cross_sections_and_mix(self):
        for chapter in self.chapters[7:]:
            section_by_kp = {kp["id"]: s["id"] for s in chapter["sections"] for kp in s["knowledgePoints"]}
            tests = [self.by_id[qid] for qid in chapter["chapterTestQuestionIds"]]
            self.assertEqual((5, 3, 2), tuple(sum(q["type"] == kind for q in tests)
                                               for kind in ("scenario", "multiple_choice", "single_choice")))
            for q in tests:
                self.assertGreaterEqual(len({section_by_kp[kid] for kid in q["knowledgePointIds"]}), 2, q["id"])

    def test_all_global_ids_unique(self):
        identifiers = [self.package["course"]["id"]]
        for chapter in self.chapters:
            identifiers.append(chapter["id"])
            for section in chapter["sections"]:
                identifiers.append(section["id"])
                for kp in section["knowledgePoints"]:
                    identifiers.append(kp["id"])
                    identifiers.extend(card["id"] for card in kp["cards"])
        identifiers.extend(q["id"] for q in self.questions)
        self.assertEqual(len(identifiers), len(set(identifiers)))

    def test_new_question_review_and_options(self):
        self.assertEqual(46, len(self.new))
        for q in self.new:
            self.assertEqual("reviewed", q["reviewStatus"], q["id"])
            self.assertEqual("AgentGym-P4-03-QA", q["reviewedBy"], q["id"])
            option_ids = [o["id"] for o in q["options"]]
            self.assertEqual(len(option_ids), len(set(option_ids)), q["id"])
            self.assertTrue(set(q["correctOptionIds"]) <= set(option_ids), q["id"])
            self.assertTrue(q["sourceRefs"], q["id"])

    def test_new_explanations_are_explanatory_and_unique(self):
        self.assertEqual((46, 0, 0, 0), explanation_quality_counts(self.new))
        for q in self.new:
            self.assertGreaterEqual(len(q["explanation"]), 28, q["id"])

    def test_new_card_shape_and_checkpoint_coverage(self):
        for chapter in self.chapters[7:]:
            for section in chapter["sections"]:
                for kp in section["knowledgePoints"]:
                    self.assertEqual(1, len(kp["cards"]))
                    self.assertTrue(4 <= kp["estimatedMinutes"] <= 10)
                    card = kp["cards"][0]
                    self.assertTrue(2 <= len(card["blocks"]) <= 6)
                    self.assertTrue(card["checkpointQuestionIds"])
                    for qid in card["checkpointQuestionIds"]:
                        self.assertIn(kp["id"], self.by_id[qid]["knowledgePointIds"])
                    self.assertTrue(all(block["type"] not in ("image", "quote") for block in card["blocks"]))
                    code = [b for b in card["blocks"] if b["type"] == "code"]
                    self.assertLessEqual(len(code), 1)
                    self.assertTrue(all(len(b.get("text", "").splitlines()) <= 24 for b in code))

    def test_unsupported_blocks_hard_fail(self):
        for kind in ("image", "quote"):
            package = json.loads(json.dumps(self.package))
            block = package["chapters"][7]["sections"][0]["knowledgePoints"][0]["cards"][0]["blocks"][0]
            block["type"] = kind
            errors, _ = validate(package, self.lock)
            self.assertTrue(any("unsupported Reader block" in item for item in errors), errors)

    def test_ch8_implementation_details_are_not_answers(self):
        volatile = re.compile(r"(?i)默认容量|默认.?50|TTL.?\d|分钟.?\d|min_importance|candidate_pool_multiplier|"
                              r"默认.?Provider|默认.?Vector|默认.?模型|具体.?类签名|\d{4}.*\d{4}")
        for q in self.new[:22]:
            correct = " ".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
            self.assertNotRegex(correct, volatile, q["id"])

    def test_ch9_implementation_details_are_not_answers(self):
        volatile = re.compile(r"(?i)ContextConfig.?默认|默认.?权重|默认.?token|note_\d+|"
                              r"grep\s+-|awk\s+|shell.?参数|Flask.?\d+|文件.?\d+个")
        for q in self.new[22:]:
            correct = " ".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
            self.assertNotRegex(correct, volatile, q["id"])

    def test_terminal_safety_is_preserved_in_answers(self):
        unsafe = re.compile(r"关闭.*(白名单|沙箱|超时|限制)|绕过.*(工作区|沙箱|白名单)|"
                            r"任意命令访问系统|rm\s+-rf|删除系统文件")
        for q in self.new[22:]:
            correct = " ".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
            self.assertNotRegex(correct, unsafe, q["id"])
            self.assertNotRegex(q["stem"], r"执行.*(rm\s+-rf|删除系统文件)", q["id"])

    def test_source_lock_and_refs(self):
        self.assertEqual("5caceca4e4c9a3d25cd14627881436953f4d6912", self.lock["commitSha"])
        self.assertEqual(("0635cbdb9dd4d6994da06105ea407bf831e1d216",
                          "311817b07ade3e3806a14be573da5414e7c08f98"),
                         tuple(entry["blobSha"] for entry in self.lock["files"][7:]))
        self.assertEqual(630, sum(1 for _ in all_refs(self.package)))
        if not (SOURCE / ".git").exists():
            self.skipTest("pinned local Hello-Agents checkout unavailable")
        errors, head = verify_source(self.package, self.lock, SOURCE)
        self.assertEqual(self.lock["commitSha"], head)
        self.assertEqual([], errors)


if __name__ == "__main__":
    unittest.main()
