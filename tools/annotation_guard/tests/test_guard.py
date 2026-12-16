"""Frozen Chapter 1 fixtures plus independent formatter and fail-closed CLI checks."""

import copy
import csv
import hashlib
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

TOOL = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOL))
from guard import (CHAPTER_ID, block_id, check, read_json, snapshot,
                   validate_baseline, write_json)

BASELINE = TOOL / 'baselines/AgentGym_V1.2_Chapter1_Block_Baseline.json'
BASELINE_CSV = BASELINE.with_suffix('.csv')
BASELINE_SHA256 = '5c3c48886a3b4694b727260034a6749736f025eacb93f6633473daba03e675d4'
NEW_BLOCK = {'type': 'paragraph', 'text': 'Fixture only: appended example, never production content.'}


def frozen_package(baseline):
    """Minimal legal Guard input, independent of the mutable runtime asset.

    The trusted v1.1.1 chapterPayload is the sole source of legacy content.
    A synthetic second chapter preserves the cross-chapter duplicate-ID test.
    This fixture is for the Guard contract, not an installable content package.
    """
    return {
        'packageId': baseline['source']['packageId'],
        'course': {'id': baseline['source']['courseId']},
        'chapters': [copy.deepcopy(baseline['chapterPayload']), {
            'id': 'fixture.other.chapter',
            'order': 2,
            'sections': [{
                'id': 'fixture.other.section',
                'order': 1,
                'knowledgePoints': [{
                    'id': 'fixture.other.kp',
                    'cards': [{
                        'id': 'fixture.other.card',
                        'blocks': [copy.deepcopy(NEW_BLOCK)],
                    }],
                }],
            }],
        }],
    }


def card(package):
    chapter = next(c for c in package['chapters'] if c['id'] == CHAPTER_ID)
    return chapter['sections'][0]['knowledgePoints'][0]['cards'][0]


def kp(package):
    return package['chapters'][0]['sections'][0]['knowledgePoints'][0]


def key_fixture(number, package):
    candidate = copy.deepcopy(package)
    blocks = card(candidate)['blocks']
    if number in {2, 9}:
        blocks.append(copy.deepcopy(NEW_BLOCK))
        if number == 9:
            blocks.extend([{'type': 'code', 'code': 'fixture()\n', 'language': 'python'},
                           {'type': 'callout', 'text': 'Fixture checkpoint'}])
    elif number == 3:
        blocks.insert(0, copy.deepcopy(NEW_BLOCK))
    elif number == 4:
        blocks.insert(1, copy.deepcopy(NEW_BLOCK))
    elif number == 5:
        del blocks[1]
    elif number == 6:
        blocks[0], blocks[1] = blocks[1], blocks[0]
    elif number == 7:
        blocks[0]['text'] = '完全替换为烹饪课程。准备面粉、鸡蛋与牛奶，混合后烤制蛋糕。'
    elif number == 8:
        blocks[0]['text'] = blocks[0]['text'].replace('实体', '实休')
    return candidate


EXPECTED = {1: 'PASS', 2: 'PASS', 3: 'FAIL', 4: 'FAIL', 5: 'FAIL',
            6: 'FAIL', 7: 'REVIEW', 8: 'REVIEW', 9: 'PASS', 10: 'PASS'}


class GuardTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        # Pin the trusted LF Git bytes, allowing only checkout newline conversion.
        baseline_bytes = BASELINE.read_bytes().replace(b'\r\n', b'\n')
        if hashlib.sha256(baseline_bytes).hexdigest() != BASELINE_SHA256:
            raise ValueError('Frozen v1.1.1 test baseline SHA256 mismatch')
        cls.baseline = read_json(BASELINE)
        validate_baseline(cls.baseline)
        cls.package = frozen_package(cls.baseline)

    def verify_fixture(self, number):
        result = check(self.baseline, key_fixture(number, self.package))
        self.assertEqual(EXPECTED[number], result['status'], result['findings'])
        self.assertEqual('OPEN' if EXPECTED[number] == 'PASS' else 'BLOCKED', result['gateStatus'])
        return result

    def test_01_unchanged(self):
        result = self.verify_fixture(1)
        self.assertEqual(15, result['counts']['unchangedBlocks'])

    def test_02_tail_append(self):
        self.assertEqual(1, self.verify_fixture(2)['counts']['certifiedAppendedBlocks'])

    def test_03_insert_before_zero(self):
        self.verify_fixture(3)

    def test_04_insert_inside_prefix(self):
        self.verify_fixture(4)

    def test_05_remove_old_block(self):
        self.verify_fixture(5)

    def test_06_swap_old_blocks(self):
        self.verify_fixture(6)

    def test_07_semantic_replacement_blocked(self):
        result = self.verify_fixture(7)
        self.assertTrue(any(f['code'] == 'SEMANTIC_REVIEW' for f in result['reviewQueue']))
        self.assertEqual('BLOCKED', result['gateStatus'])

    def test_08_typo_review(self):
        result = self.verify_fixture(8)
        self.assertEqual(['TEXT_REVIEW'], [f['code'] for f in result['reviewQueue']])

    def test_09_append_keeps_all_old_ids_and_payloads(self):
        result = self.verify_fixture(9)
        self.assertEqual(3, result['counts']['certifiedAppendedBlocks'])
        self.assertTrue(all(row['blockId'] == row['candidateBlockId'] and
                            row['oldPayloadSha256'] == row['newPayloadSha256'] for row in result['anchors']))

    def test_10_baseline_unique_and_complete(self):
        self.assertTrue(validate_baseline(self.baseline))
        records = self.baseline['records']
        self.assertEqual(15, len(set(row['blockId'] for row in records)))
        self.assertEqual({'chapters': 1, 'sections': 3, 'knowledgePoints': 8, 'cards': 8, 'blocks': 15}, self.baseline['counts'])
        self.verify_fixture(10)

    def assert_change(self, edit, expected='FAIL', code=None):
        candidate = copy.deepcopy(self.package)
        edit(candidate)
        result = check(self.baseline, candidate)
        self.assertEqual(expected, result['status'], result['findings'])
        if code:
            self.assertIn(code, [f['code'] for f in result['findings']])
        return result

    def test_kp_removed_or_renamed(self):
        self.assert_change(lambda p: p['chapters'][0]['sections'][0]['knowledgePoints'].pop(0))
        self.assert_change(lambda p: kp(p).__setitem__('id', 'renamed.kp'))

    def test_card_removed_or_renamed(self):
        self.assert_change(lambda p: kp(p)['cards'].clear())
        self.assert_change(lambda p: card(p).__setitem__('id', 'renamed.card'))

    def test_card_moved_to_another_kp(self):
        def edit(p):
            moving = kp(p)['cards'].pop()
            p['chapters'][0]['sections'][0]['knowledgePoints'][1]['cards'].append(moving)
        self.assert_change(edit, code='IDENTITY_RELATION_OR_ORDER_CHANGED')

    def test_kp_order_changed(self):
        self.assert_change(lambda p: p['chapters'][0]['sections'][0]['knowledgePoints'].reverse())

    def test_section_identity_removed(self):
        self.assert_change(lambda p: p['chapters'][0]['sections'].pop(0))

    def test_chapter_removed(self):
        self.assert_change(lambda p: p['chapters'].pop(0))

    def test_type_change_is_fail_under_accepted_design(self):
        self.assert_change(lambda p: card(p)['blocks'][0].__setitem__('type', 'callout'), code='EXISTING_TYPE_CHANGED')

    def test_style_change_without_snapshot_change_still_review(self):
        self.assert_change(lambda p: card(p)['blocks'][2].__setitem__('style', 'warning'), 'REVIEW', 'PAYLOAD_REVIEW')

    def test_trailing_space_change_without_snapshot_change_still_review(self):
        self.assert_change(lambda p: card(p)['blocks'][0].__setitem__('text', card(p)['blocks'][0]['text'] + ' '),
                           'REVIEW', 'PAYLOAD_REVIEW')

    def test_small_negation_never_auto_passes(self):
        self.assert_change(lambda p: card(p)['blocks'][0].__setitem__('text', '不' + card(p)['blocks'][0]['text']), 'REVIEW')

    def test_edit_and_growth_fails_conservatively(self):
        def edit(p):
            card(p)['blocks'][0]['text'] += '补充'
            card(p)['blocks'].append(copy.deepcopy(NEW_BLOCK))
        self.assert_change(edit, code='PREFIX_CHANGED_WITH_GROWTH')

    def test_delete_and_append_cannot_silently_pass(self):
        def edit(p):
            del card(p)['blocks'][1]
            card(p)['blocks'].append(copy.deepcopy(NEW_BLOCK))
        self.assert_change(edit)

    def test_identical_duplicate_insertion_detected(self):
        self.assert_change(lambda p: card(p)['blocks'].insert(1, copy.deepcopy(card(p)['blocks'][0])))

    def test_duplicate_ids_rejected(self):
        candidate = copy.deepcopy(self.package)
        candidate['chapters'][1]['sections'][0]['knowledgePoints'][0]['cards'][0]['id'] = card(candidate)['id']
        with self.assertRaisesRegex(ValueError, 'duplicate global identity'):
            check(self.baseline, candidate)

    def test_new_card_review(self):
        self.assert_change(lambda p: kp(p)['cards'].append({'id': 'new.card', 'blocks': [copy.deepcopy(NEW_BLOCK)]}), 'REVIEW')

    def test_unknown_appended_type_review(self):
        self.assert_change(lambda p: card(p)['blocks'].append({'type': 'image', 'caption': 'fixture'}), 'REVIEW')

    def test_package_and_course_identity_changed(self):
        self.assert_change(lambda p: p.__setitem__('packageId', 'another.package'))
        self.assert_change(lambda p: p['course'].__setitem__('id', 'another.course'))

    def test_baseline_tampering_and_missing_row_rejected(self):
        for edit in [lambda b: b['records'].pop(), lambda b: b['records'][0].__setitem__('blockId', 'fake'),
                     lambda b: b['records'][0].__setitem__('snapshotSha256', '0' * 64),
                     lambda b: b['counts'].__setitem__('blocks', 1)]:
            baseline = copy.deepcopy(self.baseline)
            edit(baseline)
            with self.assertRaises(ValueError):
                check(baseline, self.package)

    def test_csv_json_agree(self):
        # Normalize checkout line endings, including LF snapshots inside CSV cells.
        # Windows core.autocrlf can otherwise turn the same Git fixture into CRLF.
        with BASELINE_CSV.open(encoding='utf-8-sig', newline=None) as stream:
            rows = list(csv.DictReader(stream))
        self.assertEqual(15, len(rows))
        for actual, expected in zip(rows, self.baseline['records']):
            for key, value in actual.items():
                self.assertEqual(str(expected[key]), value)

    def test_key_order_only_change_passes(self):
        self.assert_change(lambda p: card(p)['blocks'].__setitem__(0, dict(reversed(list(card(p)['blocks'][0].items())))), 'PASS')

    def test_cli_codes_and_report(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            for number, expected_code in [(1, 0), (3, 1), (7, 2)]:
                candidate = directory / f'{number}.json'
                report = directory / f'{number}.report.json'
                write_json(candidate, key_fixture(number, self.package))
                result = subprocess.run([sys.executable, str(TOOL / 'guard.py'), 'check', '--baseline', str(BASELINE),
                                         '--candidate', str(candidate), '--out', str(report)], capture_output=True)
                self.assertEqual(expected_code, result.returncode, result.stderr)
                self.assertEqual(EXPECTED[number], read_json(report)['status'])

    def test_cli_rejects_wrong_trusted_hash_and_duplicate_json_key(self):
        with tempfile.TemporaryDirectory() as temp:
            directory = Path(temp)
            bad = directory / 'bad.json'
            bad.write_text('{"chapters": [], "chapters": []}', encoding='utf-8')
            for more in [[], ['--expected-baseline-sha256', '0' * 64]]:
                result = subprocess.run([sys.executable, str(TOOL / 'guard.py'), 'check', '--baseline', str(BASELINE),
                                         '--candidate', str(bad), '--out', str(directory / 'out.json'), *more], capture_output=True)
                self.assertEqual(3, result.returncode)
            self.assertFalse((directory / 'out.json').exists())

    def test_guard_refuses_unknown_block_fields(self):
        candidate = copy.deepcopy(self.package)
        card(candidate)['blocks'][0]['id'] = 'unsupported.explicit.id'
        with self.assertRaises(ValueError):
            check(self.baseline, candidate)

    def test_each_of_15_frozen_blocks_is_protected(self):
        for old in self.baseline['records']:
            with self.subTest(blockId=old['blockId']):
                candidate = copy.deepcopy(self.package)
                ch = candidate['chapters'][0]
                target_card = next(c for s in ch['sections'] for k in s['knowledgePoints'] for c in k['cards']
                                   if c['id'] == old['cardId'])
                target_card['blocks'][old['blockIndex']]['caption'] = 'changed fixture metadata'
                self.assertEqual('REVIEW', check(self.baseline, candidate)['status'])

    def test_delete_last_and_replace_is_blocked_when_identity_is_unobservable(self):
        def edit(p):
            card(p)['blocks'].pop()
            card(p)['blocks'].append({'type': 'callout', 'text': '不同主题的内容'})
        result = self.assert_change(edit, 'REVIEW', 'SEMANTIC_REVIEW')
        self.assertEqual('BLOCKED', result['gateStatus'])

    def test_invalid_course_is_rejected(self):
        candidate = copy.deepcopy(self.package)
        candidate['course'] = None
        with self.assertRaises(ValueError):
            check(self.baseline, candidate)


class FormatterTests(unittest.TestCase):
    def test_paragraph_callout_and_code_trim_only_end(self):
        self.assertEqual('  A\n B', snapshot({'type': 'paragraph', 'text': '  A\n B \n'}))
        self.assertEqual('text', snapshot({'type': 'callout', 'text': 'text\t'}))
        self.assertEqual('  run()\n next()', snapshot({'type': 'code', 'code': '  run()\n next()\n\n'}))

    def test_lists_and_fallback_match_frozen_kotlin_examples(self):
        self.assertEqual('• 环境：智能体所处的外部世界\n• 传感器：获取环境信息的入口', snapshot(
            {'type': 'bullet_list', 'items': ['环境：智能体所处的外部世界', '传感器：获取环境信息的入口']}))
        self.assertEqual('1. A\n2. B', snapshot({'type': 'numbered_list', 'items': ['A', 'B']}))
        self.assertEqual('fallback', snapshot({'type': 'bullet_list', 'items': [], 'text': 'fallback '}))

    def test_table_and_unknown_match_kotlin_contract(self):
        self.assertEqual('A | B\n1 | 2\n3 | 4', snapshot({'type': 'table', 'headers': ['A', 'B'], 'rows': [['1', '2'], ['3', '4']]}))
        self.assertEqual('1 | 2', snapshot({'type': 'table', 'rows': [['1', '2']]}))
        self.assertEqual('正文', snapshot({'type': 'image', 'text': '正文', 'caption': '标题'}))
        self.assertEqual('标题', snapshot({'type': 'image', 'caption': '标题'}))
        self.assertEqual('', snapshot({'type': 'quote'}))

    def test_kotlin_whitespace_differs_from_python_rstrip(self):
        self.assertEqual('x', snapshot({'type': 'code', 'code': 'x\u00a0\u2003'}))
        self.assertEqual('x\u0085', snapshot({'type': 'paragraph', 'text': 'x\u0085'}))

    def test_block_index_padding(self):
        self.assertEqual('c.block.000', block_id('c', 0))
        self.assertEqual('c.block.015', block_id('c', 15))
        self.assertEqual('c.block.1000', block_id('c', 1000))


if __name__ == '__main__':
    unittest.main()
