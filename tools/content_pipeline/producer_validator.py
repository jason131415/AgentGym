"""Release checks for a generated Content Package."""

import json
import re
from collections import Counter
from pathlib import Path

SCHEMA = Path(__file__).resolve().parents[2] / "docs/content-schema/AgentGym_ContentPackage_Schema_V1.1.json"
SUPPORTED_BLOCKS = {"paragraph", "bullet_list", "numbered_list", "callout", "code", "table"}


def _shape(value, rule, schema, where, errors):
    if "$ref" in rule:
        rule = schema["$defs"][rule["$ref"].split("/")[-1]]
    kind = rule.get("type")
    matches = {"object": lambda v: isinstance(v, dict),
               "array": lambda v: isinstance(v, list),
               "string": lambda v: isinstance(v, str),
               "integer": lambda v: type(v) is int,
               "boolean": lambda v: type(v) is bool}
    if kind in matches and not matches[kind](value):
        errors.append(f"{where}: expected {kind}")
        return
    if "const" in rule and value != rule["const"]:
        errors.append(f"{where}: expected {rule['const']!r}")
    if "enum" in rule and value not in rule["enum"]:
        errors.append(f"{where}: invalid value {value!r}")
    if kind == "object":
        for key in rule.get("required", []):
            if key not in value:
                errors.append(f"{where}: missing {key}")
        properties = rule.get("properties", {})
        for key, item in value.items():
            if key not in properties:
                if rule.get("additionalProperties") is False:
                    errors.append(f"{where}: unknown field {key}")
            else:
                _shape(item, properties[key], schema, f"{where}.{key}", errors)
    elif kind == "array":
        if len(value) < rule.get("minItems", 0) or len(value) > rule.get("maxItems", float("inf")):
            errors.append(f"{where}: invalid item count {len(value)}")
        if rule.get("uniqueItems") and len({json.dumps(v, sort_keys=True, ensure_ascii=False) for v in value}) != len(value):
            errors.append(f"{where}: duplicate items")
        for index, item in enumerate(value):
            _shape(item, rule.get("items", {}), schema, f"{where}[{index}]", errors)
    elif kind == "string":
        if len(value) < rule.get("minLength", 0) or ("pattern" in rule and not re.search(rule["pattern"], value)):
            errors.append(f"{where}: invalid string")
    elif kind == "integer":
        if value < rule.get("minimum", -float("inf")) or value > rule.get("maximum", float("inf")):
            errors.append(f"{where}: invalid integer {value}")


def validate(package, lock):
    errors, warnings = [], []
    schema = json.loads(SCHEMA.read_text(encoding="utf-8"))
    _shape(package, schema, schema, "package", errors)
    if package.get("schemaVersion") != "1.1":
        errors.append("schemaVersion must be 1.1")
    if not isinstance(lock.get("commitSha"), str) or len(lock.get("commitSha", "")) != 40:
        errors.append("source lock commitSha must be a 40-char commit SHA")
    files = lock.get("files", [])
    if not files:
        errors.append("source lock files must be nonempty")
    for item in files:
        if not item.get("chapterId") or not isinstance(item.get("path"), str) or not item.get("path"):
            errors.append("source lock file requires chapterId and nonempty path")
        if not isinstance(item.get("blobSha"), str) or len(item.get("blobSha", "")) != 40:
            errors.append(f"{item.get('path')}: source lock file blobSha must be a 40-char blob SHA")
    lock_by_chapter = {item["chapterId"]: item for item in lock.get("files", [])}
    seen = set()

    def unique(item, where):
        identifier = item.get("id")
        if not identifier or identifier in seen:
            errors.append(f"{where}: duplicate or empty global ID {identifier!r}")
        seen.add(identifier)

    def refs(owner, ref_list, entry):
        if not ref_list:
            errors.append(f"{owner}: at least one SourceRef required")
        for ref in ref_list:
            for key, expected in (("repository", lock.get("repository")),
                                  ("path", entry.get("path")), ("sourceSha", entry.get("blobSha"))):
                if ref.get(key) != expected:
                    errors.append(f"{owner}: SourceRef {key} differs from source lock")
            if not ref.get("headingPath"):
                errors.append(f"{owner}: empty headingPath")

    unique(package.get("course", {}), "course")
    questions = package.get("questions", [])
    by_id = {q.get("id"): q for q in questions}
    for q in questions:
        unique(q, "question")
        if not q.get("sourceRefs"):
            errors.append(f"{q.get('id')}: at least one SourceRef required")
        if q.get("reviewStatus") != "reviewed" or not str(q.get("reviewedBy") or "").strip():
            errors.append(f"{q.get('id')}: release requires reviewed status and reviewer")
        option_ids = [o.get("id") for o in q.get("options", [])]
        correct = q.get("correctOptionIds", [])
        if len(option_ids) != len(set(option_ids)) or not correct or len(correct) != len(set(correct)) or not set(correct) <= set(option_ids):
            errors.append(f"{q.get('id')}: invalid correctOptionIds/options")
        if q.get("type") in ("single_choice", "true_false") and len(correct) != 1:
            errors.append(f"{q.get('id')}: exactly one correct option required")
        if q.get("estimatedSeconds", 60) > 600:
            warnings.append(f"{q.get('id')}: high estimatedSeconds")
    chapter_orders = set()
    claimed_questions = set()
    for chapter in package.get("chapters", []):
        cid = chapter.get("id")
        unique(chapter, "chapter")
        entry = lock_by_chapter.get(cid)
        if not entry:
            errors.append(f"{cid}: missing source lock")
            entry = {}
        order = chapter.get("order")
        if type(order) is not int or order < 1 or order in chapter_orders:
            errors.append(f"{cid}: invalid or duplicate chapter order")
        chapter_orders.add(order)
        kps, checkpoint, kp_checkpoint = {}, [], {}
        section_orders = set()
        for section in chapter.get("sections", []):
            sid = section.get("id")
            unique(section, "section")
            order = section.get("order")
            if type(order) is not int or order < 1 or order in section_orders:
                errors.append(f"{sid}: invalid or duplicate section order")
            section_orders.add(order)
            for kp in section.get("knowledgePoints", []):
                kid = kp.get("id")
                unique(kp, "knowledgePoint")
                kps[kid] = kp
                refs(kid, kp.get("sourceRefs", []), entry)
                kp_checkpoint[kid] = []
                if kp.get("estimatedMinutes", 0) > 120:
                    warnings.append(f"{kid}: high estimatedMinutes")
                for card in kp.get("cards", []):
                    unique(card, "card")
                    for block in card.get("blocks", []):
                        if block.get("type") not in SUPPORTED_BLOCKS:
                            errors.append(f"{kid}: unsupported Reader block {block.get('type')}")
                    card_questions = card.get("checkpointQuestionIds", [])
                    checkpoint.extend(card_questions)
                    kp_checkpoint[kid].extend(card_questions)
        if len(checkpoint) != len(set(checkpoint)):
            errors.append(f"{cid}: duplicate checkpoint reference")
        for qid in checkpoint:
            q = by_id.get(qid)
            if q is None or not set(q.get("knowledgePointIds", [])) <= kps.keys():
                errors.append(f"{cid}: invalid checkpoint {qid}")
            claimed_questions.add(qid)
        for kid in kps:
            if not any(kid in by_id[qid].get("knowledgePointIds", []) for qid in kp_checkpoint[kid] if qid in by_id):
                errors.append(f"{kid}: no reviewed checkpoint coverage")
            for qid in kp_checkpoint[kid]:
                if qid in by_id and kid not in by_id[qid].get("knowledgePointIds", []):
                    errors.append(f"{kid}: checkpoint {qid} does not reference owning KP")
        test_ids = chapter.get("chapterTestQuestionIds", [])
        if not 5 <= len(test_ids) <= 20 or len(test_ids) != len(set(test_ids)):
            errors.append(f"{cid}: chapter test requires 5-20 distinct questions")
        if set(test_ids) & set(checkpoint):
            errors.append(f"{cid}: checkpoint/chapter test overlap")
        covered = set()
        for qid in test_ids:
            q = by_id.get(qid)
            if q is None:
                errors.append(f"{cid}: missing chapter test question {qid}")
                continue
            qkps = q.get("knowledgePointIds", [])
            if len(set(qkps)) < 2 or not set(qkps) <= kps.keys():
                errors.append(f"{qid}: chapter test needs >=2 local KPs")
            covered.update(qkps)
            claimed_questions.add(qid)
        if set(kps) - covered:
            errors.append(f"{cid}: chapter test lacks KP coverage: {sorted(set(kps)-covered)}")
        for qid in set(checkpoint) | set(test_ids):
            if qid in by_id:
                refs(qid, by_id[qid].get("sourceRefs", []), entry)
    if set(by_id) != claimed_questions:
        errors.append(f"unclaimed questions: {sorted(set(by_id)-claimed_questions)}")
    if set(lock_by_chapter) != {c.get("id") for c in package.get("chapters", [])}:
        errors.append("source lock chapter set differs from package")
    return errors, warnings
