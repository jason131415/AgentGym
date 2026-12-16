# A17 incremental producer

`python tools/content_a17/pipeline.py build --out <path>` rebuilds the immutable F parent through `tools/content_f/pipeline.py`, verifies its original Git fixture raw/canonical identity, then applies only the authorized four append blocks, A17 minutes 7→10, package version and canonical integrity. The complete E4/F0A snapshot is the trusted parent; the original E1 author script has not been recovered.

`verify --asset <path> --out <report>` requires exact candidate equality and restores the parent in memory to compare every field. `python -m unittest discover -s tools/content_a17/tests` exercises scope rejection. Runtime unknown fields and author provenance remain separate. Hypothetical JSON is editorial expected data, not a model execution.

Restore only these authorized files from the preserved baseline to undo source changes. Never restore a database or delete annotations. Device validation is a v10 content update, not FIX01/FIX02 or a v9 migration. All new anchors require separate downgrade handling if users annotate them.
