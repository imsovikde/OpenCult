# Roadmap and governance

OpenCult is an open-source `GPL-3.0-or-later` Android app for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) scales. Every pull request is checked against the automated rules in `INVARIANTS.md`, known regression records in `HALL_OF_SHAME.md`, and CI tests.

## What is on the OpenCult roadmap?

Planned work focuses on expanding hardware protocol support, adding optional user-configured backup sync, translating the UI, and validating Pro handle captures across firmware revisions. All roadmap items preserve offline defaults and verified hardware rules.

1. Add decoders for more `0xFFF0`, `0xFFB0`, and `0x181B` OEM scale models backed by anonymized `btsnoop_hci.log` captures and `ScaleFrameParserTest` fixtures.
2. Add an optional settings UI so users can attach personal Supabase Postgres or Cloudflare Worker + D1 endpoints via `SecureVault` without bundling maintainer servers (`INV-60`).
3. Move UI strings into localized `strings.xml` files with `360dp @ 1.5x` accessibility coverage and plain-English copy (`INV-42`, `ConsumerCopyPolicyTest`).
4. Validate multi-user `0xBE` and `0xDF` handle captures across `Cult Smart Scale Pro (8E)` firmware revisions (`INV-01`, `INV-02`).

## How does OpenCult enforce quality and release security?

OpenCult enforces raw packet immutability, zero-fabrication BIA math, single-Primary Health Connect isolation, custom Canvas parity, offline defaults, backup cryptography, and zero open CodeQL alerts through invariants `INV-01` through `INV-65` in `INVARIANTS.md`. Every bug fix requires a regression test alongside matching entries in `HALL_OF_SHAME.md` and `INVARIANTS.md` (`INV-23`). Release tags (`v*`) generate changelogs via `.github/release.yml`, `SHA256SUMS.txt` checksums, and SLSA build attestations (`actions/attest@v4`), while vulnerability reports follow `SECURITY.md` with a 72-hour acknowledgment target.

## What license does OpenCult use and what upstream work does it build on?

OpenCult is licensed under `GPL-3.0-or-later` (`LICENSE`), so modified or adapted source files must retain `GPL-3.0-or-later` headers. Bluetooth frame analysis and body composition models adapt notes and equations published under `GPL-3.0-or-later` by [openScale](https://github.com/oliexdev/openScale) (`CultSmartScaleProHandler`, `OneByoneHandler`, `StandardImpedanceLib`, `S400BodyComposition`).
