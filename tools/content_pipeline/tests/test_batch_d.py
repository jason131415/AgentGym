"""P4-03D Ch1-Ch11 frozen historical gates."""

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
CANONICAL = "149167e36c2dc1f73d9f81e55813ac16d7f7a9057201c7e53ce5d0202309abaa"
DOUBLE = re.compile(r"。。|；。|。；|！！|？？|!!|\?\?|！？|？！|，。|,\.")


def normalize(value):
    return "".join(char for char in value if not char.isspace()
                   and not unicodedata.category(char).startswith("P"))


class BatchDTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(AUTHOR / "manifest-p4-03d.json")
        cls.chapters = cls.package["chapters"]
        cls.questions = cls.package["questions"]
        cls.by_id = {q["id"]: q for q in cls.questions}
        cls.new = [q for q in cls.questions if q["id"].startswith(
            ("ha.q.ch10.", "ha.qt.ch10.", "ha.q.ch11.", "ha.qt.ch11."))]

    def test_frozen_manifest_and_snapshot(self):
        self.assertEqual([f"chapters/ch{i:02d}.json" for i in range(1, 12)], self.manifest["chapterFiles"])
        self.assertEqual(CANONICAL, self.package["integrity"]["payloadSha256"])
        self.assertEqual("source-lock-p4-03d.json", self.manifest["sourceLockFile"])
        self.assertEqual(([], []), (self.errors, self.warnings))

    def test_structure_counts_and_question_partition(self):
        sections = [s for c in self.chapters for s in c["sections"]]
        points = [kp for s in sections for kp in s["knowledgePoints"]]
        cards = [card for kp in points for card in kp["cards"]]
        checkpoint = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = [qid for c in self.chapters for qid in c["chapterTestQuestionIds"]]
        self.assertEqual((11, 50, 114, 114, 247),
                         tuple(map(len, (self.chapters, sections, points, cards, self.questions))))
        self.assertEqual((137, 110), (len(checkpoint), len(tests)))
        self.assertFalse(set(checkpoint) & set(tests))
        self.assertEqual(len(self.questions), len(self.by_id))
        self.assertEqual(set(self.by_id), set(checkpoint) | set(tests))
        ids = [self.package["course"]["id"]]
        for c in self.chapters:
            ids.append(c["id"])
            for s in c["sections"]:
                ids.append(s["id"])
                for kp in s["knowledgePoints"]:
                    ids.append(kp["id"])
                    ids.extend(card["id"] for card in kp["cards"])
        ids.extend(self.by_id)
        self.assertEqual(len(ids), len(set(ids)))

    def test_new_chapters_and_coverage(self):
        for number, expected in ((10, (5, 12, 12, 14, 10, 24)),
                                 (11, (6, 14, 14, 16, 10, 26))):
            chapter = self.chapters[number - 1]
            sections = chapter["sections"]
            points = [kp for s in sections for kp in s["knowledgePoints"]]
            cards = [card for kp in points for card in kp["cards"]]
            cp = [qid for card in cards for qid in card["checkpointQuestionIds"]]
            qs = [q for q in self.new if q["id"].startswith(
                (f"ha.q.ch{number}.", f"ha.qt.ch{number}."))]
            tests = [self.by_id[qid] for qid in chapter["chapterTestQuestionIds"]]
            self.assertEqual(expected, tuple(map(len, (sections, points, cards, cp, tests, qs))))
            self.assertEqual(set(kp["id"] for kp in points),
                             set(kid for q in tests for kid in q["knowledgePointIds"]))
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

    def test_review_explanations_and_anti_trivia(self):
        self.assertEqual(50, len(self.new))
        normalized = []
        anti_10 = re.compile(r"(?i)(?:package\s*version|transport\s*(?:数量|种)|端口\s*\d|"
                             r"\b(?:npm|pip|npx)\s+install|CLI\s*参数|版本号\s*\d)")
        anti_11 = re.compile(r"(?i)(?:learning[_ ]?rate\s*[=:]\s*\d|batch[_ ]?size\s*[=:]\s*\d|"
                             r"epoch\s*[=:]\s*\d|GPU\s*数量\s*\d|group[_ ]?size\s*[=:]\s*\d|"
                             r"\b(?:reward|KL|loss)\s*[=:]\s*\d|GRPO.{0,10}公式)")
        for q in self.new:
            self.assertEqual(("reviewed", "AgentGym-P4-03-QA"),
                             (q["reviewStatus"], q["reviewedBy"]), q["id"])
            self.assertGreaterEqual(len(q["explanation"]), 28, q["id"])
            correct = "".join(o["text"] for o in q["options"] if o["id"] in q["correctOptionIds"])
            self.assertNotEqual(normalize(correct), normalize(q["explanation"]), q["id"])
            self.assertNotRegex(q["explanation"], DOUBLE, q["id"])
            normalized.append(normalize(q["explanation"]))
            exam_text = q["stem"] + " " + correct
            self.assertNotRegex(exam_text, anti_10 if ".ch10." in q["id"] else anti_11, q["id"])
            self.assertTrue(q["sourceRefs"], q["id"])
        self.assertEqual(0, sum(n - 1 for n in Counter(normalized).values() if n > 1))

    def test_unsupported_blocks_hard_fail(self):
        for kind in ("image", "quote"):
            package = json.loads(json.dumps(self.package))
            package["chapters"][9]["sections"][0]["knowledgePoints"][0]["cards"][0]["blocks"][0]["type"] = kind
            errors, _ = validate(package, self.lock)
            self.assertTrue(any("unsupported Reader block" in error for error in errors))

    def test_pinned_sources_and_refs(self):
        self.assertEqual("5caceca4e4c9a3d25cd14627881436953f4d6912", self.lock["commitSha"])
        self.assertEqual(("9a398efbd92acdb18f94ad5b940a7636600a5722",
                          "abf9e74acf802fb87316051775422db9ff21568a"),
                         tuple(item["blobSha"] for item in self.lock["files"][9:]))
        self.assertGreater(sum(1 for _ in all_refs(self.package)), 630)
        if not (SOURCE / ".git").exists():
            self.skipTest("pinned local Hello-Agents checkout unavailable")
        errors, head = verify_source(self.package, self.lock, SOURCE)
        self.assertEqual(self.lock["commitSha"], head)
        self.assertEqual([], errors)


if __name__ == "__main__":
    unittest.main()
