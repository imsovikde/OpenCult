<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases">
    <img src="docs/assets/hero-banner.svg" alt="OpenCult offline Android companion for Cult Smart Scale CS-BF01 and Pro 8E" width="100%" />
  </a>
</p>

<p align="center">
  <img src="docs/assets/opencult-mark.svg" alt="OpenCult logo" width="52" height="52" />
</p>

<h1 align="center">OpenCult</h1>

<p align="center">
  <strong>Offline Android companion for Cult Smart Scale (<code>CS-BF01</code>) and Cult Smart Scale Pro (<code>8E</code>).</strong><br />
  <sub>Android 12-16 (API 31-36) · Kotlin 2.1 + Jetpack Compose · Room SQLite · Health Connect · GPL-3.0-or-later</sub>
</p>

<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases">Download Signed APK</a> &nbsp;·&nbsp;
  <a href="https://imsovikde.github.io/OpenCult/">Documentation Site</a> &nbsp;·&nbsp;
  <a href="docs/wiki/Home.md">Wiki Guides</a> &nbsp;·&nbsp;
  <a href="docs/BYOD_ARCHITECTURE.md">BYOD Architecture</a> &nbsp;·&nbsp;
  <a href="SECURITY.md">Security Policy</a>
</p>

OpenCult connects directly to Cult smart body composition scales over Bluetooth Low Energy (`BLE`), decodes `0xCF`, `0xBE`, and `0xDF` telemetry on your phone, calculates up to 75 metrics in pure Kotlin, syncs one Primary Member with Google Health Connect (plus optional Samsung Health), and backs up all tables into portable passphrase-encrypted `.opencult` archives. Official builds run with zero accounts, zero cloud servers, zero GPS location permissions, and zero telemetry.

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

## Why OpenCult Replaces Cloud-Locked Scale Apps

Vendor scale apps typically bind weigh-ins to remote accounts, estimate body fat even when your feet miss the electrodes, and ask for location permission before scanning Bluetooth. OpenCult removes cloud dependencies and enforces hardware measurement contracts locally on Android.

| Behavior | Typical Cloud Scale Apps | OpenCult Local-First App |
|---|---|---|
| Account & network | Login required before stepping on | Zero accounts (`CLOUD_SYNC_ENABLED = false`) |
| Location permission | Often requests fine/coarse GPS | Uses `BLUETOOTH_SCAN` (`neverForLocation`) |
| Socks or open electrodes | Synthesizes BMI and body fat | Saves weight (plus HW pulse if present); leaves derived fields `null` |
| Static passive BLE wakeups | Can open weigh-in on cached bytes | Ignores static `0x00`/`0xA0` frames until live `0x01` settling motion |
| Unexpected weight shifts | Silently mixes guests into logs | Pauses `> 1.0 kg` 7-day jumps behind member confirmation |
| Multi-member health sync | Risks cross-writing family data | Restricts Health Connect / Samsung Health writes to one Primary Member |
| Device migration | Tied to vendor server availability | Exports `PBKDF2 310k + AES-256-GCM` `.opencult` files offline |

## Technical Specifications

| Component | Specification |
|---|---|
| Android compatibility | Android 12 to Android 16 (minSdk `31`, compileSdk/targetSdk `36`) |
| Supported scale models | Cult Smart Scale (`CS-BF01`, 4-electrode) and Cult Smart Scale Pro (`8E`, 8-electrode) |
| BLE GATT characteristics | Service `0xFFF0`, write `0xFFF1`, notify `0xFFF4` (`FD 37 -> F1 -> FE 01 -> F2 00` init) |
| Protocol decoding | `0xCF` weight + BH11 24-bit `50 kHz` Z (`0x80`/`0xC0` HR), `0xBE` 10-ch dual-freq (`20`/`100 kHz`), `0xDF` |
| Local database | Room SQLite (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, health ledgers) |
| Encrypted backups | `.opencult` (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM` + inner SHA-256), plain JSON, RFC-4180 safe CSV |
| Health integrations | Two-way Google Health Connect SDK; dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health bridge |
| Verification baseline | 16 Gradle modules, 145 automated unit and Robolectric tests, `scripts/audit_repo_hygiene.py` |

## Supported Scales & Capabilities

<img src="docs/assets/hardware-matrix.svg" alt="OpenCult Hardware Compatibility Matrix for Cult Smart Scale CS-BF01 and Cult Smart Scale Pro 8E" width="100%" />

| Capability | Cult Smart Scale (`CS-BF01`) | Cult Smart Scale Pro (`8E`) |
|---|---|---|
| Electrodes & sensing | 4 ITO foot electrodes (`50 kHz` single whole-body impedance, no per-corner bitmask) | 4 foot + 4 retractable handle electrodes (`20 kHz` / `100 kHz`) |
| GATT protocol frames | `0xCF` (weight, BH11 24-bit Z, `0xC0` optical/ECG HR) | `0xCF` + `0xBE` (10-ch segmental Z) + `0xDF` |
| Metrics surface | 25 whole-body consumer metrics (`STANDARD`) | 75 total catalog metrics + 5-segment Body Map (`PRO`) |
| Feet-only handling | Standard 4E measurement | Single-frequency fallback without handle guesses |
| Raw packet ledger | Every frame persisted in `raw_ble_packets` | Every frame persisted in `raw_ble_packets` |
| Health Connect sync | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR |

Protocol byte layouts and BIA equations are documented in [Supported Scales & BLE Protocols](docs/wiki/Supported-Scales-and-BLE-Protocols.md) and [Body Composition Math & 75 Metrics](docs/wiki/Body-Composition-Math-and-75-Metrics.md).

## System Architecture & Optional BYOD Templates

<img src="docs/assets/architecture.svg" alt="OpenCult Local-First Module Pipeline and Dormant Bring-Your-Own-Database Boundary" width="100%" />

Official builds run completely offline without writing cloud outbox queues (`@CloudOutboxEnabled = false`). Developers or self-hosters who want multi-device sync under their own database quota can extend `CloudSyncProvider` inside `:core:sync-supabase` using either included template:

- Supabase Postgres + RLS (`supabase/`): [`supabase/README.md`](supabase/README.md) (`migrations/` and `before-user-created` Edge Function)
- Cloudflare Workers + D1 SQLite (`cloudflare/`): [`cloudflare/worker/README.md`](cloudflare/worker/README.md) (`d1/schema.sql` and bearer-authenticated Worker API)

Read [`docs/BYOD_ARCHITECTURE.md`](docs/BYOD_ARCHITECTURE.md) for the offline isolation design and why OAuth secrets never ship inside the Android APK.

## Quick Start

### Install on Android

1. Download the latest signed `.apk` from [GitHub Releases](https://github.com/imsovikde/OpenCult/releases) (Android 12 / API 31 or higher).
2. Complete the 3-step setup (`Welcome` -> `Bluetooth & Health Connect` -> `Scale & Profile`), or tap **Restore from Backup** on Step 1 when moving from another device.
3. Step barefoot onto your paired Cult scale with Bluetooth turned on. OpenCult connects automatically without requesting location permission.

### Build & Test from Source

Zero API keys or `.env` files are required to compile, run tests, or assemble release/debug APKs:

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Run pure-Kotlin BIA/BLE suites and Android Robolectric/Compose tests
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Build debug APK
./gradlew :app:assembleDebug

# Run repository sanitization and prose hygiene audit
python scripts/audit_repo_hygiene.py
```

## Frequently Asked Questions

### Does OpenCult require an account, internet access, or GPS permission?
No. Official builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false` and contain zero login screens. Bluetooth discovery declares `neverForLocation` under Android 12+ `BLUETOOTH_SCAN`, so all telemetry, member matching, Health Connect reads/writes, and charts run locally without location permission.

### What happens if I weigh myself with socks or step off early?
When valid electrode impedance is absent (`hasMeasuredBia == false`), OpenCult records only your measured weight (and hardware heart rate if present). BMI, ideal weight, target delta, obesity degree, cardiac index score, reference ranges, and all bioimpedance metrics remain `null` instead of being generated from height and weight formulas.

### Which Cult Smart Scales are supported?
OpenCult works with the 4-electrode **Cult Smart Scale (`CS-BF01`)** and the 8-electrode **Cult Smart Scale Pro (`8E`)**, switching automatically to whole-body 4E math on the Pro scale when the handle stays stowed. Owners of other `0xFFF0` / `0xFFB0` / `0x181B` OEM hardware can attach anonymized packet captures via the [Scale Hardware Support template](.github/ISSUE_TEMPLATE/scale_hardware_support.yml).

### How does OpenCult protect family weights and Health Connect history?
Up to 10 household profiles live on one phone, and only the single selected **Primary Member** writes to or reads from Health Connect and Samsung Health (`INV-05`). Automatic commits that differ by more than `1.0 kg` from a member's confirmed weight in the last 7 days pause in `pending_review` (`"Is this really <Name>'s weight?"`) before touching external health stores.

### How do I transfer my history to a new phone?
Open **Settings -> Backup & Data Portability -> Export Encrypted Backup** to save a passphrase-protected `.opencult` archive using Android's file picker (`PBKDF2WithHmacSHA256` + `AES-256-GCM`). On the replacement phone, choose **Restore from Backup** on Onboarding Step 1 (or Settings); **Smart Merge** removes the empty default placeholder automatically and restores all tables and preferences.

### Is OpenCult affiliated with Curefit, Cult.fit, or Cultsport?
No. OpenCult is an independent `GPL-3.0-or-later` interoperability project (`LICENSE`). Brand names (`Cult.fit`, `Cultsport`, `Cult Smart Scale`) appear strictly for nominative hardware compatibility identification.

## Contributing & Attribution

Contributions are welcome across BLE packet decoding, BIA equation verification, Jetpack Compose Canvas graphics, `360dp @ 1.5x` accessibility layouts, and hardware documentation. Review [`CONTRIBUTING.md`](CONTRIBUTING.md) and [`INVARIANTS.md`](INVARIANTS.md), use our [Issue Templates](.github/ISSUE_TEMPLATE/config.yml) for anonymized `btsnoop_hci.log` traces, and follow [`SECURITY.md`](SECURITY.md) for private security disclosures.

OpenCult builds on BLE reverse-engineering notes and BIA equations published under `GPL-3.0-or-later` by [openScale](https://github.com/oliexdev/openScale) (`CultSmartScaleProHandler`, `OneByoneHandler`, `StandardImpedanceLib`, `S400BodyComposition`).

<p align="center">
  <img src="docs/assets/opencult-wordmark.svg" alt="OpenCult Local-First Smart Scale Client" width="260" />
</p>
