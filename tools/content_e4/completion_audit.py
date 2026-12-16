"""Checks every KP against reviewed, payload-bound Content 2.0 evidence.
Semantic coverage and A/B ratings are explicit editorial evidence, not auto grades.
"""
import argparse,hashlib,json,sys,collections
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'tools/content_e4'))
from audit_e4 import points,measure,counts,digest,canonical_sha256,SUPPORTED_BLOCKS,VERSION
TRUSTED_EVIDENCE_SHA='d8b106d03c8ad6d4ceac6aeca6c75e8bda906e29b7e6536cfb15d0dae75078c5'
def completion(pack,evidence):
 checks={};rows=[];problems=[]
 actual={k['id']:k for k in points(pack)}
 declared={r['knowledgePointId']:r for r in evidence['rows']}
 checks['structure_16_78_176_176_369']=all(counts(pack)[key]==n for key,n in zip(['chapters','sections','knowledgePoints','cards','questions'],[16,78,176,176,369]))
 checks['current_canonical_integrity']=pack['integrity']['payloadSha256']==canonical_sha256(pack)
 checks['current_version']=pack['contentVersion']==VERSION
 checks['supported_blocks']=all(b['type'] in SUPPORTED_BLOCKS for k in actual.values() for ca in k['cards'] for b in ca['blocks'])
 checks['all_176_unique_evidence']=len(evidence['rows'])==len(declared)==176 and set(actual)==set(declared)
 for id,k in actual.items():
  e=declared.get(id)
  if e is None:problems.append('Missing evidence '+id);continue
  ca=k['cards'][0];b,u,cl=measure(ca['blocks']);mods=e['modules'];roles={m['role'] for m in mods}
  low={'basic':500,'standard':800,'advanced':900,'core':900}[e['depthTier']]
  checks[id+'_depth']=u>=low
  checks[id+'_measured_evidence_exact']=(b,u,cl)==(e['measuredBodyChars'],e['measuredProseUnits'],e['nonEmptyCodeLines']) and k['estimatedMinutes']==e['estimatedMinutes']
  checks[id+'_module_payloads_exact']=all(m['blockId']==ca['id']+f'.block.{m["blockIndex"]:03d}' and m['blockIndex']<len(ca['blocks']) and digest(ca['blocks'][m['blockIndex']])==m['payloadSha256'] for m in mods)
  checks[id+'_no_short_unexpanded_card']=len(ca['blocks'])>e['frozenPrefixLength'] and [m['blockIndex'] for m in mods]==list(range(e['frozenPrefixLength'],len(ca['blocks'])))
  checks[id+'_reviewed_A_B']=e['grade'] in ('A','B')
  checks[id+'_example_checkpoint_source']=bool(roles & {'example','case_start'}) and bool(ca['checkpointQuestionIds']) and bool(k['sourceRefs'])
  checks[id+'_core_protocol']=not e['coreEngineering'] or cl>0
  checks[id+'_editorial_minimum_coverage']=all(e['minimumTeachingCoverage'][x] is True for x in ['what','why','how','judgmentOrApplication'])
  ok=all(v for key,v in checks.items() if key.startswith(id+'_'))
  rows.append({'knowledgePointId':id,'chapterId':id[:7],'stage':e['stage'],'primaryType':e['primaryType'],'depthTier':e['depthTier'],'grade':e['grade'],'proseUnits':u,'bodyChars':b,'blocks':len(ca['blocks']),'estimatedMinutes':k['estimatedMinutes'],'coreEngineering':e['coreEngineering'],'status':'PASS' if ok else 'FAIL','evidenceBlockIds':[m['blockId'] for m in mods]})
 return {'status':'PASS' if all(checks.values()) and not problems else 'FAIL','checks':checks,'problems':problems,'coveredKps':sum(r['status']=='PASS' for r in rows),'totalKps':176,'unexpandedShortCards':[r['knowledgePointId'] for r in rows if r['status']!='PASS'],'chapterCoverage':{f'ha.ch{i:02d}':sum(r['status']=='PASS' and r['chapterId']==f'ha.ch{i:02d}' for r in rows) for i in range(1,17)},'grades':dict(collections.Counter(r['grade'] for r in rows)),'rows':rows,'evidenceNature':'All payloads measured now; prior accepted ledgers revalidated against exact frozen content; current E4 semantic grades are primary-agent self-review. No automated or independent semantic acceptance inferred.'}
if __name__=='__main__':
 ap=argparse.ArgumentParser();ap.add_argument('--candidate',required=True);ap.add_argument('--out',required=True);args=ap.parse_args()
 raw=(ROOT/'tools/content_e4/full-course-evidence.json').read_bytes();assert hashlib.sha256(raw).hexdigest()==TRUSTED_EVIDENCE_SHA
 pack=json.loads(Path(args.candidate).read_text('utf-8'));report=completion(pack,json.loads(raw));report['evidenceSha256']=TRUSTED_EVIDENCE_SHA
 report['candidateFileSha256']=hashlib.sha256(Path(args.candidate).read_bytes()).hexdigest();report['contentVersion']=pack['contentVersion'];report['counts']=counts(pack)
 Path(args.out).write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
 print(json.dumps({'status':report['status'],'coveredKps':report['coveredKps'],'grades':report['grades'],'failedChecks':[k for k,v in report['checks'].items() if not v]}));raise SystemExit(report['status']!='PASS')
