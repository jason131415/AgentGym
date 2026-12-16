# P6-02B1 Annotation Compatibility Guard

Offline Python standard-library guard for the Chapter 1 legacy prefix. Phase is
**implementation complete, pending independent acceptance**. P6-02C is not started.

## Frozen baseline

- Source: `main`, `336a4d922d9963c7c7b9083aee82216a52d1c37f`, v1.1.1 / versionCode 6.
- Asset: `app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json`.
- Chapter: `ha.ch01`, 3 sections (`s01/s02/s04`), 8 KPs, 8 cards, 15 blocks; all six native types.
- Source file SHA256: `8c15dc87e3dfb33bff5f5c6ccfdbaf0e4ea084c2843898a566024c2e584e9a52`.
- Trusted baseline JSON file SHA256: `5c3c48886a3b4694b727260034a6749736f025eacb93f6633473daba03e675d4`.
- Baseline JSON/CSV are under `baselines/`; they are immutable acceptance artifacts.

## Run from repository root

```powershell
python -X utf8 -B -m unittest discover -s tools/annotation_guard/tests -v
python -X utf8 -B tools/annotation_guard/guard.py check --baseline tools/annotation_guard/baselines/AgentGym_V1.2_Chapter1_Block_Baseline.json --candidate <candidate-full-course.json> --expected-baseline-sha256 5c3c48886a3b4694b727260034a6749736f025eacb93f6633473daba03e675d4 --out <fresh-report.json>
```

Replace angle-bracket paths. Report output must be new. Exit 0 = PASS/OPEN,
1 = FAIL/BLOCKED, 2 = REVIEW/BLOCKED, 3 = invalid input/output. A caller must proceed
only on exit 0. No option waives reviews, approves semantic edits or regenerates
the frozen baseline from the candidate.

To reproduce the baseline from the trusted source only, use fresh output paths:

```powershell
python -X utf8 -B tools/annotation_guard/guard.py baseline --source-head 336a4d922d9963c7c7b9083aee82216a52d1c37f --out <fresh-baseline.json> --csv <fresh-baseline.csv>
```

`--source-head` is provenance supplied by the caller; it does not prove the source
checkout. Verify Git HEAD and the frozen source file SHA256 first. Pin the trusted
baseline file SHA256 externally when checking a Pilot candidate. An internally
consistent replacement baseline is not proof of compatibility.

## Rules and limits

- Existing chapter/section/KP/card IDs, parents and existing order are frozen.
- Block index, derived ID and full payload are frozen. Exact prefix plus appended
  tail passes; shorter lists or displaced exact payload witnesses fail.
- A changed prefix combined with list growth fails conservatively. An editorial
  edit plus a valid append also fails this strict route until the prefix is restored.
- Type changes fail under the accepted P6-02B default-route rule.
- Every old payload change yields review evidence, including snapshot-neutral
  style, language, whitespace, caption or null-field changes. Raw snapshot hash
  differences always require review. No similarity threshold grants PASS.
- Similarity <0.80 (raw or whitespace-normalized), or length delta >=0.30, labels
  `SEMANTIC_REVIEW`. Other text changes are `TEXT_REVIEW`; unchanged snapshots
  with changed payloads are `PAYLOAD_REVIEW`. All reviews block progression.
- Identical payloads are not true IDs. Ambiguous delete-plus-replacement and
  small semantic flips cannot be resolved automatically; they stay blocked.
- New sections/KPs/cards and unsupported appended types require review.
- Guard checks Chapter 1 annotation anchors. It is not the schema, integrity,
  question, source, non-Pilot scope, Android import or real upgrade gate.

Tests generate hypothetical fixtures in memory/temporary directories. They do
not edit any course asset. A candidate with stale package integrity in a fixture
is intentional and is never an installable content package.

## Local result

41 tests passed; 10 key fixtures matched expected classifications; actual frozen
Chapter 1 passed 15/15. Android JVM/device/real Pilot upgrade and remote CI were
not run in this stage. Future Pilot acceptance requires the authorized real
v1.1.1 -> Pilot upgrade with pre-seeded Note/Highlight/Reading Position.
