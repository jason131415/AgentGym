import copy, hashlib, json, sys, unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_e1'))
import audit_e1 as a
class E1CompatibilityTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pack=json.loads((ROOT/'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json').read_text('utf-8'))
        cls.base=json.loads((ROOT/'tools/content_e1/pilot-compatibility-baseline.json').read_text('utf-8'))
    def setUp(self): self.p=copy.deepcopy(self.pack)
    def kp(self): return self.p['chapters'][1]['sections'][0]['knowledgePoints'][0]
    def check_failed(self): self.assertEqual('FAIL',a.compatibility(self.p,self.base)['status'])
    def test_actual_candidate_preserves_all_535_anchors(self):
        r=a.compatibility(self.p,self.base)
        self.assertEqual('PASS',r['status']);self.assertEqual(535,r['oldAnchorMatches']);self.assertEqual(52,r['scopeAnchorMatches'])
    def test_baseline_manifest_is_trusted_pilot_fingerprint(self):
        self.assertEqual(a.BASELINE_MANIFEST_SHA,hashlib.sha256((ROOT/'tools/content_e1/pilot-compatibility-baseline.json').read_bytes()).hexdigest())
        self.assertEqual([16,78,176,176,369],[self.base['counts'][k] for k in ['chapters','sections','knowledgePoints','cards','questions']])
    def test_reject_old_payload_whitespace_drift(self):
        self.kp()['cards'][0]['blocks'][0]['text']+=' ';self.check_failed()
    def test_reject_old_payload_field_addition(self):
        self.kp()['cards'][0]['blocks'][0]['style']='info';self.check_failed()
    def test_reject_insert_before_prefix(self):
        self.kp()['cards'][0]['blocks'].insert(0,{'type':'paragraph','text':'new'});self.check_failed()
    def test_reject_delete_old_block(self):
        self.kp()['cards'][0]['blocks'].pop(0);self.check_failed()
    def test_reject_old_reorder(self):
        b=self.kp()['cards'][0]['blocks'];b[0],b[1]=b[1],b[0];self.check_failed()
    def test_reject_card_id_change(self):
        self.kp()['cards'][0]['id']+='x';self.check_failed()
    def test_reject_kp_parent_change(self):
        sections=self.p['chapters'][1]['sections'];sections[1]['knowledgePoints'].append(sections[0]['knowledgePoints'].pop(0));self.check_failed()
    def test_reject_section_order_change(self):
        self.p['chapters'][1]['sections'].reverse();self.check_failed()
    def test_reject_source_ref_prefix_edit(self):
        self.kp()['sourceRefs'][0]['lineStart']+=1;self.check_failed()
    def test_accept_source_ref_tail_and_minutes_only_for_scope(self):
        self.kp()['sourceRefs'].append(copy.deepcopy(self.kp()['sourceRefs'][0]));self.kp()['estimatedMinutes']+=1
        self.assertEqual('PASS',a.compatibility(self.p,self.base)['status'])
    def test_reject_question_change(self):
        self.p['questions'][0]['explanation']+='x';self.check_failed()
    def test_reject_checkpoint_change(self):
        self.kp()['cards'][0]['checkpointQuestionIds']=[];self.check_failed()
    def test_reject_chapter_test_mapping_change(self):
        self.p['chapters'][1]['chapterTestQuestionIds'].pop();self.check_failed()
    def test_reject_pilot_appended_block_drift(self):
        self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='x';self.check_failed()
    def test_reject_ch5_change(self):
        self.p['chapters'][4]['title']+='x';self.check_failed()
    def test_reject_unsupported_appended_type(self):
        self.kp()['cards'][0]['blocks'].append({'type':'image','assetId':'fake'});self.check_failed()
    def test_reject_generated_at_change(self):
        self.p['generatedAt']='changed';self.check_failed()
    def test_e1_parser_schema_integrity_depth_and_code_size(self):
        errors,_=a.validate(self.p,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_text('utf-8')))
        self.assertEqual([],errors);self.assertEqual(a.canonical_sha256(self.p),self.p['integrity']['payloadSha256'])
        for c in self.p['chapters'][1:4]:
            for s in c['sections']:
                for k in s['knowledgePoints']:
                    self.assertGreater(len(k['cards'][0]['blocks']),2)
                    for b in k['cards'][0]['blocks'][2:]:
                        if b['type']=='code':
                            self.assertLessEqual(sum(bool(line.strip()) for line in b['code'].splitlines()),40)
                            self.assertTrue(all(len(line)<=100 for line in b['code'].splitlines()))
if __name__=='__main__': unittest.main()
