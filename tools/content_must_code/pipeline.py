"""Bounded append-only author mapping over the verified, immutable D2 candidate."""
import argparse, ast, copy, hashlib, importlib.util, json, math, sys
from pathlib import Path
ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT/'tools/content_pipeline'))
from canonical import canonical_sha256
from producer_validator import validate
spec=importlib.util.spec_from_file_location('a17_reading_units',ROOT/'tools/content_a17/pipeline.py')
reading=importlib.util.module_from_spec(spec);spec.loader.exec_module(reading)
units=reading.units
PARENT = ROOT/'app/src/androidTest/assets/p6-02g/d2-budget-parent.json'
AUTHOR = ROOT/'content-src/hello-agents/repairs/p6-02g-must-code-v1.json'
FIXTURES = Path(__file__).resolve().parent / 'fixtures'
BASE = FIXTURES
RAW = '463d42f76352af3ba79b3f48da46f2a7d59c13c4314543cdb14e023f653b0dd5'
CANON = '73a59b2e798173002b8bb1b736ed74107598c244280fc3328566ef0e0190190a'
def encoded(p): return (json.dumps(p,ensure_ascii=False,indent=2,allow_nan=False)+'\n').encode('utf-8')
def sha(b): return hashlib.sha256(b).hexdigest()
def points(p): return [k for c in p['chapters'] for s in c['sections'] for k in s['knowledgePoints']]
def parent():
    raw=PARENT.read_bytes(); assert sha(raw)==RAW, 'D2 parent bytes changed'
    p=json.loads(raw); assert canonical_sha256(p)==CANON==p['integrity']['payloadSha256']
    return p
def missing():
    e=json.loads((BASE/'must-code-evaluation.json').read_bytes())
    return {x['id'] for x in e['rows'] if x['mustCode'] and x['status']!='QUALIFIED'}
def author_modules():
    result=[]
    for n in range(1,7):
        f=Path(__file__).with_name(f'author_batch{n}.py')
        if f.exists():
            spec=importlib.util.spec_from_file_location(f'author_batch{n}',f)
            mod=importlib.util.module_from_spec(spec); spec.loader.exec_module(mod)
            for x in mod.rows(): result.append(dict(x,batch=n))
    return result
def generate_author(write=True):
    p=parent(); ks={k['id']:k for k in points(p)}; goals={x['id']:x for x in json.loads((BASE/'must-code-authority-v1.1.json').read_bytes())['rows']}
    source=author_modules(); ids=[x['id'] for x in source]
    assert len(ids)==len(set(ids)) and set(ids)<=missing()
    rows=[]
    gates=json.loads((FIXTURES/'content-gate-current-decisions.json').read_bytes())
    ns={x['id']:2 for x in gates['kp176']}
    ns.update({x['id']:x['N'] for x in gates['joint96']})
    for id in ['ha.ch05.s04.kp01','ha.ch06.s01.kp01','ha.ch06.s02.kp01','ha.ch06.s04.kp01','ha.ch07.s01.kp02','ha.ch08.s03.kp01','ha.ch08.s03.kp03']:
        ns[id]=1
    for x in source:
        k=ks[x['id']]; blocks=k['cards'][0]['blocks']; start=len(blocks)
        new=[{'type':'paragraph','text':x['before']},{'type':'code','language':x['language'],'code':x['code']},{'type':'paragraph','text':x['after']}]
        lines=sum(bool(s.strip()) for s in x['code'].splitlines()); assert 5<=lines<=25
        assert max(map(len,x['code'].splitlines()))<=100
        if x['language']=='python': ast.parse(x['code'])
        if x['language']=='json': json.loads(x['code'])
        # Inherited N is determined from explicit old tasks; the append adds no exercise.
        tasks=[(i,b) for i,b in enumerate(blocks) if any(t in b.get('text','') for t in ['自检','检查自己','请判断','请比较'])]
        rows.append(dict(knowledgePointId=k['id'],title=k['title'],learningGoal=k['summary'],
          classificationReason=goals[k['id']]['reason'],batch=x['batch'],codeKind=x['kind'],
          fragmentType={'python':'Python纯函数','json':'JSON教学契约'}.get(x['language'],{'prompt':'Prompt','trace':'协议轨迹'}.get(x['kind'],'伪代码/接口契约')),
          gapReason='基线缺少支持该目标的可解释code片段；现有叙述/列表/表格不计实现覆盖',
          parentKpSha256=sha(encoded(k)),oldBlockCount=start,cardId=k['cards'][0]['id'],
          mappedBlocks=[f"{k['cards'][0]['id']}.block.{i:03d}" for i in range(start,start+3)],
          originKind='original_teaching',supportingRefIndexes=[],preservedSourceRefs=k['sourceRefs'],
          resultNature='hypothetical_expected_result_not_live_model_or_service_run',
          authorSource=f"tools/content_must_code/author_batch{x['batch']}.py",N=ns[k['id']],
          thinkingEvidence=[f"{k['cards'][0]['id']}.block.{i:03d}" for i in range(start-2,start)],
          thinkingDecision='Existing explicit exercises only; joint96 inherits scoped N. Seven early single diagnosis/contract exercises count as one. New explanatory steps and code add no N.',appendedBlocks=new))
    a=dict(task='P6-02G-MUST-CODE-REMEDIATION',date='2026-10-14',parentRawSha256=RAW,parentCanonicalSha256=CANON,allowedIds=sorted(missing()),rows=rows)
    if write: AUTHOR.write_bytes(encoded(a))
    return a
def build(batch=6):
    a=json.loads(AUTHOR.read_bytes());assert (a['parentRawSha256'],a['parentCanonicalSha256'])==(RAW,CANON)
    assert a==generate_author(write=False), 'Author sidecar differs from actual source mapping'
    assert set(a['allowedIds'])==missing() and len(missing())==62
    p=parent();ks={k['id']:k for k in points(p)}; measurements=[];seen=set()
    # Baseline N is read from its inherited gate evidence, never inferred from step count.
    gates=json.loads((FIXTURES/'content-gate-current-decisions.json').read_bytes())
    for row in a['rows']:
        if row['batch']>batch: continue
        id=row['knowledgePointId'];assert id in missing() and id not in seen;seen.add(id)
        k=ks[id];assert sha(encoded(k))==row['parentKpSha256'];assert row['preservedSourceRefs']==k['sourceRefs']
        assert row['originKind']=='original_teaching' and row['supportingRefIndexes']==[]
        assert len(k['cards'])==1 and k['cards'][0]['id']==row['cardId']
        assert len(k['cards'][0]['blocks'])==row['oldBlockCount']
        k['cards'][0]['blocks']+=copy.deepcopy(row['appendedBlocks'])
        u,l=units(k['cards'][0]['blocks']);n=row['N'];minutes=min(30,max(1,math.ceil(u/200+l/12+.5*n)))
        k['estimatedMinutes']=minutes
        measurements.append(dict(id=id,batch=row['batch'],U=u,L=l,N=n,E=minutes,oldBlockCount=row['oldBlockCount'],mappedBlocks=row['mappedBlocks']))
    p['contentVersion']='3.0+5caceca4e4c9.p6-02g-must-code1'+(f'.batch{batch}' if batch<6 else '')
    p['integrity']['payloadSha256']=canonical_sha256(p)
    errors,warnings=validate(p,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_bytes()))
    assert not errors,errors
    restored=copy.deepcopy(p);old=parent(); oks={k['id']:k for k in points(old)}
    for k in points(restored):
        if k['id'] in seen:
            k['cards'][0]['blocks']=k['cards'][0]['blocks'][:len(oks[k['id']]['cards'][0]['blocks'])]
            k['estimatedMinutes']=oks[k['id']]['estimatedMinutes']
    restored['contentVersion']=old['contentVersion'];restored['integrity']=old['integrity']
    assert restored==old,'Legacy complete object changed'
    assert p['questions']==old['questions'] and len(p['questions'])==369
    report=dict(status='PASS',batch=batch,repaired=len(seen),mustDenominator=138,qualified=76+len(seen),
      parentRawSha256=RAW,canonical=p['integrity']['payloadSha256'],rawSha256=sha(encoded(p)),
      contentVersion=p['contentVersion'],oldBlocks=2231,newBlocks=2231+3*len(seen),producerWarnings=warnings,
      measurements=measurements,scope='Exact append delta, complete parent restoration, syntax and producer; semantic author review is separately recorded')
    return p,report
if __name__=='__main__':
    ap=argparse.ArgumentParser();ap.add_argument('command',choices=['author','build','verify']);ap.add_argument('--batch',type=int,default=6);ap.add_argument('--out');ap.add_argument('--asset');a=ap.parse_args()
    if a.command=='author': print('Author rows',len(generate_author()['rows']))
    else:
        p,report=build(a.batch)
        if a.command=='build':Path(a.out).write_bytes(encoded(p))
        else: assert json.loads(Path(a.asset).read_bytes())==p;Path(a.out).write_bytes(encoded(report))
        print(json.dumps({k:v for k,v in report.items() if k not in ('measurements','producerWarnings')}))
