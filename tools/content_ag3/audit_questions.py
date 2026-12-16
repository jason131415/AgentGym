"""AG-BEG-03-R1 question-bank statistical audit (independent, reproducible).

Audits the authoring sources in ``content-src/beginner-full/`` (all questions
there are authored; the 5 pilot KPs are injected by the builder and are out of
scope for this audit - they are the accepted AG-BEG-01-R1 baseline).

Gates (a failing gate exits 1 and lists every violation):

  structure   4 options, ids exactly a,b,c,d in array order, exactly one
              correct id, every wrong option carries a non-empty misconception,
              the correct option carries none, all option texts distinct.
  length      per question: max(len)/min(len) <= 1.8 (no option towers over the
              others in either direction - kills both "longest = answer" and
              "stuffed distractor" signals).
  position    per chapter: the correct option's letter share within [15%, 35%].
  aggregate   over all authored questions: correct-is-longest <= 35%,
              correct-is-shortest <= 30%, median of len(correct)/mean(wrong)
              within [0.85, 1.15].

Usage:
  python audit_questions.py                     # audit + gate, human report
  python audit_questions.py --json out.json     # also write machine-readable stats
"""
from __future__ import annotations

import argparse
import collections
import glob
import json
import statistics
import sys
from pathlib import Path

SRC = Path(__file__).resolve().parents[2] / "content-src" / "beginner-full"

LENGTH_RATIO_MAX = 1.8
POSITION_MIN, POSITION_MAX = 0.15, 0.35
LONGEST_MAX = 0.32
LONGEST_MAX_CHAPTER = 0.45
RATIO_MEAN_MAX_CHAPTER = 1.3
SHORTEST_MAX = 0.30
MEDIAN_MIN, MEDIAN_MAX = 0.90, 1.20


def chapter_questions():
    """Yield (chapter_no, orig_id, q_no, question) for every authored question."""
    for path in sorted(glob.glob(str(SRC / "ch*.json"))):
        ch_no = int(path[-7:-5])
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        for kp in data["kps"]:
            for q in kp.get("questions", []):
                yield ch_no, kp["origId"], q["no"], q


def audit():
    errors = []
    per_chapter = collections.defaultdict(lambda: collections.Counter())
    ch_ratio_sum = collections.defaultdict(float)
    ch_longest = collections.Counter()
    ratio_longest = ratio_shortest = 0
    ratios = []
    total = 0

    for ch_no, orig_id, q_no, q in chapter_questions():
        where = f"ch{ch_no:02d}/{orig_id}/q{q_no}"
        opts = q["options"]
        ids = [o["id"] for o in opts]
        texts = [o["text"] for o in opts]
        total += 1

        if len(opts) != 4:
            errors.append(f"{where}: expected 4 options, got {len(opts)}")
            continue
        if ids != ["a", "b", "c", "d"]:
            errors.append(f"{where}: option ids must be a,b,c,d in order, got {ids}")
        if len(set(texts)) != 4:
            errors.append(f"{where}: duplicate option texts")
        if len(q["correct"]) != 1 or q["correct"][0] not in ids:
            errors.append(f"{where}: exactly one valid correct id required, got {q['correct']}")
            continue
        for o in opts:
            if o["id"] in q["correct"]:
                if o.get("misconception"):
                    errors.append(f"{where}: correct option carries a misconception")
            elif not (o.get("misconception") or "").strip():
                errors.append(f"{where}: wrong option {o['id']} has no misconception")
        if any(len(t) < 4 for t in texts):
            errors.append(f"{where}: degenerate option text (<4 chars)")

        ci = ids.index(q["correct"][0])
        lens = [len(t) for t in texts]
        if max(lens) / min(lens) > LENGTH_RATIO_MAX:
            errors.append(
                f"{where}: length ratio max/min = {max(lens)/min(lens):.2f} > {LENGTH_RATIO_MAX}"
            )
        letter = ids[ci]
        per_chapter[ch_no][letter] += 1
        wrong_mean = statistics.mean([l for i, l in enumerate(lens) if i != ci])
        q_ratio = lens[ci] / wrong_mean
        ratios.append(q_ratio)
        ch_ratio_sum[ch_no] += q_ratio
        if lens[ci] == max(lens):
            ratio_longest += 1
            ch_longest[ch_no] += 1
        if lens[ci] == min(lens):
            ratio_shortest += 1

    # position balance per chapter
    for ch_no, counter in sorted(per_chapter.items()):
        n = sum(counter.values())
        for letter in "abcd":
            share = counter[letter] / n
            if not (POSITION_MIN <= share <= POSITION_MAX):
                errors.append(
                    f"ch{ch_no:02d}: correct-letter {letter} share {share:.0%} outside "
                    f"[{POSITION_MIN:.0%}, {POSITION_MAX:.0%}] ({counter[letter]}/{n})"
                )
        if ch_longest[ch_no] / n > LONGEST_MAX_CHAPTER:
            errors.append(
                f"ch{ch_no:02d}: correct-is-longest {ch_longest[ch_no]}/{n} exceeds "
                f"{LONGEST_MAX_CHAPTER:.0%} - make distractors equally specific"
            )
        if ch_ratio_sum[ch_no] / n > RATIO_MEAN_MAX_CHAPTER:
            errors.append(
                f"ch{ch_no:02d}: mean len(correct)/mean(wrong) {ch_ratio_sum[ch_no]/n:.2f} "
                f"exceeds {RATIO_MEAN_MAX_CHAPTER}"
            )

    # aggregate
    longest_share = ratio_longest / total
    shortest_share = ratio_shortest / total
    median = statistics.median(ratios)
    if longest_share > LONGEST_MAX:
        errors.append(f"aggregate: correct-is-longest {longest_share:.0%} > {LONGEST_MAX:.0%}")
    if shortest_share > SHORTEST_MAX:
        errors.append(f"aggregate: correct-is-shortest {shortest_share:.0%} > {SHORTEST_MAX:.0%}")
    if not (MEDIAN_MIN <= median <= MEDIAN_MAX):
        errors.append(f"aggregate: median len ratio {median:.2f} outside [{MEDIAN_MIN}, {MEDIAN_MAX}]")

    stats = {
        "total": total,
        "per_chapter": {f"ch{c:02d}": dict(sorted(v.items())) for c, v in sorted(per_chapter.items())},
        "correct_is_longest": ratio_longest,
        "correct_is_shortest": ratio_shortest,
        "longest_share": round(longest_share, 4),
        "shortest_share": round(shortest_share, 4),
        "length_ratio_median": round(median, 3),
        "length_ratio_p10": round(sorted(ratios)[len(ratios) // 10], 3),
        "length_ratio_p90": round(sorted(ratios)[9 * len(ratios) // 10], 3),
        "thresholds": {
            "per_question_max_min": LENGTH_RATIO_MAX,
            "position_share": [POSITION_MIN, POSITION_MAX],
            "longest_max": LONGEST_MAX,
            "shortest_max": SHORTEST_MAX,
            "median": [MEDIAN_MIN, MEDIAN_MAX],
        },
        "errors": errors,
    }
    return stats, errors


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--json", dest="json_out", help="write machine-readable stats here")
    ap.add_argument("--chapter", type=int, help="only report violations for this chapter")
    args = ap.parse_args()

    stats, errors = audit()
    if args.chapter:
        prefix = f"ch{args.chapter:02d}"
        errors = [e for e in errors if e.startswith(prefix + ":") or e.startswith(prefix + "/")]
        total = sum(
            1 for ch, *_ in chapter_questions() if ch == args.chapter
        )
        print(f"chapter ch{args.chapter:02d}: {total} questions, {len(errors)} violation(s)")
        for e in errors:
            print(" -", e)
        sys.exit(1 if errors else 0)
    print(f"authored questions audited: {stats['total']}")
    print(f"correct position per chapter: {stats['per_chapter']}")
    print(
        f"correct-is-longest: {stats['correct_is_longest']}/{stats['total']} "
        f"({stats['longest_share']:.0%}, gate <= {LONGEST_MAX:.0%})"
    )
    print(
        f"correct-is-shortest: {stats['correct_is_shortest']}/{stats['total']} "
        f"({stats['shortest_share']:.0%}, gate <= {SHORTEST_MAX:.0%})"
    )
    print(
        f"len(correct)/mean(wrong): median={stats['length_ratio_median']} "
        f"p10={stats['length_ratio_p10']} p90={stats['length_ratio_p90']} "
        f"(median gate [{MEDIAN_MIN}, {MEDIAN_MAX}])"
    )
    if args.json_out:
        Path(args.json_out).write_text(
            json.dumps(stats, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )
        print(f"stats written: {args.json_out}")
    if errors:
        print(f"\nAUDIT FAILED: {len(errors)} violation(s)")
        for e in errors[:40]:
            print(" -", e)
        sys.exit(1)
    print("AUDIT OK")


if __name__ == "__main__":
    main()
