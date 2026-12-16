import copy,sys,unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from pipeline import build,protection
class QuestionQualityProtectionTest(unittest.TestCase):
 @classmethod
 def setUpClass(cls):cls.pack=build()[0]
 def setUp(self):self.p=copy.deepcopy(self.pack)
 def rejected(self):self.assertEqual('FAIL',protection(self.p)['status'])
 def test_candidate_and_all_frozen_body_fields(self):self.assertEqual('PASS',protection(self.p)['status'])
 def test_reject_body_change(self):self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][0]['text']+='drift';self.rejected()
 def test_reject_source_change(self):self.p['questions'][0]['sourceRefs'][0]['headingPath']=['fake'];self.rejected()
 def test_reject_id_reuse(self):self.p['questions'][0]['id']=self.p['questions'][0]['assessmentKey'];self.rejected()
 def test_reject_lineage_change(self):self.p['questions'][0]['assessmentKey']='fake';self.rejected()
 def test_reject_target_change(self):self.p['questions'][0]['knowledgePointIds']=['ha.ch02.s01.kp01'];self.rejected()
 def test_reject_checkpoint_mapping_change(self):self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['checkpointQuestionIds'].reverse();self.rejected()
 def test_reject_chapter_mapping_change(self):self.p['chapters'][0]['chapterTestQuestionIds'].reverse();self.rejected()
 def test_reject_question_order(self):self.p['questions'].reverse();self.rejected()
 def test_reject_question_removal(self):self.p['questions'].pop();self.rejected()
 def test_reject_extra_question(self):self.p['questions'].append(copy.deepcopy(self.p['questions'][0]));self.rejected()
 def test_reject_correct_option_change(self):self.p['questions'][0]['correctOptionIds']=['missing'];self.rejected()
 def test_reject_duplicate_option(self):self.p['questions'][0]['options'][1]=copy.deepcopy(self.p['questions'][0]['options'][0]);self.rejected()
 def test_reject_empty_explanation(self):self.p['questions'][0]['explanation']='';self.rejected()
 def test_reject_integrity_change(self):self.p['integrity']['payloadSha256']='0'*64;self.rejected()
 def test_reject_version_change(self):self.p['contentVersion']='fake';self.rejected()
 def test_reject_metadata(self):self.p['generatedAt']='fake';self.rejected()
 def test_reject_course_attribution_change(self):self.p['course']['attribution']='fake';self.rejected()
 def test_reject_kp_minutes(self):self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['estimatedMinutes']+=1;self.rejected()
 def test_reject_block_insert(self):self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'].insert(0,{'type':'paragraph','text':'insert'});self.rejected()
if __name__=='__main__':unittest.main()
