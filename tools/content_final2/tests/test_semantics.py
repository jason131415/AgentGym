import json,re,unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
A=json.loads((ROOT/'content-src/hello-agents/repairs/p6-02g-final2-v1.json').read_bytes())
def summary():
    b=next(x for x in A['rows'] if x['knowledgePointId']=='ha.ch12.s02.kp03')['appendedBlocks'][2]
    ns={};exec(compile(b['code'],'actual_appended_evaluation_summary','exec'),ns)
    return ns['evaluation_summary']
class SemanticTest(unittest.TestCase):
    def test_five_records_have_exact_original_and_repost_relationships(self):
        rows=A['rows'][0]['appendedBlocks'][1]['rows']
        self.assertEqual(['R1','R2','R3','R4','R5'],[r[0] for r in rows])
        self.assertEqual(['E01','E01','E01','E02','E03'],[re.search(r'E\d+',r[1]).group() for r in rows])
        for row in rows[1:3]:self.assertIn('链接回指R1/S1',row[1])
        active=[r for r in rows if '10月14日' in r[2]]
        self.assertEqual(['R1','R2','R3','R4'],[r[0] for r in active])
        events={re.search(r'E\d+',r[1]).group() for r in active}
        self.assertEqual({'E01','E02'},events);self.assertEqual(2,len(events))
        self.assertIn('排除',rows[4][3]);self.assertIn('关联没有证据',A['rows'][0]['appendedBlocks'][2]['items'][3])
    def test_accuracy_coverage_and_acceptance_are_distinct(self):
        result=summary()(20,12,4,4)
        self.assertEqual(dict(total=20,**{'pass':12,'fail':4,'not_run':4},executed=16,executed_accuracy=.75,
          execution_coverage=.8,execution='INCOMPLETE',observed_quality='FAIL',overall_accepted=False),result)
    def test_all_unexecuted_and_locally_perfect_are_not_accepted(self):
        f=summary();none=f(20,0,0,20);self.assertIsNone(none['executed_accuracy']);self.assertEqual(0,none['execution_coverage']);self.assertFalse(none['overall_accepted']);self.assertEqual('NOT_EVALUATED',none['observed_quality'])
        local=f(20,16,0,4);self.assertEqual(1,local['executed_accuracy']);self.assertEqual(.8,local['execution_coverage']);self.assertFalse(local['overall_accepted']);self.assertEqual(4,local['not_run'])
    def test_complete_failure_and_complete_success_keep_total(self):
        f=summary();bad=f(20,16,4,0);self.assertEqual('COMPLETE',bad['execution']);self.assertEqual('FAIL',bad['observed_quality']);self.assertFalse(bad['overall_accepted']);self.assertEqual(.8,bad['executed_accuracy'])
        good=f(20,20,0,0);self.assertTrue(good['overall_accepted']);self.assertEqual(1,good['execution_coverage']);self.assertEqual(20,good['total'])
    def test_invalid_partitions_and_false_positive_counts_are_rejected(self):
        f=summary()
        for args in [(0,0,0,0),(20,12,4,0),(20,12,-1,9),(20,12,4,5),(20,True,0,19),(20,12.0,4,4)]:
            with self.subTest(args=args),self.assertRaises(ValueError):f(*args)
if __name__=='__main__':unittest.main()
