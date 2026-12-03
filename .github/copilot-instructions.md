# OpenCult Copilot & Cloud Agent Instructions

OpenCult (`org.opencult.scale`) is a `GPL-3.0-or-later`, zero-account, local-first Android companion application (Kotlin, Jetpack Compose, Hilt, Room, `blessed-kotlin`) for Cult Smart Scale (`CS-BF01`, 4-electrode) and Cult Smart Scale Pro (`8E`, 8-electrode) smart scales.

## Repository Layout (16 Gradle Modules)

- `app/`: Application shell, `MainActivity`, `MainViewModel`, Hilt DI (`AppConfigModule`), `NavHost` (`minSdk 31`, `compileSdk 36`, `targetSdk 36`).
- `core/bia/`: Pure-Kotlin JVM module calculating 75 body composition metrics (`M-01..M-75`), dual-frequency Cole-Cole modeling, `RecoveryScoreEngine`, and `PeriodAnalyticsEngine`.
- `core/ble/`: `CultBleController` serialized single-looper GATT client (`OpenCultBleThread`), `0xCF`/`0xBE`/`0xDF` frame decoders, and `ScaleSessionStateMachine`.
- `core/database/`: Room SQLite entities/DAOs, migrations, `HouseholdMatcher`, `PrimaryOwnershipPolicy`, and `.opencult` `PBKDF2WithHmacSHA256` (`310,000` iterations) + `AES-256-GCM` backup engine.
- `core/designsystem/`: `OpenCultTheme` (Daylight Clinical Pastel & Obsidian Night), `OpenCultMotion`, custom Canvas charts, `Scale3dCadVisualizer`, and `OpenCultBrandMark`.
- `core/healthconnect/`: Two-way Google Health Connect gateway restricted to the single Primary Member.
- `core/samsunghealth/`: Dual-flavor (`sdkStub` default / `sdkEnabled` when partner `.aar` is staged) Samsung Health Data SDK adapter.
- `core/sync-supabase/`: Dormant `CloudSyncProvider` boundary (`BuildConfig.CLOUD_SYNC_ENABLED = false`, `SupabaseConfig.Dormant`) and Keystore-backed `SecureVault`.
- `core/audio/`: 44.1 kHz PCM weigh-in sound cues gated by ringer mode.
- `feature/*`: `onboarding`, `home`, `weighin`, `bodymap`, `reports`, `profiles`, `inspector`.
- `supabase/` and `cloudflare/`: Self-hosted Bring-Your-Own-Database (BYOD) Postgres/Edge Function and Cloudflare Worker/D1 templates.
- `scripts/`: `audit_repo_hygiene.py`, `bump_version.py`, `generate_release_notes.py`.

## Mandatory Guardrails

1. Read `AGENTS.md`, `INVARIANTS.md`, and `HALL_OF_SHAME.md` before changing source files (`MICROENGINEERING.md` and `MOTIONENGINEERING.md` before UI or animation edits).
2. Hardware truth (`INV-01`, `INV-02`, `INV-54`, `INV-63`): Never invent BLE packet fields without real `btsnoop_hci.log` evidence and unit fixtures in `ScaleFrameParserTest`. When `hasMeasuredBia == false`, keep derived BMI and body composition outputs `null`.
3. Primary isolation (`INV-05`, `INV-46`): Only one active profile (`isPrimaryHcUser == true`) reads from or writes to Health Connect and Samsung Health.
4. Dormant official builds (`INV-60`): Never embed maintainer cloud URLs, API keys, `.env.local` values, or personal device identifiers/MACs.
5. Design token exclusivity (`INV-10`, `INV-19`): Never hardcode `Color(0x...)`, font sizes, corner radii, or inline `spring()` specs inside `feature/` screens; resolve from `OpenCultTheme` and `OpenCultMotion`.
6. CodeQL cleanliness (`INV-36`, `INV-65`): Avoid unread local variables, boxed primitive copies, and redundant post-guard null checks.
7. GPL-3.0-or-later compliance: Retain GPL-3.0 license headers and upstream `openScale` attribution when adapting protocol or BIA modules.

## Verification Commands

Run these commands locally and verify exit code `0` before completing work:

```bash
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain
./gradlew :app:assembleDebug :app:lintDebug --no-daemon --max-workers=2 --console=plain
python scripts/audit_repo_hygiene.py
```
