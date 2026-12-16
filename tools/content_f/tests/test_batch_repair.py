"""Known omission regression + immutable Repair 3 scope, never semantic acceptance."""
import copy, hashlib, json, re, sys, unittest, zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_f'))
from pipeline import build, encoded
SCOPE=json.loads((ROOT/'tools/content_f/batch-repair-scope.json').read_bytes())

def frozen():
    with zipfile.ZipFile(ROOT/'app/src/androidTest/assets/p6-02f/repair3-baseline.zip') as z:raw=z.read('repair3.json')
    if hashlib.sha256(raw).hexdigest()!=SCOPE['baselineRawSha256']:raise ValueError('untrusted Repair 3')
    return json.loads(raw)

def expected():
    p=frozen()
    for row in SCOPE['questions']:
        i=next(i for i,q in enumerate(p['questions']) if q['id']==row['questionId'])
        p['questions'][i]=copy.deepcopy(row['after'])
    return p

def within_scope(p):
    e=expected();e['integrity']=p['integrity']
    return p==e

def known_omission_removed(q):
    row=next(s for s in SCOPE['questions'] if s['questionId']==q['id'])
    # Exact approved formulation prevents diagnosed before-answer or partial-answer regression.
    # This cannot judge a novel paraphrase or certify global teaching semantics.
    return q==row['after']

def balanced(q):
    lens={o['id']:len(re.sub(r'\s','',o['text'])) for o in q['options']}
    return max(lens[i] for i in q['correctOptionIds'])<=1.3*max(v for k,v in lens.items() if k not in q['correctOptionIds'])

class BatchRepairGuardTest(unittest.TestCase):
    def setUp(self):
        # Preserve the first batch's exact scope on its immutable committed payload.
        with zipfile.ZipFile(ROOT/'app/src/androidTest/assets/p6-02f/batch-repair-baseline.zip') as z:raw=z.read('batch-repair.json')
        self.assertEqual('04a485e4adf54389ffc83f5cdea1dfc11acac31b622a6c8edb653512c67d08e8',hashlib.sha256(raw).hexdigest())
        self.p=json.loads(raw)
    def test_exact_batch_scope_and_reproducible_runtime(self):
        self.assertTrue(within_scope(self.p))
        self.assertEqual(encoded(build()[0]),(ROOT/'app/src/androidTest/assets/p6-02f/f-question2-parent.json').read_bytes())
        self.assertEqual(16,len(SCOPE['questions']))
        self.assertEqual(9,sum(s['candidateOrigin']=='original_9' for s in SCOPE['questions']))
    def test_all_sixteen_old_incomplete_answers_rejected(self):
        for row in SCOPE['questions']:
            with self.subTest(id=row['questionId']):
                self.assertTrue(known_omission_removed(row['after']))
                self.assertFalse(known_omission_removed(row['before']))
    def test_missing_failure_propagation_rejected(self):
        q=copy.deepcopy(next(q for q in self.p['questions'] if q['id']=='ha.qt.ch07.009.f2'))
        next(o for o in q['options'] if o['id']=='a')['text']='按 schema 解析校验参数，执行后直接将返回合并为成功'
        self.assertFalse(known_omission_removed(q))
    def test_component_omission_in_new_answer_rejected(self):
        for row in SCOPE['questions']:
            with self.subTest(id=row['questionId']):
                q=copy.deepcopy(row['after']);o=next(o for o in q['options'] if o['id']=='a');o['text']=re.split('[，、；]',o['text'])[0]
                self.assertFalse(known_omission_removed(q))
    def test_identity_answer_key_kp_and_option_order_drift_rejected(self):
        for field in ['id','assessmentKey','version','knowledgePointIds','correctOptionIds','type']:
            with self.subTest(field=field):
                p=copy.deepcopy(self.p);p['questions'][0][field]='invalid' if isinstance(p['questions'][0][field],str) else 999
                self.assertFalse(within_scope(p))
        p=copy.deepcopy(self.p);p['questions'][0]['options'].reverse();self.assertFalse(within_scope(p))
    def test_frozen_body_and_unlisted_question_drift_rejected(self):
        p=copy.deepcopy(self.p);p['chapters'][0]['sections'][0]['knowledgePoints'][0]['summary']+=' altered';self.assertFalse(within_scope(p))
        p=copy.deepcopy(self.p);p['questions'][0]['explanation']+=' altered';self.assertFalse(within_scope(p))
    def test_previous_three_repairs_remain_whole_object_exact(self):
        old=frozen()
        for id in ['ha.q.ch04.008.f2','ha.q.ch11.005.f2','ha.q.ch04.006.f2']:
            self.assertEqual(next(q for q in old['questions'] if q['id']==id),next(q for q in self.p['questions'] if q['id']==id))
    def test_new_length_cues_rejected_as_heuristic_not_semantic_grade(self):
        for row in SCOPE['questions']:
            with self.subTest(id=row['questionId']):
                self.assertTrue(balanced(row['after']))
                q=copy.deepcopy(row['after']);next(o for o in q['options'] if o['id']=='a')['text']+='附加提示'*100
                self.assertFalse(balanced(q))
