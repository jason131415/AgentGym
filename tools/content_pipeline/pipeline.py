"""Offline Content Package producer. Run with Python 3, no third-party packages."""

import argparse
import json
import sys
import tempfile
from pathlib import Path

from canonical import canonical_sha256
from producer_validator import validate
from provenance import all_refs, verify_source
from report import make_report


def _unique_pairs(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"duplicate JSON key: {key}")
        result[key] = value
    return result


def read_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8-sig"), object_pairs_hook=_unique_pairs)


def _manifest_file(root, name):
    relative = Path(name)
    target = (root / relative).resolve()
    if relative.is_absolute() or ".." in relative.parts or not target.is_relative_to(root):
        raise ValueError(f"manifest file escapes authoring root: {name}")
    return target


def load(manifest_path):
    path = Path(manifest_path).resolve()
    root = path.parent
    manifest = read_json(path)
    if manifest.get("pipelineVersion") != "1" or manifest.get("schemaVersion") != "1.1":
        raise ValueError("unsupported pipeline or schema version")
    files = manifest.get("chapterFiles", [])
    if not files or len(files) != len(set(files)):
        raise ValueError("chapterFiles must be nonempty and unique")
    course = read_json(_manifest_file(root, manifest["courseFile"]))
    lock = read_json(_manifest_file(root, manifest["sourceLockFile"]))
    fragments = [read_json(_manifest_file(root, name)) for name in files]
    chapters, questions = [], []
    for fragment in fragments:
        if set(fragment) != {"chapter", "questions"}:
            raise ValueError("chapter fragment requires exactly chapter and questions")
        chapters.append(fragment["chapter"])
        questions.extend(fragment["questions"])
    package = {"schemaVersion": manifest["schemaVersion"],
               "packageId": manifest["packageId"],
               "contentVersion": manifest["contentVersion"],
               "generatedAt": manifest["generatedAt"],
               "course": course, "chapters": chapters, "questions": questions, "assets": []}
    digest = canonical_sha256(package)
    package["integrity"] = {"algorithm": "sha256", "payloadSha256": digest}
    errors, warnings = validate(package, lock)
    if digest != manifest.get("expectedCanonicalSha256"):
        errors.append(f"canonical SHA drift: {digest} != {manifest.get('expectedCanonicalSha256')}")
    if [c["id"] for c in chapters] != [item["chapterId"] for item in lock.get("files", [])]:
        errors.append("chapterFiles order differs from source lock chapter order")
    return manifest, lock, package, errors, warnings


def encoded(package):
    return (json.dumps(package, ensure_ascii=False, indent=2, allow_nan=False) + "\n").encode("utf-8")


def write(path, content):
    target = Path(path)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(content)


def _show(errors, warnings):
    for warning in warnings:
        print(f"WARNING: {warning}")
    for error in errors:
        print(f"ERROR: {error}", file=sys.stderr)
    print(f"errors={len(errors)} warnings={len(warnings)}")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    for name in ("build", "lint", "verify", "verify-source", "report"):
        command = commands.add_parser(name)
        command.add_argument("--manifest", required=True, type=Path)
        if name in ("build", "report"):
            command.add_argument("--out", required=True, type=Path)
        if name == "verify":
            command.add_argument("--asset", required=True, type=Path)
        if name == "verify-source":
            command.add_argument("--source-root", required=True, type=Path)
    scaffold = commands.add_parser("scaffold-chapter")
    scaffold.add_argument("--number", required=True, type=int)
    scaffold.add_argument("--out", required=True, type=Path)
    args = parser.parse_args(argv)
    try:
        if args.command == "scaffold-chapter":
            if args.number < 1 or args.out.exists():
                raise ValueError("chapter number must be positive and output must not exist")
            skeleton = {"chapter": {"id": f"ha.ch{args.number:02d}", "title": "",
                                    "order": args.number, "summary": "", "sections": [],
                                    "chapterTestQuestionIds": []}, "questions": []}
            write(args.out, encoded(skeleton))
            print(f"Created {args.out}. Add it to chapterFiles manually after authoring and review.")
            return 0
        manifest, lock, package, errors, warnings = load(args.manifest)
        if args.command == "verify-source":
            source_errors, head = verify_source(package, lock, args.source_root)
            errors.extend(source_errors)
            print(f"source-root HEAD: {head}")
            print(f"SourceRefs checked: {sum(1 for _ in all_refs(package))}")
        elif args.command == "verify" and not errors:
            with tempfile.TemporaryDirectory() as temp:
                built = Path(temp) / "content.json"
                write(built, encoded(package))
                asset = read_json(args.asset)
                if asset.get("integrity", {}).get("payloadSha256") != package["integrity"]["payloadSha256"]:
                    errors.append("asset canonical SHA differs from generated package")
                if canonical_sha256(asset) != package["integrity"]["payloadSha256"]:
                    errors.append("asset payload hash differs from generated package")
                if asset != read_json(built):
                    errors.append("asset JSON differs from generated package")
                if not errors:
                    print("asset canonical SHA and parsed JSON match")
        elif args.command == "build" and not errors:
            write(args.out, encoded(package))
            print(f"built {args.out} SHA-256={package['integrity']['payloadSha256']}")
        elif args.command == "report":
            write(args.out, make_report(package, lock, errors, warnings).encode("utf-8"))
            print(f"wrote {args.out}")
        _show(errors, warnings)
        return 1 if errors else 0
    except (OSError, ValueError, KeyError, TypeError, json.JSONDecodeError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
