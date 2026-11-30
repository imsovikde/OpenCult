<div align="center">

<img src="docs/assets/hero-banner.svg" alt="OpenCult Open-Source Local-First Android Companion for Cult Smart Scale and Cult Smart Scale Pro" width="100%" />

# OpenCult

**Unofficial open-source, zero-account, offline-first Android companion for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`).**

[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-2185F7?style=for-the-badge)](LICENSE)
[![Android 12+](https://img.shields.io/badge/Android-12%2B%20(API%2031--36)-34D399?style=for-the-badge&logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin 2.1+](https://img.shields.io/badge/Kotlin-2.1%2B-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Zero Account](https://img.shields.io/badge/Cloud%20Account-Not%20Required-0F1115?style=for-the-badge)](docs/BYOD_ARCHITECTURE.md)
[![Backup](https://img.shields.io/badge/Backup-AES--256--GCM%20.opencult-F59E0B?style=for-the-badge)](docs/wiki/Encrypted-Backup-and-Restore.md)

[Download APK](https://github.com/imsovikde/OpenCult/releases) · [Wiki Guides](docs/wiki/Home.md) · [Documentation Site](https://imsovikde.github.io/OpenCult/) · [BYOD Architecture](docs/BYOD_ARCHITECTURE.md) · [Contribute](CONTRIBUTING.md)

</div>

---

OpenCult connects directly to Cult smart body fat scales over Bluetooth Low Energy (`BLE`), decodes raw `0xCF`, `0xBE`, and `0xDF` telemetry frames on-device, computes up to 75 body composition parameters locally in pure Kotlin, syncs primary member readings two-way with Google Health Connect (and optional Samsung Health), and backs up your entire history into portable passphrase-encrypted `.opencult` files.

There is no sign-up screen, no maintainer server quota, no location permission prompt, and no telemetry.

---

## Interface Gallery (Daylight Clinical Pastel & Obsidian Night)

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/dashboard-daylight.png" alt="OpenCult Daylight Dashboard showing weight trend bars, body fat wave curve, arc gauge, and stippled chart" width="200" /><br />
      <sub><strong>Dashboard Trends (Daylight)</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/weighin-hr-daylight.png" alt="OpenCult Live Weigh-In with 3D footplate electrode contact and Phase 2 heart rate tracking" width="200" /><br />
      <sub><strong>Live 3D Scale &amp; Heart Rate</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/weighin-partial-obsidian.png" alt="OpenCult Obsidian Night showing partial 2-pad corner contact guidance without fake bioimpedance" width="200" /><br />
      <sub><strong>Partial-Contact Truth (Obsidian)</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshots/bodymap-obsidian.png" alt="OpenCult 5-segment anatomical body map in Obsidian Night theme" width="200" /><br />
      <sub><strong>8E Segmental Map (Obsidian)</strong></sub>
    </td>
  </tr>
</table>

---

## Why Use OpenCult Instead of Cloud-Locked Scale Apps?

- **Zero accounts or vendor cloud dependency (`INV-60`):** Official builds compile with `CLOUD_SYNC_ENABLED = false` and `SupabaseConfig.Dormant`. Every measurement and raw packet stays inside on-device Room SQLite storage.
- **Zero fake body composition or calculated estimates (`INV-54`, `INV-59`, `INV-63`):** Step onto the scale with socks, slip off an electrode, or save early while weight settles: OpenCult persists only measured weight (and confirmed pulse rate if measured) while leaving BMI, ideal weight, and every derived bioimpedance metric `null` instead of generating synthetic calculations from height and weight alone.
- **Complete BH11 & dual-frequency hardware fidelity (`INV-53`, `INV-57`, `INV-63`):** Decodes 24-bit encrypted `0xCF` barefoot `50 kHz` single whole-body impedance, Phase 2 optical/ECG heart rate gating (`0x80` / `0xC0`), sequential `FD 37` / `F1` / `FE 01` / `F2 00` GATT handshakes, and 10-channel `0xBE` (`20 kHz` / `100 kHz`) Pro handle sweeps while quarantining cached replay, passive static frames, and history packets.
- **No GPS prompt (`neverForLocation`):** Uses Android 12+ `BLUETOOTH_SCAN` (`neverForLocation`) and `BLUETOOTH_CONNECT`, never asking for location permissions.
- **10 household profiles with strict Primary isolation (`INV-05`, `INV-63`):** Supports up to 10 family members with weight-window auto-matching, explicit confirmation on `> 1.0 kg` 7-day weight shifts or overlapping weights, and external Health Connect / Samsung Health sync strictly restricted to one designated Primary Member.
- **1-tap cross-device encrypted backups (`INV-61`):** Export 100% of Room tables and app settings to a portable `.opencult` file encrypted with `PBKDF2WithHmacSHA256` (`310,000` iterations) and `AES-256-GCM`, or export SHA-256-verified plain JSON and formula-safe CSV spreadsheets via Android's native file picker.

---

## Supported Scales & Capabilities

<img src="docs/assets/hardware-matrix.svg" alt="OpenCult Hardware Compatibility Matrix for Cult Smart Scale CS-BF01 and Cult Smart Scale Pro 8E" width="100%" />

| Feature | Cult Smart Scale (`CS-BF01`) | Cult Smart Scale Pro (`8E`) |
|---|---|---|
| **Electrodes & Sensing** | 4 foot ITO electrodes (`50 kHz`) | 4 foot + 4 handle electrodes (`20 kHz` / `100 kHz`) |
| **GATT Protocol Frames** | `0xCF` (weight, BH11 24-bit Z, HR `0xC0`) | `0xCF` + `0xBE` (10-ch segmental Z) + `0xDF` |
| **Metrics Surface** | 25 consumer whole-body metrics (`STANDARD`) | 75 total catalog metrics + 5-segment Body Map (`PRO`) |
| **Feet-Only Mode** | Standard 4E measurement | Clean single-frequency fallback without handle fakes |
| **Raw Packet Ledger** | Stored losslessly in `raw_ble_packets` | Stored losslessly in `raw_ble_packets` |
| **Health Connect Sync** | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR |

Deep wire-level details live in the [Supported Scales & BLE Protocols Wiki](docs/wiki/Supported-Scales-and-BLE-Protocols.md) and [Body Composition Math & 75 Metrics Wiki](docs/wiki/Body-Composition-Math-and-75-Metrics.md).

---

## System Architecture & Optional BYOD Templates

<img src="docs/assets/architecture.svg" alt="OpenCult Local-First Module Pipeline and Dormant Bring-Your-Own-Database Boundary" width="100%" />

Official builds run strictly offline without writing cloud outbox queues (`@CloudOutboxEnabled = false`). Developers or self-hosters who later want multi-device sync under their own database quota can extend `CloudSyncProvider` in `:core:sync-supabase` using either included template:

- **Supabase Postgres + RLS:** [`supabase/`](supabase/README.md) (`migrations/` + `before-user-created` Edge Function)
- **Cloudflare Workers + D1 SQLite:** [`cloudflare/`](cloudflare/worker/README.md) (`d1/schema.sql` + bearer-authenticated Worker API)

Read [`docs/BYOD_ARCHITECTURE.md`](docs/BYOD_ARCHITECTURE.md) for the exact security model and why OAuth secrets are never shipped inside the Android APK.

---

## Quick Start

### Install on Android

1. Download the latest signed `.apk` from [GitHub Releases](https://github.com/imsovikde/OpenCult/releases) (requires Android 12+ / API 31 or higher).
2. Open OpenCult, step through the 3-step setup (`Welcome` -> `Bluetooth & Health Connect` -> `Scale & Profile`), or tap **Restore from Backup** directly on Step 1 if moving from an existing phone.
3. Step barefoot onto your Cult scale with Bluetooth enabled. OpenCult automatically detects nearby paired scales without requiring location permission.

### Build & Test from Source

Zero API keys or `.env` files are needed to compile, run tests, or assemble APKs:

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Run pure-Kotlin BIA math tests + 15-module Android Robolectric/Compose suites
./gradlew :core:bia:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Build debug APK
./gradlew :app:assembleDebug

# Run public repository sanitization & prose hygiene checks
python scripts/audit_repo_hygiene.py
```

---

## Frequently Asked Questions

### Does OpenCult work without an account or internet connection?
Yes. Official builds have `BuildConfig.CLOUD_SYNC_ENABLED = false` and zero account screens. All scale telemetry, member matching, Health Connect reads/writes, and charts run offline on your phone.

### Which Cult Smart Scales work with OpenCult?
OpenCult supports the 4-electrode **Cult Smart Scale (`CS-BF01`)** and the 8-electrode **Cult Smart Scale Pro (`8E`)**, including graceful feet-only fallback on the Pro scale when you do not hold the handle. If you own another `0xFFF0` / `0xFFB0` / `0x181B` OEM scale variant, submit anonymized packet captures through the [Scale Hardware Support template](.github/ISSUE_TEMPLATE/scale_hardware_support.yml).

### How do I move my weigh-ins and members to a new phone?
In OpenCult, go to **Settings -> Backup & Data Portability -> Export Encrypted Backup** to save a passphrase-protected `.opencult` archive using Android's native file picker. On your new phone, tap **Restore from Backup** on Onboarding Step 1 (or in Settings); **Smart Merge** removes the empty initial placeholder automatically and restores all profiles, scales, weigh-ins, raw BLE packets, and settings.

### Will family members' weights mix into my Google Health Connect or Samsung Health?
No. Household storage isolates up to 10 member profiles locally and writes to Health Connect or Samsung Health only for the single designated **Primary Member**. Switching Primary Member atomically clears non-primary sync ledger entries (`INV-05`).

### Is OpenCult affiliated with Curefit, Cult.fit, or Cultsport?
No. OpenCult is an independent open-source interoperability project licensed under [`GPL-3.0-or-later`](LICENSE). Brand names (`Cult.fit`, `Cultsport`, `Cult Smart Scale`) are referenced solely for nominative hardware compatibility identification.

---

## Contributing & Upstream Attribution

Contributions are welcome across BLE frame decoding, BIA equation validation, Jetpack Compose charts, accessibility (`360dp @ 1.5x`), and hardware Wiki documentation.

- Start with [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`INVARIANTS.md`](INVARIANTS.md).
- Report bugs or submit anonymized `btsnoop_hci.log` scale captures using our [Issue Templates](.github/ISSUE_TEMPLATE/config.yml).
- Report security issues privately under [`SECURITY.md`](SECURITY.md).

OpenCult builds on reverse-engineering documentation and BIA reference math shared under `GPL-3.0-or-later` by the [openScale](https://github.com/oliexdev/openScale) community (`CultSmartScaleProHandler`, `OneByoneHandler`, `StandardImpedanceLib`, `S400BodyComposition`).
