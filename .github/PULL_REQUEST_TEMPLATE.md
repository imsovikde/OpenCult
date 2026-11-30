## Summary

Describe the root cause addressed or feature added in plain technical terms.

## Related Issues / Hardware

- Closes #
- Scale model tested (if applicable): `Cult Smart Scale (CS-BF01)` / `Cult Smart Scale Pro (8E)` / Unit-test fixture only

## Engineering & Governance Checklist

- [ ] Read `INVARIANTS.md` and `HALL_OF_SHAME.md` before editing
- [ ] Updated `MICROENGINEERING.md` / `MOTIONENGINEERING.md` / `INVARIANTS.md` / `HALL_OF_SHAME.md` if behavior or UI changed
- [ ] Retained `GPL-3.0-or-later` license headers where applicable
- [ ] Zero hardcoded secrets, personal LAN IPs, handset serials, real scale MACs, or `BuildConfig` cloud keys
- [ ] Verified backups remain portable and Primary Member Health Connect isolation holds

## Verification Run & Observed Exit Codes

Quote the exact commands you ran after your final edit and their exit status:

- `./gradlew :core:bia:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain`:
- `python scripts/audit_repo_hygiene.py`:
- Additional checks (lint, assembleDebug, physical device test):

## Unverified Scope / Known Limitations

State plainly anything not exercised locally (e.g., physical 8-electrode handle hardware vs emulator).
