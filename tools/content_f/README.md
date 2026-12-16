# P6-02F Question 2.0 authoring and protection

The complete E4/F0A payload is immutable input in `e4-baseline.zip`. Its raw SHA256
is `7e4e8da59b21314198c77b798ad0db93dffcb339354078deb898253c17c4aad9`, from accepted
commit `2a694cf661bf1c86f036485a50dbc714ec816b60`. Never regenerate it from F.

`editorial-decisions.json` contains explicit edits, baseline/new cognition,
retained-question reasons and reviewed equivalent answer formulations. It is
authoring evidence, not runtime metadata or independent acceptance.

```powershell
python tools/content_f/pipeline.py build --out <fresh-content.json>
python tools/content_f/pipeline.py verify --asset <content.json> --out <fresh-report.json>
python -m unittest discover -s tools/content_f/tests
```

The builder replaces 361 concrete IDs with `.f2`, explicitly inherits their
stable assessmentKeys and keeps eight complete question objects unchanged.
It preserves goal associations, source arrays, pool membership and order, then
updates only the corresponding current references and package revision/hash.
No cognitive field is added to strict runtime schema.

Protection compares the full reproducible candidate and every E4 body/metadata
field after reversing only declared reference aliases. Current checkpoint keys
must remain 209 unique slots. Mutation tests reject body, source, mapping, ID,
key, target, version, answer and integrity drift.

Historical E1/E2/E3/E4 assertions remain on hash-verified stage fixtures; their
original expectations and three early AssetTest whitelists are frozen. Current
F has dedicated full asset and real-package repository/UI tests. Only explicit
F references normalize to legacy keys for historical body comparisons; body
text and payloads are never normalized.

Semantic grades, cognitive levels, same-goal inheritance and similarity warning
dispositions require editorial review and independent acceptance. Structural
test success cannot certify teaching quality or actual learner outcomes.
