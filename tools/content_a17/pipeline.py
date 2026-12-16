"""A17 append-only delta over the exact accepted F authoring chain."""
import argparse, copy, hashlib, importlib.util, json, math, re, sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'tools/content_pipeline'))
from canonical import canonical_sha256
from producer_validator import validate
F=ROOT/'app/src/androidTest/assets/p6-02f/f-question2-parent.json'
AUTHOR=ROOT/'content-src/hello-agents/repairs/p6-02g-a17-worked-v1.json'
RAW='5b0ab11dda2cbceadfe89b34aabf92e94e91fc0a6b3371e7860754bd6262dbc6'
CANON='00faa4c8295069922d2074a881ff9378481a33ce5027ce8c97f25aed90514068'
VERSION='3.0+5caceca4e4c9.p6-02g-a17-worked1'
KP='ha.ch03.s02.kp01'
def encoded(p):return (json.dumps(p,ensure_ascii=False,indent=2,allow_nan=False)+'\n').encode('utf-8')
def sha(b):return hashlib.sha256(b).hexdigest()
def kps(p):return [k for c in p['chapters'] for s in c['sections'] for k in s['knowledgePoints']]
def target(p):return next(k for k in kps(p) if k['id']==KP)
def parent():
 raw=F.read_bytes()
 if sha(raw)!=RAW:raise ValueError('F fixture raw identity')
 p=json.loads(raw)
 if canonical_sha256(p)!=CANON or p['integrity']['payloadSha256']!=CANON:raise ValueError('F canonical identity')
 spec=importlib.util.spec_from_file_location('f_parent_pipeline',ROOT/'tools/content_f/pipeline.py');mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod)
 if mod.encoded(mod.build()[0])!=raw:raise ValueError('F authoring chain does not reproduce exact Git parent')
 if len(kps(p))!=176 or len(p['questions'])!=369 or len(target(p)['cards'][0]['blocks'])!=13:raise ValueError('parent inventory')
 return p
def units(blocks):
 def texts(b):
  if b['type']=='code':return []
  return ([b['text']] if 'text' in b else [])+b.get('items',[])+b.get('headers',[])+[x for row in b.get('rows',[]) for x in row]
 u=sum(sum('\u3400'<=c<='\u4dbf' or '\u4e00'<=c<='\u9fff' or '\uf900'<=c<='\ufaff' or '\U00020000'<=c<='\U0002fa1f' or '\U00030000'<=c<='\U000323af' for c in t)+len(re.findall(r'[A-Za-z][A-Za-z0-9_./+-]*|[0-9]+(?:\.[0-9]+)?',t)) for b in blocks for t in texts(b))
 l=sum(sum(bool(x.strip()) for x in b['code'].splitlines()) for b in blocks if b['type']=='code')
 return u,l
def build():
 p=parent();a=json.loads(AUTHOR.read_bytes())
 if a['baseRawSha256']!=RAW or a['parentCanonicalSha256']!=CANON or a['knowledgePointId']!=KP or a['N']!=2:raise ValueError('author scope identity')
 if a['originKind']!='original_teaching' or a['resultNature']!='hypothetical_editorial_expected_result_not_model_run' or a['supportingRefIndexes']!=[]:raise ValueError('author provenance')
 blocks=a['appendedBlocks']
 if len(blocks)!=4 or [b['type'] for b in blocks]!=['paragraph','numbered_list','code','callout']:raise ValueError('exact four blocks required')
 # Bind the approved delta, not an arbitrary edited source claiming the same version.
 if sha(encoded(blocks))!='e0e88e04933f1a237ef7a13c4027aa31ae083f508b1c655df5e48244b8524a5e':raise ValueError('approved appended payload changed')
 t=target(p);t['cards'][0]['blocks'].extend(copy.deepcopy(blocks))
 u,l=units(t['cards'][0]['blocks']);e=math.ceil(u/200+l/12+.5*2)
 if (u,l,e)!=(1467,14,10):raise ValueError(('reading estimate',u,l,e))
 t['estimatedMinutes']=e;p['contentVersion']=VERSION;p['integrity']['payloadSha256']=canonical_sha256(p)
 errors,warnings=validate(p,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_bytes()))
 if errors:raise ValueError(errors)
 return p,warnings
def verify(candidate):
 expected,_=build()
 if candidate!=expected:raise ValueError('candidate differs from exact authorized append-only delta')
 p=parent();restored=copy.deepcopy(candidate)
 t=target(restored);t['cards'][0]['blocks']=t['cards'][0]['blocks'][:13];t['estimatedMinutes']=7
 restored['contentVersion']=p['contentVersion'];restored['integrity']=p['integrity']
 if restored!=p:raise ValueError('old complete objects changed')
 return dict(status='PASS',oldBlocks=2223,newBlocks=2227,unchangedKps=175,questions=369,canonical=candidate['integrity']['payloadSha256'],rawSha256=sha(encoded(candidate)),U=1467,L=14,N=2,E=10)
if __name__=='__main__':
 ap=argparse.ArgumentParser();ap.add_argument('command',choices=['build','verify']);ap.add_argument('--out',required=True);ap.add_argument('--asset');args=ap.parse_args()
 if args.command=='build':
  p,w=build();verify(p);Path(args.out).write_bytes(encoded(p));print(json.dumps(dict(verify(p),producerWarnings=len(w))))
 else:
  r=verify(json.loads(Path(args.asset).read_bytes()));Path(args.out).write_text(json.dumps(r,indent=2)+'\n',encoding='utf-8');print(r)
