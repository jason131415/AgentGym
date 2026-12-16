"""Current unsigned CI contract: rebuild and validate the shipped beginner assets.

Historical v1.2.0 Final2 is verified separately by verify-historical-final2.py.
Pinned runtime identities and exact APK bytes are never inferred from metadata.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "app/src/main/assets"
ENTRY = "assets/content/hello-agents/beginner-full-v1.0.json"
ASSET = BASE / ENTRY.removeprefix("assets/")
REPORT = ROOT / "scripts/current-content-identity.json"
sys.path.insert(0, str(ROOT / "tools/content_ag3"))
import build_full_pack as producer
import validate_pack as validator
import audit_questions as audit


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha(raw):
    return hashlib.sha256(raw).hexdigest()


def encoded(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def verify_current(asset=None):
    require(__debug__, "Producer assertions must be enabled (no Python optimization)")
    identity = json.loads(REPORT.read_bytes())
    pilot = BASE / "content/hello-agents/beginner-pilot-v1.0.json"
    require(sha(pilot.read_bytes()) == identity["pilotRawSha256"], "Accepted pilot identity drift")
    package, terms, path, report, errors = producer.build()
    schema = json.loads(Path(validator.SCHEMA_PATH).read_bytes())
    validator.schema_shape(package, schema, schema, "package", errors)
    require(not errors, "Current Schema failed: " + str(errors[:5]))
    validator.business_rules(package, errors)
    validator.pilot_identity(package, errors)
    validator.teaching_gates(package, errors)
    validator.integrity_check(package, errors)
    stats, audit_errors = audit.audit()
    errors.extend(audit_errors)
    require(stats["total"] == 342, "Authored question audit coverage drift")
    require(not errors, "Current validation/audit failed: " + str(errors[:5]))
    kps = {kp["id"]: kp for ch in package["chapters"] for s in ch["sections"] for kp in s["knowledgePoints"]}
    counts = dict(chapters=len(package["chapters"]),
                  sections=sum(len(ch["sections"]) for ch in package["chapters"]),
                  knowledgePoints=len(kps), questions=len(package["questions"]),
                  pathUnits=len(path["recommended"]["units"]), terms=len(terms["terms"]))
    require(counts == identity["counts"], "Current content count drift")
    require(package["contentVersion"] == identity["contentVersion"], "Content version drift")
    require(package["integrity"]["payloadSha256"] == identity["canonical"], "Current canonical SHA drift")
    require(path["courseId"] == package["course"]["id"], "Path course reference drift")
    for items in [path["recommended"]["units"], terms["terms"]]:
        require(len({item["id"] for item in items}) == len(items), "Duplicate associated asset IDs")
    for term in terms["terms"]:
        require(term["knowledgePointId"] in kps, "Term knowledge point reference drift")
        require(term["knowledgePointTitle"] == kps[term["knowledgePointId"]]["title"], "Term title drift")
    built_assets = {ENTRY: encoded(package), "assets/content/beginner/beginner-terms.json": encoded(terms),
                    "assets/content/beginner/learning-path.json": encoded(path)}
    for entry, built in built_assets.items():
        raw = Path(asset).read_bytes() if entry == ENTRY and asset else (BASE / entry.removeprefix("assets/")).read_bytes()
        require(json.loads(raw) == json.loads(built), "Current asset full JSON differs from producer: " + entry)
        require(raw == built, "Current asset raw bytes differ from producer: " + entry)
        require(sha(raw) == identity["assets"][entry], "Pinned runtime asset SHA drift: " + entry)
    require(identity["rawSha256"] == identity["assets"][ENTRY], "Primary asset identity drift")
    return identity, built_assets[ENTRY]


def verify_apk(path, identity):
    with zipfile.ZipFile(path) as apk:
        for entry, expected in identity["assets"].items():
            require(apk.namelist().count(entry) == 1, "APK must contain exactly one runtime asset: " + entry)
            require(sha(apk.read(entry)) == expected, "APK embedded asset SHA drift: " + entry)


def verify_metadata(path, identity):
    path = Path(path)
    metadata = json.loads(path.read_text(encoding="utf-8-sig"))
    require(Path(str(path) + ".sha256").read_text(encoding="utf-8-sig") ==
            f"{sha(path.read_bytes())}  {path.name}\n", "Metadata SHA sidecar drift")
    config = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    version = re.search(r'versionName\s*=\s*"([^"]+)"', config).group(1)
    code = int(re.search(r'versionCode\s*=\s*(\d+)', config).group(1))
    head = subprocess.check_output(["git", "-C", str(ROOT), "rev-parse", "HEAD"],
                                   text=True, encoding="utf-8").strip()
    for key, expected in {"versionName": version, "versionCode": code,
                          "applicationId": "com.jason.agentgym",
                          "gitCommit": head,
                          "contentVersion": identity["contentVersion"],
                          "bundledAssetSha256": identity["rawSha256"],
                          "contentCanonicalSha256": identity["canonical"],
                          "bundledAssets": identity["assets"]}.items():
        require(metadata.get(key) == expected, "Metadata mismatch: " + key)
    for key, suffix in [("debugApk", "debug"), ("releaseUnsignedApk", "release-unsigned")]:
        entry = metadata[key]
        require(entry["file"] == f"AgentGym-{version}-{suffix}.apk", "Metadata APK filename drift")
        apk = path.parent / entry["file"]
        require(entry["sha256"] == sha(apk.read_bytes()), "Metadata APK SHA drift: " + key)
        require(entry["sizeBytes"] == apk.stat().st_size, "Metadata APK size drift: " + key)
        verify_apk(apk, identity)
        require(Path(str(apk) + ".sha256").read_text(encoding="utf-8-sig") ==
                f"{entry['sha256']}  {entry['file']}\n", "APK SHA sidecar drift")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--asset", type=Path, default=ASSET)
    parser.add_argument("--out", type=Path, help="Write the actually rebuilt current package")
    parser.add_argument("--apk", action="append", type=Path, default=[])
    parser.add_argument("--metadata", type=Path)
    args = parser.parse_args()
    try:
        identity, built = verify_current(args.asset)
        for apk in args.apk:
            verify_apk(apk, identity)
        if args.metadata:
            verify_metadata(args.metadata, identity)
        if args.out:
            args.out.parent.mkdir(parents=True, exist_ok=True)
            args.out.write_bytes(built)
        print(json.dumps(identity))
        return 0
    except (AssertionError, OSError, ValueError, KeyError, TypeError,
            subprocess.CalledProcessError, zipfile.BadZipFile) as exc:
        print(f"ERROR: current content contract: {type(exc).__name__}: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
