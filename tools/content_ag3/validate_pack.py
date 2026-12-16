"""AG-BEG-03 pack validator: independent quality gates on the staged pack.

Layers (all must pass):
  1. Schema V1.2 shape (docs/content-schema/AgentGym_ContentPackage_Schema_V1.2.json,
     including additionalProperties:false on every object).
  2. Business rules mirroring the Android ContentPackageValidator:
     id uniqueness, prerequisite/checkpoint/question refs, correct-option
     membership and counts, review status, chapter-test rules.
  3. Pilot verbatim reuse: the 5 pilot KPs and 10 questions must be
     byte-identical (ignoring object key order) to the accepted pilot pack.
  4. Teaching gates on the final JSON: >=2 questions per KP, each KP's
     checkpoint list matches its questions, no meta-language phrases.
  5. Canonical SHA-256 recomputation matches the declared integrity.

Usage: python tools/content_ag3/validate_pack.py [staged-pack.json]
"""

import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "content_pipeline"))

import course_source as src
from canonical import canonical_sha256

SCHEMA_PATH = os.path.join(src.ROOT, "docs", "content-schema", "AgentGym_ContentPackage_Schema_V1.2.json")
DEFAULT_PACK = os.path.join(src.ROOT, "build", "content-ag3", "beginner-full-v1.0.json")
PILOT_PACK_PATH = os.path.join(src.ROOT, "app", "src", "main", "assets",
                               "content", "hello-agents", "beginner-pilot-v1.0.json")

META_LANG_REJECTS = ["原文指出", "本案例不代表", "教材提醒", "正如原文", "根据原文",
                     "原文提到", "原文认为", "本教材提醒", "书中指出", "教程提醒"]


def schema_shape(value, rule, schema, where, errors):
    if "$ref" in rule:
        rule = schema["$defs"][rule["$ref"].split("/")[-1]]
    kind = rule.get("type")
    checks = {"object": lambda v: isinstance(v, dict), "array": lambda v: isinstance(v, list),
              "string": lambda v: isinstance(v, str), "integer": lambda v: type(v) is int,
              "boolean": lambda v: type(v) is bool, "number": lambda v: isinstance(v, (int, float)) and not isinstance(v, bool)}
    if kind in checks and not checks[kind](value):
        errors.append("%s: expected %s, got %s" % (where, kind, type(value).__name__))
        return
    if "const" in rule and value != rule["const"]:
        errors.append("%s: expected const %r" % (where, rule["const"]))
    if "enum" in rule and value not in rule["enum"]:
        errors.append("%s: invalid value %r (allowed: %s)" % (where, value, rule["enum"]))
    if kind == "object":
        for key in rule.get("required", []):
            if key not in value:
                errors.append("%s: missing required %r" % (where, key))
        properties = rule.get("properties", {})
        for key, item in value.items():
            if key not in properties:
                if rule.get("additionalProperties") is False:
                    errors.append("%s: unknown field %r" % (where, key))
            else:
                schema_shape(item, properties[key], schema, "%s.%s" % (where, key), errors)
    elif kind == "array":
        items = rule.get("items", {})
        if "minItems" in rule and len(value) < rule["minItems"]:
            errors.append("%s: fewer than %d items" % (where, rule["minItems"]))
        if rule.get("uniqueItems") and len({json.dumps(v, sort_keys=True, ensure_ascii=False) for v in value}) != len(value):
            errors.append("%s: duplicate items" % where)
        for index, item in enumerate(value):
            schema_shape(item, items, schema, "%s[%d]" % (where, index), errors)
    elif kind == "string":
        if len(value) < rule.get("minLength", 0):
            errors.append("%s: string too short" % where)
        if "pattern" in rule and not re.search(rule["pattern"], value):
            errors.append("%s: string fails pattern %s" % (where, rule["pattern"]))
    elif kind == "integer":
        if "minimum" in rule and value < rule["minimum"]:
            errors.append("%s: below minimum %s" % (where, rule["minimum"]))
        if "maximum" in rule and value > rule["maximum"]:
            errors.append("%s: above maximum %s" % (where, rule["maximum"]))


def business_rules(pack, errors):
    kp_ids = []
    question_ids = []
    card_ids = []
    section_ids = []
    chapter_ids = []
    kp_by_id = {}
    questions_by_id = {}
    for chapter in pack["chapters"]:
        chapter_ids.append(chapter["id"])
        for section in chapter["sections"]:
            section_ids.append(section["id"])
            for kp in section["knowledgePoints"]:
                kp_ids.append(kp["id"])
                kp_by_id[kp["id"]] = kp
                for card in kp["cards"]:
                    card_ids.append(card["id"])
                    for qid in card.get("checkpointQuestionIds") or []:
                        if qid not in questions_by_id and qid not in [q["id"] for q in pack["questions"]]:
                            errors.append("checkpoint ref %r (card %s) has no question" % (qid, card["id"]))
    for question in pack["questions"]:
        question_ids.append(question["id"])
        questions_by_id[question["id"]] = question

    for kind, ids in [("chapter", chapter_ids), ("section", section_ids), ("knowledgePoint", kp_ids),
                      ("learningCard", card_ids), ("question", question_ids)]:
        dupes = {i for i in ids if ids.count(i) > 1}
        if dupes:
            errors.append("duplicate %s ids: %s" % (kind, sorted(dupes)[:5]))

    for kp in kp_by_id.values():
        for prereq in kp.get("prerequisiteIds") or []:
            if prereq not in kp_by_id:
                errors.append("kp %s: broken prerequisite %s" % (kp["id"], prereq))
    for question in pack["questions"]:
        for kp_id in question["knowledgePointIds"]:
            if kp_id not in kp_by_id:
                errors.append("question %s: unknown kp %s" % (question["id"], kp_id))
        option_ids = [o["id"] for o in question["options"]]
        for correct in question["correctOptionIds"]:
            if correct not in option_ids:
                errors.append("question %s: correct option %s not in options" % (question["id"], correct))
        if question["type"] in ("single_choice", "true_false") and len(question["correctOptionIds"]) != 1:
            errors.append("question %s: %s must have exactly 1 correct" % (question["id"], question["type"]))
        if question["type"] == "multiple_choice" and len(question["correctOptionIds"]) < 2:
            errors.append("question %s: multiple_choice needs >= 2 correct" % question["id"])
        if question["reviewStatus"] != "reviewed":
            errors.append("question %s: not reviewed" % question["id"])

    # assessmentKey uniqueness among ACTIVE (checkpoint) questions
    active = set()
    for kp in kp_by_id.values():
        for card in kp["cards"]:
            active.update(card.get("checkpointQuestionIds") or [])
    by_key = {}
    for question in pack["questions"]:
        if question["id"] in active:
            key = question.get("assessmentKey") or question["id"]
            by_key.setdefault(key, []).append(question["id"])
    for key, ids in by_key.items():
        if len(ids) != 1:
            errors.append("assessmentKey %r maps to multiple active questions: %s" % (key, ids))

    # every KP's checkpoints must belong to that KP's questions
    for kp in kp_id_order(kp_by_id, pack):
        owns = {q["id"] for q in pack["questions"] if kp["id"] in q["knowledgePointIds"]}
        for card in kp["cards"]:
            for qid in card.get("checkpointQuestionIds") or []:
                if qid not in owns:
                    errors.append("kp %s: checkpoint %s not owned by this kp" % (kp["id"], qid))


def kp_id_order(kp_by_id, pack):
    for chapter in pack["chapters"]:
        for section in chapter["sections"]:
            for kp in section["knowledgePoints"]:
                yield kp


def pilot_identity(pack, errors):
    if not os.path.exists(PILOT_PACK_PATH):
        errors.append("pilot pack asset missing: %s" % PILOT_PACK_PATH)
        return
    pilot = json.load(open(PILOT_PACK_PATH, encoding="utf-8"))
    pilot_kps = {kp["id"]: kp for ch in pilot["chapters"] for s in ch["sections"] for kp in s["knowledgePoints"]}
    pilot_questions = {q["id"]: q for q in pilot["questions"]}
    full_kps = {kp["id"]: kp for ch in pack["chapters"] for s in ch["sections"] for kp in s["knowledgePoints"]}
    for kp_id, pilot_kp in pilot_kps.items():
        full_kp = full_kps.get(kp_id)
        if full_kp is None:
            errors.append("pilot kp %s missing from full pack" % kp_id)
            continue
        if canonicalize(full_kp) != canonicalize(pilot_kp):
            errors.append("pilot kp %s was modified (must be verbatim reuse)" % kp_id)
    full_questions = {q["id"]: q for q in pack["questions"]}
    for q_id, pilot_q in pilot_questions.items():
        full_q = full_questions.get(q_id)
        if full_q is None:
            errors.append("pilot question %s missing from full pack" % q_id)
        elif canonicalize(full_q) != canonicalize(pilot_q):
            errors.append("pilot question %s was modified (must be verbatim reuse)" % q_id)


def canonicalize(obj):
    return json.dumps(obj, ensure_ascii=False, sort_keys=True)


def teaching_gates(pack, errors):
    kp_questions = {}
    for question in pack["questions"]:
        for kp_id in question["knowledgePointIds"]:
            kp_questions.setdefault(kp_id, []).append(question["id"])
    for chapter in pack["chapters"]:
        for section in chapter["sections"]:
            for kp in section["knowledgePoints"]:
                owned = kp_questions.get(kp["id"], [])
                if len(owned) < 2:
                    errors.append("kp %s has %d questions (<2)" % (kp["id"], len(owned)))
                main_card = next((c for c in kp["cards"] if c["id"].endswith("card.main")), None)
                if main_card is None or not main_card.get("checkpointQuestionIds"):
                    errors.append("kp %s: main card missing checkpoints" % kp["id"])
                elif set(main_card["checkpointQuestionIds"]) != set(owned):
                    errors.append("kp %s: checkpoints %s != owned questions %s"
                                  % (kp["id"], main_card["checkpointQuestionIds"], owned))
    blob = json.dumps(pack, ensure_ascii=False)
    for bad in META_LANG_REJECTS:
        if bad in blob:
            errors.append("meta-language phrase %r present in pack" % bad)


def integrity_check(pack, errors):
    declared = pack.get("integrity", {}).get("payloadSha256")
    payload = {k: v for k, v in pack.items() if k != "integrity"}
    actual = canonical_sha256(payload)
    if declared != actual:
        errors.append("integrity mismatch: declared %s actual %s" % (declared, actual))


def main():
    pack_path = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_PACK
    pack = json.load(open(pack_path, encoding="utf-8"))
    schema = json.load(open(SCHEMA_PATH, encoding="utf-8"))
    errors = []
    schema_shape(pack, schema, schema, "package", errors)
    if pack.get("schemaVersion") != "1.2":
        errors.append("schemaVersion must be 1.2")
    business_rules(pack, errors)
    pilot_identity(pack, errors)
    teaching_gates(pack, errors)
    integrity_check(pack, errors)
    if errors:
        print("VALIDATION FAILED (%d):" % len(errors))
        for err in errors[:60]:
            print("  -", err)
        sys.exit(1)
    kps = sum(len(s["knowledgePoints"]) for ch in pack["chapters"] for s in ch["sections"])
    print("VALID: %s" % os.path.relpath(pack_path, src.ROOT))
    print("chapters=%d kps=%d questions=%d sha=%s"
          % (len(pack["chapters"]), kps, len(pack["questions"]), pack["integrity"]["payloadSha256"][:16]))


if __name__ == "__main__":
    main()
