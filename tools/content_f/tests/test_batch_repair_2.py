"""Batch 2 authorized scope and diagnosed omissions; no semantic acceptance claim."""
import copy,hashlib,json,re,sys,unittest,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_f'))
from pipeline import build,encoded
SCOPE=json.loads((ROOT/'tools/content_f/batch-repair-2-scope.json').read_bytes())

def frozen():
    with zipfile.ZipFile(ROOT/'app/src/androidTest/assets/p6-02f/batch-repair-baseline.zip') as z:raw=z.read('batch-repair.json')
    if hashlib.sha256(raw).hexdigest()!=SCOPE['baselineRawSha256']:raise ValueError('untrusted Batch 1 fixture')
    return json.loads(raw)

def in_scope(pack):
    expected=frozen()
    for row in SCOPE['questions']:
        if row['decision'] not in ['FIXED','IMPROVE']:continue
        index=next(i for i,q in enumerate(expected['questions']) if q['id']==row['questionId'])
        expected['questions'][index]=copy.deepcopy(row['after'])
    expected['integrity']=pack['integrity']
    return pack==expected

FACETS={
 'ha.qt.ch05.007.f2':{'a':['评估','导入','分块','召回相关性','答案忠实性','资料适用性'],'b':['评估','核心需求','团队技术背景','项目目标']},
 'ha.q.ch06.003.f2':{'a':['消息接收者','交接产物','实现后触发审查','顺序或条件']},
 'ha.q.ch14.003.f2':{'a':['搜索目标','预期产物','结束判据']},
 'ha.q.ch14.011.f2':{'a':['去重','交叉核实冲突','标明差异','可追溯引用']},
 'ha.qt.ch16.009.f2':{'a':['撤销或轮换','暴露凭证','检查暴露范围','分离 Secret','复核复现']}
}
def addresses(q):
    options={o['id']:o['text'] for o in q['options']}
    return all(all(f in options[k] for f in facets) for k,facets in FACETS[q['id']].items())

class BatchRepair2GuardTest(unittest.TestCase):
    def setUp(self):
        # Keep Batch 2's historical exact scope on its immutable committed payload.
        with zipfile.ZipFile(ROOT/'app/src/androidTest/assets/p6-02f/source-audit-baseline.zip') as z:raw=z.read('source-audit.json')
        self.assertEqual('eae8f51e21d0ad11fca6536145b590d6d01cb11f36e672ddcc7d8272b1fa5f30',hashlib.sha256(raw).hexdigest())
        self.p=json.loads(raw);self.by={q['id']:q for q in self.p['questions']}
    def test_reproducible_runtime_and_exact_authorized_scope(self):
        self.assertTrue(in_scope(self.p));self.assertEqual(encoded(build()[0]),(ROOT/'app/src/androidTest/assets/p6-02f/f-question2-parent.json').read_bytes())
        self.assertEqual(5,sum(r['mandatory'] for r in SCOPE['questions']));self.assertEqual(11,sum(r['before']!=r['after'] for r in SCOPE['questions']))
    def test_five_old_omissions_and_each_required_component_rejected(self):
        for row in SCOPE['questions']:
            if not row['mandatory']:continue
            self.assertTrue(addresses(row['after']));self.assertFalse(addresses(row['before']))
            for id,facets in FACETS[row['questionId']].items():
                for facet in facets:
                    with self.subTest(question=row['questionId'],option=id,facet=facet):
                        q=copy.deepcopy(row['after']);o=next(o for o in q['options'] if o['id']==id);o['text']=o['text'].replace(facet,'')
                        self.assertFalse(addresses(q))
    def test_frozen_identity_key_type_source_and_order_rejected(self):
        for field in ['id','assessmentKey','version','knowledgePointIds','correctOptionIds','type','sourceRefs','stem','scenarioContext']:
            with self.subTest(field=field):
                p=copy.deepcopy(self.p);p['questions'][0][field]='drift';self.assertFalse(in_scope(p))
        p=copy.deepcopy(self.p);p['questions'].reverse();self.assertFalse(in_scope(p))
        p=copy.deepcopy(self.p);p['questions'][0]['options'].reverse();self.assertFalse(in_scope(p))
    def test_body_version_pool_and_unlisted_question_rejected(self):
        p=copy.deepcopy(self.p);p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][0]['text']+='drift';self.assertFalse(in_scope(p))
        p=copy.deepcopy(self.p);p['contentVersion']='drift';self.assertFalse(in_scope(p))
        p=copy.deepcopy(self.p);p['questions'][0]['explanation']+='drift';self.assertFalse(in_scope(p))
    def test_only_allowed_text_fields_changed_and_first_batch_exact(self):
        old=frozen();changed={r['questionId'] for r in SCOPE['questions'] if r['before']!=r['after']}
        for a,b in zip(old['questions'],self.p['questions']):
            with self.subTest(id=a['id']):
                if a['id'] not in changed:self.assertEqual(a,b);continue
                restored=copy.deepcopy(b);restored['explanation']=a['explanation']
                for i,o in enumerate(restored['options']):o['text']=a['options'][i]['text']
                self.assertEqual(a,restored)
        first=json.loads((ROOT/'tools/content_f/batch-repair-scope.json').read_bytes())
        for row in first['questions']:self.assertEqual(row['after'],self.by[row['questionId']])
    def test_optional_decisions_and_retained_escalation(self):
        self.assertEqual(6,list(SCOPE['optionalDecisions'].values()).count('IMPROVE'))
        self.assertEqual('ESCALATE',SCOPE['optionalDecisions']['ha.qt.ch01.002'])
        self.assertEqual('KEEP',SCOPE['optionalDecisions']['ha.qt.ch05.008.f2'])
        self.assertIn('梯度消失',self.by['ha.q.ch03.009.f2']['explanation'])
        self.assertIn('任务难度',next(o['text'] for o in self.by['ha.qt.ch12.007.f2']['options'] if o['id']=='b'))
    def test_current_explanations_match_real_distractors(self):
        for id in ['ha.q.ch13.007.f2','ha.q.ch14.014.f2','ha.q.ch15.003.f2']:self.assertNotIn('颜色',self.by[id]['explanation'])
        q=self.by['ha.qt.ch04.008.f2'];self.assertNotEqual(next(o['text'] for o in q['options'] if o['id']=='c'),next(o['text'] for o in q['options'] if o['id']=='d'))
    def test_no_new_correct_answer_length_cue_heuristic(self):
        for row in SCOPE['questions']:
            q=row['after']
            if q['options']==row['before']['options']:continue
            lens={o['id']:len(re.sub(r'\s','',o['text'])) for o in q['options']}
            self.assertLessEqual(max(lens[i] for i in q['correctOptionIds']),1.3*max(v for i,v in lens.items() if i not in q['correctOptionIds']),q['id'])
