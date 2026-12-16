"""Offline P6-02B1 guard. Only frozen-prefix equality can automatically pass."""

import argparse
import csv
from difflib import SequenceMatcher
import hashlib
import json
from pathlib import Path
import sys
import unicodedata

RULE_VERSION = 'p6-02b1.v1'
FORMAT = 'AgentGym.ChapterBlockBaseline.v1'
CHAPTER_ID = 'ha.ch01'
ROOT = Path(__file__).resolve().parents[2]
ASSET = ROOT / 'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json'
SUPPORTED = {'paragraph', 'bullet_list', 'numbered_list', 'callout', 'code', 'table'}
CSV_FIELDS = ['chapterId', 'sectionId', 'knowledgePointId', 'cardId', 'blockIndex',
              'orderIndex', 'blockId', 'type', 'snapshot', 'snapshotSha256', 'payloadSha256']


def canonical(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(',', ':'), allow_nan=False)


def sha_text(value):
    return hashlib.sha256(value.encode('utf-8')).hexdigest()


def sha_value(value):
    return sha_text(canonical(value))


def reject_duplicate_keys(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f'duplicate JSON key: {key}')
        result[key] = value
    return result


def read_json(path):
    return json.loads(Path(path).read_text(encoding='utf-8'), object_pairs_hook=reject_duplicate_keys,
                      parse_constant=lambda value: (_ for _ in ()).throw(ValueError(value)))


def write_json(path, value):
    # Evidence is immutable by default; callers must choose a fresh output path.
    with Path(path).open('x', encoding='utf-8', newline='\n') as stream:
        stream.write(json.dumps(value, indent=2, ensure_ascii=False, allow_nan=False) + '\n')


def trim_end(value):
    """Kotlin/JVM Char.isWhitespace = isWhitespace OR isSpaceChar."""
    if value is None:
        return ''
    end = len(value)
    while end and (value[end - 1] in '\t\n\v\f\r\x1c\x1d\x1e\x1f' or
                   unicodedata.category(value[end - 1]) in {'Zs', 'Zl', 'Zp'}):
        end -= 1
    return value[:end]


def snapshot(block):
    """Equivalent valid-DTO formatter; invalid JSON fields fail input validation."""
    kind = block['type']
    if kind in {'paragraph', 'callout'}:
        return trim_end(block.get('text'))
    if kind in {'bullet_list', 'numbered_list'}:
        items = block.get('items') or []
        if not items:
            return trim_end(block.get('text'))
        return '\n'.join(('• ' if kind == 'bullet_list' else f'{i + 1}. ') + item
                         for i, item in enumerate(items))
    if kind == 'code':
        return trim_end(block.get('code'))
    if kind == 'table':
        headers, rows = block.get('headers') or [], block.get('rows') or []
        return '\n'.join(' | '.join(row) for row in ([headers] if headers else []) + rows)
    return trim_end(block.get('text') if block.get('text') is not None else block.get('caption'))


def block_id(card_id, index):
    return f'{card_id}.block.{index:03d}'


def validate_block(block):
    if not isinstance(block, dict) or not isinstance(block.get('type'), str) or not block['type']:
        raise ValueError('block requires a nonempty type string')
    allowed = {'type', 'text', 'items', 'language', 'code', 'assetId', 'caption', 'headers', 'rows', 'style'}
    if set(block) - allowed:
        raise ValueError(f'unknown ContentBlockDto fields: {sorted(set(block) - allowed)}')
    for key in {'text', 'language', 'code', 'assetId', 'caption', 'style'}:
        if block.get(key) is not None and not isinstance(block[key], str):
            raise ValueError(f'{key} must be a string or null')
    for key in {'items', 'headers'}:
        value = block.get(key)
        if value is not None and (not isinstance(value, list) or any(not isinstance(x, str) for x in value)):
            raise ValueError(f'{key} must be a string list or null')
    rows = block.get('rows')
    if rows is not None and (not isinstance(rows, list) or any(
            not isinstance(row, list) or any(not isinstance(x, str) for x in row) for row in rows)):
        raise ValueError('rows must be a string matrix or null')


def required_list(node, key):
    if not isinstance(node, dict):
        raise ValueError('content node must be an object')
    value = node.get(key)
    if not isinstance(value, list):
        raise ValueError(f'{key} must be an array')
    return value


def required_id(node):
    if not isinstance(node, dict) or not isinstance(node.get('id'), str) or not node['id']:
        raise ValueError('content identity must be a nonempty string')
    return node['id']


def inventory(package):
    """All supplied chapters are scanned to catch cross-chapter identity collisions."""
    identities = {'chapters': [], 'sections': [], 'knowledgePoints': [], 'cards': []}
    records = []
    seen = set()

    def add(kind, node, **fields):
        identity = required_id(node)
        if identity in seen:
            raise ValueError(f'duplicate global identity: {identity}')
        seen.add(identity)
        entry = {'id': identity, **fields}
        identities[kind].append(entry)
        return identity

    for ci, chapter in enumerate(required_list(package, 'chapters')):
        cid = add('chapters', chapter, orderIndex=ci, order=chapter.get('order'))
        for si, section in enumerate(required_list(chapter, 'sections')):
            sid = add('sections', section, chapterId=cid, orderIndex=si, order=section.get('order'))
            for ki, kp in enumerate(required_list(section, 'knowledgePoints')):
                kid = add('knowledgePoints', kp, chapterId=cid, sectionId=sid, orderIndex=ki)
                for cardi, card in enumerate(required_list(kp, 'cards')):
                    cardid = add('cards', card, chapterId=cid, sectionId=sid,
                                 knowledgePointId=kid, orderIndex=cardi)
                    for bi, block in enumerate(required_list(card, 'blocks')):
                        validate_block(block)
                        bid = block_id(cardid, bi)
                        if bid in seen:
                            raise ValueError(f'duplicate global identity: {bid}')
                        seen.add(bid)
                        text = snapshot(block)
                        records.append({'chapterId': cid, 'sectionId': sid, 'knowledgePointId': kid,
                                        'cardId': cardid, 'blockIndex': bi, 'orderIndex': bi,
                                        'blockId': bid, 'type': block['type'], 'snapshot': text,
                                        'snapshotSha256': sha_text(text), 'payload': block,
                                        'payloadSha256': sha_value(block)})
    return identities, records


def chapter_inventory(chapter):
    return inventory({'chapters': [chapter]})


def make_baseline(package, source):
    inventory(package)
    chapters = [chapter for chapter in package['chapters'] if chapter['id'] == CHAPTER_ID]
    if len(chapters) != 1:
        raise ValueError('exactly one Chapter 1 required')
    chapter = chapters[0]
    identities, records = chapter_inventory(chapter)
    result = {'format': FORMAT, 'ruleVersion': RULE_VERSION, 'chapterId': CHAPTER_ID,
              'source': source, 'canonicalization': 'UTF-8; sorted keys; compact JSON; text unchanged',
              'snapshotFormatter': 'ContentBlockSnapshotFormatter valid DTO equivalent, Kotlin trimEnd',
              'counts': {**{k: len(v) for k, v in identities.items()}, 'blocks': len(records)},
              'identities': identities, 'chapterPayload': chapter,
              'chapterPayloadSha256': sha_value(chapter), 'records': records}
    result['baselineContentSha256'] = sha_value(result)
    return result


def validate_baseline(baseline):
    if not isinstance(baseline, dict):
        raise ValueError('baseline must be an object')
    if baseline.get('format') != FORMAT or baseline.get('ruleVersion') != RULE_VERSION:
        raise ValueError('unsupported baseline format or rule version')
    rebuilt = make_baseline({'chapters': [baseline['chapterPayload']]}, baseline['source'])
    if canonical(baseline) != canonical(rebuilt):
        raise ValueError('baseline digest, coverage, identity, order, snapshot or payload mismatch')
    return True


def change_metrics(old, new):
    raw = SequenceMatcher(None, old, new, autojunk=False).ratio()
    norm = lambda text: ''.join(text.split())
    normalized = SequenceMatcher(None, norm(old), norm(new), autojunk=False).ratio()
    length_delta = abs(len(old) - len(new)) / max(1, len(old), len(new))
    large = raw < 0.80 or normalized < 0.80 or length_delta >= 0.30
    return {'rawSimilarity': round(raw, 6), 'normalizedSimilarity': round(normalized, 6),
            'lengthDeltaRatio': round(length_delta, 6), 'largeChange': large}


def check(baseline, candidate):
    validate_baseline(baseline)
    identities, candidate_records = inventory(candidate)
    if not isinstance(candidate.get('course'), dict):
        raise ValueError('candidate course must be an object')
    findings, anchors, appended = [], [], []

    def finding(status, code, owner, reason, **evidence):
        findings.append({'status': status, 'code': code, 'ownerId': owner, 'reason': reason,
                         'ruleVersion': RULE_VERSION, 'decision': 'unresolved', **evidence})

    for key in ['packageId', 'courseId']:
        actual = candidate.get('packageId') if key == 'packageId' else candidate.get('course', {}).get('id')
        expected = baseline['source'].get(key)
        if expected is not None and actual != expected:
            finding('FAIL', 'ROOT_ID_CHANGED', key, 'Frozen package/course identity differs',
                    old=expected, new=actual)
    for kind, old_entries in baseline['identities'].items():
        by_id = {entry['id']: entry for entry in identities[kind]}
        for old in old_entries:
            current = by_id.get(old['id'])
            if current is None:
                finding('FAIL', 'EXISTING_ID_REMOVED', old['id'], f'Frozen {kind} ID missing')
            else:
                # Chapter global index is outside this Chapter-only guard; explicit order is frozen.
                keys = set(old) - ({'orderIndex'} if kind == 'chapters' else set())
                if any(old[key] != current.get(key) for key in keys):
                    finding('FAIL', 'IDENTITY_RELATION_OR_ORDER_CHANGED', old['id'],
                            'Frozen parent relationship or order changed', old=old, new=current)
        frozen_ids = {entry['id'] for entry in old_entries}
        for entry in identities[kind]:
            if entry.get('chapterId') == CHAPTER_ID and entry['id'] not in frozen_ids:
                finding('REVIEW', 'NEW_CHAPTER_IDENTITY', entry['id'],
                        'Pilot freezes sections/KPs/cards; new identity requires scope review')

    current_by_card = {}
    for row in candidate_records:
        current_by_card.setdefault(row['cardId'], []).append(row)
    old_by_card = {}
    for row in baseline['records']:
        old_by_card.setdefault(row['cardId'], []).append(row)
    unchanged_count = 0
    for cardid, old_rows in old_by_card.items():
        rows = current_by_card.get(cardid, [])
        n = len(old_rows)
        if len(rows) < n:
            finding('FAIL', 'EXISTING_BLOCK_REMOVED', cardid, 'Candidate is shorter than frozen prefix',
                    oldCount=n, newCount=len(rows))
        prefix_exact = len(rows) >= n and all(old['payloadSha256'] == new['payloadSha256']
                                            for old, new in zip(old_rows, rows))
        if len(rows) > n and not prefix_exact:
            finding('FAIL', 'PREFIX_CHANGED_WITH_GROWTH', cardid,
                    'Cannot certify tail append while frozen prefix differs; insertion cannot be ruled out',
                    oldCount=n, newCount=len(rows))
        for old in old_rows:
            index = old['blockIndex']
            if index >= len(rows):
                anchors.append({'blockId': old['blockId'], 'status': 'FAIL', 'current': None})
                continue
            new = rows[index]
            anchor = {'blockId': old['blockId'], 'candidateBlockId': new['blockId'],
                      'blockIndex': index, 'oldPayloadSha256': old['payloadSha256'],
                      'newPayloadSha256': new['payloadSha256'],
                      'oldSnapshotSha256': old['snapshotSha256'], 'newSnapshotSha256': new['snapshotSha256']}
            if old['payloadSha256'] == new['payloadSha256']:
                anchor['status'] = 'PASS'
                unchanged_count += 1
            else:
                moved = [row['blockIndex'] for row in rows if row['payloadSha256'] == old['payloadSha256']]
                # Exact payload witnesses signal a displaced old block. Duplicated payloads are
                # deliberately conservative; text equality cannot establish true block identity.
                if moved:
                    finding('FAIL', 'STRUCTURAL_ANCHOR_DRIFT', old['blockId'],
                            'Frozen payload occurs at a different index', oldIndex=index, candidateIndices=moved)
                type_changed = old['type'] != new['type']
                if type_changed:
                    finding('FAIL', 'EXISTING_TYPE_CHANGED', old['blockId'],
                            'Accepted P6-02B default route freezes old block types', oldType=old['type'], newType=new['type'])
                metrics = change_metrics(old['snapshot'], new['snapshot'])
                code = ('SEMANTIC_REVIEW' if metrics['largeChange'] else
                        'TEXT_REVIEW' if old['snapshotSha256'] != new['snapshotSha256'] else 'PAYLOAD_REVIEW')
                finding('REVIEW', code, old['blockId'],
                        'Old payload changed; similarity does not prove semantic continuity',
                        blockIndex=index, oldPayload=old['payload'], newPayload=new['payload'],
                        oldSnapshot=old['snapshot'], newSnapshot=new['snapshot'],
                        oldSnapshotSha256=old['snapshotSha256'], newSnapshotSha256=new['snapshotSha256'],
                        metrics=metrics, requiresIndependentReview=True)
                anchor['status'] = 'FAIL' if moved or type_changed or len(rows) != n else 'REVIEW'
            anchors.append(anchor)
        if prefix_exact:
            for row in rows[n:]:
                appended.append({'blockId': row['blockId'], 'cardId': cardid,
                                 'blockIndex': row['blockIndex'], 'payloadSha256': row['payloadSha256']})
                if row['type'] not in SUPPORTED:
                    finding('REVIEW', 'UNSUPPORTED_APPENDED_TYPE', row['blockId'],
                            'Reader uses UNKNOWN fallback for this type')
    status = 'FAIL' if any(f['status'] == 'FAIL' for f in findings) else 'REVIEW' if findings else 'PASS'
    return {'ruleVersion': RULE_VERSION, 'status': status,
            'gateStatus': 'OPEN' if status == 'PASS' else 'BLOCKED',
            'scope': 'Chapter 1 identities and frozen blocks; not schema/integrity/device/Pilot acceptance',
            'baselineContentSha256': baseline['baselineContentSha256'],
            'candidateChapterPayloadSha256': next((sha_value(c) for c in candidate['chapters'] if c['id'] == CHAPTER_ID), None),
            'counts': {'frozenBlocks': len(baseline['records']), 'unchangedBlocks': unchanged_count,
                       'certifiedAppendedBlocks': len(appended), 'failFindings': sum(f['status'] == 'FAIL' for f in findings),
                       'reviewFindings': sum(f['status'] == 'REVIEW' for f in findings)},
            'findings': findings, 'reviewQueue': [f for f in findings if f['status'] == 'REVIEW'],
            'anchors': anchors, 'appended': appended}


def export_csv(path, baseline):
    with Path(path).open('x', encoding='utf-8-sig', newline='') as stream:
        writer = csv.DictWriter(stream, fieldnames=CSV_FIELDS, extrasaction='ignore')
        writer.writeheader()
        writer.writerows(baseline['records'])


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    freeze = commands.add_parser('baseline', help='Freeze trusted full-course Chapter 1')
    freeze.add_argument('--asset', type=Path, default=ASSET)
    freeze.add_argument('--source-head', required=True)
    freeze.add_argument('--out', type=Path, required=True)
    freeze.add_argument('--csv', type=Path, required=True)
    verify = commands.add_parser('check', help='PASS=0, FAIL=1, REVIEW/BLOCKED=2, invalid input=3')
    verify.add_argument('--baseline', type=Path, required=True)
    verify.add_argument('--candidate', type=Path, required=True)
    verify.add_argument('--expected-baseline-sha256', help='Trusted frozen file SHA256, required by Pilot procedure')
    verify.add_argument('--out', type=Path, required=True)
    args = parser.parse_args(argv)
    try:
        if args.command == 'baseline':
            package = read_json(args.asset)
            relative_asset = 'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json'
            source_path = relative_asset if args.asset.as_posix().endswith(relative_asset) else str(args.asset)
            source = {'assetPath': source_path, 'assetSha256': hashlib.sha256(args.asset.read_bytes()).hexdigest(),
                      'head': args.source_head, 'packageId': package['packageId'], 'courseId': package['course']['id'],
                      'schemaVersion': package['schemaVersion'], 'contentVersion': package['contentVersion']}
            baseline = make_baseline(package, source)
            validate_baseline(baseline)
            if args.out.exists() or args.csv.exists():
                raise ValueError('Refusing to overwrite baseline/CSV')
            write_json(args.out, baseline)
            export_csv(args.csv, baseline)
            print(canonical({'status': 'PASS', 'counts': baseline['counts'],
                             'baselineContentSha256': baseline['baselineContentSha256']}))
            return 0
        digest = hashlib.sha256(args.baseline.read_bytes()).hexdigest()
        if args.expected_baseline_sha256 and digest != args.expected_baseline_sha256:
            raise ValueError('Trusted baseline file SHA256 mismatch')
        result = check(read_json(args.baseline), read_json(args.candidate))
        result.update({'baselineFileSha256': digest,
                       'candidateFileSha256': hashlib.sha256(args.candidate.read_bytes()).hexdigest()})
        write_json(args.out, result)
        print(canonical({'status': result['status'], 'gateStatus': result['gateStatus'], 'counts': result['counts']}))
        return {'PASS': 0, 'FAIL': 1, 'REVIEW': 2}[result['status']]
    except (ValueError, KeyError, TypeError, OSError) as error:
        print(f'INVALID_INPUT_OR_OUTPUT: {error}', file=sys.stderr)
        return 3


if __name__ == '__main__':
    sys.exit(main())
