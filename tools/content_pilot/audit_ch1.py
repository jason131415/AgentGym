"""Read-only P6-02C audit. Editorial ratings/coverage require an evidence ledger.

Usage: python -X utf8 -B tools/content_pilot/audit_ch1.py --baseline BASE
  --candidate ASSET --ledger LEDGER --source SOURCE_MD --out-dir FRESH_DIRECTORY
The tool never edits an asset or approves independent/device acceptance.
"""
import argparse, copy, csv, difflib, hashlib, json, math, re, statistics, sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'tools/content_pipeline'))
from canonical import canonical_sha256
from pipeline import read_json
from producer_validator import validate
from provenance import _heading_scopes

def texts(b):
    t=b['type']
    if t in ('paragraph','callout'): return [b['text']]
    if t in ('bullet_list','numbered_list'): return b['items']
    if t=='code': return [b['code']]
    if t=='table': return b['headers']+[c for r in b['rows'] for c in r]
    raise ValueError('unsupported block: '+t)
def measure(blocks):
    body=sum(sum(not c.isspace() for c in t) for b in blocks for t in texts(b))
    prose='\n'.join(t for b in blocks if b['type']!='code' for t in texts(b))
    ranges=[(0x3400,0x4dbf),(0x4e00,0x9fff),(0xf900,0xfaff),(0x20000,0x2fa1f),(0x30000,0x323af)]
    u=sum(any(a<=ord(c)<=z for a,z in ranges) for c in prose)+len(re.findall(r'[A-Za-z][A-Za-z0-9_./+-]*|[0-9]+(?:\.[0-9]+)?',prose))
    l=sum(sum(bool(s.strip()) for s in b['code'].splitlines()) for b in blocks if b['type']=='code')
    return body,u,l
def kps(pack): return [k for c in pack['chapters'] for s in c['sections'] for k in s['knowledgePoints']]
def digest(value): return hashlib.sha256(json.dumps(value,ensure_ascii=False,sort_keys=True,separators=(',',':')).encode()).hexdigest()
def counts(pack):
    ks=kps(pack); cs=[c for k in ks for c in k['cards']]
    return {'chapters':len(pack['chapters']),'sections':sum(len(c['sections']) for c in pack['chapters']),'knowledgePoints':len(ks),'cards':len(cs),'blocks':sum(len(c['blocks']) for c in cs),'questions':len(pack['questions'])}
def run(args):
    out=Path(args.out_dir); out.mkdir(parents=True,exist_ok=False)
    old=read_json(args.baseline); new=read_json(args.candidate); ledger=read_json(args.ledger)
    checks={}; findings=[]; warnings=[]
    def check(name,condition): checks[name]=bool(condition)
    lock=read_json(ROOT/'content-src/hello-agents/source-lock-full.json')
    errors,pipeline_warn=validate(new,lock); findings.extend(errors); warnings.extend(pipeline_warn)
    check('schema_and_business_validator',not errors)
    check('canonical_integrity',new['integrity']['payloadSha256']==canonical_sha256(new))
    check('course_and_assets_unchanged',new['course']==old['course'] and new['assets']==old['assets'])
    check('non_pilot_chapters_exact',new['chapters'][1:]==old['chapters'][1:])
    check('questions_exact_369',new['questions']==old['questions'] and len(new['questions'])==369)
    check('structure_16_78_176_176_369',all(counts(new)[k]==v for k,v in zip(['chapters','sections','knowledgePoints','cards','questions'],[16,78,176,176,369])))
    check('content_version_changed',new['contentVersion']!=old['contentVersion'])
    old_by={k['id']:k for k in kps(old)}; new_by={k['id']:k for k in kps(new)}; ledger_by={r['knowledgePointId']:r for r in ledger}
    pilot=[k for k in kps(new) if k['id'].startswith('ha.ch01.')]
    check('ledger_exact_8',len(ledger)==8 and set(ledger_by)=={k['id'] for k in pilot})
    anchors=[]; rows=[]; paragraphs=[]; core=[]
    for kp in kps(old):
        newer=new_by[kp['id']]
        for a,b in zip(kp['cards'],newer['cards']):
            for i,payload in enumerate(a['blocks']):
                record={'blockId':f"{a['id']}.block.{i:03d}",'oldPayloadHash':digest(payload),'newPayloadHash':digest(b['blocks'][i])}
                record['match']=record['oldPayloadHash']==record['newPayloadHash']; anchors.append(record)
    check('all_461_old_block_payloads',len(anchors)==461 and all(r['match'] for r in anchors))
    stripped=copy.deepcopy(new['chapters'][0])
    for section in stripped['sections']:
        for kp in section['knowledgePoints']:
            frozen=old_by[kp['id']]
            kp['estimatedMinutes']=frozen['estimatedMinutes']
            kp['sourceRefs']=kp['sourceRefs'][:len(frozen['sourceRefs'])]
            for ca,cb in zip(kp['cards'],frozen['cards']): ca['blocks']=ca['blocks'][:len(cb['blocks'])]
    check('chapter1_only_allowed_fields',stripped==old['chapters'][0])
    source=Path(args.source).read_bytes(); blob=hashlib.sha1(b'blob '+str(len(source)).encode()+b'\0'+source).hexdigest()
    check('source_blob',blob=='bcfac6b0112002fbb3dc89eadc925b8f916de18f')
    lines=source.decode('utf-8-sig').splitlines(); scopes=_heading_scopes(lines)
    source_errors=[]; refs_checked=0
    owners=pilot+[q for q in new['questions'] if any(k.startswith('ha.ch01.') for k in q['knowledgePointIds'])]
    for owner in owners:
        for ref in owner['sourceRefs']:
            refs_checked+=1
            start,end=ref.get('lineStart'),ref.get('lineEnd')
            valid=(ref['sourceSha']==blob and ref['path']=='docs/chapter1/第一章 初识智能体.md' and type(start)==int and type(end)==int and 1<=start<=end<=len(lines) and any(a<=start and end<=b for a,b,p in scopes if p==ref['headingPath']))
            if not valid: source_errors.append(owner['id'])
    check('chapter1_source_refs_locations',not source_errors); findings.extend('sourceRef '+i for i in source_errors)
    for kp in pilot:
        frozen=old_by[kp['id']]; l=ledger_by[kp['id']]; blocks=kp['cards'][0]['blocks']; old_blocks=frozen['cards'][0]['blocks']; n_old=len(old_blocks)
        check(kp['id']+'_source_prefix',kp['sourceRefs'][:len(frozen['sourceRefs'])]==frozen['sourceRefs'])
        body,u,cl=measure(blocks); oldbody=measure(old_blocks)[0]
        modules=l['modules']; role={m['role']:m['blockId'] for m in modules}
        codeids=[m['blockId'] for m in modules if m['role']=='code']
        check(kp['id']+'_ledger_positions',all(m['blockId']==f"{kp['cards'][0]['id']}.block.{m['blockIndex']:03d}" for m in modules) and [m['blockIndex'] for m in modules]==list(range(n_old,len(blocks))))
        N=sum(t['independentSteps'] for t in l['thinkingEvidence']); E=math.ceil(u/200+cl/12+0.5*N)
        check(kp['id']+'_reading_estimate',N<=4 and E==kp['estimatedMinutes'] and (body,u,cl)==(l['newBodyChars'],l['proseUnits'],l['nonEmptyCodeLines']))
        low,high=(500,800) if l['depthTier']=='basic' else (800,1500)
        if not low<=u<=high: findings.append(f"{kp['id']}: proseUnits={u} outside {low}..{high}")
        for i,b in enumerate(blocks[n_old:],n_old):
            if b['type']=='code':
                count=sum(bool(t.strip()) for t in b['code'].splitlines())
                if count>40 or any(len(t)>100 for t in b['code'].splitlines()): findings.append(f"{kp['id']} code size {i}")
            if b['type'] in ('paragraph','callout'):
                normalized=re.sub(r'\W','',b['text']); paragraphs.append((f"{kp['cards'][0]['id']}.block.{i:03d}",normalized))
        # These semantic fields are explicit editorial judgments, with block evidence.
        has_example=l['exampleLevel'] in ('short','worked') and any(r in role for r in ('example','case_start'))
        has_code=bool(codeids) and l.get('codeKind') in ('prompt','pseudo','trace','executable')
        has_compare='comparison' in role
        has_misconception=any('误区' in t for b in blocks[n_old:] for t in texts(b))
        has_judgment='judgment' in role
        if l['coreEngineering']: core.append(kp['id'])
        validcp=all(qid in {q['id'] for q in new['questions'] if kp['id'] in q['knowledgePointIds'] and q['reviewStatus']=='reviewed'} for qid in kp['cards'][0]['checkpointQuestionIds'])
        check(kp['id']+'_valid_checkpoint',bool(kp['cards'][0]['checkpointQuestionIds']) and validcp)
        rows.append({'knowledgePointId':kp['id'],'title':kp['title'],'primaryType':l['primaryType'],'depthTier':l['depthTier'],'oldBlocks':n_old,'appendedBlocks':len(blocks)-n_old,'totalBlocks':len(blocks),'oldBodyChars':oldbody,'appendedBodyChars':body-oldbody,'totalBodyChars':body,'proseUnits':u,'nonEmptyCodeLines':cl,'thinkingSteps':N,'oldEstimatedMinutes':frozen['estimatedMinutes'],'estimatedMinutes':E,'example':has_example,'exampleLevel':l['exampleLevel'],'code':has_code,'comparison':has_compare,'misconception':has_misconception,'engineeringJudgment':has_judgment,'grade':l['grade'],'evidence':role,'ratingNature':'editorial self-review; independent acceptance pending'})
    duplicates=[]; similar=[]
    for i,(aid,a) in enumerate(paragraphs):
        for bid,b in paragraphs[i+1:]:
            if a==b: duplicates.append([aid,bid])
            elif min(len(a),len(b))>=40:
                ratio=difflib.SequenceMatcher(None,a,b).ratio()
                if ratio>=0.85: similar.append({'a':aid,'b':bid,'ratio':round(ratio,4)})
    check('no_duplicate_paragraphs',not duplicates)
    if similar: warnings.append('high similarity paragraphs require editorial review')
    coverage={key:{'count':sum(r[key] for r in rows),'total':8} for key in ['example','code','comparison','misconception','engineeringJudgment']}
    coverage['checkpoint']={'count':sum(checks[k['id']+'_valid_checkpoint'] for k in pilot),'total':8}
    coverage['coreCode']={'count':sum(r['code'] for r in rows if r['knowledgePointId'] in core),'total':len(core),'ids':core}
    coverage['misconceptionOrJudgment']={'count':sum(r['misconception'] or r['engineeringJudgment'] for r in rows),'total':8}
    check('example_8_of_8',coverage['example']['count']==8)
    check('code_at_least_3_and_core_2_of_2',coverage['code']['count']>=3 and coverage['coreCode']['count']==2 and len(core)==2)
    check('grades_A_or_B',all(r['grade'] in ('A','B') for r in rows))
    check('no_length_failures',not findings)
    report={'status':'PASS' if all(checks.values()) and not findings else 'FAIL','checks':checks,'baselineCounts':counts(old),'candidateCounts':counts(new),'rows':rows,'coverage':coverage,'oldAnchorMatches':sum(r['match'] for r in anchors),'sourceRefsChecked':refs_checked,'duplicates':duplicates,'highSimilarityCandidates':similar,'findings':findings,'warnings':warnings,'medianEstimatedMinutes':statistics.median(r['estimatedMinutes'] for r in rows),'readingFormula':'proseUnits/200 + nonEmptyCodeLines/12 + 0.5*N; ceil; not empirical reading time','semanticReview':'Primary agent review of roles and cited blocks; no automatic keyword grade or independent acceptance','candidateFileSha256':hashlib.sha256(Path(args.candidate).read_bytes()).hexdigest()}
    (out/'AgentGym_V1.2_P6-02C_Content_Audit.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    (out/'old-anchor-payload-hashes.json').write_text(json.dumps(anchors,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    flat=[{k:v for k,v in r.items() if k!='evidence'} for r in rows]
    with (out/'AgentGym_V1.2_P6-02C_Content_Audit.csv').open('w',encoding='utf-8-sig',newline='') as f:
        writer=csv.DictWriter(f,fieldnames=list(flat[0])); writer.writeheader(); writer.writerows(flat)
    print(json.dumps({k:report[k] for k in ['status','coverage','medianEstimatedMinutes','findings','warnings']},ensure_ascii=False))
    return 0 if report['status']=='PASS' else 1
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    for key in ['baseline','candidate','ledger','source','out-dir']: parser.add_argument('--'+key,required=True)
    raise SystemExit(run(parser.parse_args()))
