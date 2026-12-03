# Contributing to OpenCult

OpenCult is an independent `GPL-3.0-or-later` Android companion app for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) body composition scales. Contributions are welcome across Bluetooth packet decoding, pure-Kotlin BIA math verification, Jetpack Compose UI, accessibility testing, and documentation. All unit tests, lint checks, and repository hygiene gates run offline without cloud keys.

## How can I contribute to OpenCult?

You can contribute by capturing anonymized Bluetooth frames, writing Kotlin unit tests for BIA math, verifying Compose contrast and large-font layouts, or picking up starter issues in GitHub. Check open [`good first issue`](https://github.com/imsovikde/OpenCult/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) and [`help wanted`](https://github.com/imsovikde/OpenCult/issues?q=is%3Aissue+is%3Aopen+label%3A%22help+wanted%22) tickets, or propose an approach in [GitHub Discussions](https://github.com/imsovikde/OpenCult/discussions).

- Capture and decode `btsnoop_hci.log` frames for `0xFFF0`, `0xFFB0`, `0x181B`, or `0x181D` scales after stripping personal MAC addresses.
- Add pure-Kotlin JVM unit tests in `:core:bia` and `:core:ble`.
- Verify custom Canvas charts (`DRD:C-01..C-06`), Daylight and Obsidian theme contrast, and `360dp @ 1.5x` font scaling without text clipping.

## How do I set up a local development build?

You need JDK 17 (Temurin recommended), Android SDK (`compileSdk 36`, `minSdk 31`, `targetSdk 36`), and Python 3.12+. Official debug and release builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false` and `SupabaseConfig.Dormant`, so no `.env.local` files, Supabase projects, or API keys are required to build or run tests.

### Prerequisites

Install JDK 17, Android SDK Platform 36 with Build Tools, and Python 3.12+.

### Clone and verify

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Run pure-JVM BIA/BLE tests and all Android module unit tests
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Build debug APK and verify debug lint (release APK tasks require keystore secrets)
./gradlew :app:assembleDebug :app:lintDebug --no-daemon --max-workers=2 --console=plain

# Run repository sanitization and prose hygiene audit
python scripts/audit_repo_hygiene.py
```

### Building with the Samsung Health partner SDK

The `:core:samsunghealth` module compiles with no external SDK files using the `sdkStub` flavor (`StubSamsungHealthPlatformBridge`). If you hold an approved Samsung Health Data SDK partner `.aar`, place it at the gitignored path `core/samsunghealth/libs/samsung-health-data-api-1.1.0.aar` to enable `sdkEnabled`.

## How are the 16 Gradle modules organized?

OpenCult separates app entry wiring, core domain libraries, and feature UI modules across 16 Gradle subprojects. Core math modules keep zero Android framework imports so unit tests execute fast on the JVM, and feature screens consume visual and motion tokens solely from `:core:designsystem`.

```text
app/                    Application shell, Hilt wiring, MainActivity, NavHost
core/audio/             Scale lock audio synthesis & ringer-gated toggles
core/bia/               Pure-Kotlin dual-freq 8E / 4E BIA math & 75 metrics
core/ble/               blessed-kotlin GATT client, 0xCF/0xBE/0xDF parsers, state machine
core/database/          Room SQLite DAOs, migrations, matching, .opencult AES-256-GCM backups
core/designsystem/      OpenCultTheme, OpenCultMotion, Canvas charts, 3D CAD visualizer
core/healthconnect/     Health Connect 2-way read/write gateway + Primary isolation
core/samsunghealth/     Dual-flavor Samsung Health adapter (sdkStub / sdkEnabled)
core/sync-supabase/     Dormant CloudSyncProvider boundary, SecureVault, SAF BackupManager
feature/onboarding/     3-step zero-account setup + Restore from Backup
feature/home/           Dashboard hero trends, daily steps/sleep context, recovery readiness
feature/weighin/        Live 3D CAD scale monitor, phase transitions, multi-member matching
feature/bodymap/        5-segment 8-electrode anatomical map (Pro tier)
feature/reports/        Multi-horizon analytics (Weekly / Monthly / Yearly / Lifetime)
feature/profiles/       Household profiles (max 10), permissions, encrypted Export/Restore
feature/inspector/      7-tap Developer BLE packet inspector + BYOD readiness view
```

## What rules apply to pull requests?

Read `INVARIANTS.md`, `HALL_OF_SHAME.md`, `MICROENGINEERING.md`, and `MOTIONENGINEERING.md` before changing source code. Every pull request must preserve `GPL-3.0-or-later` headers, use only `OpenCultTheme` and `OpenCultMotion` tokens inside UI screens, and pass `python scripts/audit_repo_hygiene.py` with zero secrets or leaked identifiers.

1. Decode BLE bytes only from a captured `btsnoop_hci.log` trace with a unit test in `ScaleFrameParserTest`, and leave body fat and muscle metrics blank when `hasMeasuredBia == false` (`INV-01`, `INV-02`, `INV-54`).
2. Never commit personal IP addresses, phone serial numbers, real scale MACs, `.env.local`, keystores, or `.aar` binaries (`INV-62`).
3. Keep CodeQL checks clean by avoiding unread local variables, boxed primitive copies, and redundant null checks (`INV-36`, `INV-65`).
4. Include a regression test plus matching entries in `HALL_OF_SHAME.md` and `INVARIANTS.md` for every bug fix (`INV-23`).

## How do I submit a pull request?

Branch from `main` using a descriptive name (`feat/...`, `fix/...`, `docs/...`) and keep commits signed and focused on one logical concern. Run `./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain`, `:app:lintDebug`, and `python scripts/audit_repo_hygiene.py` locally. Complete `.github/PULL_REQUEST_TEMPLATE.md` with the exact commands and exit codes you observed.
