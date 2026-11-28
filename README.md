# OpenCult

OpenCult is an unofficial, GPL-3.0 Android companion app for the **Cult Smart Scale Pro** (8-electrode, 61 tracked parameters) and **Cult Smart Body Fat Scale `CS-BF01`** (4-electrode, 20 tracked parameters). It is built with Kotlin, Jetpack Compose, Google Health Connect two-way sync, on-device 44.1 kHz PCM audio cues, offline-first Room storage, and Supabase Realtime with Row-Level Security.

> **Disclaimer:** OpenCult is an independent open-source interoperability project for personal data ownership. It is not affiliated with, endorsed by, or sponsored by Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport. Body composition metrics derived from bioelectrical impedance or anthropometric equations are trend estimates, not clinical diagnoses.

---

## Core Capabilities

1. **Zero-Tap Foreground BLE Auto-Connect:** Isolates `blessed-kotlin` broadcast receivers inside `BleReceiverCompatContext` (`RECEIVER_EXPORTED` on API 33+), serializes GATT calls onto a single `OpenCultBleThread` looper, scans with OS `ScanFilter` entries and a 5-scans-per-30-second limiter, matches randomized private addresses by device name or service UUID, awaits CCCD `onNotificationStateUpdate` before issuing handshake writes (`FD 37`, `F1`, `FE 01`, `CA 10`), and re-arms after automatic weigh-in commit.
2. **Protocol Decode Across Cult Hardware Variants:** Decodes `0xFFF0` (`OneByone` `CF`/`F1`/`F2` and `Lefu`/`BodyPod2` `FE 01`/`BE`/`CF`/`DF`), `0xFFB0` (`Runstar` `A1`..`A4`/`BA`/`B0` and two-part 8E), and `0xFFF1`/`0xFFF2` (`Chipsea` `0xCA`), calibrates `0xBE` scaling (`1.0` vs `/ 10.0`), requires consecutive impedance stability across `CS-BF01` `0xCF` frames before locking, and stores every raw packet in SQLite before running all 61 body composition calculations (`M-01..M-61`) on-device.
3. **Google Health Connect Two-Way Sync and Recovery Meter:** Writes weight, body fat percentage, lean body mass, bone mass, body water mass, BMR, height, and heart rate per locked measurement using deterministic `clientRecordId` keys (`opencult:<measurementId>:<metric>`). Reads steps, calories, external weight changes, `SleepSessionRecord` stages (Deep, REM, Light, Awake), `ExerciseSessionRecord`, and `HeartRateVariabilityRmssdRecord` against 30-day baselines to score recovery readiness without fabricating values for ungranted permissions.
4. **Household Profiles and Session Continuity:** Persists the active household member across launches, validates saved IDs against Room at startup, swaps profiles in one tap from the Home or Weigh-In header without clearing stored readings, and removes mid-metric Health Connect records cleanly when reassigning a pending weigh-in.
5. **Daylight and Obsidian Canvas UI with Synthesized Audio:** Implements a separated 4-tab `#0F1115` capsule dock with a single sliding active pill (`4.dp` outer inset) and Cobalt `+` button, custom Compose `DrawScope` charts (capsule sparkbars, curved wave cards, rounded segmented arc gauge, staggered dot-matrix bars, recovery readiness arc, sleep stage breakdown bar, 5-segment anatomical body map), directional spring transitions (`OpenCultMotion`), bundled `Plus Jakarta Sans` and `JetBrains Mono` static fonts, responsive `360dp` text wrapping at `1.5x` font scale, and Hann-windowed `AudioTrack` PCM cues.
6. **Verified Onboarding and Anti-Bot Cloud Sync:** Runs a 4-step `HorizontalPager` onboarding flow with empty user defaults, optional scale pairing in Step 4, Health Connect 8-schema disclosure alongside OpenCult's 20 and 61 local parameters, and optional Supabase Auth signup protected by Cloudflare Turnstile (`WebView`), 6-digit email OTP verification, and server-side Postgres + Edge Function disposable-domain/MX filtering.

---

## Architecture Overview

```mermaid
flowchart LR
    Scale8E["Cult Smart Scale Pro (8-Electrode: 0xCF, 0xBE, 0xDF)"] -->|BLE GATT 0xFFF4/0xFFB2/0xFFF2| BLE[":core:ble (OpenCultBleThread)"]
    Scale4E["Cult Smart Body Fat Scale CS-BF01 (4-Electrode: 0xCF)"] -->|BLE GATT 0xFFF4| BLE
    BLE --> Audio[":core:audio (PCM AudioTrack Cues)"]
    BLE --> BIA[":core:bia (61-Param Dual-Freq + 4E + Recovery)"]
    BIA --> Room[":core:database (Room SQLite + Raw Packet Archive)"]
    Room --> UI["Jetpack Compose UI (DRD Daylight / Obsidian)"]
    Room -->|Deterministic clientRecordId| HC["Google Health Connect (Read + Write)"]
    Room <-->|Outbox + Postgres Changes WS| Supa["Supabase Postgres + RLS + Realtime"]
```

---

## Governing Documents and Specifications

| File | Purpose |
|---|---|
| [AGENTS.md](AGENTS.md) | Project agent governance, honesty contract, UI enforcement rules, Second Brain protocol, GPL-3.0 compliance |
| [PRD.md](PRD.md) | Product scope, hardware matrix, complete parameter catalog, Health Connect and Supabase flows |
| [TRD.md](TRD.md) | Stack, BLE wire protocol (`0xCF` / `0xBE` / `0xDF`), BIA math, PostgreSQL DDL, RLS, Realtime, Health Connect |
| [INVARIANTS.md](INVARIANTS.md) | Binary architectural, hardware, UI, and motion invariants (`INV-01` .. `INV-40`) |
| [HALL_OF_SHAME.md](HALL_OF_SHAME.md) | Regression ledger logging root causes, fixes, and prevention rules for every defect (`SHAME-001` .. `SHAME-031`) |
| [MICROENGINEERING.md](MICROENGINEERING.md) | Applied UI rules, 4-stage interaction contract, `48.dp` hitboxes, Canvas geometry |
| [MOTIONENGINEERING.md](MOTIONENGINEERING.md) | Closed spring/easing tokens, polar arc and telemetry damping, 120 Hz GPU rules, reduced-motion parity |
| [DRD.md](DRD.md) | Design tokens, custom Canvas charts, 9-screen layout spec, Daylight Pastel and Obsidian Night modes |
| [supabase/migrations/20261126000001_opencult_initial_schema.sql](supabase/migrations/20261126000001_opencult_initial_schema.sql) | Supabase Postgres schema, 10-profile trigger, strict RLS, and Realtime publication |
| [supabase/migrations/20261126000002_auth_email_guard.sql](supabase/migrations/20261126000002_auth_email_guard.sql) | Private schema disposable-domain table and `before_user_created_hook` SQL guard |
| [supabase/functions/before-user-created/index.ts](supabase/functions/before-user-created/index.ts) | Supabase Auth webhook verifying HMAC signature, disposable domains, and MX records |

---

## Build and Verification

```powershell
# Run all 14 module JVM / Robolectric unit & UI test suites
.\gradlew.bat testDebugUnitTest --console=plain

# Verify release lint, R8 configuration analysis, and signed release APK
.\gradlew.bat :app:lintRelease :app:analyzeReleaseR8Config :app:assembleRelease :app:bundleRelease --console=plain
```

Required local configuration stays gitignored (`.env.local` for public `OPENCULT_SUPABASE_URL`, `OPENCULT_SUPABASE_ANON_KEY`, and optional `OPENCULT_TURNSTILE_SITE_KEY`, plus `keystore.properties` and `keystore/` for release signing). Keep `SUPABASE_TURNSTILE_SECRET` and webhook secrets strictly in Supabase project secrets (`supabase secrets set`).

---

## Credits and License

- Protocol and BIA research informed by [oliexdev/openScale](https://github.com/oliexdev/openScale) (`GPL-3.0`) and [anshuman852/occult](https://github.com/anshuman852/occult) (`MIT`).
- Licensed under the **GNU General Public License v3.0 or later** ([LICENSE](LICENSE)).
