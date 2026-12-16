"""P4-03E Ch1-Ch13 current package, source, assessment and QA gates."""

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
DOUBLE = re.compile(r"。。|；。|。；|！！|？？|!!|\?\?|！？|？！|，。|,\.")
CH12_TRIVIA = re.compile(
    r"(?i)(?:\b(?:pip|CLI|token|HF_TOKEN|judge_model)\b|排行榜|安装命令|"
    r"(?:BFCL|GAIA).{0,14}(?:版本号|样本数量|多少|\d{3,})|"
    r"(?:19|20)\d{2}年|(?:3\.5|4\.5)|\d+(?:\.\d+)?\s*%|"
    r"(?:阈值|样本数|模型名称|package\s*version).{0,8}\d)")
CH13_TRIVIA = re.compile(
    r"(?i)(?:\b(?:npm|npx|uvx|axios|localhost|API[_ ]?KEY|timeout)\b|"
    r"(?:端口|工具数量|固定预算|固定进度|SDK\s*version|Vue\s*版本|"
    r"FastAPI\s*版本|数组方法).{0,10}\d|\b\d+\s*(?:ms|毫秒|元|%)\b|"
    r"(?:Vue|FastAPI|Axios|Ant Design)\s*(?:API|语法|组件名))")


def normalize(value):
    return "".join(char for char in value if not char.isspace()
                   and not unicodedata.category(char).startswith("P"))


class BatchETests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(AUTHOR / "manifest-p4-03e.json")
        cls.chapters = cls.package["chapters"]
        cls.questions = cls.package["questions"]
        cls.by_id = {q["id"]: q for q in cls.questions}
        cls.new = [q for q in cls.questions if q["id"].startswith(
            ("ha.q.ch12.", "ha.qt.ch12.", "ha.q.ch13.", "ha.qt.ch13."))]

    def test_current_and_frozen_snapshot(self):
        self.assertEqual([f"chapters/ch{i:02d}.json" for i in range(1, 14)], self.manifest["chapterFiles"])
        self.assertEqual("source-lock-p4-03e.json", self.manifest["sourceLockFile"])
        self.assertEqual(self.manifest["expectedCanonicalSha256"],
                         self.package["integrity"]["payloadSha256"])
        self.assertEqual(([], []), (self.errors, self.warnings))
        frozen, lock, package, errors, warnings = load(AUTHOR / "manifest-p4-03e.json")
        self.assertEqual("source-lock-p4-03e.json", frozen["sourceLockFile"])
        self.assertEqual((self.lock, self.package), (lock, package))
        self.assertEqual(([], []), (errors, warnings))

    def test_structure_counts_and_global_ids(self):
        sections = [s for c in self.chapters for s in c["sections"]]
        points = [kp for s in sections for kp in s["knowledgePoints"]]
        cards = [card for kp in points for card in kp["cards"]]
        cp = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = [qid for c in self.chapters for qid in c["chapterTestQuestionIds"]]
        self.assertEqual((13, 60, 138, 138, 295),
                         tuple(map(len, (self.chapters, sections, points, cards, self.questions))))
        self.assertEqual((165, 130), (len(cp), len(tests)))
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
        for number, expected in ((12, (4, 11, 11, 13, 10, 23)),
                                 (13, (6, 13, 13, 15, 10, 25))):
            chapter = self.chapters[number - 1]
            sections = chapter["sections"]
            points = [kp for s in sections for kp in s["knowledgePoints"]]
            cards = [card for kp in points for card in kp["cards"]]
            cp = [qid for card in cards for qid in card["checkpointQuestionIds"]]
            qs = [q for q in self.new if q["id"].startswith(
                (f"ha.q.ch{number}.", f"ha.qt.ch{number}."))]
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
                self.assertTrue(all(block["type"] not in ("image", "quote") for block in card["blocks"]))

    def test_explanation_qa_and_review(self):
        self.assertEqual(48, len(self.new))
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

    def test_ch12_implementation_details_are_not_answers(self):
        for q in self.new:
            if ".ch12." in q["id"]:
                correct = " ".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
                self.assertNotRegex(q["stem"] + " " + correct, CH12_TRIVIA, q["id"])

    def test_ch13_implementation_details_are_not_answers(self):
        for q in self.new:
            if ".ch13." in q["id"]:
                correct = " ".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
                self.assertNotRegex(q["stem"] + " " + correct, CH13_TRIVIA, q["id"])

    def test_unsupported_blocks_hard_fail(self):
        for kind in ("image", "quote"):
            package = json.loads(json.dumps(self.package))
            package["chapters"][11]["sections"][0]["knowledgePoints"][0]["cards"][0]["blocks"][0]["type"] = kind
            errors, _ = validate(package, self.lock)
            self.assertTrue(any("unsupported Reader block" in error for error in errors))

    def test_pinned_chinese_sources_and_refs(self):
        self.assertEqual("5caceca4e4c9a3d25cd14627881436953f4d6912", self.lock["commitSha"])
        self.assertEqual(("dd0f42d9ba3296a175a1cc60580349a1ec3e4fd8",
                          "497be175bd8da54bc25d0c72548ad00c2e394590"),
                         tuple(item["blobSha"] for item in self.lock["files"][11:]))
        for q in self.new:
            expected = self.lock["files"][11 if ".ch12." in q["id"] else 12]
            for ref in q["sourceRefs"]:
                self.assertEqual((expected["path"], expected["blobSha"]),
                                 (ref["path"], ref["sourceSha"]))
                self.assertNotIn("Chapter12-", ref["path"])
                self.assertNotIn("Chapter13-", ref["path"])
        self.assertGreater(sum(1 for _ in all_refs(self.package)), 770)
        if not (SOURCE / ".git").exists():
            self.skipTest("pinned local Hello-Agents checkout unavailable")
        errors, head = verify_source(self.package, self.lock, SOURCE)
        self.assertEqual(self.lock["commitSha"], head)
        self.assertEqual([], errors)


if __name__ == "__main__":
    unittest.main()
