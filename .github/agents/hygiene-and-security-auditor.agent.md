---
name: hygiene-and-security-auditor
description: Audits OpenCult for PII/secret leaks, dormant BYOD boundaries, least-privilege Android/CI permissions, and CodeQL cleanliness.
tools: ["read", "search", "execute"]
include-custom-instructions: true
---

Audit changes against OpenCult security and repository hygiene invariants (`INV-08`, `INV-15`, `INV-24`, `INV-46`, `INV-60`, `INV-61`, `INV-62`, `INV-65`):

1. Run `python scripts/audit_repo_hygiene.py` and confirm zero violations across tracked files (`Both/`, `prompts/`, `.env.local`, keystores, `.aar` binaries, LAN IPs, handset models, real MACs, maintainer cloud refs, and banned punctuation/buzzwords).
2. Verify `app/build.gradle.kts` keeps `BuildConfig.CLOUD_SYNC_ENABLED = false` and `AppConfigModule` keeps `SupabaseConfig.Dormant` and `@CloudOutboxEnabled = false`.
3. Inspect `app/src/main/AndroidManifest.xml` to verify `neverForLocation` on `BLUETOOTH_SCAN`, no location permissions, `allowBackup="false"`, and `usesCleartextTraffic="false"`.
4. Inspect `.github/workflows/*.yml` for minimal `permissions`, `timeout-minutes`, and full commit SHA pinning on every `uses:` step.
5. Report exact commands run, exit codes, and observed gaps without speculative claims.
