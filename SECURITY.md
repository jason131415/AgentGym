# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in **AgentGym**, please **do not** disclose it in a public GitHub issue.

Instead, please report it privately via **GitHub Security Advisories** ("Security" → "Advisories" → "Report a vulnerability" in this repository). Include:

- A clear description of the vulnerability and potential impact;
- Steps to reproduce or a minimal proof of concept;
- Suggested remediation if you have one.

We will acknowledge your report promptly and coordinate a fix before public disclosure.

## Privacy & Security Architecture

- **Offline-First & Zero Network Permissions**: AgentGym does not declare `android.permission.INTERNET` and embeds no analytics, crash reporting, ads, push, or network SDKs. External repository links open only via the system browser (`Intent`).
- **On-Device Data Storage**: All learning progress, answers, wrong-answer history, review schedules, mastery snapshots, notes, highlights, and bookmarks remain strictly in local private storage (Room3 database `agentgym.db` + DataStore). System backup is disabled (`android:allowBackup="false"`).
- **Content Package Integrity**: Bundled course packages are validated against strict schema contracts and canonical SHA-256 checksums before atomic import. User-owned tables have no foreign-key cascade deletes from course content tables.
- **Release Signing Hygiene**: Production release builds read signing credentials strictly from `AGENTGYM_SIGNING_*` environment variables (never from committed properties files). Never commit `*.keystore`, `*.jks`, `*.p12`, `*.pfx`, or `local.properties` to version control.
- **APK Verification**: Official releases publish `AgentGym-<version>.apk.sha256` and `AgentGym-<version>-metadata.json` so users can independently verify APK checksums and production signer certificate identity (see [docs/production-signing-identity.md](docs/production-signing-identity.md)).
