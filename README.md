<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/opencult-lockup-dark.png" />
      <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/opencult-lockup-light.png" />
      <img src="docs/assets/readme/opencult-lockup-light.png" alt="OpenCult logo and Obsidian Aperture Scale brand mark for local-first Cult Smart Scale tracking" width="520" />
    </picture>
  </a>
</p>

<h1 align="center">Offline Android Client for Cult Smart Scale (<code>CS-BF01</code>) &amp; Pro (<code>8E</code>)</h1>

<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest">
    <img src="https://img.shields.io/github/v/release/imsovikde/OpenCult?style=flat-square&label=release&color=2185F7" alt="Latest OpenCult Release" />
  </a>
  <a href="https://github.com/imsovikde/OpenCult/releases">
    <img src="https://img.shields.io/github/downloads/imsovikde/OpenCult/total?style=flat-square&color=059669" alt="Total APK Downloads" />
  </a>
  <a href="https://github.com/imsovikde/OpenCult/actions/workflows/android-intelligent-release.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/imsovikde/OpenCult/android-intelligent-release.yml?branch=main&style=flat-square&logo=githubactions&logoColor=white&label=Android%20CI" alt="Android CI Status" />
  </a>
  <a href="https://github.com/imsovikde/OpenCult/actions/workflows/codeql.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/imsovikde/OpenCult/codeql.yml?branch=main&style=flat-square&logo=github&label=CodeQL" alt="CodeQL Security Status" />
  </a>
  <br />
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/imsovikde/OpenCult?style=flat-square&color=0F1115" alt="License GPL-3.0-or-later" />
  </a>
  <a href="app/build.gradle.kts">
    <img src="https://img.shields.io/badge/Android-12--16%20(API%2031--36)-34D399?style=flat-square&logo=android&logoColor=0F1115" alt="Android 12 to 16 API 31 to 36" />
  </a>
  <a href="gradle/libs.versions.toml">
    <img src="https://img.shields.io/badge/Kotlin-2.1%20%2B%20Compose-2185F7?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.1 and Jetpack Compose" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest"><strong>Download Signed APK</strong></a> &nbsp;·&nbsp;
  <a href="#interface-gallery-daylight-clinical-pastel--obsidian-night">Interface Gallery</a> &nbsp;·&nbsp;
  <a href="#supported-scales--capabilities">Supported Scales</a> &nbsp;·&nbsp;
  <a href="#system-architecture--16-module-layout">Architecture</a> &nbsp;·&nbsp;
  <a href="#portable-encrypted-backups-opencult">Encrypted Backups</a> &nbsp;·&nbsp;
  <a href="docs/wiki/Home.md">Wiki Guides</a> &nbsp;·&nbsp;
  <a href="SECURITY.md">Security</a>
</p>

<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/hero-banner-dark.png" />
      <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/hero-banner-light.png" />
      <img src="docs/assets/readme/hero-banner-light.png" alt="OpenCult raw BLE telemetry dissection, 3D scale electrode deck, and local-first AES-256-GCM pipeline" width="100%" />
    </picture>
  </a>
</p>

OpenCult connects directly to Cult smart body composition scales over Bluetooth Low Energy (`BLE`), decodes `0xCF`, `0xBE`, and `0xDF` telemetry frames on your phone, calculates up to 75 bioelectrical impedance analysis (`BIA`) metrics locally in pure Kotlin, syncs one Primary Member with Google Health Connect (and optional Samsung Health), and stores every measurement inside on-device Room SQLite storage with portable passphrase-encrypted `.opencult` backups. Official APK builds operate with zero user accounts, zero cloud servers, zero GPS location permissions (`neverForLocation`), and zero telemetry.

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

Vendor companion apps often gate scale history behind login walls, synthesize body fat numbers when socks block the electrodes, and demand location access for Bluetooth discovery. OpenCult enforces hardware measurement contracts locally on Android.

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
| Android compatibility | Android 12 to Android 16 (`minSdk 31`, `compileSdk 36`, `targetSdk 36`) |
| Supported scale models | Cult Smart Scale (`CS-BF01`, 4-electrode) and Cult Smart Scale Pro (`8E`, 8-electrode) |
| BLE GATT characteristics | Service `0xFFF0`, write `0xFFF1`, notify `0xFFF4` (`FD 37 -> F1 -> FE 01 -> F2 00` init) |
| Protocol decoding | `0xCF` weight + BH11 24-bit `50 kHz` Z (`0x80`/`0xC0` HR), `0xBE` 10-ch dual-freq (`20`/`100 kHz`), `0xDF` |
| Local database | Room SQLite (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, health ledgers) |
| Encrypted backups | `.opencult` (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM` + inner SHA-256), plain JSON, RFC-4180 safe CSV |
| Health integrations | Two-way Google Health Connect SDK; dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health bridge |
| Verification baseline | 16 Gradle modules, 146 automated unit and Robolectric tests, `scripts/audit_repo_hygiene.py` |

## Supported Scales & Capabilities

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/hardware-matrix-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/hardware-matrix-light.png" />
    <img src="docs/assets/readme/hardware-matrix-light.png" alt="OpenCult Hardware Compatibility Matrix for Cult Smart Scale CS-BF01 and Cult Smart Scale Pro 8E" width="100%" />
  </picture>
</p>

| Capability | Cult Smart Scale (`CS-BF01`) | Cult Smart Scale Pro (`8E`) |
|---|---|---|
| Electrodes & sensing | 4 ITO foot electrodes (`50 kHz` single whole-body impedance, no per-corner bitmask) | 4 foot + 4 retractable handle electrodes (`20 kHz` / `100 kHz`) |
| GATT protocol frames | `0xCF` (weight, BH11 24-bit Z, `0xC0` optical/ECG HR) | `0xCF` + `0xBE` (10-ch segmental Z) + `0xDF` |
| Metrics surface | 25 whole-body consumer metrics (`STANDARD`) | 75 total catalog metrics + 5-segment Body Map (`PRO`) |
| Feet-only handling | Standard 4E measurement | Single-frequency fallback without handle guesses |
| Raw packet ledger | Every frame persisted in `raw_ble_packets` | Every frame persisted in `raw_ble_packets` |
| Health Connect sync | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR |

Protocol byte layouts and BIA equations are documented in [Supported Scales & BLE Protocols](docs/wiki/Supported-Scales-and-BLE-Protocols.md) and [Body Composition Math & 75 Metrics](docs/wiki/Body-Composition-Math-and-75-Metrics.md).

## System Architecture & 16-Module Layout

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/architecture-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/architecture-light.png" />
    <img src="docs/assets/readme/architecture-light.png" alt="OpenCult 16-module Local-First Pipeline and Dormant Bring-Your-Own-Database Boundary" width="100%" />
  </picture>
</p>

```text
OpenCult
├── app/                     # Entry point, Hilt graph, adaptive/monochrome icons, navigation host
├── core/
│   ├── designsystem/        # Daylight & Obsidian tokens, custom Canvas charts, OpenCultBrandMark
│   ├── ble/                 # GATT state machine, 0xCF/0xBE/0xDF frame decoders, BH11 Z decoding
│   ├── bia/                 # Pure-Kotlin 75-parameter body composition math & zero-fabrication guard
│   ├── database/            # Room SQLite tables, 10-profile isolation, encrypted backup engine
│   ├── healthconnect/       # Primary-only two-way Health Connect gateway & sync ledger
│   ├── samsunghealth/       # Dual-flavor (sdkStub / sdkEnabled) Samsung Health mapper & retry worker
│   ├── sync-supabase/       # Dormant CloudSyncProvider boundary & Keystore SecureVault
│   └── audio/               # Tactile weigh-in PCM cues gated by ringer mode
├── feature/                 # Compose screens: onboarding, home, weighin, bodymap, reports, profiles, inspector
├── supabase/                # Self-hosted BYOD Postgres migrations, RLS policies & Edge templates
├── cloudflare/              # Self-hosted BYOD Cloudflare Worker + D1 SQLite templates
└── docs/                    # Wiki guides, hardware specs, SEO site HTML & visual brand assets
```

Official builds run offline with zero cloud outbox writes (`@CloudOutboxEnabled = false`). Self-hosters who want multi-device sync under their own database quota can extend `CloudSyncProvider` inside `:core:sync-supabase` using [`supabase/README.md`](supabase/README.md) or [`cloudflare/worker/README.md`](cloudflare/worker/README.md). Read [`docs/BYOD_ARCHITECTURE.md`](docs/BYOD_ARCHITECTURE.md) for isolation guarantees.

## Portable Encrypted Backups (`.opencult`)

- **Cipher & key derivation:** `.opencult` exports encrypt all 6 Room tables (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, `health_connect_sync_ledger`, `samsung_health_sync_ledger`) plus portable preferences using `PBKDF2WithHmacSHA256` (`310,000` iterations), `AES-256-GCM` with authenticated associated data, and an inner constant-time SHA-256 checksum.
- **Plain & spreadsheet formats:** Exports also support SHA-256-verified JSON envelopes, legacy v1 bundle imports, and RFC-4180 formula-injection-safe CSV exports via Android's Storage Access Framework (`FileProvider`).
- **Fresh-install Smart Merge:** Restoring `.opencult` on Onboarding Step 1 (or in Settings) detects untouched default placeholders, remaps MAC conflicts cleanly, enforces the 10-profile limit, and preserves single-Primary Health Connect ownership ([Backup Guide](docs/wiki/Encrypted-Backup-and-Restore.md)).

## Quick Start

### Install Signed APK

1. Download the latest signed `.apk` (`SHA256SUMS.txt` verified) from [GitHub Releases](https://github.com/imsovikde/OpenCult/releases/latest) (Android 12 / API 31 or higher).
2. Complete the 3-step setup (`Welcome` -> `Bluetooth & Health Connect` -> `Scale & Profile`), or tap **Restore from Backup** on Step 1 when moving from another phone.
3. Step barefoot onto your paired Cult scale with Bluetooth turned on. OpenCult connects automatically without requesting location permission.

### Build & Verify from Source

Zero API keys or `.env` files are required to compile, run tests, or assemble APKs:

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Run pure-Kotlin BIA/BLE suites and Android Robolectric/Compose tests (146 tests)
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Build debug APK and verify release lint
./gradlew :app:assembleDebug :app:lintRelease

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

Contributions are welcome across BLE packet decoding, BIA equation verification, Jetpack Compose Canvas graphics, `360dp @ 1.5x` accessibility layouts, and hardware documentation. Review [`CONTRIBUTING.md`](CONTRIBUTING.md), [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md), and [`INVARIANTS.md`](INVARIANTS.md), use our [Issue Templates](.github/ISSUE_TEMPLATE/config.yml) for anonymized `btsnoop_hci.log` traces, and follow [`SECURITY.md`](SECURITY.md) for private security disclosures.

OpenCult builds on BLE reverse-engineering notes and BIA equations published under `GPL-3.0-or-later` by [openScale](https://github.com/oliexdev/openScale) (`CultSmartScaleProHandler`, `OneByoneHandler`, `StandardImpedanceLib`, `S400BodyComposition`).

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/opencult-wordmark-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/opencult-wordmark-light.png" />
    <img src="docs/assets/readme/opencult-wordmark-light.png" alt="OpenCult Local-First Smart Scale Client" width="280" />
  </picture>
</p>
