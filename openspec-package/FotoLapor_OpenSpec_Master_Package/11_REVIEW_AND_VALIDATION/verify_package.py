#!/usr/bin/env python3
"""Verify package structure, trace mapping and exact official validator input. Not the official OpenSpec validator."""
from pathlib import Path
import re, csv, json, hashlib, tarfile, sys, xml.etree.ElementTree as ET
from collections import defaultdict
ROOT=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else Path(__file__).resolve().parents[1]
LOG=ROOT/'11_REVIEW_AND_VALIDATION/VALIDATION_RAW_LOGS'
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def require(ok,desc):
    if not ok: raise AssertionError(desc)
    print('PASS',desc)
def rows(p):
    with p.open(encoding='utf-8-sig',newline='') as f:return list(csv.DictReader(f))
archive=LOG/'openspec-validation.tar.xz'
require(sha(archive)=='29a9cdceb91130c63f2096dc3119618172cd900e2abf875034a1e7a045c98dfe','official validation input archive hash')
with tarfile.open(archive,'r:xz') as t:
    ar={m.name:hashlib.sha256(t.extractfile(m).read()).hexdigest() for m in t.getmembers() if m.isfile()}
actual={p.relative_to(ROOT).as_posix():sha(p) for p in (ROOT/'openspec').rglob('*') if p.is_file()}
require(actual==ar,'every OpenSpec file byte-identical to archive validated officially')
validation=json.loads((LOG/'official-validation.json').read_text())
require(validation['summary']['totals']=={'items':16,'passed':16,'failed':0} and all(x['valid'] and not x['issues'] for x in validation['items']),'retrieved official CLI result 16/16 valid, 0 issues')
base=list((ROOT/'openspec/specs').glob('*/spec.md')); changes=sorted((ROOT/'openspec/changes').glob('*/proposal.md'))
require(len(base)==9 and len(changes)==7,'9 baseline capabilities / 7 active changes')
all_ids={}; scenario_ids={}; spec_files=base+list((ROOT/'openspec/changes').glob('*/specs/*/spec.md'))
for p in spec_files:
    text=p.read_text(encoding='utf-8'); req=re.split(r'^### Requirement: (\w+\d+) (.+)$',text,flags=re.M)
    for i in range(1,len(req),3):
        ident,title,body=req[i:i+3]; assert ident not in all_ids,ident;all_ids[ident]=p
        assert 'SHALL' in body,ident
        sc=re.findall(r'^#### Scenario: (\w+-S\d+) ',body,re.M);assert sc,ident
        assert body.count('**WHEN**')==len(sc) and body.count('**THEN**')==len(sc),ident
        for s in sc:assert s not in scenario_ids and s.startswith(ident+'-');scenario_ids[s]=ident
require(len(all_ids)==60 and len(scenario_ids)==102,'26 baseline + 34 delta requirements; 102 unique scenarios with normative behavior')
trace=rows(ROOT/'10_IMPLEMENTATION_HANDOVER/REQUIREMENT_TRACEABILITY_MATRIX.csv');tests=rows(ROOT/'09_TESTING_AND_QA/TEST_CASES.csv')
require(len(trace)==len(tests)==102 and {r['scenario'] for r in trace}==set(scenario_ids) and {r['scenario'] for r in tests}==set(scenario_ids),'complete scenario trace and test coverage')
require(len({r['case_id'] for r in tests})==102 and all(r['status']=='NOT_RUN' for r in tests),'unique test IDs and no fabricated runtime PASS')
require(all(r['requirement']==scenario_ids[r['scenario']] and r['task'] and r['required_evidence'] for r in trace),'scenario -> requirement -> task -> evidence trace')
deps=json.loads((ROOT/'10_IMPLEMENTATION_HANDOVER/change-dependencies.json').read_text()); names={d['id'] for d in deps}; checked=set()
for d in deps:
    assert set(d['depends_on'])<=names and set(d['depends_on'])<=checked,d['id'];checked.add(d['id'])
    c=ROOT/'openspec/changes'/d['id']; task=(c/'tasks.md').read_text();
    assert not re.search(r'^- \[x\]',task,re.M|re.I),d['id'];assert all(re.search(r'^- \[ \] 2\.\d+ \*\*'+i+r':',task,re.M) for i in d['requirements']),d['id']
    assert (c/'proposal.md').exists() and (c/'design.md').exists() and (c/'.openspec.yaml').exists(),d['id']
require(len(checked)==7,'acyclic dependency order and 34 delta requirements mapped to unchecked implementation tasks')
require(not (ROOT/'openspec/changes/archive').exists(),'no archived unfinished changes')
svgs=list(ROOT.rglob('*.svg')); require(len(svgs)==20,'20 editable visual assets')
for p in svgs: ET.parse(p); assert p.with_suffix('.png').exists(),p
require(True,'SVG XML parses and paired PNG previews exist')
ht=ROOT/'04_UI_UX_DESIGN/visual-review.html'; refs=re.findall(r'(?:href|src)="([^"#]+)"',ht.read_text())
require(all((ht.parent/x).resolve().is_file() for x in refs),'offline visual index relative links resolve')
for p in [ROOT/'README.md',ROOT/'START_HERE.md']:
    for link in re.findall(r'\]\(([^)]+)\)',p.read_text()):
        if '://' not in link and (link != 'CHECKSUMS.sha256' or (ROOT/'CHECKSUMS.sha256').exists()): assert (p.parent/link).exists(),(p,link)
require(True,'root Markdown navigation links resolve')
if (ROOT/'CHECKSUMS.sha256').exists():
    lines=(ROOT/'CHECKSUMS.sha256').read_text().splitlines(); expected={p:h for h,p in (x.split('  ',1) for x in lines)}
    allfiles={p.relative_to(ROOT).as_posix():sha(p) for p in ROOT.rglob('*') if p.is_file() and p.name!='CHECKSUMS.sha256'}
    require(expected==allfiles,'manifest SHA256 covers every file except checksum file itself')
print('LOCAL PACKAGE CHECK PASS — not an app runtime test')
