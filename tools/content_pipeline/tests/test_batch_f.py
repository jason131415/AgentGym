"""P4-03F final content, source, assessment and authoring gates."""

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
from provenance import all_refs, verify_source  # noqa: E402

AUTHOR = ROOT / "content-src/hello-agents"
SOURCE = ROOT / "build/source/hello-agents"
DOUBLE = re.compile(r"。。|；。|。；|！！|？？|!!|\?\?|！？|？！|，。|,\.")
TRIVIA = {
    14: re.compile(r"(?i)(?:\b(?:npm|node|localhost|max_results|SSE|API_KEY|python\s*\d|token\s*\d)\b|端口\s*\d|\d+\s*分钟|具体文件名|固定\s*TODO\s*数量)"),
    15: re.compile(r"(?i)(?:\b(?:top_k|TTL|localhost|FastAPI\s*\d|Godot\s*\d)\b|好感度.{0,8}[+\-]\d|\d+\s*(?:秒|分钟)轮询|具体\s*API\s*路径|按.{0,3}键交互)"),
    16: re.compile(r"(?i)(?:\b(?:pip\s+install|git\s+clone|ssh-keygen|Python\s*\d|API\s*endpoint)\b|\d+\s*MB\s*限制|固定\s*PR\s*标题|具体\s*dependency\s*版本)"),
}


def normalize(value):
    return "".join(char for char in value if not char.isspace()
                   and not unicodedata.category(char).startswith("P"))


class BatchFTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(AUTHOR / "manifest-full.json")
        cls.chapters = cls.package["chapters"]
        cls.questions = cls.package["questions"]
        cls.by_id = {q["id"]: q for q in cls.questions}
        cls.new = [q for q in cls.questions if q["id"].startswith(tuple(
            f"ha.{prefix}.ch{number}." for number in (14, 15, 16)
            for prefix in ("q", "qt")))]

    def test_final_and_frozen_snapshot(self):
        self.assertEqual([f"chapters/ch{i:02d}.json" for i in range(1, 17)], self.manifest["chapterFiles"])
        self.assertEqual("source-lock-full.json", self.manifest["sourceLockFile"])
        self.assertEqual("14a5d7ef49d0c487dc2ded2bebd338c2e3e018adc5af17b793e46f72fcf222de",
                         self.package["integrity"]["payloadSha256"])
        self.assertEqual(([], []), (self.errors, self.warnings))
        frozen, lock, package, errors, warnings = load(AUTHOR / "manifest-p4-03f.json")
        self.assertEqual("source-lock-p4-03f.json", frozen["sourceLockFile"])
        self.assertEqual((self.lock, self.package), (lock, package))
        self.assertEqual(([], []), (errors, warnings))
        self.assertEqual("hello-agents.zh-cn.chapter01.sample", self.package["packageId"])
        self.assertEqual("hello-agents.zh-cn", self.package["course"]["id"])
        self.assertEqual("3.0+5caceca4e4c9", self.package["contentVersion"])

    def test_counts_ids_and_assessment_partition(self):
        sections = [s for c in self.chapters for s in c["sections"]]
        points = [kp for s in sections for kp in s["knowledgePoints"]]
        cards = [card for kp in points for card in kp["cards"]]
        cp = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = [qid for c in self.chapters for qid in c["chapterTestQuestionIds"]]
        self.assertEqual((16, 78, 176, 176, 369),
                         tuple(map(len, (self.chapters, sections, points, cards, self.questions))))
        self.assertEqual((209, 160), (len(cp), len(tests)))
        self.assertFalse(set(cp) & set(tests))
        self.assertEqual(len(self.questions), len(self.by_id))
        self.assertEqual(set(self.by_id), set(cp) | set(tests))
        ids = [self.package["course"]["id"]]
        for chapter in self.chapters:
            ids.append(chapter["id"])
            for section in chapter["sections"]:
                ids.append(section["id"])
                for kp in section["knowledgePoints"]:
                    ids.append(kp["id"])
                    ids.extend(card["id"] for card in kp["cards"])
        ids.extend(self.by_id)
        self.assertEqual(len(ids), len(set(ids)))

    def test_new_chapters_counts_coverage_and_cross_section(self):
        self.assertEqual(74, len(self.new))
        for number, expected in ((14, (6, 13, 13, 15, 10, 25)),
                                 (15, (6, 13, 13, 15, 10, 25)),
                                 (16, (6, 12, 12, 14, 10, 24))):
            chapter = self.chapters[number - 1]
            sections = chapter["sections"]
            points = [kp for s in sections for kp in s["knowledgePoints"]]
            cards = [card for kp in points for card in kp["cards"]]
            cp = [qid for card in cards for qid in card["checkpointQuestionIds"]]
            qs = [q for q in self.new if q["id"].startswith((f"ha.q.ch{number}.", f"ha.qt.ch{number}."))]
            tests = [self.by_id[qid] for qid in chapter["chapterTestQuestionIds"]]
            self.assertEqual(expected, tuple(map(len, (sections, points, cards, cp, tests, qs))))
            self.assertEqual({kp["id"] for kp in points},
                             {kid for q in tests for kid in q["knowledgePointIds"]})
            self.assertEqual((5, 3, 2), tuple(sum(q["type"] == kind for q in tests)
                                               for kind in ("scenario", "multiple_choice", "single_choice")))
            section_by_kp = {kp["id"]: s["id"] for s in sections for kp in s["knowledgePoints"]}
            for q in tests:
                self.assertGreaterEqual(len(set(q["knowledgePointIds"])), 2, q["id"])
                self.assertGreaterEqual(len({section_by_kp[kid] for kid in q["knowledgePointIds"]}), 2, q["id"])
            for kp in points:
                self.assertEqual(1, len(kp["cards"]))
                card = kp["cards"][0]
                self.assertTrue(card["checkpointQuestionIds"])
                self.assertTrue(all(kp["id"] in self.by_id[qid]["knowledgePointIds"]
                                    for qid in card["checkpointQuestionIds"]))

    def test_question_review_and_explanation_quality(self):
        normalized = []
        for q in self.new:
            self.assertEqual(("reviewed", "AgentGym-P4-03-QA"),
                             (q["reviewStatus"], q["reviewedBy"]), q["id"])
            self.assertGreaterEqual(len(q["explanation"]), 28, q["id"])
            correct = "".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
            self.assertNotEqual(normalize(correct), normalize(q["explanation"]), q["id"])
            self.assertNotRegex(q["explanation"], DOUBLE, q["id"])
            self.assertTrue(q["sourceRefs"], q["id"])
            normalized.append(normalize(q["explanation"]))
        self.assertEqual(0, sum(n - 1 for n in Counter(normalized).values() if n > 1))

    def _check_trivia(self, number):
        for q in self.new:
            if f".ch{number}." in q["id"]:
                correct = " ".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
                self.assertNotRegex(q["stem"] + " " + correct, TRIVIA[number], q["id"])

    def test_ch14_implementation_details_are_not_answers(self):
        self._check_trivia(14)

    def test_ch15_implementation_details_are_not_answers(self):
        self._check_trivia(15)

    def test_ch16_implementation_details_are_not_answers(self):
        self._check_trivia(16)

    def test_pinned_chinese_sources_and_refs(self):
        self.assertEqual("5caceca4e4c9a3d25cd14627881436953f4d6912", self.lock["commitSha"])
        self.assertEqual(("6952efff146b584cd4375dc163aa605b275de1c0",
                          "d50e1ed97731c3b4721468e2ed59110c1c8998dd",
                          "10731bf10c04c2cba4704bc59c3f0cccfe3e4ab5"),
                         tuple(item["blobSha"] for item in self.lock["files"][13:]))
        for q in self.new:
            number = next(n for n in (14, 15, 16) if f".ch{n}." in q["id"])
            expected = self.lock["files"][number - 1]
            for ref in q["sourceRefs"]:
                self.assertEqual((expected["path"], expected["blobSha"]),
                                 (ref["path"], ref["sourceSha"]))
                self.assertNotIn(f"Chapter{number}-", ref["path"])
        self.assertGreater(sum(1 for _ in all_refs(self.package)), 900)
        if not (SOURCE / ".git").exists():
            self.skipTest("pinned local Hello-Agents checkout unavailable")
        errors, head = verify_source(self.package, self.lock, SOURCE)
        self.assertEqual(self.lock["commitSha"], head)
        self.assertEqual([], errors)


if __name__ == "__main__":
    unittest.main()
