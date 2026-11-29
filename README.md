# OpenCult

OpenCult is an unofficial, GPL-3.0 Android companion app for the Cult Smart Scale Pro (dual-frequency 8-electrode handles, 75 cataloged body metrics covering 56+ core/segmental outputs) and Cult Smart Scale (CS-BF01, 4-electrode, 25 consumer parameters with full body composition and heart rate). It uses Kotlin, Jetpack Compose, dual Google Health Connect and native Samsung Health Data SDK (`com.samsung.android.sdk.health.data`) sync isolated to a single Primary Household Member, on-device 44.1 kHz PCM audio cues, offline-first Room storage, and optional Supabase Realtime backup with Row-Level Security.

> Disclaimer: OpenCult is an independent open-source interoperability project for personal data ownership. It is not affiliated with, endorsed by, or sponsored by Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport. Body composition metrics derived from bioelectrical impedance or anthropometric equations are trend estimates, not clinical diagnoses.

## Core capabilities

1. Zero-tap foreground scale connection: isolates `blessed-kotlin` receivers inside `BleReceiverCompatContext` (`RECEIVER_EXPORTED` on API 33+), serializes Bluetooth GATT calls onto a single `OpenCultBleThread` looper, scans with filtered OS `ScanFilter` entries and a 5-scans-per-30-second rate limiter, matches rotating randomized addresses by device name or service UUID, awaits CCCD notification confirmation before handshake writes (`FD 37`, `F1`, `FE 01`, `CA 10`), and re-arms after automatic weigh-in save.
2. Full-duration hardware capture across Cult models: decodes `0xFFF0` (`OneByone` `CF`/`F1`/`F2` and `Lefu`/`BodyPod2` `FE 01`/`BE`/`CF`/`DF`), `0xFFB0` (`Runstar` `A1`..`A4`/`BA`/`B0` and two-part 8E), and `0xFFF1`/`0xFFF2` (`Chipsea` `0xCA`), calibrates `0xBE` ohm scaling (`1.0` vs `/ 10.0`), holds Phase 2 open for `HR_LOCK_FRAMES = 3` and impedance stability (`6000 ms` rolling idle / `45000 ms` max post-lock), and stores raw frames in Room SQLite before running body composition physics on-device.
3. Consumer-first interface and dynamic capability mode: keeps onboarding, live weigh-in, home dashboard, Analysis, Body Map, and Settings in plain English with zero exposed abbreviations or developer jargon, defaults safely to "Cult Smart Scale" (`CULT_BF01_4E`) with generic scale disambiguation (`Confirm Your Scale Model`), adapts navigation automatically via `ScaleCapabilityMode` (3-tab dock and 25 active parameters for Cult Smart Scale; 4-tab dock with Body Segment Map and 75 metrics for Cult Smart Scale Pro), supports in-Settings scale switching/removal, and tucks developer diagnostics behind 7 taps in Settings About.
4. Full Day-1 lifetime history and Analysis dashboards: removes row caps across Room queries, paginated Supabase pulls (500-row range pages), backup JSON export, and Health Connect backfill; powers Weekly, Monthly, Yearly, and Lifetime charts (`StippledBarChart` horizontal scroll and `InteractiveMetricTrendChart`), automatic and custom Period A vs B comparisons, and `MetricAnalyticsDetailScreen` views pairing trend history with age-, sex-, and height-calibrated plain-English `MetricResearchCatalog` documentation.
5. Single-Primary-Member external health isolation: restricts reads, imports, recovery signal merges, and writes to both Google Health Connect and Samsung Health strictly to the single `isPrimaryHcUser` household member (`PrimaryOwnershipPolicy`), shows `"Private Scale Profile"` notices on Secondary Member dashboards, and purges orphaned external records via `ExternalHealthIsolationAuditor`.
6. Dual-flavor Samsung Health Data SDK (`v1.1.0`) integration (`:core:samsunghealth`): compiles without binary blobs in public `sdkStub` builds and activates `SdkEnabledPlatformBridge` (`sdkEnabled`) whenever `samsung-health-data-api*.aar` is placed in `core/samsunghealth/libs/`; maps body composition and heart rate separately within Samsung Health XML schema limits, handles all 21 `ErrorCode` values (`1000..9007`), merges steps/sleep/workouts/`SpO2`/Energy Score via `RecoverySignalMerger`, and backfills missing history idempotently.
7. Verified onboarding and optional cloud sync: guides users through a 4-step `HorizontalPager` onboarding flow with empty profile defaults, consent cards for Bluetooth, Google Health Connect, and Samsung Health (granting Primary status only when health sync consent is given, plus optional `"Fill from Samsung Health"` height/sex/birth-date import), Step 4 automatic nearby scale scan and pairing, and optional Supabase Auth signup protected by Cloudflare Turnstile, 6-digit email OTP verification, and server-side disposable-domain/MX checks.

## Architecture overview

```mermaid
flowchart LR
    Scale8E["Cult Smart Scale Pro (Handles: 0xCF, 0xBE, 0xDF)"] -->|BLE GATT 0xFFF4/0xFFB2/0xFFF2| BLE[":core:ble (OpenCultBleThread)"]
    Scale4E["Cult Smart Scale CS-BF01 (4-Electrode: 0xCF)"] -->|BLE GATT 0xFFF4| BLE
    BLE --> Audio[":core:audio (PCM AudioTrack Cues)"]
    BLE --> BIA[":core:bia (Dual-Freq + M-01..M-75 + Recovery)"]
    BIA --> Room[":core:database (Room v2 + PrimaryOwnershipPolicy)"]
    Room --> UI["Jetpack Compose UI (Standard 3-Tab / Pro 4-Tab)"]
    Room -->|Primary Member Only| HC["Google Health Connect (Read + Write)"]
    Room -->|Primary Member Only| SH[":core:samsunghealth (Dual sdkStub / sdkEnabled)"]
    Room <-->|Outbox + Postgres Changes WS| Supa["Supabase Postgres + RLS + Realtime"]
```

## Governing documents and specifications

| File | Purpose |
|---|---|
| [AGENTS.md](AGENTS.md) | Agent governance, honesty contract, UI rules, Second Brain protocol, GPL-3.0 rules |
| [PRD.md](PRD.md) | Product scope, hardware matrix, complete parameter catalog, Health Connect and Supabase flows |
| [TRD.md](TRD.md) | Stack, BLE wire protocol (`0xCF` / `0xBE` / `0xDF`), BIA math, PostgreSQL DDL, RLS, Realtime, Health Connect |
| [INVARIANTS.md](INVARIANTS.md) | Binary architectural, hardware, isolation, UI, and motion invariants (`INV-01` .. `INV-52`) |
| [HALL_OF_SHAME.md](HALL_OF_SHAME.md) | Regression ledger recording root causes, fixes, and prevention rules (`SHAME-001` .. `SHAME-038`) |
| [docs/SAMSUNG_HEALTH_REA_REPORT.md](docs/SAMSUNG_HEALTH_REA_REPORT.md) | Samsung Health APK/DEX reverse-engineering proof, XML field validations, and open AAR blocker |
| [MICROENGINEERING.md](MICROENGINEERING.md) | Applied UI rules, interaction stages, `48.dp` hitboxes, Canvas geometry |
| [MOTIONENGINEERING.md](MOTIONENGINEERING.md) | Closed spring and easing tokens, polar arc and telemetry damping, GPU transform rules, reduced-motion parity |
| [DRD.md](DRD.md) | Design tokens, custom Canvas charts, screen layout specs, Daylight and Obsidian themes |
| [supabase/migrations/20261126000001_opencult_initial_schema.sql](supabase/migrations/20261126000001_opencult_initial_schema.sql) | Supabase Postgres schema, 10-profile cap trigger, strict RLS, and Realtime publication |
| [supabase/migrations/20261126000002_auth_email_guard.sql](supabase/migrations/20261126000002_auth_email_guard.sql) | Private schema disposable-domain table and `before_user_created_hook` SQL guard |
| [supabase/functions/before-user-created/index.ts](supabase/functions/before-user-created/index.ts) | Supabase Auth webhook verifying HMAC signature, disposable domains, and MX records |

## Build and verification

```powershell
# Run core BIA JVM tests plus all 15 Android module JVM / Robolectric suites
.\gradlew.bat :core:bia:test testDebugUnitTest --console=plain

# Verify release lint, R8 configuration analysis, and signed release APK
.\gradlew.bat :app:lintRelease :app:analyzeReleaseR8Config :app:assembleRelease :app:bundleRelease --console=plain
```

Required local configuration stays gitignored (`.env.local` for public `OPENCULT_SUPABASE_URL`, `OPENCULT_SUPABASE_ANON_KEY`, and optional `OPENCULT_TURNSTILE_SITE_KEY`, plus `keystore.properties` and `keystore/` for release signing). Keep `SUPABASE_TURNSTILE_SECRET` and webhook secrets strictly inside Supabase project secrets (`supabase secrets set`).

## Credits and license

- Protocol and BIA research informed by [oliexdev/openScale](https://github.com/oliexdev/openScale) (`GPL-3.0`) and [anshuman852/occult](https://github.com/anshuman852/occult) (`MIT`).
- Licensed under the GNU General Public License v3.0 or later ([LICENSE](LICENSE)).
