---
applyTo: "README.md,SECURITY.md,SUPPORT.md,CONTRIBUTING.md,CODE_OF_CONDUCT.md,CHANGELOG.md,llms.txt,llms-full.txt,docs/**/*.md,docs/**/*.html,docs/**/*.txt"
---

# Public Documentation & AEO Writing Rules

- Write active, verifiable technical prose aligned with `scripts/audit_repo_hygiene.py` (`INV-62`) and `humanizer` standards.
- Never use em dashes, en dashes, double hyphens as prose dashes, curly quotes, or any banned promotional cliché listed in `BANNED_SLOP_WORDS` inside `scripts/audit_repo_hygiene.py` and `AGENTS.md` section 0.7.
- Use periods, commas, colons, or parentheses instead of dashes in prose, and avoid "not X, but Y" contrasts or forced three-item marketing lists.
- Keep all metric counts (42 consumer-visible standard metrics / 75 total catalog metrics), module counts (16 Gradle modules), Android SDK levels (`minSdk 31`, `targetSdk 36`), and encryption parameters (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM`) consistent with code and `CITATION.cff`.
- Keep hardware reverse-engineering documentation strictly framed around owner interoperability and nominative trademark separation from Curefit Healthcare Pvt. Ltd., Cult.fit, and Cultsport.
- Preserve the 4-card `Interface Gallery` in `README.md` (`INV-64`).
