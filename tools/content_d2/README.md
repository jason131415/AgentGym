# D2 append-only teaching erratum

The immutable input is the byte-exact previously verified A17 candidate at
`app/src/androidTest/assets/p6-02g/a17-worked-parent.json`. Its original author
source, producer, four appended blocks and validation evidence are retained.
A17 historical assertions use this fixed input; the D2 tests own the current
candidate identity. No A17 teaching transformation is applied again.

Run `python tools/content_d2/pipeline.py build --out <new-path>` or
`verify --asset <candidate> --out <new-report>`. Only D2 blocks 013–016,
its reading estimate 7→11, package version and canonical integrity can change.
Restoring those fields in memory must reproduce every complete A17 parent object.

Run `python -m unittest discover -s tools/content_d2/tests -v` for the actual
appended pseudocode branches with an offline settlement stub and mutation checks.
These are deterministic teaching-protocol checks, not SDK, model or service runs.
The pseudocode uses a single documented scalar budget unit. Unknown cost bounds
stop before further actions; cancellation preserves already recorded overspend.

The erratum supersedes the old 004 route order and qualifies 005/006 explicitly.
Old blocks remain at their original slots for notes, highlights and positions.
New anchors need a separate compatibility decision for any future downgrade;
this change authorizes no downgrade, Room migration or user-data cleanup.
