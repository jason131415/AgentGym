"""Shared loaders for the AG-BEG-03 full-course build.

Sources of truth:
  - Original Hello-Agents course: content-src/hello-agents/chapters/chNN.json
    (16 chapters, 176 knowledge points). Used for chapter structure, KP
    coverage mapping, estimated minutes and difficulty, and the source refs of
    every rewritten knowledge point.
  - Accepted AG-BEG-01-R1 pilot (verbatim reuse): the 5 knowledge points and
    10 questions defined in tools/content_pipeline/build_beginner_pack.py.
  - AG-BEG-03 authored chapters: content-src/beginner-full/chNN.json.

The pilot knowledge points keep their stable ids (ha.beg.p1..p5) and question
ids so an in-place upgrade from the AG-BEG-02 app preserves question lineage.
"""

import hashlib
import importlib.util
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

ORIGINAL_DIR = os.path.join(ROOT, "content-src", "hello-agents", "chapters")
BEGINNER_DIR = os.path.join(ROOT, "content-src", "beginner-full")
PILOT_MODULE_PATH = os.path.join(ROOT, "tools", "content_pipeline", "build_beginner_pack.py")

CHAPTER_FILES = ["ch%02d" % i for i in range(1, 17)]


def sha256_file(path):
    with open(path, "rb") as f:
        return hashlib.sha256(f.read()).hexdigest()


def load_originals():
    """{ch_number: original chapter document} keyed 1..16."""
    originals = {}
    for idx, name in enumerate(CHAPTER_FILES, start=1):
        path = os.path.join(ORIGINAL_DIR, name + ".json")
        originals[idx] = json.load(open(path, encoding="utf-8"))
    return originals


def original_chapter_sha(idx):
    # Existing beginner sourceRefs identify the original Windows CRLF text.
    # Reproduce that identity on Linux without changing the historical files.
    with open(os.path.join(ORIGINAL_DIR, CHAPTER_FILES[idx - 1] + ".json"), "rb") as f:
        raw = f.read().replace(b"\r\n", b"\n").replace(b"\n", b"\r\n")
    return hashlib.sha256(raw).hexdigest()


def load_pilot():
    """Import build_beginner_pack.py and return (kps, questions) verbatim."""
    spec = importlib.util.spec_from_file_location("beginner_pilot", PILOT_MODULE_PATH)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return list(module.KPS), list(module.QUESTIONS)


def load_authored(idx):
    """Authored chapter file for chapter idx (1-based); None when absent."""
    path = os.path.join(BEGINNER_DIR, "ch%02d.json" % idx)
    if not os.path.exists(path):
        return None
    return json.load(open(path, encoding="utf-8"))


def load_learning_path():
    path = os.path.join(BEGINNER_DIR, "learning-path.json")
    if not os.path.exists(path):
        return None
    return json.load(open(path, encoding="utf-8"))


def original_kps(original):
    """Flatten [(section, kp)] in document order."""
    pairs = []
    for section in original["chapter"]["sections"]:
        for kp in section["knowledgePoints"]:
            pairs.append((section, kp))
    return pairs
