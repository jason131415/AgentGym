"""Rebuild Question 2.0 from the exact accepted E4/F0A payload and explicit edits."""
import argparse,copy,hashlib,json,sys,zipfile,collections,re
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; HERE=Path(__file__).parent
sys.path.insert(0,str(ROOT/'tools/content_pipeline'))
from canonical import canonical_sha256
from producer_validator import validate
BASE_SHA='7e4e8da59b21314198c77b798ad0db93dffcb339354078deb898253c17c4aad9'
VERSION='3.0+5caceca4e4c9.p6-02f-question2'
def baseline():
 with zipfile.ZipFile(HERE/'e4-baseline.zip') as z:raw=z.read('e4.json')
 if hashlib.sha256(raw).hexdigest()!=BASE_SHA:raise ValueError('untrusted E4/F0A baseline')
 return json.loads(raw)
def encoded(p):return (json.dumps(p,ensure_ascii=False,indent=2,allow_nan=False)+'\n').encode('utf-8')
def build():
 p=baseline();decisions=json.loads((HERE/'editorial-decisions.json').read_text('utf-8'));edits=decisions['edits']
 expected={q['id'] for q in p['questions']}
 if set(decisions['baselineLevels'])!=expected or not set(edits)<=expected:raise ValueError('editorial inventory incomplete')
 changed={id:id+'.f2' for id in edits};position=collections.Counter()
 for q in p['questions']:
  old=q['id'];e=edits.get(old)
  if e is None:continue
  q['id']=changed[old];q['assessmentKey']=old;q['version']=q.get('version',1)+1
  for field in ('stem','options','correctOptionIds','explanation'):q[field]=copy.deepcopy(e[field])
  if e['scenarioContext'] is None:q.pop('scenarioContext',None)
  else:q['scenarioContext']=e['scenarioContext']
  q['reviewedBy']='Codex P6-02F editorial review; independent acceptance pending'
  # This affects presentation only; meaning and correct IDs travel with each option.
  if len(q['correctOptionIds'])==1 and len(q['options'])>2:
   group=('chapter_test' if old.startswith('ha.qt.') else 'checkpoint',len(q['options']))
   target=position[group]%len(q['options']);position[group]+=1
   current=next(i for i,o in enumerate(q['options']) if o['id'] in q['correctOptionIds']);shift=(current-target)%len(q['options'])
   q['options']=q['options'][shift:]+q['options'][:shift]
 for c in p['chapters']:
  c['chapterTestQuestionIds']=[changed.get(id,id) for id in c['chapterTestQuestionIds']]
  for s in c['sections']:
   for k in s['knowledgePoints']:
    for ca in k['cards']:ca['checkpointQuestionIds']=[changed.get(id,id) for id in ca['checkpointQuestionIds']]
 p['contentVersion']=VERSION;p['integrity']['payloadSha256']=canonical_sha256(p)
 errors,warnings=validate(p,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_text('utf-8')))
 if errors:raise ValueError(errors)
 return p,changed,warnings
def protection(p):
 b=baseline();expected,mapping,_=build();checks={}
 def chk(k,v):checks[k]=bool(v)
 chk('exact_reproducible_authoring',p==expected)
 restored=copy.deepcopy(p['chapters']);inverse={v:k for k,v in mapping.items()}
 for c in restored:
  c['chapterTestQuestionIds']=[inverse.get(id,id) for id in c['chapterTestQuestionIds']]
  for s in c['sections']:
   for k in s['knowledgePoints']:
    for ca in k['cards']:ca['checkpointQuestionIds']=[inverse.get(id,id) for id in ca['checkpointQuestionIds']]
 chk('all_176_kp_2223_blocks_and_metadata_exact',restored==b['chapters'])
 for field in ('schemaVersion','packageId','generatedAt','course','assets'):chk(field+'_exact',p[field]==b[field])
 chk('canonical_integrity',p['integrity']['payloadSha256']==canonical_sha256(p))
 chk('expected_contentVersion',p['contentVersion']==VERSION)
 qby={q['id']:q for q in p['questions']};cp={id for c in p['chapters'] for s in c['sections'] for k in s['knowledgePoints'] for ca in k['cards'] for id in ca['checkpointQuestionIds']};ct={id for c in p['chapters'] for id in c['chapterTestQuestionIds']}
 chk('369_unique_questions',len(qby)==len(p['questions'])==369)
 chk('209_160_disjoint_complete_pools',len(cp)==209 and len(ct)==160 and not(cp&ct) and cp|ct==set(qby))
 for old,q in zip(b['questions'],p['questions']):
  chk(old['id']+'_target_and_sources',q['knowledgePointIds']==old['knowledgePointIds'] and q['sourceRefs']==old['sourceRefs'])
  chk(old['id']+'_identity',q['id']==mapping.get(old['id'],old['id']) and q.get('assessmentKey',q['id'])==old['id'])
  chk(old['id']+'_unchanged_or_versioned',q==old if old['id'] not in mapping else q['version']==old.get('version',1)+1)
 keys=[q.get('assessmentKey',q['id']) for q in p['questions'] if q['id'] in cp]
 chk('one_current_checkpoint_per_lineage',len(keys)==len(set(keys))==209)
 return {'status':'PASS' if all(checks.values()) else 'FAIL','checks':checks,'replacementCount':len(mapping),'retainedCount':369-len(mapping),'historicalReferences':'New IDs in current mapping only; original IDs remain in immutable histories and permanent lineage registry','architectureModified':False}
if __name__=='__main__':
 ap=argparse.ArgumentParser();ap.add_argument('command',choices=['build','verify']);ap.add_argument('--out',required=True);ap.add_argument('--asset');args=ap.parse_args()
 if args.command=='build':
  p,m,w=build();Path(args.out).write_bytes(encoded(p));print(json.dumps({'questions':369,'replacements':len(m),'canonical':p['integrity']['payloadSha256'],'warnings':w}))
 else:
  report=protection(json.loads(Path(args.asset).read_text('utf-8')));Path(args.out).write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n','utf-8');print(report['status']);sys.exit(report['status']!='PASS')
