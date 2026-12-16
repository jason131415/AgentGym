"""Deterministic target-letter assignment for correct options (AG-BEG-03-R1).

For every authored question in ``content-src/beginner-full/`` produce the
letter the CORRECT option must sit on, so each chapter ends up with the four
letters as evenly as possible (shares within the audit's 15%-35% band) and
the same letter rarely repeats on consecutive questions.

Prints one line per question:
  chNN  <origId>  q<no>  <current> -> <target>
"""
from __future__ import annotations

import glob
import json
from pathlib import Path

SRC = Path(__file__).resolve().parents[2] / "content-src" / "beginner-full"


def assign_letters(n: int) -> list[str]:
    base, extra = divmod(n, 4)
    counts = {l: base + (1 if i < extra else 0) for i, l in enumerate("abcd")}
    out = []
    prev = None
    for _ in range(n):
        # pick the letter with the most remaining slots, avoiding `prev`
        # when that choice is free, so consecutive questions rarely repeat
        ranked = sorted(
            (c, l) for l, c in counts.items() if c > 0
        )
        ranked.sort(key=lambda t: (-t[0], t[1] == prev, t[1]))
        letter = ranked[0][1]
        counts[letter] -= 1
        out.append(letter)
        prev = letter
    return out


def main():
    for path in sorted(glob.glob(str(SRC / "ch*.json"))):
        ch_no = int(path[-7:-5])
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        rows = []
        for kp in data["kps"]:
            for q in kp.get("questions", []):
                ids = [o["id"] for o in q["options"]]
                rows.append((kp["origId"], q["no"], ids.index(q["correct"][0])))
        letters = assign_letters(len(rows))
        print(f"== ch{ch_no:02d} ({len(rows)} questions)")
        for (orig_id, q_no, cur), target in zip(rows, letters):
            cur_letter = "abcd"[cur]
            mark = "" if cur_letter == target else "  (move)"
            print(f"  {orig_id}  q{q_no}  {cur_letter} -> {target}{mark}")


if __name__ == "__main__":
    main()
