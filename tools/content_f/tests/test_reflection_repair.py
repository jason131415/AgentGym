"""Targeted regression for F-IA-001, not independent semantic acceptance."""
import copy
import json
import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / 'tools/content_f'))
from pipeline import build


def answers_causal_stem(question):
    if question['correctOptionIds'] != ['a']:
        return False
    answer = next(o['text'] for o in question['options'] if o['id'] == 'a')
    # Only a guard against this known omission; tokens do not certify all semantics.
    return all(term in answer for term in ['初稿', '缺陷', '反馈', '修订', '检查', '改善'])


class ReflectionRepairRegressionTest(unittest.TestCase):
    def setUp(self):
        self.pack = build()[0]
        self.question = next(q for q in self.pack['questions'] if q['id'] == 'ha.q.ch04.008.f2')

    def test_runtime_and_authoring_answer_address_the_known_causal_omission(self):
        asset = json.loads((ROOT / 'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json').read_text('utf-8'))
        actual = next(q for q in asset['questions'] if q['id'] == self.question['id'])
        self.assertEqual(self.question, actual)
        self.assertTrue(answers_causal_stem(actual))
        self.assertEqual('Reflection 为什么要在初稿执行后加入反思再优化？', actual['stem'])
        self.assertEqual('ha.q.ch04.008', actual['assessmentKey'])
        self.assertEqual(2, actual['version'])

    def test_original_order_only_answer_is_rejected(self):
        before = copy.deepcopy(self.question)
        next(o for o in before['options'] if o['id'] == 'a')['text'] = '执行、反思、优化'
        self.assertFalse(answers_causal_stem(before))

    def test_missing_feedback_cannot_reintroduce_the_same_omission(self):
        mutant = copy.deepcopy(self.question)
        option = next(o for o in mutant['options'] if o['id'] == 'a')
        option['text'] = option['text'].replace('具体反馈', '重复生成')
        self.assertFalse(answers_causal_stem(mutant))
