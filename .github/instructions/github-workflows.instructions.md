---
applyTo: ".github/workflows/**/*.yml,.github/workflows/**/*.yaml"
---

# GitHub Actions Workflow Rules

- Declare explicit least-privilege `permissions` at the workflow or job level (default `contents: read`; scope `contents: write`, `attestations: write`, `id-token: write`, `pages: write`, or `security-events: write` strictly to the single job that requires it).
- Set `timeout-minutes` on every job.
- Pin every third-party `uses:` action to a full 40-character commit SHA with an inline version comment (for example `# v7.0.1`).
- Never decode signing keystores or proprietary `.aar` secrets on untrusted pull request events (`pull_request_target` is forbidden for untrusted code).
- For CodeQL `java-kotlin` manual builds, keep `--no-build-cache --rerun-tasks` so Kotlin compilation emits full bytecode coverage.
- Run `python scripts/audit_repo_hygiene.py` in CI to catch leaked identifiers or prose rule violations (`INV-62`).
