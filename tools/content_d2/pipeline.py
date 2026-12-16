"""D2 erratum over the byte-exact, already verified A17 candidate."""
import argparse
import copy
import hashlib
import json
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools/content_pipeline'))
from canonical import canonical_sha256
from producer_validator import validate
from importlib.util import spec_from_file_location, module_from_spec

KP = 'ha.ch06.s05.kp02'
PARENT = ROOT / 'app/src/androidTest/assets/p6-02g/a17-worked-parent.json'
AUTHOR = ROOT / 'content-src/hello-agents/repairs/p6-02g-d2-budget-v1.json'
RAW = '1e81cd6b1230e1f83c5a65d36a7a889b2d543822a2d7b63f087070ea914adee0'
CANON = '50a565817d07f54c0176769d09c3ac3f07ad1a5e732d8e59c3d8a2a2e7275fb9'
VERSION = '3.0+5caceca4e4c9.p6-02g-d2-budget1'

def encoded(p):
    return (json.dumps(p, ensure_ascii=False, indent=2, allow_nan=False) + '\n').encode('utf-8')

def kps(p):
    return [k for c in p['chapters'] for s in c['sections'] for k in s['knowledgePoints']]

def target(p):
    return next(k for k in kps(p) if k['id'] == KP)

def parent():
    raw = PARENT.read_bytes()
    if hashlib.sha256(raw).hexdigest() != RAW:
        raise ValueError('A17 immutable parent raw identity')
    p = json.loads(raw)
    if canonical_sha256(p) != CANON or p['integrity']['payloadSha256'] != CANON:
        raise ValueError('A17 immutable parent canonical identity')
    return p

def reading(blocks, n):
    spec = spec_from_file_location('a17_reading_units', ROOT / 'tools/content_a17/pipeline.py')
    mod = module_from_spec(spec); spec.loader.exec_module(mod)
    u, lines = mod.units(blocks)
    return u, lines, math.ceil(u / 200 + lines / 12 + .5 * n)

def build():
    p = parent()
    a = json.loads(AUTHOR.read_bytes())
    if (a['knowledgePointId'], a['cardId'], a['oldBlockCount'], a['N'], a['parentRawSha256'],
        a['parentCanonicalSha256'], a['newContentVersion']) != (KP, KP+'.card01', 13, 2, RAW, CANON, VERSION):
        raise ValueError('D2 author scope')
    if a['originKind'] != 'original_teaching' or a['supportingRefIndexes'] != []:
        raise ValueError('D2 provenance')
    blocks = a['appendedBlocks']
    if hashlib.sha256(encoded(blocks)).hexdigest() != 'f29a4faa91ce4baf27eae440355a5622c8641b9f01779e9dd5b5722a32e2b540':
        raise ValueError('Pinned D2 erratum payload changed')
    if len(blocks) != 4 or [b['type'] for b in blocks] != ['callout', 'code', 'table', 'paragraph']:
        raise ValueError('D2 exact four append blocks')
    t = target(p)
    t['cards'][0]['blocks'].extend(copy.deepcopy(blocks))
    u, lines, minutes = reading(t['cards'][0]['blocks'], a['N'])
    t['estimatedMinutes'] = minutes
    p['contentVersion'] = VERSION
    p['integrity']['payloadSha256'] = canonical_sha256(p)
    errors, warnings = validate(p, json.loads((ROOT/'content-src/hello-agents/source-lock-full.json').read_bytes()))
    if errors:
        raise ValueError(errors)
    return p, dict(U=u, L=lines, N=a['N'], E=minutes, producerWarnings=len(warnings))

def verify(candidate):
    expected, measurement = build()
    if candidate != expected:
        raise ValueError('Candidate differs from exact D2-only delta')
    old = parent(); restored = copy.deepcopy(candidate)
    t = target(restored)
    t['cards'][0]['blocks'] = t['cards'][0]['blocks'][:13]
    t['estimatedMinutes'] = target(old)['estimatedMinutes']
    restored['contentVersion'] = old['contentVersion']; restored['integrity'] = old['integrity']
    if restored != old:
        raise ValueError('Complete A17 parent objects changed')
    return dict(status='PASS', parentRawSha256=RAW, oldBlocks=2227, newBlocks=2231,
                unchangedKps=175, questions=369, contentVersion=VERSION,
                canonical=candidate['integrity']['payloadSha256'],
                rawSha256=hashlib.sha256(encoded(candidate)).hexdigest(), **measurement)

if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('command', choices=['build', 'verify'])
    ap.add_argument('--out', required=True); ap.add_argument('--asset')
    args = ap.parse_args()
    if args.command == 'build':
        p, _ = build(); result = verify(p); Path(args.out).write_bytes(encoded(p))
    else:
        result = verify(json.loads(Path(args.asset).read_bytes()))
        Path(args.out).write_text(json.dumps(result, indent=2)+'\n', encoding='utf-8')
    print(json.dumps(result))
