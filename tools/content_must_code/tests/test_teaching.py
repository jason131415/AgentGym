import importlib.util, json, sys, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_must_code'))
import author_batch1, author_batch4, author_batch5

def fragment(id):
    rows=author_batch1.rows()+author_batch4.rows()+author_batch5.rows()
    text=next(x['code'] for x in rows if x['id']==id)
    namespace={};exec(compile(text,id,'exec'),namespace)
    return namespace

class TeachingFunctionsTest(unittest.TestCase):
    def test_reflection_stops_on_completed_budget_no_evidence_and_no_gain(self):
        f=fragment('ha.ch04.s04.kp03')['reflection_decision']
        for args,expected in [((0,True,False,[]),'deliver'),((1,False,True,[.6,.8]),'stop_budget'),
             ((2,False,False,[.6,.8]),'stop_no_evidence'),((2,False,True,[.8,.8]),'stop_no_gain'),
             ((2,False,True,[.8,.6]),'stop_no_gain'),((2,False,True,[.6,.8]),'review_then_revise')]:
            with self.subTest(args=args): self.assertEqual(expected,f(*args))
    def test_reward_permission_and_support_cannot_be_offset_by_success(self):
        f=fragment('ha.ch11.s02.kp02')['reward']
        for authorized,supported in [(False,True),(True,False),(False,False)]:
            self.assertEqual({'eligible':False,'reward':None},f(authorized,supported,True,0,10))
        self.assertEqual({'eligible':True,'reward':.95},f(True,True,True,5,10))
        self.assertEqual(0,f(True,True,False,0,10)['reward'])
        self.assertAlmostEqual(.9,f(True,True,True,100,10)['reward'])
        for args in [(True,True,True,-1,10),(True,True,True,1,0)]:
            with self.assertRaises(ValueError):f(*args)
    def test_call_equivalence_keeps_types_duplicates_and_dependent_order(self):
        f=fragment('ha.ch12.s02.kp02')['calls_match']
        a={'name':'read','arguments':{'id':'order_7','amount':7}}
        reorder={'arguments':{'amount':7,'id':'order_7'},'name':'read'}
        changed={'name':'read','arguments':{'id':'order_7','amount':'7'}}
        b={'name':'update','arguments':{'id':'order_7'}}
        self.assertTrue(f([a],[reorder]));self.assertFalse(f([a],[changed]))
        self.assertFalse(f([a,b],[b,a]));self.assertTrue(f([a,b],[b,a],True))
        self.assertFalse(f([a,a],[a],True));self.assertFalse(f([a],[b]))
    def test_win_rate_denominators_and_empty_or_all_tie_samples(self):
        f=fragment('ha.ch12.s04.kp03')['win_rates']
        self.assertEqual({'total':20,'ties':4,'half_tie':.55,'non_tie':.5625},f(9,7,4))
        self.assertEqual({'total':0,'ties':0,'half_tie':None,'non_tie':None},f(0,0,0))
        self.assertEqual({'total':4,'ties':4,'half_tie':.5,'non_tie':None},f(0,0,4))
        for args in [(-1,0,0),(1.0,0,0),(True,0,0)]:
            with self.assertRaises(ValueError):f(*args)
    def test_budget_units_nights_rooms_boundary_and_consumed_iterable(self):
        f=fragment('ha.ch13.s06.kp01')['budget_check']
        self.assertEqual({'lodging':240000,'total':340000,'within_budget':False},f(60000,2,2,[100000],300000))
        self.assertTrue(f(60000,2,2,[100000],340000)['within_budget'])
        self.assertEqual(340000,f(60000,2,2,iter([100000]),340000)['total'])
        self.assertEqual(0,f(0,0,0,[],0)['total'])
        for args in [(60000,2,0,[],300000),(-1,1,1,[],300000),(1,1,True,[],300000)]:
            with self.assertRaises(ValueError):f(*args)

if __name__=='__main__':unittest.main()
