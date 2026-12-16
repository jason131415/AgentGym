"""Two-KP extension of the byte-exact verified MC candidate; all prior sources immutable."""
import argparse,copy,hashlib,importlib.util,json,math,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'tools/content_must_code'))
spec=importlib.util.spec_from_file_location('frozen_mc_pipeline',ROOT/'tools/content_must_code/pipeline.py')
mc=importlib.util.module_from_spec(spec);spec.loader.exec_module(mc)
AUTHOR=ROOT/'content-src/hello-agents/repairs/p6-02g-final2-v1.json'
PARENT=ROOT/'app/src/androidTest/assets/p6-02g/must-code-final-parent.json'
RAW='f1743e8cec5c0717bf99ea940b07ae8975ebb1a092ce060391b169e9a4cd9df0'
CANON='3f6aa3946a16c46307ef5d7a51c7295308244a76a263f8943a116b333e1349a2'
VERSION='3.0+5caceca4e4c9.p6-02g-final2-closure1'
IDS={'ha.ch05.s02.kp01','ha.ch12.s02.kp03'}
encoded=mc.encoded;sha=mc.sha;points=mc.points
def parent():
    raw=PARENT.read_bytes();assert sha(raw)==RAW
    p=json.loads(raw);assert mc.canonical_sha256(p)==CANON==p['integrity']['payloadSha256']
    assert encoded(mc.build(6)[0])==raw,'Existing MC author chain not exact'
    return p
def build():
    a=json.loads(AUTHOR.read_bytes());assert (a['parentRawSha256'],a['parentCanonicalSha256'],a['contentVersion'])==(RAW,CANON,VERSION)
    assert {x['knowledgePointId'] for x in a['rows']}==IDS and len(a['rows'])==2
    p=parent();old=copy.deepcopy(p);ks={k['id']:k for k in points(p)};measurements=[]
    for row in a['rows']:
        id=row['knowledgePointId'];k=ks[id];assert row['originKind']=='original_teaching' and row['supportingRefIndexes']==[]
        assert row['N']==2 and row['cardId']==k['cards'][0]['id'] and len(k['cards'])==1
        assert row['oldBlockCount']==len(k['cards'][0]['blocks'])==({'ha.ch05.s02.kp01':14,'ha.ch12.s02.kp03':17}[id])
        new=row['appendedBlocks'];assert [b['type'] for b in new]==(['paragraph','table','numbered_list'] if id.endswith('ch05.s02.kp01') else ['paragraph','table','code','paragraph'])
        for b in new:
            if b['type']=='code':
                import ast
                ast.parse(b['code']);assert max(map(len,b['code'].splitlines()))<=100
                assert sum(bool(s.strip()) for s in b['code'].splitlines())<=25
        k['cards'][0]['blocks']+=copy.deepcopy(new)
        u,l=mc.units(k['cards'][0]['blocks']);t=u/200+l/12+.5*row['N'];assert t<=30
        minutes=min(30,max(1,math.ceil(t)));k['estimatedMinutes']=minutes
        measurements.append(dict(id=id,U=u,L=l,N=row['N'],T=t,E=minutes,oldBlockCount=row['oldBlockCount'],appendCount=len(new),mappedBlocks=[f"{row['cardId']}.block.{i:03d}" for i in range(row['oldBlockCount'],row['oldBlockCount']+len(new))]))
    p['contentVersion']=VERSION;p['integrity']['payloadSha256']=mc.canonical_sha256(p)
    errors,warnings=mc.validate(p,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_bytes()));assert not errors,errors
    restored=copy.deepcopy(p);oldks={k['id']:k for k in points(old)}
    for k in points(restored):
        if k['id'] in IDS:
            before=oldks[k['id']];k['cards'][0]['blocks']=k['cards'][0]['blocks'][:len(before['cards'][0]['blocks'])];k['estimatedMinutes']=before['estimatedMinutes']
    restored['contentVersion']=old['contentVersion'];restored['integrity']=old['integrity'];assert restored==old
    assert p['questions']==old['questions'] and len(p['questions'])==369
    return p,dict(status='PASS_EXACT_EXTENSION',parentRawSha256=RAW,parentCanonical=CANON,rawSha256=sha(encoded(p)),canonical=p['integrity']['payloadSha256'],contentVersion=VERSION,oldBlocks=2417,newBlocks=2424,unchangedKps=174,questions=369,measurements=measurements,producerWarnings=warnings)
if __name__=='__main__':
    ap=argparse.ArgumentParser();ap.add_argument('command',choices=['build','verify']);ap.add_argument('--out',required=True);ap.add_argument('--asset');args=ap.parse_args();p,r=build()
    if args.command=='build':Path(args.out).write_bytes(encoded(p))
    else:assert json.loads(Path(args.asset).read_bytes())==p;Path(args.out).write_bytes(encoded(r))
    print(json.dumps(r))
