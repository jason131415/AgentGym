import copy,json,sys,unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_e4'))
import completion_audit as a
class FullCourseCompletionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pack=json.loads((ROOT/'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json').read_text('utf-8'))
        cls.evidence=json.loads((ROOT/'tools/content_e4/full-course-evidence.json').read_text('utf-8'))
    def setUp(self):self.p=copy.deepcopy(self.pack);self.e=copy.deepcopy(self.evidence)
    def fail(self):self.assertEqual('FAIL',a.completion(self.p,self.e)['status'])
    def test_all_176_have_depth_and_payload_bound_reviewed_evidence(self):
        r=a.completion(self.p,self.e);self.assertEqual('PASS',r['status']);self.assertEqual(176,r['coveredKps'])
    def test_reject_missing_kp_evidence(self):self.e['rows'].pop();self.fail()
    def test_reject_changed_reviewed_body(self):
        self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='drift';self.fail()
    def test_reject_unexpanded_card(self):
        self.p['chapters'][12]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks']=self.p['chapters'][12]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][:3];self.fail()
    def test_reject_missing_why_editorial_evidence(self):self.e['rows'][0]['minimumTeachingCoverage']['why']=False;self.fail()
    def test_reject_grade_C(self):self.e['rows'][0]['grade']='C';self.fail()
    def test_reject_missing_source_refs(self):self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['sourceRefs']=[];self.fail()
if __name__=='__main__':unittest.main()
