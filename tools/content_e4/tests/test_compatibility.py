import copy,hashlib,json,sys,unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_e4'))
import audit_e4 as a
class E4CompatibilityTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pack=json.loads((ROOT/'app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json').read_text('utf-8'))
        cls.base=json.loads((ROOT/'tools/content_e4/e3-compatibility-baseline.json').read_text('utf-8'))
    def setUp(self):self.p=copy.deepcopy(self.pack)
    def kp(self):return self.p['chapters'][12]['sections'][0]['knowledgePoints'][0]
    def rehash(self):self.p['integrity']['payloadSha256']=a.canonical_sha256(self.p)
    def failed(self):self.rehash();self.assertEqual('FAIL',a.compatibility(self.p,self.base)['status'])
    def test_actual_preserves_all_1690_e3_and_153_scope_anchors(self):
        r=a.compatibility(self.p,self.base);self.assertEqual('PASS',r['status']);self.assertEqual(1690,r['oldAnchorMatches']);self.assertEqual(153,r['scopeAnchorMatches'])
    def test_trusted_e3_fingerprint_bytes(self):
        self.assertEqual(a.BASELINE_MANIFEST_SHA,hashlib.sha256((ROOT/'tools/content_e4/e3-compatibility-baseline.json').read_bytes()).hexdigest());self.assertEqual(a.E3_HEAD,self.base['e3Head'])
    def test_reject_fingerprint_replacement(self):
        b=copy.deepcopy(self.base);b['kps'][self.kp()['id']]['minutes']+=1;self.assertEqual('FAIL',a.compatibility(self.p,b)['status'])
    def test_accept_tail_and_minutes_in_scope(self):
        k=self.kp();k['cards'][0]['blocks'].append({'type':'paragraph','text':'hypothetical new tail'});k['sourceRefs'].append(copy.deepcopy(k['sourceRefs'][0]));k['estimatedMinutes']+=1;self.rehash();self.assertEqual('PASS',a.compatibility(self.p,self.base)['status'])
    def test_reject_old_whitespace(self):self.kp()['cards'][0]['blocks'][0]['text']+=' ';self.failed()
    def test_reject_old_field_added(self):self.kp()['cards'][0]['blocks'][0]['style']='info';self.failed()
    def test_reject_old_type_change(self):self.kp()['cards'][0]['blocks'][0]['type']='callout';self.failed()
    def test_reject_prefix_insertion(self):self.kp()['cards'][0]['blocks'].insert(0,{'type':'paragraph','text':'new'});self.failed()
    def test_reject_prefix_deletion(self):self.kp()['cards'][0]['blocks'].pop(0);self.failed()
    def test_reject_prefix_reorder(self):
        b=self.kp()['cards'][0]['blocks'];b[0],b[1]=b[1],b[0];self.failed()
    def test_reject_card_id(self):self.kp()['cards'][0]['id']+='x';self.failed()
    def test_reject_kp_id(self):self.kp()['id']+='x';self.failed()
    def test_reject_kp_parent(self):
        s=self.p['chapters'][12]['sections'];s[1]['knowledgePoints'].append(s[0]['knowledgePoints'].pop(0));self.failed()
    def test_reject_section_order(self):self.p['chapters'][12]['sections'].reverse();self.failed()
    def test_reject_chapter_order(self):self.p['chapters'].reverse();self.failed()
    def test_reject_source_prefix(self):self.kp()['sourceRefs'][0]['lineStart']+=1;self.failed()
    def test_reject_question_text(self):self.p['questions'][0]['stem']+='x';self.failed()
    def test_reject_question_answer(self):self.p['questions'][0]['correctOptionIds']=[];self.failed()
    def test_reject_question_explanation(self):self.p['questions'][0]['explanation']+='x';self.failed()
    def test_reject_question_mapping(self):self.p['questions'][0]['knowledgePointIds']=[];self.failed()
    def test_reject_checkpoint(self):self.kp()['cards'][0]['checkpointQuestionIds']=[];self.failed()
    def test_reject_chapter_test_mapping(self):self.p['chapters'][12]['chapterTestQuestionIds'].pop();self.failed()
    def test_reject_ch1_pilot_tail(self):self.p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='x';self.failed()
    def test_reject_ch4_e1_tail(self):self.p['chapters'][3]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='x';self.failed()
    def test_reject_ch12(self):self.p['chapters'][11]['title']+='x';self.failed()
    def test_reject_non_scope_minutes(self):self.p['chapters'][7]['sections'][0]['knowledgePoints'][0]['estimatedMinutes']+=1;self.failed()
    def test_reject_unsupported_tail(self):self.kp()['cards'][0]['blocks'].append({'type':'image','assetId':'x'});self.failed()
    def test_reject_generated_at(self):self.p['generatedAt']='changed';self.failed()
    def test_reject_unchanged_version(self):self.p['contentVersion']=self.base['e3ContentVersion'];self.failed()
    def test_reject_integrity_drift(self):self.p['integrity']['payloadSha256']='0'*64;self.assertEqual('FAIL',a.compatibility(self.p,self.base)['status'])
    def test_e4_schema_validator_integrity_supported_types(self):
        errors,_=a.validate(self.p,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_text('utf-8')));self.assertEqual([],errors);self.assertEqual(a.canonical_sha256(self.p),self.p['integrity']['payloadSha256'])

    def test_reject_ch8_e2_tail(self):
        self.p['chapters'][7]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='x';self.failed()
    def test_reject_scope_kp_order(self):self.p['chapters'][12]['sections'][0]['knowledgePoints'].reverse();self.failed()
    def test_reject_source_prefix_reorder(self):self.kp()['sourceRefs'].reverse();self.failed()
    def test_reject_non_scope_append(self):
        self.p['chapters'][10]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'].append({'type':'paragraph','text':'x'});self.failed()
    def test_reject_question_order(self):self.p['questions'].reverse();self.failed()
    def test_reject_old_code_payload(self):
        b=next(b for k in a.points(self.p) for c in k['cards'] for b in c['blocks'] if b['type']=='code');b['code']+='\n# drift';self.failed()
    def test_reject_old_table_cell(self):
        b=next(b for k in a.points(self.p) for c in k['cards'] for b in c['blocks'] if b['type']=='table');b['rows'][0][0]+='x';self.failed()
    def test_reject_old_list_item(self):
        b=next(b for k in a.points(self.p) for c in k['cards'] for b in c['blocks'] if b['type']=='bullet_list');b['items'][0]+='x';self.failed()
    def test_reject_integrity_metadata_change(self):self.p['integrity']['algorithm']='changed';self.failed()
    def test_reject_arbitrary_new_version(self):self.p['contentVersion']='4.0';self.failed()


    def test_reject_ch9_e3_tail(self):
        self.p['chapters'][8]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='x';self.failed()
    def test_reject_ch12_e3_tail(self):
        self.p['chapters'][11]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][3]['text']+='x';self.failed()
    def test_reject_question_option_text(self):
        self.p['questions'][0]['options'][0]['text']+='x';self.failed()
    def test_reject_question_option_order(self):
        self.p['questions'][0]['options'].reverse();self.failed()
    def test_reject_scope_card_title(self):
        self.kp()['cards'][0]['title']+='x';self.failed()
    def test_reject_scope_source_prefix_removal(self):
        self.kp()['sourceRefs'].pop(0);self.failed()
    def test_reject_scope_chapter_id(self):
        self.p['chapters'][12]['id']+='x';self.failed()
    def test_reject_old_block_merge(self):
        b=self.kp()['cards'][0]['blocks'];b[0]['text']+=b[1]['text'];b.pop(1);self.failed()
    def test_reject_old_block_split(self):
        b=self.kp()['cards'][0]['blocks'];text=b[0]['text'];b[0]['text']=text[:3];b.insert(1,{'type':'paragraph','text':text[3:]});self.failed()

if __name__=='__main__':unittest.main()
