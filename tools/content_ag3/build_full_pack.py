"""AG-BEG-03 full-course pack builder + quality gates.

Assembles the 16-chapter beginner course (Schema V1.2) from:
  - the original Hello-Agents course structure (coverage + source of truth),
  - the 5 accepted AG-BEG-01-R1 pilot knowledge points (verbatim reuse),
  - AG-BEG-03 authored chapters (content-src/beginner-full/chNN.json).

Usage:
  python tools/content_ag3/build_full_pack.py --batch 4     # chapters 1..4 to staging
  python tools/content_ag3/build_full_pack.py               # all 16 chapters to staging
  python tools/content_ag3/build_full_pack.py --install     # full build -> app assets

Outputs (staging: build/content-ag3/):
  beginner-full-v1.0.json   the content pack (Schema V1.2, canonical sha256)
  beginner-terms.json       glossary asset
  learning-path.json        recommended-path asset (when authored)
  build-report.json         counts + coverage + gate results

Every teaching gate below is a hard error: the build fails with a report of
every violation, never a partial pack.
"""

import argparse
import copy
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "content_pipeline"))

import course_source as src  # noqa: E402  (tools/content_ag3/course_source.py)
from canonical import canonical_sha256  # noqa: E402  (tools/content_pipeline/canonical.py)

STAGING_DIR = os.path.join(src.ROOT, "build", "content-ag3")
ASSETS_DIR = os.path.join(src.ROOT, "app", "src", "main", "assets", "content")
CONTENT_VERSION = "4.0-beginner-full.2"
PACKAGE_ID = "hello-agents.zh-cn.chapter01.sample"  # same lineage as pilot/v3.0: in-place upgrade
COURSE_ID = "hello-agents.zh-cn"

META_LANG_REJECTS = ["原文指出", "本案例不代表", "教材提醒", "正如原文", "根据原文", "原文提到",
                     "原文认为", "本教材提醒", "书中指出", "教程提醒"]
BLOCK_KINDS = {"p", "h", "ul", "ol", "steps", "note", "term", "table", "code",
               # friendly aliases accepted alongside the pilot's short forms
               "bullet_list", "numbered_list", "paragraph", "heading"}
DIFFICULTIES = {"foundation", "intermediate", "advanced"}
Q_DIFFICULTIES = {"easy", "medium", "hard"}
Q_TYPES = {"single_choice", "multiple_choice", "true_false", "scenario"}


class GateError(Exception):
    def __init__(self, errors):
        self.errors = errors
        super().__init__("%d gate error(s)" % len(errors))


# ----------------------------------------------------------------------------
# Authoring-format -> Schema V1.2 conversion (mirrors the accepted pilot).
# ----------------------------------------------------------------------------

def convert_block(item, where, errors):
    t = item.get("t")
    if t not in BLOCK_KINDS:
        errors.append("%s: unknown block kind %r" % (where, t))
        return None
    if t in ("p", "paragraph"):
        return {"type": "paragraph", "text": item.get("x", "")}
    if t in ("h", "heading"):
        return {"type": "heading", "text": item.get("x", "")}
    if t in ("ul", "bullet_list", "ol", "steps", "numbered_list"):
        block_type = "bullet_list" if t in ("ul", "bullet_list") else "numbered_list"
        return {"type": block_type, "items": item.get("items", [])}
    if t == "note":
        style = "warning" if item.get("style") == "warn" else "key"
        return {"type": "callout", "style": style, "text": item.get("x", "")}
    if t == "term":
        en = item.get("en", "")
        text = "%s：%s" % (item.get("term", ""), item.get("x", "")) if not en else \
            "%s（%s）：%s" % (item.get("term", ""), en, item.get("x", ""))
        return {"type": "callout", "style": "term", "text": text}
    if t == "table":
        return {"type": "table", "headers": item.get("headers", []), "rows": item.get("rows", [])}
    if t == "code":
        return {"type": "code", "language": item.get("language", "text"), "code": item.get("code", "")}
    return None


def build_kp_cards(kp, kp_id, title, summary, minutes, difficulty, tags, question_ids, source_refs, errors, where):
    main_blocks = [{"type": "heading", "text": "学习目标"}, {"type": "bullet_list", "items": kp["goal"]}]
    for item in kp["intro"]:
        block = convert_block(item, where, errors)
        if block:
            main_blocks.append(block)
    main_blocks += [{"type": "heading", "text": "读完自查"}, {"type": "bullet_list", "items": kp["selfCheck"]}]

    misconception_blocks = [
        {"type": "paragraph",
         "text": "初学者常在下面这些地方卡住。先自己想一想，再看答案——如果正是你刚才的疑问，说明你已经把最容易混淆的点排除掉了。"},
    ]
    for pair in kp["misconceptions"]:
        misconception_blocks.append({
            "type": "callout", "style": "warning",
            "text": "误解：%s\n正解：%s" % (pair["wrong"], pair["right"]),
        })

    advanced_blocks = []
    for item in kp["advanced"]:
        block = convert_block(item, where + ".advanced", errors)
        if block:
            advanced_blocks.append(block)

    return {
        "id": kp_id,
        "title": title,
        "summary": summary,
        "estimatedMinutes": minutes,
        "difficulty": difficulty,
        "tags": tags,
        "cards": [
            {"id": "%s.card.main" % kp_id, "title": "", "blocks": main_blocks,
             "checkpointQuestionIds": question_ids},
            {"id": "%s.card.misconceptions" % kp_id, "title": "常见误区", "blocks": misconception_blocks},
            {"id": "%s.card.advanced" % kp_id, "title": "进阶补充", "blocks": advanced_blocks},
        ],
        "sourceRefs": source_refs,
    }


def build_authored_question(q, kp_id, source_refs):
    options = []
    for opt in q["options"]:
        entry = {"id": opt["id"], "text": opt["text"]}
        if opt.get("misconception"):
            entry["misconception"] = opt["misconception"]
        options.append(entry)
    out = {
        "id": q["id"],
        "knowledgePointIds": [kp_id],
        "type": q.get("type", "single_choice"),
        "difficulty": q.get("difficulty", "easy"),
        "stem": q["stem"],
        "options": options,
        "correctOptionIds": q["correct"],
        "explanation": q["explanation"],
        "sourceRefs": source_refs,
        "reviewStatus": "reviewed",
        "reviewedBy": "AG-BEG-03",
        "version": 1,
        # AG-BEG-03-R1: options shuffle at practice time; source positions are
        # balanced per chapter (audit_questions.py) so the shipped order itself
        # carries no answer signal either.
        "shuffleOptions": True,
        "estimatedSeconds": 60 if q.get("no") == 1 else 90,
        "assessmentKey": q["id"],
    }
    if q.get("scenarioContext"):
        out["scenarioContext"] = q["scenarioContext"]
    return out


# ----------------------------------------------------------------------------
# Pilot verbatim reuse.
# ----------------------------------------------------------------------------

def pilot_pack_kps():
    """The pilot pack's knowledge-point objects (built by the accepted script)."""
    import importlib.util
    spec = importlib.util.spec_from_file_location("beginner_pilot_build", src.PILOT_MODULE_PATH)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return {kp["origId"]: module.build_kp(kp) for kp in module.KPS}, \
           {q["id"]: module.build_question(q) for q in module.QUESTIONS}, \
           {kp["origId"]: kp for kp in module.KPS}


# ----------------------------------------------------------------------------
# Gates on the authored format.
# ----------------------------------------------------------------------------

def check_authored_kp(kp, orig_kp, where, errors):
    for key in ("title", "summary", "goal", "intro", "misconceptions", "advanced", "selfCheck", "questions"):
        if key not in kp:
            errors.append("%s: missing key %r" % (where, key))
            return
    if len(kp["goal"]) < 2:
        errors.append("%s: goal needs >= 2 items" % where)
    if len(kp["intro"]) < 6:
        errors.append("%s: intro needs >= 6 blocks" % where)
    if not any(item.get("t") == "term" for item in kp["intro"]):
        errors.append("%s: intro must explain at least one term (term callout)" % where)
    if len(kp["misconceptions"]) < 3:
        errors.append("%s: misconceptions needs >= 3 entries" % where)
    if len(kp["advanced"]) < 2:
        errors.append("%s: advanced needs >= 2 blocks" % where)
    if len(kp["selfCheck"]) < 2:
        errors.append("%s: selfCheck needs >= 2 items" % where)
    if len(kp["questions"]) < 2:
        errors.append("%s: needs >= 2 questions" % where)
    if kp.get("difficulty") and kp["difficulty"] not in DIFFICULTIES:
        errors.append("%s: bad difficulty %r" % (where, kp["difficulty"]))

    term_names = [item["term"] for item in kp["intro"] if item.get("t") == "term"]
    if len(term_names) != len(set(term_names)):
        errors.append("%s: duplicate term callout in one KP" % where)

    for item in kp["intro"] + kp["advanced"]:
        texts = []
        if item.get("t") in ("p", "h", "note", "term"):
            texts.append(item.get("x", ""))
            if item.get("t") == "term":
                texts.append(item.get("term", "") + item.get("en", ""))
        if item.get("t") in ("ul", "ol", "steps"):
            texts.extend(item.get("items", []))
        for text in texts:
            for bad in META_LANG_REJECTS:
                if bad in text:
                    errors.append("%s: meta-language %r in content" % (where, bad))

    seen_no = set()
    for q in kp["questions"]:
        q_where = "%s.q%s" % (where, q.get("id", q.get("no", "?")))
        if q.get("no") in seen_no:
            errors.append("%s: duplicate question no %r" % (where, q.get("no")))
        seen_no.add(q.get("no"))
        if q.get("type", "single_choice") not in Q_TYPES:
            errors.append("%s: bad question type %r" % (q_where, q.get("type")))
        if q.get("difficulty") not in Q_DIFFICULTIES:
            errors.append("%s: bad question difficulty %r" % (q_where, q.get("difficulty")))
        if q.get("no") == 1 and q.get("difficulty") != "easy":
            errors.append("%s: question 1 (入门理解) must be easy" % q_where)
        if q.get("no") == 2 and q.get("difficulty") == "easy":
            errors.append("%s: question 2 (应用迁移) must be medium or harder" % q_where)
        option_ids = [o["id"] for o in q["options"]]
        if len(option_ids) != len(set(option_ids)):
            errors.append("%s: duplicate option ids" % q_where)
        if len(option_ids) < 2:
            errors.append("%s: needs >= 2 options" % q_where)
        if not set(q["correct"]) <= set(option_ids):
            errors.append("%s: correct ids not in options" % q_where)
        q_type = q.get("type", "single_choice")
        if q_type in ("single_choice", "true_false") and len(q["correct"]) != 1:
            errors.append("%s: %s needs exactly 1 correct option" % (q_where, q_type))
        if q_type == "multiple_choice" and len(q["correct"]) < 2:
            errors.append("%s: multiple_choice needs >= 2 correct options" % q_where)
        for opt in q["options"]:
            if opt["id"] in q["correct"]:
                if opt.get("misconception"):
                    errors.append("%s: correct option carries a misconception note" % q_where)
            elif not opt.get("misconception"):
                errors.append("%s: wrong option %r lacks misconception note" % (q_where, opt["id"]))
        if len(q.get("explanation", "")) < 40:
            errors.append("%s: explanation too short" % q_where)


# ----------------------------------------------------------------------------
# Assembly.
# ----------------------------------------------------------------------------

def build(batch=None, run_gates=True):
    errors = []
    warnings = []
    originals = src.load_originals()
    pilot_kps, pilot_questions, pilot_raw = pilot_pack_kps()
    authored_by_orig = {}
    for idx in range(1, 17):
        authored = src.load_authored(idx)
        if authored is None:
            continue
        for kp in authored.get("kps", []):
            if kp["origId"] in authored_by_orig:
                errors.append("duplicate authored origId %s" % kp["origId"])
            authored_by_orig[kp["origId"]] = (idx, kp)

    chapters = []
    questions = []
    terms = []
    kp_index = {}          # new kp id -> kp pack object
    orig_to_new = {}       # orig kp id -> new kp id
    included = list(range(1, 17)) if batch is None else list(range(1, batch + 1))

    for idx in included:
        original = originals[idx]
        orig_ch = original["chapter"]
        authored = src.load_authored(idx)
        chapter_no = idx
        chapter_id = "ha.beg.ch%02d" % chapter_no
        section_renames = (authored or {}).get("sections", {})
        sections_out = []
        kp_counter = 0
        for section in orig_ch["sections"]:
            section_out = {
                "id": "%s.s%02d" % (chapter_id, len(sections_out) + 1),
                "title": section_renames.get(section["id"], section["title"]),
                "order": len(sections_out) + 1,
                "knowledgePoints": [],
            }
            for orig_kp in section["knowledgePoints"]:
                orig_id = orig_kp["id"]
                kp_counter += 1
                if orig_id in pilot_raw:
                    kp_pack = copy.deepcopy(pilot_kps[orig_id])
                    kp_id = kp_pack["id"]
                    for qid in pilot_raw[orig_id].get("question_ids", [
                            "ha.beg.q.p%d.1" % pilot_raw[orig_id]["no"],
                            "ha.beg.q.p%d.2" % pilot_raw[orig_id]["no"]]):
                        if qid in pilot_questions:
                            questions.append(copy.deepcopy(pilot_questions[qid]))
                    for item in pilot_raw[orig_id]["intro"]:
                        if item.get("t") == "term":
                            terms.append({
                                "id": "term.%s.%s" % (kp_id, item["term"]),
                                "term": item["term"],
                                "en": item["en"],
                                "definition": item["x"],
                                "knowledgePointId": kp_id,
                                "knowledgePointTitle": pilot_raw[orig_id]["newTitle"],
                            })
                elif orig_id in authored_by_orig:
                    authored_idx, kp = authored_by_orig[orig_id]
                    if authored_idx != idx:
                        errors.append("authored KP %s belongs to chapter %d file but maps to chapter %d KP"
                                      % (orig_id, authored_idx, idx))
                        continue
                    where = "ch%02d.%s" % (idx, orig_id)
                    if run_gates:
                        check_authored_kp(kp, orig_kp, where, errors)
                    kp_id = "ha.beg.ch%02d.k%02d" % (chapter_no, kp_counter)
                    question_ids = []
                    for q in kp["questions"]:
                        question_ids.append("ha.beg.q.ch%02d.k%02d.%d" % (chapter_no, kp_counter, q["no"]))
                    source_ref = {
                        "repository": "jason131415/agentgym",
                        "path": "content-src/hello-agents/chapters/ch%02d.json" % idx,
                        "sourceSha": src.original_chapter_sha(idx),
                        "headingPath": ["Hello-Agents 原课程", orig_ch["title"], orig_kp["title"]],
                        "attribution": "教学内容改写自 Hello-Agents / Datawhale contributors（AG-BEG-03 初学者改写）",
                        "license": "CC BY-NC-SA 4.0",
                    }
                    kp_pack = build_kp_cards(
                        kp, kp_id, kp["title"], kp["summary"],
                        kp.get("minutes", orig_kp.get("estimatedMinutes", 6)),
                        kp.get("difficulty", orig_kp.get("difficulty", "foundation")),
                        kp.get("tags", ["beginner-full", "AG-BEG-03"]),
                        question_ids, [source_ref], errors, where)
                    for q in kp["questions"]:
                        q_source_ref = dict(source_ref)
                        q_source_ref["headingPath"] = ["Hello-Agents 原课程", orig_ch["title"],
                                                       orig_kp["title"], "配套练习（新场景改写）"]
                        q["id"] = "ha.beg.q.ch%02d.k%02d.%d" % (chapter_no, kp_counter, q["no"])
                        questions.append(build_authored_question(q, kp_id, [q_source_ref]))
                    for item in kp["intro"]:
                        if item.get("t") == "term":
                            terms.append({
                                "id": "term.%s.%s" % (kp_id, item["term"]),
                                "term": item["term"],
                                "en": item["en"],
                                "definition": item["x"],
                                "knowledgePointId": kp_id,
                                "knowledgePointTitle": kp["title"],
                            })
                    for prereq in kp.get("prerequisites", []):
                        pass  # prerequisites resolved after all kp ids are known
                    kp_pack["_prerequisites"] = kp.get("prerequisites", [])
                    kp_pack["_authored"] = True
                else:
                    errors.append("ch%02d: no beginner content for original KP %s (%s)"
                                  % (idx, orig_id, orig_kp["title"]))
                    continue
                kp_pack["_origId"] = orig_id
                orig_to_new[orig_id] = kp_id
                kp_index[kp_id] = kp_pack
                section_out["knowledgePoints"].append(kp_pack)
            sections_out.append(section_out)

        chapters.append({
            "id": chapter_id,
            "title": (authored or {}).get("title", orig_ch["title"]),
            "order": chapter_no,
            "summary": (authored or {}).get("summary", orig_ch.get("summary")),
            "sections": sections_out,
        })

    # Orphan authored KPs (authored but not part of any included chapter's originals)
    covered_orig = set(orig_to_new)
    for orig_id, (authored_idx, _kp) in authored_by_orig.items():
        if authored_idx not in included:
            continue
        if orig_id not in covered_orig:
            errors.append("authored KP %s does not match any original KP of chapter %d" % (orig_id, authored_idx))

    # Prerequisite resolution (authored KPs may reference new or pilot kp ids).
    for kp_id, kp_pack in kp_index.items():
        prereqs = kp_pack.pop("_prerequisites", [])
        resolved = []
        for prereq in prereqs:
            if prereq not in kp_index:
                errors.append("%s: prerequisite %r not found in pack" % (kp_id, prereq))
            else:
                resolved.append(prereq)
        if resolved:
            kp_pack["prerequisiteIds"] = resolved
        kp_pack.pop("_authored", None)
        kp_pack.pop("_origId", None)

    if run_gates and errors:
        raise GateError(errors)

    pack = {
        "schemaVersion": "1.2",
        "packageId": PACKAGE_ID,
        "contentVersion": CONTENT_VERSION,
        "generatedAt": "2026-10-24T00:00:00Z",
        "course": {
            "id": COURSE_ID,
            "title": "AgentGym 智能体入门（全课程）",
            "language": "zh-CN",
            "sourceRepository": "https://github.com/jason131415/hello-agents",
            "sourceBranch": "main",
            "license": "CC BY-NC-SA 4.0",
            "attribution": "教学内容改写自 Hello-Agents / Datawhale contributors（AG-BEG-03 全课程初学者改造）",
        },
        "chapters": chapters,
        "questions": questions,
        "assets": [],
    }
    pack["integrity"] = {"algorithm": "sha256", "payloadSha256": canonical_sha256(
        {k: v for k, v in pack.items() if k != "integrity"})}

    terms_asset = {"version": 1, "terms": terms}

    # Learning path (only validated once all 16 chapters are present).
    learning_path = src.load_learning_path()
    path_report = None
    if learning_path is not None:
        path_errors, path_report = validate_learning_path(learning_path, kp_index, batch)
        errors += path_errors
        if run_gates and errors:
            raise GateError(errors)

    coverage = build_coverage(originals, included, orig_to_new, kp_index)
    report = {
        "contentVersion": CONTENT_VERSION,
        "batch": batch,
        "chapters": len(chapters),
        "knowledgePoints": len(kp_index),
        "questions": len(questions),
        "terms": len(terms),
        "payloadSha256": pack["integrity"]["payloadSha256"],
        "coverage": coverage,
        "learningPath": path_report,
        "warnings": warnings,
    }
    if run_gates:
        report = final_gates(report, pack, kp_index, questions, errors)
    return pack, terms_asset, learning_path, report, errors


def validate_learning_path(path, kp_index, batch):
    errors = []
    seen = []
    optional = []
    units = path.get("recommended", {}).get("units", [])
    if not units:
        errors.append("learning-path.json: recommended.units is empty")
    for unit in units:
        for kp_id in unit.get("kpIds", []) + unit.get("optionalKpIds", []):
            if kp_id in seen:
                errors.append("learning-path.json: %s appears twice" % kp_id)
            seen.append(kp_id)
        optional += unit.get("optionalKpIds", [])
    for kp_id in seen:
        if kp_id not in kp_index:
            errors.append("learning-path.json: unknown kp %s" % kp_id)
    if batch is None:
        missing = set(kp_index) - set(seen)
        if missing:
            errors.append("learning-path.json: %d kps missing from the recommended path: %s"
                          % (len(missing), sorted(missing)[:5]))
    report = {"units": len(units), "stops": len(seen), "optionalStops": len(optional)}
    return errors, report


def build_coverage(originals, included, orig_to_new, kp_index):
    per_chapter = []
    total_orig = 0
    total_covered = 0
    for idx in range(1, 17):
        if idx not in included:
            per_chapter.append({"chapter": idx, "status": "not-in-batch"})
            continue
        orig_ids = [kp["id"] for s in originals[idx]["chapter"]["sections"] for kp in s["knowledgePoints"]]
        covered = [orig_id in orig_to_new for orig_id in orig_ids]
        total_orig += len(orig_ids)
        total_covered += sum(covered)
        per_chapter.append({
            "chapter": idx,
            "originalKps": len(orig_ids),
            "covered": sum(covered),
            "missing": [oid for oid, c in zip(orig_ids, covered) if not c],
        })
    return {"totalOriginal": total_orig, "totalCovered": total_covered,
            "totalBeginnerKps": len(kp_index), "perChapter": per_chapter}


def final_gates(report, pack, kp_index, questions, errors):
    kp_count = report["knowledgePoints"]
    if report["chapters"] == 16:
        if kp_count != 176:
            errors.append("full build must have exactly 176 knowledge points, got %d" % kp_count)
        if report["questions"] < 352:
            errors.append("full build must have >= 352 questions, got %d" % report["questions"])
    if report["questions"] < 2 * kp_count:
        errors.append("questions (%d) below 2x knowledge points (%d)" % (report["questions"], kp_count))
    stems = [q["stem"] for q in questions]
    if len(stems) != len(set(stems)):
        dupes = {s for s in stems if stems.count(s) > 1}
        errors.append("duplicate question stems: %s" % sorted(dupes)[:3])
    if errors:
        raise GateError(errors)
    return report


def write_outputs(pack, terms_asset, learning_path, report):
    os.makedirs(STAGING_DIR, exist_ok=True)
    pack_path = os.path.join(STAGING_DIR, "beginner-full-v1.0.json")
    with open(pack_path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(pack, f, ensure_ascii=False, indent=2)
        f.write("\n")
    with open(os.path.join(STAGING_DIR, "beginner-terms.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(terms_asset, f, ensure_ascii=False, indent=2)
        f.write("\n")
    if learning_path is not None:
        with open(os.path.join(STAGING_DIR, "learning-path.json"), "w", encoding="utf-8", newline="\n") as f:
            json.dump(learning_path, f, ensure_ascii=False, indent=2)
            f.write("\n")
    with open(os.path.join(STAGING_DIR, "build-report.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
        f.write("\n")
    return pack_path


def install(pack_path):
    import shutil
    targets = [
        ("beginner-full-v1.0.json", os.path.join(ASSETS_DIR, "hello-agents", "beginner-full-v1.0.json")),
        ("beginner-terms.json", os.path.join(ASSETS_DIR, "beginner", "beginner-terms.json")),
        ("learning-path.json", os.path.join(ASSETS_DIR, "beginner", "learning-path.json")),
    ]
    for name, dest in targets:
        source = os.path.join(STAGING_DIR, name)
        if not os.path.exists(source):
            continue
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        shutil.copyfile(source, dest)
        print("installed:", os.path.relpath(dest, src.ROOT))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--batch", type=int, default=None, help="only include chapters 1..N (staging)")
    parser.add_argument("--install", action="store_true", help="copy staged outputs into app assets")
    args = parser.parse_args()

    if args.install and args.batch is not None and args.batch != 16:
        print("refusing --install for a partial batch (use --install only with the full 16-chapter build)")
        sys.exit(2)

    try:
        pack, terms_asset, learning_path, report, errors = build(batch=args.batch)
    except GateError as exc:
        print("GATE FAILURES (%d):" % len(exc.errors))
        for err in exc.errors[:80]:
            print("  -", err)
        if len(exc.errors) > 80:
            print("  ... and %d more" % (len(exc.errors) - 80))
        sys.exit(1)

    pack_path = write_outputs(pack, terms_asset, learning_path, report)
    print("pack:", os.path.relpath(pack_path, src.ROOT))
    print("chapters=%d kps=%d questions=%d terms=%d sha=%s"
          % (report["chapters"], report["knowledgePoints"], report["questions"], report["terms"],
             report["payloadSha256"][:16]))
    covered = report["coverage"]
    print("coverage: %d/%d original KPs covered"
          % (covered["totalCovered"], covered["totalOriginal"]))
    if args.install:
        install(pack_path)
        print("installed to app assets")


if __name__ == "__main__":
    main()
