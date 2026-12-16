"""Historical v1.2.0 Final2 frozen producer contract (not the current runtime).

The frozen producer report is the identity source, independently pinned here.
Text inputs allow Git's LF/CRLF checkout conversion; runtime/APK bytes do not.
No assets, inputs, fixtures, or expectations are rewritten by this verifier.
"""

import argparse
import hashlib
import importlib.util
import json
from pathlib import Path
import re
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
REPORT = ROOT / "app/src/androidTest/assets/p6-02g/final2-manifest.json"
REPORT_SHA = "6ccd542d3474fe3bd7c12c9e0c7decb7955d65ce50dbdce4044402f9a351bea5"
AUTHOR_SHA = "88633dba749d6e1e611cfe1a5916b1977f2d3db19e97f24c29e901fa48a791ef"
ASSET = None  # Historical runtime file is no longer shipped; rebuild against frozen report.
ENTRY = "assets/content/hello-agents/hello-agents-full-v3.0.json"
spec = importlib.util.spec_from_file_location("ci_final2", ROOT / "tools/content_final2/pipeline.py")
producer = importlib.util.module_from_spec(spec)
spec.loader.exec_module(producer)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def sha(raw):
    return hashlib.sha256(raw).hexdigest()


def verify_current(asset=None):
    require(__debug__, "Producer assertions must be enabled (no Python optimization)")
    require(sha(REPORT.read_bytes().replace(b"\r\n", b"\n")) == REPORT_SHA,
            "Frozen Final2 identity report drift")
    require(sha(producer.AUTHOR.read_bytes().replace(b"\r\n", b"\n")) == AUTHOR_SHA,
            "Final2 author input drift")
    expected = json.loads(REPORT.read_bytes())
    package, report = producer.build()
    require(report == expected, "Final2 producer report differs from frozen identity")
    built = producer.encoded(package)
    raw = Path(asset or ASSET).read_bytes() if asset or ASSET else built
    require(json.loads(raw) == package, "Current asset full JSON differs from Final2 producer")
    require(raw == built, "Current asset raw bytes differ from Final2 producer")
    require(sha(raw) == expected["rawSha256"], "Current asset raw SHA drift")
    require(producer.mc.canonical_sha256(package) == expected["canonical"] ==
            package["integrity"]["payloadSha256"], "Current asset canonical SHA drift")
    require(package["contentVersion"] == expected["contentVersion"], "Content version drift")
    parent_raw = producer.PARENT.read_bytes()
    require(sha(parent_raw) == expected["parentRawSha256"], "Final2 controlled parent drift")
    parent = json.loads(parent_raw)
    require(producer.mc.canonical_sha256(parent) == expected["parentCanonical"],
            "Final2 controlled parent canonical drift")
    old_kps = {kp["id"]: kp for kp in producer.points(parent)}
    kps = producer.points(package)
    require(len(kps) == len(old_kps) == 176, "KP count drift")
    old_count = new_count = 0
    for kp in kps:
        old = old_kps[kp["id"]]
        require(len(kp["cards"]) == len(old["cards"]) == 1, "Card scope drift")
        before, after = old["cards"][0]["blocks"], kp["cards"][0]["blocks"]
        require(after[:len(before)] == before, "Legacy blocks changed: " + kp["id"])
        require(kp["id"] in producer.IDS or kp == old, "Unapproved KP changed: " + kp["id"])
        old_count += len(before)
        new_count += len(after)
    require((old_count, new_count) == (2417, 2424), "2417 old / 7 added block scope drift")
    require(package["questions"] == parent["questions"] and len(package["questions"]) == 369,
            "Protected 369 questions changed")
    return expected, built


def verify_apk(path, identity):
    with zipfile.ZipFile(path) as apk:
        require(apk.namelist().count(ENTRY) == 1, "APK must contain exactly one runtime asset")
        require(sha(apk.read(ENTRY)) == identity["rawSha256"], "APK embedded asset SHA drift")


def verify_metadata(path, identity):
    path = Path(path)
    metadata = json.loads(path.read_text(encoding="utf-8-sig"))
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
                          "contentCanonicalSha256": identity["canonical"]}.items():
        require(metadata.get(key) == expected, "Metadata mismatch: " + key)
    for key, suffix in [("debugApk", "debug"), ("releaseUnsignedApk", "release-unsigned")]:
        entry = metadata[key]
        require(entry["file"] == f"AgentGym-{version}-{suffix}.apk", "Metadata APK filename drift")
        apk = path.parent / entry["file"]
        require(entry["sha256"] == sha(apk.read_bytes()), "Metadata APK SHA drift: " + key)
        require(entry["sizeBytes"] == apk.stat().st_size, "Metadata APK size drift: " + key)
        verify_apk(apk, identity)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--asset", type=Path, default=ASSET)
    parser.add_argument("--out", type=Path, help="Write the rebuilt historical Final2 package")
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
        print(f"ERROR: historical Final2 contract: {type(exc).__name__}: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
