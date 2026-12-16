"""Standalone single-chapter gate check (safe to run while other chapters
are being authored in parallel).

Checks a single authored chapter file against the same teaching gates the
full builder applies, plus chapter-local coverage (every original KP of that
chapter has exactly one authored entry) and question-stem uniqueness.

Usage: python tools/content_ag3/check_chapter.py content-src/beginner-full/ch07.json
"""

import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "content_pipeline"))

import course_source as src
from build_full_pack import check_authored_kp, META_LANG_REJECTS, Q_DIFFICULTIES

def main():
    path = sys.argv[1]
    name = os.path.basename(path)
    chapter_no = int(name[2:4])
    authored = json.load(open(path, encoding="utf-8"))
    original = src.load_originals()[chapter_no]

    errors = []
    orig_kps = [(kp["id"], kp) for s in original["chapter"]["sections"] for kp in s["knowledgePoints"]]
    orig_ids = [i for i, _ in orig_kps]
    authored_ids = [kp["origId"] for kp in authored.get("kps", [])]
    dupes = {i for i in authored_ids if authored_ids.count(i) > 1}
    if dupes:
        errors.append("duplicate authored origIds: %s" % sorted(dupes))
    unknown = set(authored_ids) - set(orig_ids)
    if unknown:
        errors.append("authored origIds not in original chapter: %s" % sorted(unknown))
    missing = [i for i in orig_ids if i not in authored_ids]
    # pilot KPs legitimately have no authored entry (reused verbatim)
    pilot_kps, _pilot_questions = src.load_pilot()
    pilot_orig = {kp["origId"] for kp in pilot_kps}
    truly_missing = [i for i in missing if i not in pilot_orig]
    if truly_missing:
        errors.append("original KPs without beginner content: %s" % truly_missing)
    skipped_pilot = [i for i in missing if i in pilot_orig]
    if skipped_pilot:
        print("note: %d pilot KPs reused verbatim (no authored entry needed): %s"
              % (len(skipped_pilot), skipped_pilot))

    orig_by_id = dict(orig_kps)
    stems = []
    for kp in authored.get("kps", []):
        where = "ch%02d.%s" % (chapter_no, kp["origId"])
        check_authored_kp(kp, orig_by_id[kp["origId"]], where, errors)
        for q in kp["questions"]:
            stems.append(q["stem"])
    if len(stems) != len(set(stems)):
        errors.append("duplicate question stems within chapter")
    blob = json.dumps(authored, ensure_ascii=False)
    for bad in META_LANG_REJECTS:
        if bad in blob:
            errors.append("meta-language phrase %r present" % bad)

    if errors:
        print("CHAPTER CHECK FAILED (%d):" % len(errors))
        for e in errors[:50]:
            print("  -", e)
        sys.exit(1)
    print("CHAPTER CHECK OK: %s" % name)
    print("authored KPs: %d | pilot-covered: %d | original total: %d"
          % (len(authored_ids), len(skipped_pilot), len(orig_ids)))
    print("questions: %d | terms: %d"
          % (sum(len(kp["questions"]) for kp in authored["kps"]),
             sum(1 for kp in authored["kps"] for b in kp["intro"] if b.get("t") == "term")))


if __name__ == "__main__":
    main()
