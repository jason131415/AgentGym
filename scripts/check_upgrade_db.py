#!/usr/bin/env python3
"""P5-01A upgrade DB checker.

Verifies a pulled agentgym.db against the expected pre-upgrade (beta v6) or
post-upgrade (RC v8) contract. Used by scripts/verify-beta-to-rc-upgrade.ps1.

Usage:
  python check_upgrade_db.py --db <path> --stage before
  python check_upgrade_db.py --db <path> --stage after

Exits 0 on full match, 1 on any mismatch.
"""
import argparse
import sqlite3
import sys

KP = "ha.ch01.s01.kp01"
SESSION = "p302-seed-session"
ANSWER = "p302-seed-answer"
SCHEDULE = "review:ha.ch01.s01.kp01:ha.q.ch01.001"


def fail(msg):
    print("FAIL: " + msg)
    sys.exit(1)


def check_before(con):
    v = con.execute("PRAGMA user_version").fetchone()[0]
    print("user_version = %d" % v)
    if v != 6:
        fail("expected user_version=6 before upgrade, got %d" % v)

    row = con.execute(
        "SELECT status FROM user_knowledge_progress WHERE knowledgePointId=?", (KP,)
    ).fetchone()
    if not row:
        fail("missing user_knowledge_progress %s" % KP)
    if row[0] != "COMPLETED":
        fail("user_knowledge_progress %s status=%s, expected COMPLETED" % (KP, row[0]))
    print("user_knowledge_progress %s = COMPLETED" % KP)

    s = con.execute(
        "SELECT id, mode, knowledgePointId FROM practice_session WHERE id=?", (SESSION,)
    ).fetchone()
    if not s:
        fail("missing practice_session %s" % SESSION)
    print("practice_session %s exists (mode=%s kp=%s)" % (s[0], s[1], s[2]))

    a = con.execute(
        "SELECT id, isCorrect, selectedOptionIdsJson FROM user_answer WHERE id=?", (ANSWER,)
    ).fetchone()
    if not a:
        fail("missing user_answer %s" % ANSWER)
    if a[1] != 1:
        fail("user_answer %s isCorrect=%s, expected 1" % (ANSWER, a[1]))
    print("user_answer %s exists (isCorrect=%s)" % (a[0], a[1]))

    r = con.execute("SELECT id, status FROM review_schedule WHERE id=?", (SCHEDULE,)).fetchone()
    if not r:
        fail("missing review_schedule %s" % SCHEDULE)
    print("review_schedule %s exists (status=%s)" % (r[0], r[1]))

    m = con.execute("SELECT knowledgePointId FROM user_mastery WHERE knowledgePointId=?", (KP,)).fetchone()
    if not m:
        fail("missing user_mastery %s" % KP)
    print("user_mastery %s exists" % KP)
    print("BEFORE OK")


def check_after(con):
    v = con.execute("PRAGMA user_version").fetchone()[0]
    print("user_version = %d" % v)
    if v != 8:
        fail("expected user_version=8 after upgrade, got %d" % v)

    counts = {
        "course": con.execute("SELECT COUNT(*) FROM course").fetchone()[0],
        "chapter": con.execute("SELECT COUNT(*) FROM chapter").fetchone()[0],
        "section": con.execute("SELECT COUNT(*) FROM section").fetchone()[0],
        "knowledge_point": con.execute("SELECT COUNT(*) FROM knowledge_point").fetchone()[0],
        "question": con.execute("SELECT COUNT(*) FROM question").fetchone()[0],
        "card_checkpoint_question": con.execute("SELECT COUNT(*) FROM card_checkpoint_question").fetchone()[0],
        "chapter_test_question": con.execute("SELECT COUNT(*) FROM chapter_test_question").fetchone()[0],
    }
    print("counts = %s" % counts)
    expect = {
        "course": 1,
        "chapter": 16,
        "section": 78,
        "knowledge_point": 176,
        "question": 369,
        "card_checkpoint_question": 209,
        "chapter_test_question": 160,
    }
    for k, want in expect.items():
        if counts[k] != want:
            fail("%s = %d, expected %d" % (k, counts[k], want))

    row = con.execute(
        "SELECT status FROM user_knowledge_progress WHERE knowledgePointId=?", (KP,)
    ).fetchone()
    if not row or row[0] != "COMPLETED":
        fail("progress %s not preserved as COMPLETED" % KP)
    print("progress preserved: %s COMPLETED" % KP)

    s = con.execute(
        "SELECT sessionKind, questionKnowledgePointIdsJson, knowledgePointId FROM practice_session WHERE id=?",
        (SESSION,),
    ).fetchone()
    if not s:
        fail("practice_session %s missing after upgrade" % SESSION)
    kind, qkp, kp = s
    if kind != "KNOWLEDGE_POINT":
        fail("sessionKind=%s, expected KNOWLEDGE_POINT" % kind)
    if qkp != "[]":
        fail("questionKnowledgePointIdsJson=%s, expected []" % qkp)
    if kp != KP:
        fail("knowledgePointId=%s, expected %s" % (kp, KP))
    print("session preserved: sessionKind=%s questionKnowledgePointIdsJson=%s knowledgePointId=%s" % (kind, qkp, kp))

    a = con.execute(
        "SELECT isCorrect, selectedOptionIdsJson, correctOptionIdsJson FROM user_answer WHERE id=?", (ANSWER,)
    ).fetchone()
    if not a:
        fail("user_answer %s missing after upgrade" % ANSWER)
    if a[0] != 1:
        fail("user_answer verdict changed: isCorrect=%s, expected 1" % a[0])
    print("answer preserved: isCorrect=%s selected=%s correct=%s" % (a[0], a[1], a[2]))

    r = con.execute("SELECT id, status, stage FROM review_schedule WHERE id=?", (SCHEDULE,)).fetchone()
    if not r:
        fail("review_schedule %s missing after upgrade" % SCHEDULE)
    print("review preserved: status=%s stage=%s" % (r[1], r[2]))

    m = con.execute(
        "SELECT score, algorithmVersion FROM user_mastery WHERE knowledgePointId=?", (KP,)
    ).fetchone()
    if not m:
        fail("user_mastery %s missing after upgrade" % KP)
    print("mastery preserved: score=%s algorithmVersion=%s" % (m[0], m[1]))
    print("AFTER OK")


def check_fresh(con):
    """Fresh Install RC: DB v8 + Full Course counts; no user data expected."""
    v = con.execute("PRAGMA user_version").fetchone()[0]
    print("user_version = %d" % v)
    if v != 8:
        fail("expected user_version=8 on fresh install, got %d" % v)
    counts = {
        "course": con.execute("SELECT COUNT(*) FROM course").fetchone()[0],
        "chapter": con.execute("SELECT COUNT(*) FROM chapter").fetchone()[0],
        "section": con.execute("SELECT COUNT(*) FROM section").fetchone()[0],
        "knowledge_point": con.execute("SELECT COUNT(*) FROM knowledge_point").fetchone()[0],
        "question": con.execute("SELECT COUNT(*) FROM question").fetchone()[0],
        "card_checkpoint_question": con.execute("SELECT COUNT(*) FROM card_checkpoint_question").fetchone()[0],
        "chapter_test_question": con.execute("SELECT COUNT(*) FROM chapter_test_question").fetchone()[0],
    }
    print("counts = %s" % counts)
    expect = {
        "course": 1, "chapter": 16, "section": 78, "knowledge_point": 176,
        "question": 369, "card_checkpoint_question": 209, "chapter_test_question": 160,
    }
    for k, want in expect.items():
        if counts[k] != want:
            fail("%s = %d, expected %d" % (k, counts[k], want))
    print("FRESH OK")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--db", required=True)
    ap.add_argument("--stage", required=True, choices=["before", "after", "fresh"])
    args = ap.parse_args()
    con = sqlite3.connect(args.db)
    try:
        if args.stage == "before":
            check_before(con)
        elif args.stage == "after":
            check_after(con)
        else:
            check_fresh(con)
    finally:
        con.close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
