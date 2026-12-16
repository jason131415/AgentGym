"""Producer acceptance and negative gates for the Ch1 golden source."""

import copy
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

TOOL = Path(__file__).resolve().parents[1]
ROOT = TOOL.parents[1]
sys.path.insert(0, str(TOOL))
from canonical import canonical_sha256  # noqa: E402
from pipeline import encoded, load, main, read_json  # noqa: E402
from producer_validator import validate  # noqa: E402
from provenance import all_refs, verify_source  # noqa: E402

MANIFEST = ROOT / "content-src/hello-agents/manifest.json"
ASSET = ROOT / "app/src/main/assets/content/hello-agents/hello-agents-ch01-v1.1.json"
GOLDEN = "b3157360de1bb480ec60d3ebcc551730bb14f4bd038f146c843fdc1810f3e765"


class PipelineTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.manifest, cls.lock, cls.package, cls.errors, cls.warnings = load(MANIFEST)

    def modified(self):
        return copy.deepcopy(self.package), copy.deepcopy(self.lock)

    def fails(self, change, needle):
        package, lock = self.modified()
        change(package, lock)
        errors, _ = validate(package, lock)
        self.assertTrue(any(needle in error for error in errors), errors)

    def test_ch1_canonical_matches_kotlin_golden(self):
        self.assertEqual(GOLDEN, canonical_sha256(self.package))
        self.assertEqual(GOLDEN, read_json(ASSET)["integrity"]["payloadSha256"])

    def test_ch1_counts_and_coverage(self):
        chapter = self.package["chapters"][0]
        kps = [kp for s in chapter["sections"] for kp in s["knowledgePoints"]]
        cards = [card for kp in kps for card in kp["cards"]]
        checkpoint = [qid for card in cards for qid in card["checkpointQuestionIds"]]
        tests = chapter["chapterTestQuestionIds"]
        by_id = {q["id"]: q for q in self.package["questions"]}
        self.assertEqual((1, 3, 8, 8, 15, 21, 11, 10),
                         (len(self.package["chapters"]), len(chapter["sections"]), len(kps),
                          len(cards), sum(len(card["blocks"]) for card in cards),
                          len(by_id), len(checkpoint), len(tests)))
        self.assertEqual(set(), set(checkpoint) & set(tests))
        self.assertEqual(10, sum(len(by_id[qid]["knowledgePointIds"]) >= 2 for qid in tests))
        self.assertEqual({kp["id"] for kp in kps}, {kid for qid in tests for kid in by_id[qid]["knowledgePointIds"]})

    def test_build_twice_byte_identical(self):
        with tempfile.TemporaryDirectory() as temp:
            a, b = Path(temp) / "a.json", Path(temp) / "b.json"
            self.assertEqual(0, main(["build", "--manifest", str(MANIFEST), "--out", str(a)]))
            self.assertEqual(0, main(["build", "--manifest", str(MANIFEST), "--out", str(b)]))
            self.assertEqual(a.read_bytes(), b.read_bytes())

    def test_asset_matches_generated_package(self):
        self.assertEqual(0, main(["verify", "--manifest", str(MANIFEST), "--asset", str(ASSET)]))

    def test_asset_drift_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            asset = Path(temp) / "asset.json"
            document = read_json(ASSET)
            document["course"]["title"] += " changed"
            asset.write_text(json.dumps(document, ensure_ascii=False), encoding="utf-8")
            self.assertEqual(1, main(["verify", "--manifest", str(MANIFEST), "--asset", str(asset)]))

    def test_authoring_drift_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            base = Path(temp)
            (base / "chapters").mkdir()
            for name in ("manifest.json", "course.json", "source-lock.json", "chapters/ch01.json"):
                target = base / name
                target.write_bytes((MANIFEST.parent / name).read_bytes())
            course = read_json(base / "course.json")
            course["title"] += " changed"
            (base / "course.json").write_text(json.dumps(course, ensure_ascii=False), encoding="utf-8")
            _, _, rebuilt, _, _ = load(base / "manifest.json")
            manifest = read_json(base / "manifest.json")
            manifest["expectedCanonicalSha256"] = rebuilt["integrity"]["payloadSha256"]
            (base / "manifest.json").write_text(json.dumps(manifest), encoding="utf-8")
            self.assertEqual(1, main(["verify", "--manifest", str(base / "manifest.json"), "--asset", str(ASSET)]))

    def test_duplicate_global_id_fails(self):
        self.fails(lambda p, _: p["questions"].__setitem__(1, {**p["questions"][1], "id": p["questions"][0]["id"]}), "duplicate or empty global ID")

    def test_release_statuses_fail(self):
        for status in ("draft", "rejected", "deprecated"):
            with self.subTest(status=status):
                self.fails(lambda p, _, status=status: p["questions"][0].__setitem__("reviewStatus", status), "release requires reviewed")

    def test_missing_reviewer_fails(self):
        self.fails(lambda p, _: p["questions"][0].__setitem__("reviewedBy", ""), "release requires reviewed")

    def test_kp_without_checkpoint_fails(self):
        def change(p, _):
            p["chapters"][0]["sections"][0]["knowledgePoints"][0]["cards"][0]["checkpointQuestionIds"] = []
        self.fails(change, "no reviewed checkpoint coverage")

    def test_chapter_test_single_kp_fails(self):
        def change(p, _):
            q = next(q for q in p["questions"] if q["id"] == p["chapters"][0]["chapterTestQuestionIds"][0])
            q["knowledgePointIds"] = q["knowledgePointIds"][:1]
        self.fails(change, "needs >=2 local KPs")

    def test_chapter_coverage_missing_fails(self):
        def change(p, _):
            last_kp = p["chapters"][0]["sections"][-1]["knowledgePoints"][-1]["id"]
            for q in p["questions"]:
                if q["id"] in p["chapters"][0]["chapterTestQuestionIds"]:
                    q["knowledgePointIds"] = [kid for kid in q["knowledgePointIds"] if kid != last_kp]
        self.fails(change, "lacks KP coverage")

    def test_checkpoint_test_overlap_fails(self):
        def change(p, _):
            p["chapters"][0]["chapterTestQuestionIds"][0] = p["chapters"][0]["sections"][0]["knowledgePoints"][0]["cards"][0]["checkpointQuestionIds"][0]
        self.fails(change, "overlap")

    def test_unsupported_image_and_quote_fail(self):
        for kind in ("image", "quote"):
            with self.subTest(kind=kind):
                self.fails(lambda p, _, kind=kind: p["chapters"][0]["sections"][0]["knowledgePoints"][0]["cards"][0]["blocks"][0].__setitem__("type", kind), "unsupported Reader block")

    def test_source_sha_mismatch_fails(self):
        self.fails(lambda p, _: p["questions"][0]["sourceRefs"][0].__setitem__("sourceSha", "0" * 40), "SourceRef sourceSha differs")

    def test_wrong_correct_option_fails(self):
        self.fails(lambda p, _: p["questions"][0].__setitem__("correctOptionIds", ["missing"]), "invalid correctOptionIds")

    def test_unknown_authoring_field_fails(self):
        self.fails(lambda p, _: p["course"].__setitem__("producerNote", "x"), "unknown field")

    def test_scaffold_only_empty_skeleton(self):
        with tempfile.TemporaryDirectory() as temp:
            output = Path(temp) / "ch02.json"
            self.assertEqual(0, main(["scaffold-chapter", "--number", "2", "--out", str(output)]))
            item = read_json(output)
            self.assertEqual("ha.ch02", item["chapter"]["id"])
            self.assertEqual([], item["chapter"]["sections"])
            self.assertEqual([], item["questions"])
            self.assertNotIn("reviewed", output.read_text(encoding="utf-8"))
            package, lock = self.modified()
            package["chapters"] = [item["chapter"]]
            package["questions"] = item["questions"]
            lock["files"] = [{**lock["files"][0], "chapterId": "ha.ch02"}]
            self.assertTrue(validate(package, lock)[0], "empty scaffold must fail release lint")
            self.assertEqual(1, main(["scaffold-chapter", "--number", "2", "--out", str(output)]))


class ProvenanceTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        subprocess.run(["git", "init", "-q", str(self.root)], check=True)
        source = self.root / "chapter.md"
        source.write_text("# First\n## Nested\ncontent\n## Other\ncontent\n", encoding="utf-8")
        subprocess.run(["git", "-C", str(self.root), "add", "chapter.md"], check=True)
        subprocess.run(["git", "-C", str(self.root), "-c", "user.email=test@example.com",
                        "-c", "user.name=Test", "commit", "-qm", "fixture"], check=True)
        self.head = subprocess.check_output(["git", "-C", str(self.root), "rev-parse", "HEAD"], text=True).strip()
        self.blob = subprocess.check_output(["git", "-C", str(self.root), "rev-parse", "HEAD:chapter.md"],
                                            text=True).strip()
        _, lock, package, _, _ = load(MANIFEST)
        self.lock, self.package = copy.deepcopy(lock), copy.deepcopy(package)
        self.lock["commitSha"] = self.head
        self.lock["files"][0]["path"] = "chapter.md"
        self.lock["files"][0]["blobSha"] = self.blob
        for _, ref in all_refs(self.package):
            ref.update(path="chapter.md", sourceSha=self.blob, headingPath=["First", "Nested"],
                       lineStart=3, lineEnd=3)

    def tearDown(self):
        self.temp.cleanup()

    def check_error(self, change, needle):
        change()
        errors, _ = verify_source(self.package, self.lock, self.root)
        self.assertTrue(any(needle in error for error in errors), errors)

    def test_valid_pinned_source(self):
        self.assertEqual(([], self.head), verify_source(self.package, self.lock, self.root))

    # Formal spec regression: commit SHA and blob SHA are distinct objects that
    # must never be confused. Both match their own lock layer -> PASS.
    def test_commit_and_blob_distinct_both_match_own_lock(self):
        self.assertNotEqual(self.head, self.blob)
        self.assertEqual(self.lock["commitSha"], self.head)
        self.assertEqual(self.lock["files"][0]["blobSha"], self.blob)
        self.assertEqual(([], self.head), verify_source(self.package, self.lock, self.root))

    # Formal spec gate 1: repository HEAD != commitSha -> hard fail.
    def test_repository_head_mismatch_commit_sha_fails(self):
        self.check_error(lambda: self.lock.__setitem__("commitSha", "0" * 40), "HEAD")

    # Formal spec gate 2: repository HEAD == commitSha -> repository gate passes.
    def test_repository_head_matches_commit_sha(self):
        self.assertEqual(self.lock["commitSha"], self.head)
        errors, head = verify_source(self.package, self.lock, self.root)
        self.assertEqual(head, self.head)
        self.assertFalse(any("differs from lock commitSha" in error for error in errors), errors)

    # Formal spec gate 3: file blob != source-lock blobSha -> hard fail.
    def test_file_blob_mismatch_lock_blob_sha_fails(self):
        self.check_error(lambda: self.lock["files"][0].__setitem__("blobSha", "0" * 40), "differs from lock blobSha")

    # Formal spec gate 4: SourceRef.sourceSha != file blobSha -> hard fail.
    def test_source_ref_sha_mismatch_file_blob_fails(self):
        self.check_error(lambda: self.package["questions"][0]["sourceRefs"][0].__setitem__("sourceSha", "0" * 40),
                         "SourceRef sourceSha differs from lock blobSha")

    def test_head_mismatch(self):
        self.check_error(lambda: self.lock.__setitem__("commitSha", "0" * 40), "HEAD")

    def test_source_path_missing(self):
        self.check_error(lambda: self.package["questions"][0]["sourceRefs"][0].__setitem__("path", "missing.md"), "no source lock entry")

    def test_source_path_traversal(self):
        self.check_error(lambda: self.package["questions"][0]["sourceRefs"][0].__setitem__("path", "../chapter.md"), "escapes")

    def test_heading_missing(self):
        self.check_error(lambda: self.package["questions"][0]["sourceRefs"][0].__setitem__("headingPath", ["First", "Absent"]), "headingPath missing")

    def test_line_out_of_bounds(self):
        self.check_error(lambda: self.package["questions"][0]["sourceRefs"][0].__setitem__("lineEnd", 20), "out of bounds")

    def test_line_outside_heading(self):
        self.check_error(lambda: self.package["questions"][0]["sourceRefs"][0].__setitem__("lineEnd", 5), "outside deepest heading")

    # Working-tree blob gate: modified (uncommitted) source file must hard fail
    # even though HEAD and HEAD:<path> blobs stay unchanged.
    def test_working_tree_file_modified_fails(self):
        source = self.root / "chapter.md"
        source.write_text("# First\n## Nested\nchanged\n## Other\ncontent\n", encoding="utf-8")
        self.check_error(lambda: None, "working-tree blob")

    # Normal locked checkout continues to pass the working-tree blob gate.
    def test_working_tree_file_matches_locked_blob_passes(self):
        errors, head = verify_source(self.package, self.lock, self.root)
        self.assertEqual(([], self.head), (errors, head))


if __name__ == "__main__":
    unittest.main()
