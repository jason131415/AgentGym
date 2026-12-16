# P6-02G must-code controlled authoring

The 62 target IDs come exclusively from the confirmed MC-B-v1.1 gap ledger.
Six author batches provide original teaching input, reusable fragment and output/
failure explanation. `author` maps them into a sidecar, never into unknown runtime
fields. `build --batch N --out <path>` and `verify --batch N --asset <path> --out
<report>` reproduce a candidate over the byte-exact D2 parent. Restoration of
every append, time estimate and package identity must equal the full D2 object.

Old 2231 blocks, 369 question objects, sources and all relationships are immutable.
Only the named 62 KPs' append and reading estimate plus package version/integrity
may change. A17 and D2 authoring, payloads and original evidence are retained.
New block IDs are the existing mapper's appended array indices.

Python fragments use only the standard library and are checked offline with
`python -m unittest discover -s tools/content_must_code/tests -v`. JSON is parsed.
Prompts, protocol traces and pseudocode describe hypothetical expected behavior;
no SDK, network service, model, training or deployment execution is claimed.
Syntax, identity and producer success do not replace semantic teaching review.

Final unit/runtime/Reader evidence belongs to the combined report under
`docs/evidence/p6-02g/must-code-remediation-20261014/`. Independent acceptance and
CI are separate. No commit, push, main integration or H/I action is performed.
