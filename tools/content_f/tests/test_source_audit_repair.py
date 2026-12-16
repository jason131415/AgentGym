"""Explicit source-audit boundary; no new semantic acceptance or global grading."""
import collections,copy,hashlib,json,sys,unittest,zipfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools/content_f'))
from pipeline import build,encoded
SCOPE=json.loads((ROOT/'tools/content_f/source-audit-repair-scope.json').read_bytes())

def frozen():
    with zipfile.ZipFile(ROOT/'app/src/androidTest/assets/p6-02f/source-audit-baseline.zip') as z:
        raw=z.read('source-audit.json');ledger=z.read('editorial-decisions.json')
    if hashlib.sha256(raw).hexdigest()!=SCOPE['baselineRawSha256']:raise ValueError('untrusted candidate input')
    if hashlib.sha256(ledger).hexdigest()!=SCOPE['baselineLedgerRawSha256']:raise ValueError('untrusted authoring input')
    return json.loads(raw),json.loads(ledger)

def authorized(pack,ledger):
    expected,authoring=frozen()
    by={q['id']:q for q in expected['questions']}
    for row in SCOPE['rows']:
        q=by[row['questionId']];edit=authoring['edits'][q['assessmentKey']]
        if row['changedField']=='level':edit['level']=row['after']
        else:q['explanation']=row['after'];edit['explanation']=row['after']
    expected['integrity']=pack['integrity']
    return pack==expected and ledger==authoring

class SourceAuditRepairGuardTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.pack=build()[0]
        cls.ledger=json.loads((ROOT/'tools/content_f/editorial-decisions.json').read_bytes())
    def test_exact_19_levels_four_explanations_and_runtime_rebuild(self):
        self.assertTrue(authorized(self.pack,self.ledger))
        self.assertEqual(encoded(self.pack),(ROOT/'app/src/androidTest/assets/p6-02f/f-question2-parent.json').read_bytes())
        self.assertEqual(19,sum(r['changedField']=='level' for r in SCOPE['rows']))
        self.assertEqual(4,sum(r['changedField']=='explanation' for r in SCOPE['rows']))
    def test_all_runtime_fields_other_than_four_explanations_frozen(self):
        old,_=frozen();allowed={r['questionId'] for r in SCOPE['rows'] if r['changedField']=='explanation'}
        changed=[]
        for a,b in zip(old['questions'],self.pack['questions']):
            if a!=b:
                changed.append(a['id']);restored=copy.deepcopy(b);restored['explanation']=a['explanation'];self.assertEqual(a,restored)
        self.assertEqual(allowed,set(changed));self.assertEqual(old['chapters'],self.pack['chapters'])
    def test_identity_answers_options_source_body_and_unlisted_edits_rejected(self):
        for field in ['id','assessmentKey','version','type','knowledgePointIds','correctOptionIds','options','sourceRefs','stem','scenarioContext']:
            with self.subTest(field=field):
                p=copy.deepcopy(self.pack);next(q for q in p['questions'] if q['id']=='ha.q.ch15.004.f2')[field]='drift';self.assertFalse(authorized(p,self.ledger))
        p=copy.deepcopy(self.pack);p['questions'][0]['explanation']+='drift';self.assertFalse(authorized(p,self.ledger))
        p=copy.deepcopy(self.pack);p['questions'].reverse();self.assertFalse(authorized(p,self.ledger))
        p=copy.deepcopy(self.pack);p['chapters'][0]['sections'][0]['knowledgePoints'][0]['cards'][0]['blocks'][0]['text']+='drift';self.assertFalse(authorized(p,self.ledger))
    def test_immutable_baseline_levels_and_other_authoring_fields_rejected(self):
        for target,field in [('baselineLevels','ha.q.ch02.003'),('edits','ha.q.ch01.001')]:
            ledger=copy.deepcopy(self.ledger)
            if target=='baselineLevels':ledger[target][field]='L2'
            else:ledger[target][field]['level']='L1'
            self.assertFalse(authorized(self.pack,ledger))
        ledger=copy.deepcopy(self.ledger);ledger['edits']['ha.q.ch02.003']['stem']+='drift';self.assertFalse(authorized(self.pack,ledger))
    def test_regression_to_each_old_level_or_explanation_rejected(self):
        for row in SCOPE['rows']:
            with self.subTest(id=row['questionId']):
                p=copy.deepcopy(self.pack);ledger=copy.deepcopy(self.ledger);key=row['runtimeQuestionBefore']['assessmentKey']
                ledger['edits'][key][row['changedField']]=row['before']
                if row['changedField']=='explanation':next(q for q in p['questions'] if q['id']==row['questionId'])['explanation']=row['before']
                self.assertFalse(authorized(p,ledger))
    def test_conditional_pool_counts_keep_unknown_in_denominator(self):
        cp={i for c in self.pack['chapters'] for s in c['sections'] for k in s['knowledgePoints'] for a in k['cards'] for i in a['checkpointQuestionIds']}
        ct={i for c in self.pack['chapters'] for i in c['chapterTestQuestionIds']}
        by={q['id']:q for q in self.pack['questions']}
        for ids,total,advanced,threshold in [(cp,209,148,.4),(ct,160,125,.6),(cp|ct,369,273,.45)]:
            counts=collections.Counter(self.ledger['edits'].get(by[i].get('assessmentKey',i),{}).get('level',self.ledger['baselineLevels'].get(by[i].get('assessmentKey',i),'Unknown')) for i in ids)
            self.assertEqual(total,sum(counts.values()));self.assertEqual(0,counts['Unknown'])
            self.assertEqual(advanced,counts['L3']+counts['L4']);self.assertGreaterEqual(advanced/total,threshold)
