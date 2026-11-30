# Contributing to OpenCult

Thank you for helping improve OpenCult, an independent open-source Android companion app for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) smart scales.

---

## Ways to Contribute

- **Capture and decode Bluetooth frames (`btsnoop_hci.log`):** Help expand compatibility for newer firmware revisions or OEM variants sharing the `0xFFF0` / `0xFFB0` / `0x181B` / `0x181D` GATT families. Always strip personal MAC addresses before uploading captures.
- **Test body composition math (`:core:bia`):** Pure-Kotlin JVM unit tests run in seconds with zero Android dependencies.
- **UI craft & accessibility:** Help keep every chart custom Canvas (`DRD:C-01..C-10`), preserve Daylight Clinical Pastel & Obsidian Night contrast, and keep `360dp @ 1.5x` fontScale free of clipping.
- **Documentation & translations:** Improve hardware setup guides, Wiki articles, and plain-language health explanations.

---

## Local Development Setup

### Prerequisites

- **JDK 17** (Temurin recommended; CI runs Java 17)
- **Android SDK** (`compileSdk 36`, `minSdk 31`, `targetSdk 36`)
- **Python 3.12+** (only required for running the repository hygiene audit script)

### Clone and Run Tests

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Run pure-JVM BIA math tests + all Android module unit tests
./gradlew :core:bia:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Build debug APK (runs 100% local-first with zero cloud keys required)
./gradlew :app:assembleDebug

# Run repository sanitization & prose hygiene audit
python scripts/audit_repo_hygiene.py
```

Official debug and release builds set `BuildConfig.CLOUD_SYNC_ENABLED = false` and `SupabaseConfig.Dormant`, so you do not need any `.env.local`, Supabase account, or API keys to build and run the app.

### Samsung Health Dual-Flavor Builds

The `:core:samsunghealth` module compiles out of the box using the `sdkStub` flavor (`StubSamsungHealthPlatformBridge`). If you hold an approved Samsung Health Data SDK partner `.aar`, place it at the gitignored path `core/samsunghealth/libs/samsung-health-data-api-1.1.0.aar` to activate `sdkEnabled`.

---

## Project Module Map

```text
app/                    Application shell, Hilt wiring, MainActivity, NavHost
core/audio/             Scale lock audio synthesis & toggles
core/bia/               Pure-Kotlin dual-freq 8E / 4E BIA math + 75 metrics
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

---

## Engineering Guardrails for Pull Requests

1. **Read the governance docs first:** Review `INVARIANTS.md`, `HALL_OF_SHAME.md`, `MICROENGINEERING.md`, and `MOTIONENGINEERING.md` before modifying code.
2. **Hardware truth (`INV-01`, `INV-02`, `INV-54`):** Never invent byte meanings without a real `btsnoop_hci.log` trace and unit test fixture in `ScaleFrameParserTest`. Never fabricate body fat or muscle percentages when `hasMeasuredBia == false`.
3. **Design tokens (`INV-10`, `INV-19`):** Pull every color, typography style, shape, and spring timing constant from `OpenCultTheme` and `OpenCultMotion` inside `core/designsystem`.
4. **Repository hygiene (`INV-62`):** Never commit personal IP addresses, phone serial numbers, real scale MACs, `.env.local`, keystores, or `.aar` binaries. Verify with `python scripts/audit_repo_hygiene.py`.
5. **GPL-3.0-or-later compliance:** Retain `GPL-3.0-or-later` license headers when modifying or adapting source files.
6. **Bug-to-invariant loop (`INV-23`):** Bug fixes must include a regression test plus entries in `HALL_OF_SHAME.md` and `INVARIANTS.md`.

---

## Submitting a Pull Request

1. Branch from `main` using a descriptive name (`feat/...`, `fix/...`, `docs/...`).
2. Keep each commit focused on one logical change.
3. Run `./gradlew :core:bia:test testDebugUnitTest`, `:app:lintDebug`, and `python scripts/audit_repo_hygiene.py`.
4. Fill out all sections of `.github/PULL_REQUEST_TEMPLATE.md` with observed test results.
