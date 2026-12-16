"""Dump the full-course KP inventory (id, chapter, title, difficulty, source)
from authored chapter files + pilot reuse — for learning-path design."""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "content_pipeline"))

import course_source as src

pilot_kps, _ = src.load_pilot()
pilot_by_orig = {kp["origId"]: kp for kp in pilot_kps}

inventory = []
for idx in range(1, 17):
    original = src.load_originals()[idx]
    authored = src.load_authored(idx) or {"kps": []}
    authored_by_orig = {kp["origId"]: kp for kp in authored.get("kps", [])}
    counter = 0
    for section in original["chapter"]["sections"]:
        for kp in section["knowledgePoints"]:
            counter += 1
            if kp["id"] in pilot_by_orig:
                p = pilot_by_orig[kp["id"]]
                inventory.append((idx, p["id"], p["newTitle"], "foundation", "PILOT"))
            elif kp["id"] in authored_by_orig:
                a = authored_by_orig[kp["id"]]
                inventory.append((idx, "ha.beg.ch%02d.k%02d" % (idx, counter),
                                  a["title"], a.get("difficulty", kp.get("difficulty", "")), "authored"))
            else:
                inventory.append((idx, None, kp["title"], kp.get("difficulty", ""), "MISSING"))

for ch, kid, title, diff, kind in inventory:
    flag = "" if kind != "MISSING" else "  <-- MISSING"
    print(f"ch{ch:02d} {kid or '????':22s} [{diff:12s}] {kind:8s} {title}{flag}")
missing = [x for x in inventory if x[4] == "MISSING"]
print(f"\ntotal: {len(inventory)} | missing: {len(missing)}")
