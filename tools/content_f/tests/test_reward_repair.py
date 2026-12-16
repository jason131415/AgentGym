"""F-IA-002 regression and frozen-field protection, not semantic acceptance."""
import copy
import json
import sys
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / 'tools/content_f'))
from pipeline import build

TARGET = 'ha.q.ch11.005.f2'
ANSWER = '奖励函数只鼓励回答简短，却未充分约束正确性，因此模型可能牺牲正确率来获得更高奖励'


def addresses_known_mechanism(question):
    answer = next(o['text'] for o in question['options'] if o['id'] == 'a')
    # This guards only the diagnosed omission. Tokens cannot certify all semantics.
    return question['correctOptionIds'] == ['a'] and all(
        text in answer for text in ['奖励函数', '简短', '未充分约束正确性', '可能牺牲正确率', '更高奖励'])


class RewardRepairRegressionTest(unittest.TestCase):
    def setUp(self):
        self.question = next(q for q in build()[0]['questions'] if q['id'] == TARGET)

    def test_runtime_authoring_and_all_other_target_fields_match_frozen_original(self):
        pack = json.loads((ROOT / 'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json').read_bytes())
        actual = next(q for q in pack['questions'] if q['id'] == TARGET)
        with zipfile.ZipFile(ROOT / 'app/src/androidTest/assets/p6-02f/original-f-baseline.zip') as fixture:
            before = next(q for q in json.loads(fixture.read('original-f.json'))['questions'] if q['id'] == TARGET)
        expected = copy.deepcopy(before)
        next(o for o in expected['options'] if o['id'] == 'a')['text'] = ANSWER
        self.assertEqual(expected, actual)
        self.assertEqual(self.question, actual)
        self.assertTrue(addresses_known_mechanism(actual))
        self.assertEqual(['b', 'c', 'a'], [o['id'] for o in actual['options']])

    def test_old_phenomenon_only_answer_does_not_answer_the_mechanism(self):
        before = copy.deepcopy(self.question)
        next(o for o in before['options'] if o['id'] == 'a')['text'] = '模型变得简短但可能答错'
        self.assertFalse(addresses_known_mechanism(before))

    def test_automatic_correctness_constraint_mutant_is_rejected(self):
        mutant = copy.deepcopy(self.question)
        answer = next(o for o in mutant['options'] if o['id'] == 'a')
        answer['text'] = answer['text'].replace('未充分约束正确性', '训练自动补上正确性约束')
        self.assertFalse(addresses_known_mechanism(mutant))
