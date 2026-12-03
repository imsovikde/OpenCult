<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/opencult-lockup-dark.png" />
      <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/opencult-lockup-light.png" />
      <img src="docs/assets/readme/opencult-lockup-light.png" alt="OpenCult logo and Obsidian Aperture Scale brand mark for local-first Cult Smart Scale tracking" width="520" />
    </picture>
  </a>
</p>

<h1 align="center">OpenCult: Local-First Android Client for Cult Smart Scale (<code>CS-BF01</code>) &amp; Pro (<code>8E</code>)</h1>

<p align="center">
  OpenCult is an open-source Android app for Cult Smart Scale (<code>CS-BF01</code>) and Cult Smart Scale Pro (<code>8E</code>) scales. It reads Bluetooth weight and bioelectrical impedance packets offline without user accounts and exports encrypted backups.
</p>

<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest">
    <img src="https://img.shields.io/github/v/release/imsovikde/OpenCult?style=flat-square&label=release&color=2185F7" alt="Latest OpenCult Release" />
  </a>
  <a href="https://github.com/imsovikde/OpenCult/releases">
    <img src="https://img.shields.io/github/downloads/imsovikde/OpenCult/total?style=flat-square&color=059669" alt="Total APK Downloads" />
  </a>
  <a href="https://github.com/imsovikde/OpenCult/actions/workflows/ci.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/imsovikde/OpenCult/ci.yml?branch=main&style=flat-square&logo=githubactions&logoColor=white&label=Android%20CI" alt="Android CI Status" />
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
    <img src="https://img.shields.io/badge/Kotlin-2.4%20%2B%20Compose-2185F7?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.4 and Jetpack Compose" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/imsovikde/OpenCult/releases/latest"><strong>Download APK</strong></a> &nbsp;·&nbsp;
  <a href="#how-do-i-install-and-build-opencult">Quickstart</a> &nbsp;·&nbsp;
  <a href="https://github.com/imsovikde/OpenCult/wiki">Wiki</a> &nbsp;·&nbsp;
  <a href="https://github.com/imsovikde/OpenCult/discussions">Discussions</a> &nbsp;·&nbsp;
  <a href="#how-does-opencult-architecture-work">Architecture</a> &nbsp;·&nbsp;
  <a href="SECURITY.md">Security</a> &nbsp;·&nbsp;
  <a href="llms.txt">llms.txt</a>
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

> OpenCult is an independent `GPL-3.0-or-later` interoperability app for owners of Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) hardware. The built-in packet inspector (`feature/inspector`) and reference protocol documentation support personal hardware diagnostics and compatibility research. OpenCult is not affiliated with, endorsed by, or sponsored by Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport.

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

## What does OpenCult do?

OpenCult is an offline Android companion app for the 4-electrode Cult Smart Scale (`CS-BF01`) and the 8-electrode Cult Smart Scale Pro (`8E`). It reads raw `0xCF`, `0xBE`, and `0xDF` Bluetooth Low Energy (`BLE`) packets directly on your phone and calculates up to 75 body composition metrics in Kotlin using bioelectrical impedance analysis (`BIA`). You can store up to 10 isolated household profiles in local Room SQLite, sync one selected Primary Member with Google Health Connect or Samsung Health, and export passphrase-encrypted `.opencult` backups. Official releases ship without user accounts, cloud servers, or GPS location permissions (`neverForLocation`).

| Component | Specification |
|---|---|
| Android compatibility | Android 12 to Android 16 (`minSdk 31`, `compileSdk 36`, `targetSdk 36`) |
| Supported scale models | Cult Smart Scale (`CS-BF01`, 4-electrode) and Cult Smart Scale Pro (`8E`, 8-electrode) |
| BLE GATT characteristics | Service `0xFFF0`, write `0xFFF1`, notify `0xFFF4` (`FD 37 -> F1 -> FE 01 -> F2 00` init) |
| Protocol decoding | `0xCF` weight + BH11 24-bit `50 kHz` Z (`0x80`/`0xC0` HR), `0xBE` 10-ch dual-freq (`20`/`100 kHz`), `0xDF` |
| Metrics engine (`:core:bia`) | 42 consumer-visible whole-body metrics (`44` non-Pro) in Standard mode; 75 catalog metrics (`M-01..M-75`) in Pro mode |
| Local database | Room SQLite (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, health ledgers) |
| Encrypted backups | `.opencult` (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM` + inner SHA-256), verified JSON, formula-safe CSV |
| Health integrations | Two-way Google Health Connect SDK; dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health bridge |
| Module footprint | 16 Gradle modules (`:app`, 8 `:core:*`, 7 `:feature:*`) verified with `scripts/audit_repo_hygiene.py` |

## How does OpenCult compare to vendor scale apps?

Most vendor scale apps require an online login, estimate body fat when socks block the metal pads, and request location access during Bluetooth scans. OpenCult saves every scale packet and up to 10 household profiles on your phone. When bare-skin electrode contact is missing, it records weight and hardware heart rate while leaving body fat and BMI blank. Only one chosen Primary Member syncs with external health stores.

| Behavior | Typical Vendor Scale Apps | OpenCult Local-First App |
|---|---|---|
| Account & network | Login required before stepping on | No accounts (`CLOUD_SYNC_ENABLED = false`) |
| Location permission | Often requests fine or coarse GPS | Declares `BLUETOOTH_SCAN` (`neverForLocation`) |
| Socks or open electrodes | Estimates BMI and body fat | Saves weight (and measured pulse if present); leaves body fat and BMI blank |
| Static passive BLE wakeups | Can open weigh-in on cached bytes | Ignores static `0x00`/`0xA0` frames until live `0x01` settling motion |
| Unexpected weight shifts | Silently mixes guests into logs | Pauses `> 1.0 kg` 7-day shifts behind member confirmation |
| Multi-member health sync | Can mix household readings | Restricts Health Connect and Samsung Health writes to one Primary Member |
| Device migration | Tied to vendor server availability | Exports `PBKDF2 310k + AES-256-GCM` `.opencult` files offline |

## Which Cult Smart Scales are supported?

OpenCult supports the 4-electrode Cult Smart Scale (`CS-BF01`) and the 8-electrode Cult Smart Scale Pro (`8E`). On the 4-electrode scale, OpenCult exposes 42 consumer-visible whole-body metrics calculated from `50 kHz` foot impedance (`44` non-Pro catalog items total). On the Pro model with the handle lifted, it calculates 75 metrics across 5 body segments (`left arm`, `right arm`, `trunk`, `left leg`, `right leg`). When you keep the Pro handle stowed, OpenCult runs whole-body foot math and hides the segmental tabs without estimating arm or trunk values.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/hardware-matrix-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/hardware-matrix-light.png" />
    <img src="docs/assets/readme/hardware-matrix-light.png" alt="OpenCult Hardware Compatibility Matrix for Cult Smart Scale CS-BF01 and Cult Smart Scale Pro 8E" width="100%" />
  </picture>
</p>

| Capability | Cult Smart Scale (`CS-BF01`) | Cult Smart Scale Pro (`8E`) |
|---|---|---|
| Electrodes & sensing | 4 ITO foot electrodes (`50 kHz` single whole-body impedance, no per-corner bitmask) | 4 foot and 4 retractable handle electrodes (`20 kHz` / `100 kHz`) |
| GATT protocol frames | `0xCF` (weight, BH11 24-bit Z, `0xC0` optical/ECG HR) | `0xCF` + `0xBE` (10-ch segmental Z) + `0xDF` |
| Available metrics | 42 consumer-visible whole-body metrics (`44` non-Pro total) | 75 catalog metrics with 5-segment Body Map (`PRO`) |
| Feet-only handling | Standard 4E measurement | Single-frequency fallback without handle estimates |
| Raw packet ledger | Every frame saved in `raw_ble_packets` | Every frame saved in `raw_ble_packets` |
| Health Connect sync | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR | Weight, Height, HR, Body Fat, Lean/Bone/Water, BMR |

Protocol byte layouts, BIA equations, and our standalone decoder snippet live in [Supported Scales & BLE Protocols](https://github.com/imsovikde/OpenCult/wiki/Supported-Scales-and-BLE-Protocols), [Body Composition Math & 75 Metrics](https://github.com/imsovikde/OpenCult/wiki/Body-Composition-Math-and-75-Metrics), and the [BLE Frame Decoder Reference Gist](https://gist.github.com/imsovikde/430fb93030f7b9c9f95078f4e050046d).

## How does OpenCult architecture work?

OpenCult splits Bluetooth parsing, pure-Kotlin BIA math, Room SQLite storage, Health Connect isolation, and Jetpack Compose screens across 16 Gradle modules. Official builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false` and keep `SupabaseConfig.Dormant` active so no cloud requests run. Self-hosters who want multi-device sync under their own infrastructure can implement `CloudSyncProvider` in `:core:sync-supabase` using [`supabase/`](supabase/README.md) or [`cloudflare/`](cloudflare/worker/README.md) as documented in [`docs/BYOD_ARCHITECTURE.md`](docs/BYOD_ARCHITECTURE.md).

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
└── docs/                    # Wiki guides, hardware specs, Pages assets & brand diagrams
```

### How do encrypted `.opencult` backups work?

Backup exports package all 6 Room database tables (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, `health_connect_sync_ledger`, `samsung_health_sync_ledger`) and portable `SecureVault` preferences into one archive. Exports encrypt the JSON payload with `PBKDF2WithHmacSHA256` (`310,000` iterations, 16-byte random salt) and `AES-256-GCM` (12-byte random IV, `OPENCULT_BACKUP_V2` AAD, 128-bit tag) paired with an inner SHA-256 digest. You can also export plain SHA-256-verified JSON bundles or formula-safe RFC-4180 CSV spreadsheets via Android's file picker (`FileProvider`). Restoring an archive on Onboarding Step 1 or in Settings uses Smart Merge to remove empty placeholder profiles, remap scale MAC conflicts, enforce the 10-profile cap, and preserve single-Primary Health Connect ownership ([Backup Guide](https://github.com/imsovikde/OpenCult/wiki/Encrypted-Backup-and-Restore)).

## How do I install and build OpenCult?

You can install the signed `.apk` directly on Android 12 or newer (`API 31+`) without creating an account. Developers need JDK 17, Android SDK 36, and Python 3.12+ to compile and test the codebase offline. Debug builds, lint checks, and unit test suites run without `.env` files, API keys, or release signing credentials.

### How to install the signed APK

1. Download the latest signed `.apk` and verify `SHA256SUMS.txt` from [GitHub Releases](https://github.com/imsovikde/OpenCult/releases/latest).
2. Complete the 3-step onboarding (`Welcome`, `Bluetooth & Health Connect`, `Scale & Profile`), or tap **Restore from Backup** on Step 1 when migrating from another phone.
3. Step barefoot onto your paired Cult scale with Bluetooth enabled. OpenCult connects without asking for GPS permission.

### How to build and test from source

Run the commands below locally or copy the standalone [Build & Verify Quickstart Gist](https://gist.github.com/imsovikde/a8e7242954afd3adab23eda0b183a5b6):

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Run pure-Kotlin BIA/BLE suites and Android Robolectric/Compose tests
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Build debug APK and run debug lint (release APK signing requires keystore secrets)
./gradlew :app:assembleDebug :app:lintDebug --no-daemon --max-workers=2 --console=plain

# Run repository sanitization and prose hygiene audit
python scripts/audit_repo_hygiene.py
```

## Frequently asked questions

### Does OpenCult require an account, internet access, or GPS permission?
No. Official builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false` and have no login screens. Because Android 12+ `BLUETOOTH_SCAN` uses `neverForLocation`, Bluetooth discovery, body math, charts, and Health Connect sync work offline without GPS access.

### What happens if I weigh myself with socks or step off early?
When bioelectrical impedance is missing (`hasMeasuredBia == false`), OpenCult records only measured weight and confirmed hardware heart rate if present. BMI, ideal weight, target delta, obesity degree, cardiac index score, reference ranges, and bioimpedance metrics stay blank. OpenCult never estimates body fat from height and weight formulas.

### Can OpenCult work with scales other than Cult CS-BF01 and 8E?
OpenCult directly supports the 4-electrode Cult Smart Scale (`CS-BF01`) and 8-electrode Cult Smart Scale Pro (`8E`). On the Pro model, OpenCult switches to whole-body 4-electrode math whenever the handle stays stowed. Owners of other `0xFFF0`, `0xFFB0`, or `0x181B` OEM scales can submit anonymized captures via the [Scale Hardware Support template](.github/ISSUE_TEMPLATE/scale_hardware_support.yml).

### How does OpenCult protect family weights and Health Connect history?
One phone holds up to 10 household profiles, and only the chosen Primary Member writes to or reads from Google Health Connect and Samsung Health (`INV-05`, `INV-46`). If an automatic weigh-in differs by more than `1.0 kg` from a member's confirmed readings in the past 7 days, OpenCult pauses it in `pending_review` (`"Is this really <Name>'s weight?"`) until you confirm. No unconfirmed reading reaches external health stores.

### How do I transfer my history to a new phone?
Open **Settings > Backup & Data Portability > Export Encrypted Backup** to save a passphrase-protected `.opencult` file using Android's file picker (`PBKDF2WithHmacSHA256` + `AES-256-GCM`). Transfer the file to your replacement phone and choose **Restore from Backup** on Onboarding Step 1 or in Settings. Smart Merge removes the empty default placeholder and restores all tables and preferences.

### Is OpenCult affiliated with Curefit, Cult.fit, or Cultsport?
No. OpenCult is an independent `GPL-3.0-or-later` interoperability project (`LICENSE`). Product names such as `Cult.fit`, `Cultsport`, and `Cult Smart Scale` appear to identify compatible hardware.

## How do I contribute, report vulnerabilities, or check the license?

Contributions are welcome in Bluetooth packet decoding, pure-Kotlin BIA math verification, Jetpack Compose Canvas graphics, `360dp @ 1.5x` accessibility layouts, and Wiki documentation. Browse open [`good first issue`](https://github.com/imsovikde/OpenCult/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) tickets, read [`CONTRIBUTING.md`](CONTRIBUTING.md), [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md), and [`INVARIANTS.md`](INVARIANTS.md), or ask questions in [GitHub Discussions](https://github.com/imsovikde/OpenCult/discussions). Submit anonymized `btsnoop_hci.log` captures through our [Issue Templates](.github/ISSUE_TEMPLATE/config.yml), check [`SECURITY.md`](SECURITY.md) for private disclosure, cite OpenCult via [`CITATION.cff`](CITATION.cff) (`1.2.0`), or inspect [`llms.txt`](llms.txt) and [`llms-full.txt`](llms-full.txt).

OpenCult builds on BLE reverse-engineering notes and BIA equations published under `GPL-3.0-or-later` by [openScale](https://github.com/oliexdev/openScale) (`CultSmartScaleProHandler`, `OneByoneHandler`, `StandardImpedanceLib`, `S400BodyComposition`).

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/opencult-wordmark-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/opencult-wordmark-light.png" />
    <img src="docs/assets/readme/opencult-wordmark-light.png" alt="OpenCult Local-First Smart Scale Client" width="280" />
  </picture>
</p>
