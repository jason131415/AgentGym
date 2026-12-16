<div align="center">

# AgentGym

### An Offline-First Android App to Learn AI Agents Systematically — Follow a Path, Practice Immediately, Retain Long-Term

[简体中文](README.md) | **English**

[![Android CI](https://github.com/jason131415/AgentGym/actions/workflows/android-ci.yml/badge.svg)](https://github.com/jason131415/AgentGym/actions/workflows/android-ci.yml)
[![Release v1.4.1](https://img.shields.io/badge/Release-v1.4.1-2563eb)](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)
[![Code License: Apache-2.0](https://img.shields.io/badge/Code%20License-Apache--2.0-blue.svg)](LICENSE)
[![Content License: CC BY-NC-SA 4.0](https://img.shields.io/badge/Content%20License-CC%20BY--NC--SA%204.0-64748b.svg)](CONTENT-LICENSE.md)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%2F%20M3-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Offline-first](https://img.shields.io/badge/Offline--First-No%20INTERNET%20Permission-0F766E)](docs/privacy.md)
[![Course: 176 KPs / 352 Questions](https://img.shields.io/badge/Course-176%20KPs%20%C2%B7%20352%20Questions-4353E5)](#bundled-curriculum)

[Why AgentGym](#why-agentgym) · [Learning Loop](#end-to-end-offline-learning-loop) · [Highlights](#key-highlights) · [Screenshots](#screenshots) · [Quick Start](#quick-start) · [Curriculum](#bundled-curriculum) · [Architecture](#architecture--project-structure) · [Roadmap](#roadmap) · [Contributing](#contributing)

<br />

<img src="docs/images/hero-showcase.png" alt="AgentGym Home Screen, 14-Stop Learning Path Progress, and Dark Mode Preview" width="96%" />

</div>

---

## Why AgentGym?

Learning materials on AI Agents are everywhere, yet beginners routinely get stuck in the same loop: **bookmarking massive tutorials, rarely finishing them, struggling to verify real understanding, and forgetting concepts weeks later**. Reading raw Markdown repositories on a phone adds friction—broken offline access, dense layouts, no checkpoint exercises, and no mistake tracking.

**AgentGym** is an **offline-first, zero-network-permission, zero-account** native Android learning app (Kotlin + Jetpack Compose / Material 3). It adapts the open-source Chinese curriculum **[Hello-Agents](https://github.com/datawhalechina/hello-agents)** by Datawhale into a structured, beginner-friendly mobile learning loop bundled directly inside the APK:

| Common AI Agent Self-Study Pain Points | How AgentGym Solves Them |
|---|---|
| Long tutorials feel overwhelming; easy to lose direction mid-way | **14-Stop Recommended Path**: Organizes 176 knowledge points into 79 required + 97 optional stops, surfacing the exact next step on Home—with 1-tap switching to the full 16-chapter outline sharing the same progress |
| Reading passively creates an illusion of competence | **Immediate Practice with Misconception Explanations**: Every knowledge point pairs with 2 checkpoint questions (352 total). Wrong answers explain *why* each distractor looks tempting yet fails in practice |
| Mistakes fade away and progress bars conflate "opened" with "mastered" | **1 / 3 / 7 / 30-Day Spaced Review + Honest Metrics**: Mistakes schedule automatic reviews and persist in a dedicated Wrong-Answer History; reading progress, practice accuracy, and mastery are tracked strictly separately |
| Concerns over ads, mandatory sign-up, or cloud tracking | **100% Offline-First Privacy**: No `android.permission.INTERNET`, zero analytics/ads/crash/network SDKs, `allowBackup="false"`, and all user progress/notes stay strictly on-device |
| Course content updates risking corruption or deletion of user history | **Content / User Data Isolation**: Room3 user tables never cascade-delete from content tables, preserving answer snapshots, notes, highlights, and schedules across atomic content upgrades |

---

## End-to-End Offline Learning Loop

```mermaid
flowchart LR
    A["1. Follow a Path<br/>14-Stop Path / Full 16 Chapters<br/>Direct Next Step on Home"] --> B["2. Structured Reading<br/>6 Content Block Types<br/>Position Restore & Glossary"]
    B --> C["3. Checkpoint Practice<br/>2 Questions per KP<br/>Distractor Misconception Notes"]
    C --> D["4. Spaced Review<br/>Persistent Mistake History<br/>1 / 3 / 7 / 30-Day Schedule"]
    D --> E["5. Mastery & Tools<br/>Knowledge Map & Chapter Tests<br/>Bookmarks, Notes, Highlights & Search"]
```

---

## Key Highlights

- **Beginner-Focused Path & Dual Navigation**:
  - Growth-oriented Home screen highlights your current stop, step progress, and exact next knowledge point;
  - Seamlessly switch between the **14-Stop Recommended Path** (79 core + 97 optional) and the **Full 16-Chapter Curriculum** while sharing a single unified learning record;
  - Light / Dark Material 3 themes with font-scaling support and automatic reading position restoration.
- **Honest Metrics & Spaced Retention**:
  - **Explicit Completion**: Reading only completes when you tap "Complete Reading", never from accidental scrolling;
  - **Checkpoint, Random Practice & Chapter Tests**: Deterministic option ordering, resumable sessions, immutable answer snapshots, and 80%-pass chapter tests with weak-point diagnosis;
  - **Persistent Wrong-Answer History**: Every incorrect attempt is preserved independently and automatically enters a fixed `1 / 3 / 7 / 30`-day spaced review queue.
- **Built-In Offline Study Toolkit**:
  - **322 Bilingual Glossary Terms** linked back to their source knowledge points;
  - Bookmarks, block-level highlights, personal notes, and instant **offline search** across both curriculum text and user notes with direct anchor navigation.
- **Deterministic Content Pipeline & Verifiable Builds**:
  - Bundled JSON course packages conform to strict schemas (`docs/content-schema/`), verified by **Canonical SHA-256** checksums before atomic Room3 import;
  - Automated GitHub Actions CI validates content determinism, upstream `SourceRef` provenance, unit tests, Android Lint, Debug/Release builds, and APK asset contracts.

---

## Screenshots

The hero banner above previews the **Home Dashboard**, **14-Stop Path Progress**, and **Material 3 Dark Mode**.

Below is the core study loop—**Structured Knowledge Card Reader**, **Checkpoint Practice**, and **Misconception Breakdown & Source Attribution**:

<div align="center">
  <img src="docs/images/features-reader-practice.png" alt="AgentGym Knowledge Card Reader, Checkpoint Practice, and Misconception Breakdown" width="96%" />
</div>

> Screenshots were captured on test devices (v1.4.0 preview; core UI shipped in v1.4.1). Individual full-resolution screenshots are available in [`docs/screenshots/readme/`](docs/screenshots/readme/).

---

## Quick Start

### Option A: Learners (Install Signed APK in 30 Seconds)

1. Download **`AgentGym-1.4.1.apk`** (~12.6 MiB, Android 7.0 / API 24+) from **[GitHub Releases (v1.4.1)](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)**.
2. Allow installation from your browser/file manager on Android and open the app—no login or internet connection required.
3. Optional verification using `AgentGym-1.4.1.apk.sha256` and `AgentGym-1.4.1-metadata.json` in the same release:
   - APK SHA-256: `c7b0ce225563f838c8ffdfb8be4e1bb5cdd4390530b97164bce040bfb304e727`
   - Production signer fingerprint: [docs/production-signing-identity.md](docs/production-signing-identity.md)

> **Upgrading from v1.2.0?** Because v1.4.1 rewrote the entire curriculum and question bank for beginners, lossless migration of v1.2.0 learning history is not guaranteed. Fresh installation is recommended (note that uninstalling removes local progress).

### Option B: Developers (Build Locally in 5 Minutes)

#### Prerequisites
- **Android Studio** (latest stable) and **JDK 17**
- **Android SDK Platform 37** & **Build-Tools 37** (API 24+ emulator/device for instrumented tests)
- **Python 3.10+** (for content verification scripts)

> **Windows Note**: Clone the repository into a **pure ASCII path** (e.g., `C:\dev\AgentGym`) to avoid JDK `@argfile` encoding issues on non-ASCII Windows paths (see [docs/development.md](docs/development.md)).

```bash
# 1. Clone the repository
git clone https://github.com/jason131415/AgentGym.git
cd AgentGym

# 2. Verify bundled beginner curriculum & exact asset bytes
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json

# 3. Run JVM unit tests, Lint, and assemble Debug APK
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Debug output: `app/build/outputs/apk/debug/app-debug.apk`. Without `AGENTGYM_SIGNING_*` environment variables, `./gradlew assembleRelease` builds an unsigned release APK (see [docs/release-signing.md](docs/release-signing.md)).

---

## Bundled Curriculum

The bundled Chinese curriculum is adapted from Datawhale's open-source **[Hello-Agents](https://github.com/datawhalechina/hello-agents)** tutorial (pinned verification snapshot: [jason131415/hello-agents](https://github.com/jason131415/hello-agents)), rewritten for readers without an AI engineering background:

| Dimension | v1.4.1 Bundled Scope | Details |
| --- | --- | --- |
| Chapters & Sections | **16 Chapters / 78 Sections** | From agent fundamentals and LLMs to frameworks, memory, context engineering, evaluation, and capstone projects |
| Knowledge Points | **176 Knowledge Points** | ~4–10 min each; 6 block types (paragraph, bullet list, numbered list, callout, code, table) |
| Practice Bank | **352 Questions** | 2 checkpoint questions per knowledge point, with distractor-level misconception explanations |
| Learning Path | **14 Stops** | Covers all 176 KPs (79 core + 97 optional), switchable anytime with the full curriculum |
| Glossary | **322 Terms** | Bilingual definitions linked directly to source knowledge points |

---

## Architecture & Project Structure

Strict unidirectional layering: **Compose UI → ViewModel → Repository → Room3 / DataStore / Assets**.

```text
AgentGym/
├── .github/
│   ├── workflows/android-ci.yml      # Full CI: content verification, unit tests, Lint, APK build & static gates
│   └── ISSUE_TEMPLATE/               # Bug report & curriculum errata templates
├── app/
│   ├── build.gradle.kts              # minSdk 24, targetSdk 37, env-isolated production signing
│   └── src/
│       ├── main/
│       │   ├── assets/content/       # Bundled beginner curriculum, 14-stop path, and 322-term glossary
│       │   └── java/com/jason/agentgym/
│       │       ├── core/             # Room3 database & explicit Migrations, Navigation3, M3 theme, components
│       │       ├── data/             # Content importer/validator, DAOs, Repositories, DataStore
│       │       ├── domain/           # Judging, spaced review scheduling, mastery, search, study tools
│       │       └── feature/          # home / learn / reader / practice / review / map / search / profile / about
│       ├── test/                     # 34 JVM unit test files
│       └── androidTest/              # 45 instrumented test files (Migrations & content-update protection)
├── content-src/                      # Authoring sources (beginner-full/) & upstream source locks (hello-agents/)
├── tools/                            # Deterministic content builders, schema/quality gates & tests
├── scripts/                          # Byte-identity verifiers, RC packaging, and contract tests
├── docs/                             # Architecture, development guide, contracts, privacy, release notes & visuals
├── LICENSE                           # Source code license (Apache-2.0)
├── CONTENT-LICENSE.md                # Bundled curriculum license (CC BY-NC-SA 4.0)
├── NOTICE                            # Dual-license boundary & copyright notices
├── CONTRIBUTING.md                   # Contribution guidelines
└── SECURITY.md                       # Security policy & offline privacy architecture
```

---

## Local Verification

```bash
# Content & contract verification
python -m unittest discover -s tools/content_pipeline/tests
python -m unittest discover -s tools/content_final2/tests -v
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json
python scripts/verify-historical-final2.py --out build/content/historical-final2.json
python -m unittest discover -s scripts/tests -v

# Android build, tests & Lint
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew lintRelease assembleRelease
```

---

## Roadmap

- [x] Offline-first native Android architecture (Kotlin + Jetpack Compose / Material 3 + Room3 + Hilt + Navigation3)
- [x] Beginner-adapted Hello-Agents curriculum (16 chapters, 176 KPs, 352 questions with distractor rationales, 322 glossary terms)
- [x] 14-stop recommended path + full-course switcher, growth Home screen, and Dark Mode
- [x] Persistent Wrong-Answer History, 1/3/7/30-day spaced review, chapter tests, and isolated metrics
- [x] Bookmarks, block highlights, notes, offline search, signed v1.4.1 release, and full Android CI
- [ ] Community semantic review & errata pass across all 176 KPs and 352 questions
- [ ] Small-group real-user pilot (5–10 learners, 7–14 days) and extended device regression
- [ ] Local offline JSON backup/restore for seamless device migration
- [ ] Multi-pack open curriculum support built on the declarative Content Package Schema

---

## Contributing

Bug reports, curriculum/question errata, and Pull Requests are welcome! Before contributing, please check:

- Contribution Guide: [CONTRIBUTING.md](CONTRIBUTING.md)
- Security & Privacy Policy: [SECURITY.md](SECURITY.md)
- Engineering Invariants: [AGENTS.md](AGENTS.md)

If AgentGym helps you learn AI Agents systematically, consider giving the repo a **Star**!

---

## Privacy, Dual License & Acknowledgements

- **Offline-First Privacy**: AgentGym declares no `android.permission.INTERNET` and embeds no third-party telemetry, ads, or network SDKs. All learning records stay on your device (see [docs/privacy.md](docs/privacy.md)).
- **Archive Note**: This public repository starts from a clean `v1.4.1` snapshot matching the production-signed v1.4.1 APK byte-for-byte. Early development history and full acceptance evidence archives are retained in the private repository `AgentGym-archive`.
- **Dual License** (see [NOTICE](NOTICE)):
  - **Application source code, build scripts, and tooling**: Licensed under **[Apache License 2.0](LICENSE)**.
  - **Bundled curriculum, learning paths, glossary, and question bank**: Adapted from Datawhale's **[Hello-Agents](https://github.com/datawhalechina/hello-agents)** (copyright **Hello-Agents / Datawhale contributors**) and licensed under **[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)** (Attribution-NonCommercial-ShareAlike 4.0 International). See [CONTENT-LICENSE.md](CONTENT-LICENSE.md) and [docs/content-attribution.md](docs/content-attribution.md). Commercial use of the bundled Hello-Agents content is prohibited; if you build a commercial app from AgentGym's source code, remove and replace the Hello-Agents content assets.
