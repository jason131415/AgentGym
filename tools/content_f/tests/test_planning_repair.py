"""F-IA-003 regression and Repair 2 scope protection, not semantic acceptance."""
import copy
import json
import sys
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / 'tools/content_f'))
from pipeline import build

TARGET = 'ha.q.ch04.006.f2'
ANSWER = 'Planning 将问题分解为有序子任务；Solving 按计划逐步执行，并结合前序结果得出答案'


def addresses_known_division(question):
    answer = next(o['text'] for o in question['options'] if o['id'] == 'a')
    # Guards the diagnosed omission only; lexical evidence cannot certify semantics.
    return question['correctOptionIds'] == ['a'] and all(
        text in answer for text in ['Planning 将问题分解为有序子任务', 'Solving 按计划逐步执行', '结合前序结果得出答案'])


class PlanningRepairRegressionTest(unittest.TestCase):
    def setUp(self):
        self.pack = build()[0]
        self.question = next(q for q in self.pack['questions'] if q['id'] == TARGET)

    def test_only_target_a_and_integrity_differ_from_exact_repair2(self):
        with zipfile.ZipFile(ROOT / 'app/src/androidTest/assets/p6-02f/repair2-baseline.zip') as fixture:
            before = json.loads(fixture.read('repair2.json'))
        expected = copy.deepcopy(before)
        next(o for q in expected['questions'] if q['id'] == TARGET for o in q['options'] if o['id'] == 'a')['text'] = ANSWER
        expected['integrity'] = self.pack['integrity']
        # Keep the original Repair 2 -> 3 exact scope assertion on immutable Repair 3.
        with zipfile.ZipFile(ROOT / 'app/src/androidTest/assets/p6-02f/repair3-baseline.zip') as fixture:
            historical_repair3 = json.loads(fixture.read('repair3.json'))
        expected['integrity'] = historical_repair3['integrity']
        self.assertEqual(expected, historical_repair3)
        actual = json.loads((ROOT / 'app/src/androidTest/assets/p6-02f/f-question2-parent.json').read_bytes())
        self.assertEqual(self.pack, actual)
        self.assertTrue(addresses_known_division(self.question))
        self.assertEqual(['a', 'b', 'c', 'd'], [o['id'] for o in self.question['options']])

    def test_planning_product_only_answer_is_rejected(self):
        mutant = copy.deepcopy(self.question)
        next(o for o in mutant['options'] if o['id'] == 'a')['text'] = '清晰有序的子任务计划'
        self.assertFalse(addresses_known_division(mutant))

    def test_reversed_phase_responsibilities_are_rejected(self):
        mutant = copy.deepcopy(self.question)
        next(o for o in mutant['options'] if o['id'] == 'a')['text'] = 'Planning 按计划逐步执行；Solving 将问题分解为有序子任务，并结合前序结果得出答案'
        self.assertFalse(addresses_known_division(mutant))

    def test_solving_without_step_execution_is_rejected(self):
        mutant = copy.deepcopy(self.question)
        next(o for o in mutant['options'] if o['id'] == 'a')['text'] = ANSWER.replace('Solving 按计划逐步执行', 'Solving 跳过计划直接输出')
        self.assertFalse(addresses_known_division(mutant))
