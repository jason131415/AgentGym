"""Human-readable metrics for a generated content package."""

from collections import Counter

from provenance import all_refs
from producer_validator import SUPPORTED_BLOCKS


def make_report(package, lock, errors, warnings):
    chapters = package["chapters"]
    sections = [s for c in chapters for s in c["sections"]]
    kps = [kp for s in sections for kp in s["knowledgePoints"]]
    cards = [card for kp in kps for card in kp["cards"]]
    blocks = [block for card in cards for block in card["blocks"]]
    questions = package["questions"]
    refs = list(all_refs(package))
    type_counts = Counter(q["type"] for q in questions)
    difficulty = Counter(q["difficulty"] for q in questions)
    status = Counter(q["reviewStatus"] for q in questions)
    block_types = Counter(b["type"] for b in blocks)
    by_id = {q["id"]: q for q in questions}
    lines = ["# Content production report", "",
             f"- Package: `{package['packageId']}`",
             f"- Content version: `{package['contentVersion']}`",
             f"- Source lock: `{lock['repository']}` / commit `{lock.get('commitSha')}` / blobs `{', '.join(e.get('blobSha', '') for e in lock.get('files', []))}`",
             f"- Canonical SHA-256: `{package['integrity']['payloadSha256']}`",
             f"- Totals: {len(chapters)} chapters, {len(sections)} sections, {len(kps)} KPs, {len(cards)} cards, {len(blocks)} blocks, {len(questions)} questions",
             f"- SourceRefs: {len(refs)}; SourceRef errors (static lock lint): {sum('SourceRef' in e or 'source lock' in e for e in errors)}",
             f"- Review status: reviewed {status['reviewed']}, draft {status['draft']}, rejected {status['rejected']}, deprecated {status['deprecated']}",
             f"- Question types: {dict(sorted(type_counts.items()))}",
             f"- Question difficulties: {dict(sorted(difficulty.items()))}",
             f"- Block types: {dict(sorted(block_types.items()))}; unsupported {sum(v for k,v in block_types.items() if k not in SUPPORTED_BLOCKS)}",
             "", "## Chapter coverage", ""]
    for chapter in chapters:
        chapter_kps = [kp for s in chapter["sections"] for kp in s["knowledgePoints"]]
        checkpoint_ids = [qid for kp in chapter_kps for card in kp["cards"]
                          for qid in card.get("checkpointQuestionIds", [])]
        tests = [by_id[qid] for qid in chapter.get("chapterTestQuestionIds", []) if qid in by_id]
        covered = {kid for q in tests for kid in q["knowledgePointIds"]}
        lines += [f"### {chapter['id']}", "",
                  f"- KPs: {len(chapter_kps)}; estimated learning minutes: {sum(kp['estimatedMinutes'] for kp in chapter_kps)}",
                  f"- Checkpoint refs: {len(checkpoint_ids)}; KP coverage: {sum(any(kp['id'] in by_id[qid]['knowledgePointIds'] for qid in checkpoint_ids if qid in by_id) for kp in chapter_kps)}/{len(chapter_kps)}",
                  f"- Chapter Test questions: {len(tests)}; multi-KP: {sum(len(set(q['knowledgePointIds'])) >= 2 for q in tests)}/{len(tests)}; KP coverage: {len(covered & {kp['id'] for kp in chapter_kps})}/{len(chapter_kps)}",
                  "", "| KP | Checkpoint questions |", "| --- | ---: |"]
        for kp in chapter_kps:
            count = sum(kp["id"] in by_id[qid]["knowledgePointIds"] for qid in checkpoint_ids if qid in by_id)
            lines.append(f"| `{kp['id']}` | {count} |")
        lines.append("")
    lines += ["## Lint", "", f"- Errors: {len(errors)}", f"- Warnings: {len(warnings)}"]
    lines += [f"  - {e}" for e in errors]
    lines += [f"  - {w}" for w in warnings]
    return "\n".join(lines) + "\n"
