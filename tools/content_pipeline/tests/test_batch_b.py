"""P4-03B Ch1-Ch7 content, provenance, and historical gates."""

import json
import re
import sys
import unittest
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools/content_pipeline"))

from pipeline import load  # noqa: E402
from producer_validator import validate  # noqa: E402
from provenance import all_refs, verify_source  # noqa: E402

AUTHOR = ROOT / "content-src/hello-agents"
SOURCE = ROOT / "build/source/hello-agents"
EXPECTED = "1f0230f4f26e9ef00b0673ab588831573f4d951a0a5c9a3d9930481a3e2876cf"
DOUBLE_PUNCTUATION = re.compile(r"。。|；。|。；|！！|？？|!!|\?\?|！？|？！|，。|,\.")


def normalize_explanation_text(value):
    """Ignore spacing and punctuation when detecting answer-only explanations."""
    return "".join(char for char in value if not char.isspace()
                   and not unicodedata.category(char).startswith("P"))


def explanation_quality_counts(questions):
    repeated = 0
    doubled = 0
    for question in questions:
        correct = "".join(option["text"] for option in question["options"]
                          if option["id"] in question["correctOptionIds"])
        repeated += normalize_explanation_text(question["explanation"]) == normalize_explanation_text(correct)
        doubled += bool(DOUBLE_PUNCTUATION.search(question["explanation"]))
    return len(questions), repeated, doubled


class BatchBTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(AUTHOR / "manifest-p4-03b.json")
        cls.chapters = cls.package["chapters"]
        cls.questions = cls.package["questions"]
        cls.by_id = {q["id"]: q for q in cls.questions}

    def test_manifest_lock_and_canonical(self):
        self.assertEqual([f"chapters/ch{i:02d}.json" for i in range(1, 8)], self.manifest["chapterFiles"])
        self.assertEqual("hello-agents.zh-cn.chapter01.sample", self.manifest["packageId"])
        self.assertEqual("3.0+5caceca4e4c9", self.manifest["contentVersion"])
        self.assertEqual("5caceca4e4c9a3d25cd14627881436953f4d6912", self.lock["commitSha"])
        self.assertEqual(EXPECTED, self.package["integrity"]["payloadSha256"])
        self.assertEqual([], self.errors)
        self.assertEqual([], self.warnings)

    def test_batch_b_snapshot_is_independent(self):
        manifest, lock, package, errors, warnings = load(AUTHOR / "manifest-p4-03b.json")
        self.assertEqual("source-lock-p4-03b.json", manifest["sourceLockFile"])
        self.assertEqual(self.lock, lock)
        self.assertEqual(self.package, package)
        self.assertEqual([], errors)
        self.assertEqual([], warnings)

    def test_exact_cumulative_counts(self):
        sections = [s for c in self.chapters for s in c["sections"]]
        kps = [kp for s in sections for kp in s["knowledgePoints"]]
        cards = [card for kp in kps for card in kp["cards"]]
        self.assertEqual((7, 29, 66, 66, 151), tuple(map(len, (self.chapters, sections, kps, cards, self.questions))))
        checkpoint = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = [qid for c in self.chapters for qid in c["chapterTestQuestionIds"]]
        self.assertEqual((81, 70), (len(checkpoint), len(tests)))
        self.assertFalse(set(checkpoint) & set(tests))
        self.assertEqual(set(self.by_id), set(checkpoint) | set(tests))

    def test_new_chapter_counts(self):
        for n, expected in [(5, (5, 10, 12, 10)), (6, (5, 10, 12, 10)), (7, (5, 12, 14, 10))]:
            chapter = self.chapters[n - 1]
            sections = chapter["sections"]
            kps = [kp for s in sections for kp in s["knowledgePoints"]]
            checkpoint = [qid for kp in kps for card in kp["cards"] for qid in card["checkpointQuestionIds"]]
            self.assertEqual(expected, (len(sections), len(kps), len(checkpoint), len(chapter["chapterTestQuestionIds"])))

    def test_every_chapter_test_is_multi_kp_and_covers_chapter(self):
        for chapter in self.chapters:
            local = {kp["id"] for s in chapter["sections"] for kp in s["knowledgePoints"]}
            covered = set()
            for qid in chapter["chapterTestQuestionIds"]:
                ids = self.by_id[qid]["knowledgePointIds"]
                self.assertGreaterEqual(len(set(ids)), 2, qid)
                self.assertTrue(set(ids) <= local, qid)
                covered.update(ids)
            self.assertEqual(local, covered, chapter["id"])

    def test_new_chapter_tests_cross_sections_and_type_mix(self):
        for chapter in self.chapters[4:]:
            section_by_kp = {kp["id"]: s["id"] for s in chapter["sections"] for kp in s["knowledgePoints"]}
            questions = [self.by_id[qid] for qid in chapter["chapterTestQuestionIds"]]
            self.assertEqual((5, 3, 2), tuple(sum(q["type"] == kind for q in questions)
                                               for kind in ("scenario", "multiple_choice", "single_choice")))
            for q in questions:
                self.assertGreaterEqual(len({section_by_kp[kid] for kid in q["knowledgePointIds"]}), 2, q["id"])

    def test_global_ids_review_status_and_options(self):
        ids = [self.package["course"]["id"]]
        for chapter in self.chapters:
            ids.append(chapter["id"])
            for section in chapter["sections"]:
                ids.append(section["id"])
                for kp in section["knowledgePoints"]:
                    ids.append(kp["id"])
                    ids.extend(card["id"] for card in kp["cards"])
        ids.extend(q["id"] for q in self.questions)
        self.assertEqual(len(ids), len(set(ids)))
        for q in self.questions[83:]:
            self.assertEqual("reviewed", q["reviewStatus"], q["id"])
            self.assertEqual("AgentGym-P4-03-QA", q["reviewedBy"], q["id"])
            self.assertTrue(q["explanation"].strip(), q["id"])
            options = {o["id"] for o in q["options"]}
            self.assertEqual(len(q["options"]), len(options), q["id"])
            self.assertTrue(set(q["correctOptionIds"]) <= options, q["id"])
            self.assertTrue(q["sourceRefs"], q["id"])

    def test_new_explanations_are_not_correct_option_repeats(self):
        questions = self.questions[83:]
        total, exact_repeats, _ = explanation_quality_counts(questions)
        self.assertEqual(68, total)
        self.assertEqual(0, exact_repeats)
        for q in questions:
            self.assertTrue(normalize_explanation_text(q["explanation"]), q["id"])

    def test_new_explanations_have_clean_punctuation(self):
        questions = self.questions[83:]
        total, _, double_punctuation = explanation_quality_counts(questions)
        self.assertEqual(68, total)
        self.assertEqual(0, double_punctuation)

    def test_explanation_normalization_catches_mechanical_multi_answer_join(self):
        example = {"options": [{"id": "a", "text": "资料要先分块"},
                               {"id": "b", "text": "再检索相关片段"}],
                   "correctOptionIds": ["a", "b"],
                   "explanation": "资料要先分块；\n再检索相关片段。"}
        self.assertEqual((1, 1, 0), explanation_quality_counts([example]))

    def test_cards_blocks_and_checkpoint_coverage(self):
        for chapter in self.chapters[4:]:
            for section in chapter["sections"]:
                for kp in section["knowledgePoints"]:
                    self.assertEqual(1, len(kp["cards"]))
                    self.assertTrue(4 <= kp["estimatedMinutes"] <= 10)
                    self.assertTrue(kp["sourceRefs"])
                    card = kp["cards"][0]
                    self.assertTrue(2 <= len(card["blocks"]) <= 6)
                    self.assertTrue(card["checkpointQuestionIds"])
                    for qid in card["checkpointQuestionIds"]:
                        self.assertIn(kp["id"], self.by_id[qid]["knowledgePointIds"])
                    for block in card["blocks"]:
                        self.assertNotIn(block["type"], ("image", "quote"))

    def test_unsupported_blocks_still_fail(self):
        for kind in ("image", "quote"):
            package = json.loads(json.dumps(self.package))
            block = package["chapters"][4]["sections"][0]["knowledgePoints"][0]["cards"][0]["blocks"][0]
            block["type"] = kind
            errors, _ = validate(package, self.lock)
            self.assertTrue(any("unsupported Reader block" in e for e in errors), errors)

    def test_ch7_code_blocks_are_short_and_secret_free(self):
        chapter = self.chapters[6]
        for section in chapter["sections"]:
            for kp in section["knowledgePoints"]:
                blocks = kp["cards"][0]["blocks"]
                code = [b for b in blocks if b["type"] == "code"]
                self.assertLessEqual(len(code), 1, kp["id"])
                for block in code:
                    self.assertLessEqual(len(block.get("text", "").splitlines()), 24, kp["id"])
        text = json.dumps({"chapter": chapter, "questions": self.questions[-24:]}, ensure_ascii=False)
        self.assertNotRegex(text, r"(?i)(sk-[A-Za-z0-9]{20,}|api[_-]?key\s*[:=]\s*['\"][^'\"]{10,})")

    def test_ch5_volatile_question_guard(self):
        ch5 = [q for q in self.questions if q["id"].startswith(("ha.q.ch05.", "ha.qt.ch05."))]
        volatile = re.compile(r"(?i)QPM|Marketplace.{0,8}(数量|个数)|免费额度|积分|套餐.{0,6}(元|价格)|"
                              r"左侧栏|右上角|按钮.{0,6}(位置|名称)|当前.{0,8}(最新版本|支持\s*MCP)|"
                              r"今天.{0,8}(可访问|可用)|账号.{0,8}(有效|权限)")
        for q in ch5:
            tested = " ".join([q["stem"], q.get("scenarioContext", ""), q["explanation"]]
                              + [o["text"] for o in q["options"]])
            self.assertNotRegex(tested, volatile, q["id"])

    def test_source_refs_pinned_and_valid(self):
        if not (SOURCE / ".git").exists():
            self.skipTest("pinned local Hello-Agents checkout unavailable")
        errors, head = verify_source(self.package, self.lock, SOURCE)
        self.assertEqual(self.lock["commitSha"], head)
        self.assertEqual([], errors)
        self.assertEqual(463, sum(1 for _ in all_refs(self.package)))


if __name__ == "__main__":
    unittest.main()
