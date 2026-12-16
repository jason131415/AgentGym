"""Verify SourceRef coordinates against a pinned local Git checkout.

Dual-layer provenance (formal spec, A+):
- lock.commitSha   = repository snapshot commit SHA (git rev-parse HEAD)
- lock.files[].blobSha = Git blob SHA of each source Markdown file (git rev-parse HEAD:<path>)
- SourceRef.sourceSha  = the file blob SHA, NOT the repository commit SHA
"""

import re
import subprocess
from pathlib import Path


def all_refs(package):
    for chapter in package["chapters"]:
        for section in chapter["sections"]:
            for kp in section["knowledgePoints"]:
                for ref in kp["sourceRefs"]:
                    yield kp["id"], ref
    for question in package["questions"]:
        for ref in question["sourceRefs"]:
            yield question["id"], ref


def _heading_scopes(lines):
    headings, stack, fence = [], [], None
    for line_no, text in enumerate(lines, 1):
        marker = re.match(r"^\s*(`{3,}|~{3,})", text)
        if marker:
            symbol = marker.group(1)[0]
            if fence is None:
                fence = symbol
            elif fence == symbol:
                fence = None
            continue
        if fence:
            continue
        match = re.match(r"^ {0,3}(#{1,6})\s+(.+?)\s*#*\s*$", text)
        if not match:
            continue
        level, title = len(match.group(1)), match.group(2).strip()
        while stack and stack[-1][0] >= level:
            stack.pop()
        stack.append((level, title))
        headings.append((line_no, level, [item[1] for item in stack]))
    scopes = []
    for index, (start, level, path) in enumerate(headings):
        end = len(lines)
        for later, later_level, _ in headings[index + 1:]:
            if later_level <= level:
                end = later - 1
                break
        scopes.append((start, end, path))
    return scopes


def verify_source(package, lock, source_root):
    root = Path(source_root).resolve()
    errors = []

    # Step 1: source-root must be a Git repository root.
    proc = subprocess.run(["git", "-C", str(root), "rev-parse", "--show-toplevel"],
                          capture_output=True, text=True, encoding="utf-8")
    if proc.returncode or Path(proc.stdout.strip()).resolve() != root:
        return [f"source-root is not a Git repository root: {root}"], None

    # Step 2: repository HEAD must equal lock.commitSha (repository snapshot gate).
    proc = subprocess.run(["git", "-C", str(root), "rev-parse", "HEAD"],
                          capture_output=True, text=True, encoding="utf-8")
    if proc.returncode:
        return ["cannot read source-root HEAD"], None
    head = proc.stdout.strip()
    commit_sha = lock.get("commitSha")
    if head != commit_sha:
        errors.append(f"HEAD {head} differs from lock commitSha {commit_sha}")

    # Step 3: each locked file's Git blob SHA must equal lock.files[].blobSha,
    # and the working-tree file content must equal the locked blob
    # (working-tree blob gate; not a repo-wide clean check).
    files = lock.get("files", [])
    blob_by_path = {}
    for entry in files:
        rel = entry.get("path", "")
        proc = subprocess.run(["git", "-C", str(root), "rev-parse", f"HEAD:{rel}"],
                              capture_output=True, text=True, encoding="utf-8")
        if proc.returncode:
            errors.append(f"{rel}: file not found in repository HEAD")
            continue
        blob = proc.stdout.strip()
        blob_by_path[rel] = blob
        if blob != entry.get("blobSha"):
            errors.append(f"blob {blob} differs from lock blobSha {entry.get('blobSha')} for {rel}")
        proc = subprocess.run(["git", "-C", str(root), "hash-object", rel],
                              capture_output=True, text=True, encoding="utf-8")
        if proc.returncode:
            errors.append(f"{rel}: cannot hash working-tree file")
            continue
        working_blob = proc.stdout.strip()
        if working_blob != entry.get("blobSha"):
            errors.append(f"working-tree blob {working_blob} differs from lock blobSha {entry.get('blobSha')} for {rel}")

    # Steps 4-5: SourceRefs must match the locked file blob, plus existing provenance.
    files_by_path = {entry.get("path"): entry for entry in files}
    cache = {}
    for owner, ref in all_refs(package):
        repo, path = ref.get("repository"), ref.get("path")
        if repo != lock.get("repository"):
            errors.append(f"{owner}: SourceRef repository differs from lock")
        relative = Path(path)
        target = (root / relative).resolve()
        if relative.is_absolute() or ".." in relative.parts or not target.is_relative_to(root):
            errors.append(f"{owner}: source path escapes source-root")
            continue
        entry = files_by_path.get(path)
        if entry is None:
            errors.append(f"{owner}: no source lock entry for {path}")
            continue
        if ref.get("sourceSha") != entry.get("blobSha"):
            errors.append(f"{owner}: SourceRef sourceSha differs from lock blobSha")
        if ref.get("sourceSha") != blob_by_path.get(path):
            errors.append(f"{owner}: SourceRef sourceSha differs from repository blob")
        if not target.is_file():
            errors.append(f"{owner}: source path missing: {relative}")
            continue
        if target not in cache:
            lines = target.read_text(encoding="utf-8-sig").splitlines()
            cache[target] = (lines, _heading_scopes(lines))
        lines, scopes = cache[target]
        start, end = ref.get("lineStart"), ref.get("lineEnd")
        if type(start) is not int or type(end) is not int or start < 1 or end < start or end > len(lines):
            errors.append(f"{owner}: line range out of bounds: {start}-{end}/{len(lines)}")
            continue
        heading_path = ref.get("headingPath", [])
        matches = [(a, b) for a, b, p in scopes if p == heading_path]
        if not matches:
            errors.append(f"{owner}: headingPath missing: {heading_path}")
        elif not any(a <= start and end <= b for a, b in matches):
            errors.append(f"{owner}: line range outside deepest heading scope: {start}-{end}")
    return errors, head
