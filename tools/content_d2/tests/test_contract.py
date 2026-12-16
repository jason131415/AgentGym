import copy
import importlib.util
import json
from pathlib import Path
from types import SimpleNamespace
import unittest

ROOT = Path(__file__).resolve().parents[3]
spec = importlib.util.spec_from_file_location('d2', ROOT/'tools/content_d2/pipeline.py')
pipeline = importlib.util.module_from_spec(spec); spec.loader.exec_module(pipeline)
author = json.loads(pipeline.AUTHOR.read_bytes())
code = author['appendedBlocks'][1]['code']

class D2ContractTest(unittest.TestCase):
    def setUp(self):
        self.ledger = {}
        self.audit = []
        def settle_once(step, remaining, cost):
            if step not in self.ledger:
                self.ledger[step] = remaining-cost
            return self.ledger[step]
        self.env = dict(settle_once=settle_once, record_budget_anomaly=lambda s,b:self.audit.append((s,b)),
            has_known_nonnegative_cost_bound=lambda step:step is not None and step>=0,
            same_issue_without_new_evidence=lambda s:s.same,
            repairable_input_error=lambda s:s.input_error,
            transient_error=lambda s:s.transient, retry_allowed=lambda s:s.retry)
        exec('def route(step_id, remaining_before_step, actual_cost, state, next_step, expected_next_cost):\n'+
             '\n'.join('    '+line for line in code.splitlines()), self.env)
    def route(self, remaining=2, cost=2, verified=False, cancelled=False, bound=1, **flags):
        state=SimpleNamespace(output_verified=verified,cancelled=cancelled,same=False,input_error=False,transient=False,retry=False)
        state.__dict__.update(flags)
        return self.env['route']('step',remaining,cost,state,bound,bound)
    def test_exact_zero_verified_succeeds(self):
        self.assertEqual('success',self.route(verified=True))
    def test_exact_zero_unverified_needs_review(self):
        self.assertEqual('needs_review',self.route())
    def test_negative_budget_never_hidden_by_success(self):
        self.assertEqual('budget_violation',self.route(cost=3,verified=True))
        self.assertEqual([('step',-1)],self.audit)
    def test_cancellation_keeps_overspend_audit(self):
        self.assertEqual('cancelled',self.route(cost=3,verified=True,cancelled=True))
        self.assertEqual([('step',-1)],self.audit)
    def test_legal_positive_success(self):
        self.assertEqual('success',self.route(cost=1,verified=True))
    def test_unaffordable_next_step_cannot_retry(self):
        self.assertEqual('needs_review',self.route(remaining=3,cost=1,bound=3,transient=True,retry=True))
    def test_unknown_and_negative_cost_bounds_stop(self):
        for bound in (None,-1):
            with self.subTest(bound=bound):
                self.assertEqual('needs_review',self.route(cost=1,bound=bound))
    def test_resume_does_not_charge_same_step_twice(self):
        self.assertEqual('success',self.route(verified=True))
        self.assertEqual('success',self.route(remaining=0,verified=True))
        self.assertEqual({'step':0},self.ledger)
    def test_changed_evidence_and_repair_priorities(self):
        self.assertEqual('change_strategy',self.route(remaining=3,cost=1,same=True,input_error=True,transient=True,retry=True))
    def test_exact_parent_and_d3_protection(self):
        p,_=pipeline.build();self.assertEqual('PASS',pipeline.verify(p)['status'])
        for kp_id in ('ha.ch06.s05.kp02','ha.ch03.s02.kp01','ha.ch09.s03.kp01'):
            mutant=copy.deepcopy(p)
            k=next(k for k in pipeline.kps(mutant) if k['id']==kp_id)
            b=k['cards'][0]['blocks'][4]
            b['text']=b.get('text','')+' old-anchor mutation'
            with self.assertRaises(ValueError):pipeline.verify(mutant)
        mutant=copy.deepcopy(p);mutant['questions'][0]['explanation']='mutated'
        with self.assertRaises(ValueError):pipeline.verify(mutant)

if __name__=='__main__':unittest.main()
