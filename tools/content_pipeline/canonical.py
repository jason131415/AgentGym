"""Canonical JSON compatible with Android CanonicalSha256.kt."""

import hashlib
import json


def canonical_bytes(document):
    if not isinstance(document, dict):
        raise ValueError("Content package root must be an object")
    payload = {key: value for key, value in document.items() if key != "integrity"}
    return json.dumps(payload, ensure_ascii=False, sort_keys=True,
                      separators=(",", ":"), allow_nan=False).encode("utf-8")


def canonical_sha256(document):
    return hashlib.sha256(canonical_bytes(document)).hexdigest()
