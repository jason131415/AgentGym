"""E4 scope, E3-prefix compatibility and editorial evidence audit.

Semantic grades require a reviewed ledger; similarity only emits warnings.
The accepted annotation_guard/guard.py is neither imported nor altered here.
"""
import argparse, collections, copy, csv, difflib, hashlib, json, math, re, statistics, sys, unicodedata
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'tools/content_pilot'))
from audit_ch1 import measure, texts, counts
sys.path.insert(0,str(ROOT/'tools/content_pipeline'))
from canonical import canonical_sha256
from producer_validator import validate, SUPPORTED_BLOCKS
from provenance import _heading_scopes
BASELINE_OBJECT_SHA='42532c17cfa502c552b0044f62f9be87a5144b18988d52ff2950b678a1db0d4e'
E3_SHA='69b2713385d5323366e395fc9125a1e9ef5f040b71c001443218720f86f0438d'
E3_HEAD='cd42da16a52d061e0adf39300385af8cb89eea86'
SCOPE={'ha.ch13','ha.ch14','ha.ch15','ha.ch16'}
VERSION='3.0+5caceca4e4c9.p6-02e4-ch13-ch16'
def digest(v):
    return hashlib.sha256(json.dumps(v,ensure_ascii=False,sort_keys=True,separators=(',',':'),allow_nan=False).encode()).hexdigest()
def points(p): return [k for c in p['chapters'] for s in c['sections'] for k in s['knowledgePoints']]
def structural(p):
    v=copy.deepcopy(p['chapters'])
    for c in v:
        for s in c['sections']:
            for k in s['knowledgePoints']:
                k.pop('estimatedMinutes'); k.pop('sourceRefs')
                for ca in k['cards']: ca.pop('blocks')
    return v
def fingerprint(p):
    return {'e3Head':E3_HEAD,'e3FileSha256':E3_SHA,'e3ContentVersion':p['contentVersion'],'counts':counts(p),
      'rootFrozenSha256':digest({k:v for k,v in p.items() if k not in ('chapters','contentVersion','integrity')}),
      'integrityMetadata':{k:v for k,v in p['integrity'].items() if k!='payloadSha256'},
      'structureSha256':digest(structural(p)), 'questionsSha256':digest(p['questions']),
      'chapterSha256':{c['id']:digest(c) for c in p['chapters']},
      'kps':{k['id']:{'sourceRefs':k['sourceRefs'],'minutes':k['estimatedMinutes'],
        'cards':{ca['id']:[digest(b) for b in ca['blocks']] for ca in k['cards']}} for k in points(p)}}
def compatibility(new,base):
    checks={}; anchors=[]; problems=[]
    def check(name,v): checks[name]=bool(v)
    check('immutable_manifest',digest(base)==BASELINE_OBJECT_SHA)
    check('baseline_provenance',base['e3Head']==E3_HEAD and base['e3FileSha256']==E3_SHA)
    check('structure_ids_parents_order_and_metadata_exact',digest(structural(new))==base['structureSha256'])
    check('all_369_questions_exact',digest(new['questions'])==base['questionsSha256'] and len(new['questions'])==369)
    check('non_scope_root_fields_exact',digest({k:v for k,v in new.items() if k not in ('chapters','contentVersion','integrity')})==base['rootFrozenSha256'])
    check('integrity_metadata_exact',{k:v for k,v in new['integrity'].items() if k!='payloadSha256'}==base['integrityMetadata'])
    expected=base['counts']; actual=counts(new)
    check('structure_16_78_176_176_369',all(actual[k]==expected[k] for k in ['chapters','sections','knowledgePoints','cards','questions']))
    for c in new['chapters']:
        if c['id'] not in SCOPE: check(c['id']+'_exact_vs_e3',digest(c)==base['chapterSha256'].get(c['id']))
    for k in points(new):
        old=base['kps'].get(k['id'])
        if old is None: problems.append('unknown KP '+k['id']); continue
        check(k['id']+'_sourceRef_prefix',k['sourceRefs'][:len(old['sourceRefs'])]==old['sourceRefs'])
        for ca in k['cards']:
            frozen=old['cards'].get(ca['id'])
            if frozen is None: problems.append('unknown card '+ca['id']); continue
            check(ca['id']+'_not_shorter',len(ca['blocks'])>=len(frozen))
            for i,h in enumerate(frozen):
                now=digest(ca['blocks'][i]) if i<len(ca['blocks']) else None
                anchors.append({'knowledgePointId':k['id'],'cardId':ca['id'],'blockIndex':i,'blockId':f"{ca['id']}.block.{i:03d}",'oldPayloadSha256':h,'newPayloadSha256':now,'match':h==now})
    check('all_1690_e3_payloads_at_old_index',len(anchors)==1690 and all(a['match'] for a in anchors))
    scope=[a for a in anchors if a['knowledgePointId'][:7] in SCOPE]
    check('ch13_ch16_153_payloads_at_old_index',len(scope)==153 and all(a['match'] for a in scope))
    check('contentVersion_changed_from_e3',new['contentVersion']==VERSION and new['contentVersion']!=base['e3ContentVersion'])
    check('canonical_integrity',new['integrity']['payloadSha256']==canonical_sha256(new))
    check('all_supported_block_types',all(b['type'] in SUPPORTED_BLOCKS for k in points(new) for ca in k['cards'] for b in ca['blocks']))
    qby={q['id']:q for q in new['questions']}; cp=[]; ct=[]
    for c in new['chapters']:
        ct+=c['chapterTestQuestionIds']
        for s in c['sections']:
            for k in s['knowledgePoints']:
                for ca in k['cards']:
                    check(ca['id']+'_checkpoint_valid',bool(ca['checkpointQuestionIds']) and all(q in qby and k['id'] in qby[q]['knowledgePointIds'] for q in ca['checkpointQuestionIds']))
                    cp+=ca['checkpointQuestionIds']
    check('checkpoint_chapter_test_pools_exact_partition',len(set(cp))==209 and len(set(ct))==160 and not set(cp)&set(ct) and set(cp)|set(ct)==set(qby))
    return {'status':'PASS' if all(checks.values()) and not problems else 'FAIL','checks':checks,'problems':problems,'oldAnchorMatches':sum(a['match'] for a in anchors),'scopeAnchorMatches':sum(a['match'] for a in scope),'anchors':anchors,'stableBlockIdentityBlocker':not all(a['match'] for a in anchors)}
def normalize(t): return re.sub(r'\s','',unicodedata.normalize('NFKC',t).lower())
def grams(t): return {t[i:i+3] for i in range(max(0,len(t)-2))}
def similarity(paragraphs,bodies,signatures):
    duplicate=[]; high=[]; jaccard=[]
    for i,(aid,a) in enumerate(paragraphs):
        a=normalize(a)
        for bid,b in paragraphs[i+1:]:
            b=normalize(b)
            if len(a)>=40 and a==b: duplicate.append([aid,bid])
            elif min(len(a),len(b))>=40:
                ratio=difflib.SequenceMatcher(None,a,b,autojunk=False).ratio()
                if ratio>=.85: high.append({'a':aid,'b':bid,'ratio':round(ratio,4)})
            if min(len(a),len(b))>=80:
                aa,bb=grams(a),grams(b); ratio=len(aa&bb)/len(aa|bb) if aa|bb else 1
                if ratio>=.60: jaccard.append({'a':aid,'b':bid,'ratio':round(ratio,4),'level':'REVIEW' if ratio>=.8 else 'WARN'})
    bodywarn=[]
    for i,(aid,a) in enumerate(bodies):
        aa=grams(normalize(a))
        for bid,b in bodies[i+1:]:
            bb=grams(normalize(b)); ratio=len(aa&bb)/len(aa|bb) if aa|bb else 1
            if ratio>=.60: bodywarn.append({'a':aid,'b':bid,'ratio':round(ratio,4)})
    starts=collections.defaultdict(list)
    for id,t in paragraphs:
        if len(t)>=40: starts[normalize(t)[:8]].append(id)
    phrase=[{'prefix':p,'ids':ids} for p,ids in starts.items() if len(ids)>=3]
    sig=collections.defaultdict(list)
    for id,roles in signatures: sig[tuple(roles)].append(id)
    shared=[{'roles':list(s),'ids':ids} for s,ids in sig.items() if len(ids)>=3]
    return {'exactDuplicates':duplicate,'sequenceSimilarity085':high,'paragraphTrigramWarnings':jaccard,'bodyTrigramWarnings':bodywarn,'repeatedOpeningPhrases':phrase,'sharedModuleSignatures':shared,'policy':'Warnings only; no AI probability, auto grade, or inferred acceptance.'}
def audit(args):
    out=Path(args.out_dir); out.mkdir(parents=True,exist_ok=True)
    base=json.loads((ROOT/'tools/content_e4/e3-compatibility-baseline.json').read_text('utf-8'))
    pack=json.loads(Path(args.candidate).read_text('utf-8')); ledger=json.loads(Path(args.ledger).read_text('utf-8')); review=json.loads(Path(args.review).read_text('utf-8'))
    compat=compatibility(pack,base); checks=dict(compat['checks']); findings=list(compat['problems']); warnings=[]
    checks['immutable_manifest']=hashlib.sha256((ROOT/'tools/content_e4/e3-compatibility-baseline.json').read_bytes()).hexdigest()==BASELINE_MANIFEST_SHA
    errors,pwarn=validate(pack,json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_text('utf-8')))
    findings+=errors; warnings+=pwarn
    checks['schema_business']=not errors
    checks['canonical_integrity']=pack['integrity']['payloadSha256']==canonical_sha256(pack)
    checks['e4_version']=pack['contentVersion']==VERSION
    by={r['knowledgePointId']:r for r in ledger}; target=[k for c in pack['chapters'] if c['id'] in SCOPE for s in c['sections'] for k in s['knowledgePoints']]
    checks['51_ledger_rows_exact']=len(ledger)==51 and set(by)=={k['id'] for k in target}
    source_errors=[]; source_refs=0; rows=[]; paragraphs=[]; bodies=[]; signatures=[]
    for k in target:
        l=by[k['id']]; ca=k['cards'][0]; old=base['kps'][k['id']]; n=len(old['cards'][ca['id']]); modules=l['modules']
        checks[k['id']+'_appended']=len(ca['blocks'])>n
        checks[k['id']+'_ledger_index_exact']=[m['blockIndex'] for m in modules]==list(range(n,len(ca['blocks']))) and all(m['blockId']==f"{ca['id']}.block.{m['blockIndex']:03d}" for m in modules)
        roles=collections.defaultdict(list)
        for m in modules: roles[m['role']].append(m['blockId'])
        body,u,cl=measure(ca['blocks']); oldbody=measure(ca['blocks'][:n])[0]
        N=l['thinkingSteps']; mins=math.ceil(u/200+cl/12+.5*N)
        checks[k['id']+'_minutes']=N<=4 and mins==k['estimatedMinutes'] and (body,u,cl)==(l['newBodyChars'],l['proseUnits'],l['nonEmptyCodeLines'])
        low,high={'basic':(500,800),'standard':(800,1500),'advanced':(900,1800)}[l['depthTier']]
        checks[k['id']+'_depth_target']=low<=u<=high
        for i,b in enumerate(ca['blocks'][n:],n):
            id=f"{ca['id']}.block.{i:03d}"
            if b['type']=='code':
                nl=sum(bool(t.strip()) for t in b['code'].splitlines())
                if nl>40: findings.append(id+' >40 code lines')
                if nl>25 or any(len(t)>100 for t in b['code'].splitlines()): warnings.append(id+' code size warning')
            if b['type']=='table' and (len(b['headers'])>4 or len(b['rows'])>8): warnings.append(id+' table mobile size warning')
            if b['type'] in ('paragraph','callout') and len(b['text'])>200: warnings.append(id+' paragraph >200 chars')
            if b['type']!='code': paragraphs.extend((id+f'/text{j}',t) for j,t in enumerate(texts(b)))
        bodies.append((k['id'],'\n'.join(t for b in ca['blocks'][n:] if b['type']!='code' for t in texts(b))))
        signatures.append((k['id'],[m['role'] for m in modules]))
        src=Path(args.source_dir)/('source-'+k['id'][:7]+'.md'); data=src.read_bytes(); blob=hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest(); lines=data.decode('utf-8-sig').splitlines(); scopes=_heading_scopes(lines)
        for ref in k['sourceRefs']:
            source_refs+=1; a,b=ref.get('lineStart'),ref.get('lineEnd')
            if not (ref['sourceSha']==blob and type(a)==int and type(b)==int and 1<=a<=b<=len(lines) and any(x<=a and b<=y and h==ref['headingPath'] for x,y,h in scopes)): source_errors.append(k['id'])
        rows.append({'knowledgePointId':k['id'],'chapterId':k['id'][:7],'title':k['title'],'primaryType':l['primaryType'],'depthTier':l['depthTier'],'coreEngineering':l['coreEngineering'],'oldBlocks':n,'newBlocks':len(ca['blocks']),'appendedBlocks':len(ca['blocks'])-n,'oldBodyChars':oldbody,'newBodyChars':body,'proseUnits':u,'nonEmptyCodeLines':cl,'oldEstimatedMinutes':old['minutes'],'estimatedMinutes':mins,'grade':l['grade'],'example':bool(roles['example']),'code':cl>0 and any(b['type']=='code' for b in ca['blocks'][n:]),'comparison':bool(roles['comparison']),'misconception':bool(roles['misconception']),'engineeringJudgment':bool(roles['judgment']),'checkpoint':compat['checks'][ca['id']+'_checkpoint_valid'],'exerciseFeedback':bool(roles['exercise'] and roles['feedback']),'evidence':dict(roles),'ratingNature':'primary agent editorial self-review; independent acceptance pending'})
    checks['source_refs_blob_heading_coordinates']=not source_errors; findings+=['sourceRef '+id for id in source_errors]
    cov={key:{'count':sum(r[key] for r in rows),'total':51} for key in ['example','code','comparison','misconception','engineeringJudgment','checkpoint','exerciseFeedback']}
    core=[r for r in rows if r['coreEngineering']]; cov['coreCode']={'count':sum(r['code'] for r in core),'total':len(core)}; cov['misconceptionOrJudgment']={'count':sum(r['misconception'] or r['engineeringJudgment'] for r in rows),'total':51}
    grades=dict(collections.Counter(r['grade'] for r in rows)); checks['all_A_B_no_C_D']=all(r['grade'] in ('A','B') for r in rows); checks['A_at_least_50_percent']=grades.get('A',0)/51>=.5
    checks['example_at_least_95_percent']=cov['example']['count']/51>=.95; checks['checkpoint_100_percent']=cov['checkpoint']['count']==51; checks['misconception_or_judgment_80_percent']=cov['misconceptionOrJudgment']['count']/51>=.8; checks['core_code_80_percent']=len(core)==20 and cov['coreCode']['count']/len(core)>=.8
    samples=review['samples']; checks['manual_16_and_each_chapter_30_percent']=len(samples)>=16 and all(sum(s['knowledgePointId'][:7]==c for s in samples)/sum(r['chapterId']==c for r in rows)>=.3 for c in SCOPE)
    checks['manual_all_5_types']=set(by[s['knowledgePointId']]['primaryType'] for s in samples)=={'Concept','Mechanism','Engineering','Comparison','Design'}
    checks['no_systemic_boilerplate_editorial']=review['systemicBoilerplate'] is False and all(s['grade'] in ('A','B') for s in samples)
    sim=similarity(paragraphs,bodies,signatures)
    endings=collections.defaultdict(list)
    for k in target:
        tail=[b for b in k['cards'][0]['blocks'] if b['type']=='bullet_list']
        if tail: endings[tuple(normalize(t)[:8] for t in tail[-1]['items'])].append(k['id'])
    sim['repeatedClosingBulletStructures']=[{'prefixes':list(t),'ids':ids} for t,ids in endings.items() if len(ids)>=3]
    sim['repeatedLabelPhrases']={term:sum(term in t for _,t in paragraphs) for term in ['AgentGym自编案例','请思考','常见误区','工程判断']}
    # Expose text-pattern and mobile measurements per KP, as well as cross-chapter totals.
    candidates={k['id']:k for k in target}
    for row in rows:
        id=row['knowledgePointId']
        blocks=candidates[id]['cards'][0]['blocks'][row['oldBlocks']:]
        row['exactDuplicatePairs']=sum(any(x.startswith(id) for x in pair) for pair in sim['exactDuplicates'])
        row['highSequencePairs']=sum(v['a'].startswith(id) or v['b'].startswith(id) for v in sim['sequenceSimilarity085'])
        row['highTrigramPairs']=sum(v['a'].startswith(id) or v['b'].startswith(id) for v in sim['paragraphTrigramWarnings'])
        row['repeatedOpeningGroups']=sum(any(x.startswith(id) for x in v['ids']) for v in sim['repeatedOpeningPhrases'])
        row['repeatedClosingGroups']=sum(id in v['ids'] for v in sim['repeatedClosingBulletStructures'])
        row['sharedModuleSignatureGroups']=sum(id in v['ids'] for v in sim['sharedModuleSignatures'])
        code=[b for b in blocks if b['type']=='code'];table=[b for b in blocks if b['type']=='table']
        row['maxNonEmptyCodeLines']=max((sum(bool(t.strip()) for t in b['code'].splitlines()) for b in code),default=0)
        row['maxCodeLineChars']=max((len(t) for b in code for t in b['code'].splitlines()),default=0)
        row['maxTableColumns']=max((len(b['headers']) for b in table),default=0)
        row['maxTableRows']=max((len(b['rows']) for b in table),default=0)
        row['maxParagraphChars']=max((len(b['text']) for b in blocks if b['type'] in ('paragraph','callout')),default=0)
        row['codeMobileWarnings']=sum(sum(bool(t.strip()) for t in b['code'].splitlines())>40 or any(len(t)>100 for t in b['code'].splitlines()) for b in code)
        row['tableMobileWarnings']=sum(len(b['headers'])>4 or len(b['rows'])>8 for b in table)
    checks['no_exact_or_high_similarity_unreviewed']=not sim['exactDuplicates'] and not sim['sequenceSimilarity085']
    checks['warnings_editorially_reviewed']=review.get('antiBoilerplateReviewed') is True
    summary=[]
    for c in sorted(SCOPE):
        rr=[r for r in rows if r['chapterId']==c]; gg=dict(collections.Counter(r['grade'] for r in rr))
        summary.append({'chapterId':c,'kps':len(rr),'oldBlocks':sum(r['oldBlocks'] for r in rr),'newBlocks':sum(r['newBlocks'] for r in rr),'oldChars':sum(r['oldBodyChars'] for r in rr),'newChars':sum(r['newBodyChars'] for r in rr),'medianMinutes':statistics.median(r['estimatedMinutes'] for r in rr),'grades':gg,'aRatio':gg.get('A',0)/len(rr)})
    report={'status':'PASS' if all(checks.values()) and not findings else 'FAIL','checks':checks,'findings':findings,'warnings':warnings,'baselineCounts':base['counts'],'candidateCounts':counts(pack),'rows':rows,'chapterSummary':summary,'grades':grades,'coverage':cov,'antiBoilerplate':sim,'manualReview':review,'sourceRefsChecked':source_refs,'readingFormula':'ceil(proseUnits/200 + nonEmptyCodeLines/12 + 0.5*independentSteps); not human timing','candidateFileSha256':hashlib.sha256(Path(args.candidate).read_bytes()).hexdigest()}
    for name,value in [('AgentGym_V1.2_P6-02E4_Content_Audit.json',report),('AgentGym_V1.2_P6-02E4_Compatibility_Report.json',compat)]: (out/name).write_text(json.dumps(value,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    flat=[{k:v for k,v in r.items() if k!='evidence'} for r in rows]
    with (out/'AgentGym_V1.2_P6-02E4_Content_Audit.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.DictWriter(f,fieldnames=list(flat[0]));w.writeheader();w.writerows(flat)
    print(json.dumps({'status':report['status'],'failedChecks':[k for k,v in checks.items() if not v],'findings':findings,'summary':summary,'coverage':cov,'similarityWarnings':{k:len(v) for k,v in sim.items() if isinstance(v,list)}},ensure_ascii=False))
    return 0 if report['status']=='PASS' else 1
# Filled from a fingerprint of the immutable exact E3 Git blob, never the candidate.
BASELINE_MANIFEST_SHA='f7ce05fef37755ea362ec290cd29d1ba326b7598d24fde49813a257957e336a9'
if __name__=='__main__':
    p=argparse.ArgumentParser()
    for name in ['candidate','ledger','review','source-dir','out-dir']: p.add_argument('--'+name,required=True)
    raise SystemExit(audit(p.parse_args()))
