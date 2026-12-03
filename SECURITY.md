# Security policy

OpenCult (`org.opencult.scale`) is an independent `GPL-3.0-or-later` Android app that decodes local Bluetooth telemetry from user-owned smart scales. All weigh-in records, raw scale packets, and household profiles remain on your device by default.

## What is the authorized scope and intended use of OpenCult?

OpenCult is built for owners of Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) hardware who want local telemetry decoding, on-device analytics, and encrypted backups. The `feature/inspector` module and protocol documentation exist for personal hardware diagnostics and compatibility verification on equipment you own. OpenCult is not affiliated with, endorsed by, or sponsored by Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport.

## Which OpenCult versions receive security updates?

OpenCult maintains security fixes on the active `0.7.x` local-first release line. Releases older than `0.7.0` are unsupported, and users should upgrade to the latest signed APK from GitHub Releases.

| Version | Supported | Notes |
|---|---|---|
| `0.7.x` | Yes | Local-first build, AES-256-GCM `.opencult` backups, dormant BYOD boundaries |
| `< 0.7.0` | No | Legacy releases; upgrade to the latest signed APK from GitHub Releases |

## How do I report a security vulnerability?

Do not post security or privacy vulnerabilities in public GitHub Issues or Discussions. Report issues privately through [GitHub Private Vulnerability Reporting](https://github.com/imsovikde/OpenCult/security/advisories/new), or use `.github/VULNERABILITY_REPORT.yml` without personal weights, MAC addresses, or backup passphrases if advisories are unreachable. We acknowledge reports within 72 hours and aim to share an initial remediation plan within 7 days.

Include these details when reporting:

1. Affected module or component (`core/database/backup`, `core/ble`, `core/healthconnect`, `core/samsunghealth`, `core/sync-supabase`, `app`, or CI workflows).
2. Reproduction steps or a redacted unit-test vector.
3. Observed vs expected security impact on backup encryption, Health Connect primary isolation, BLE parsing, or build provenance.
4. Optional patch or mitigation suggestion.

## How does OpenCult protect user data and privacy?

Official builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false` and keep `SupabaseConfig.Dormant` active (`INV-60`), shipping with no analytics SDKs, crash trackers, or maintainer-operated servers. Sensitive preferences and optional BYOD configurations are encrypted using Android Keystore AES-256-GCM (`AES/GCM/NoPadding`) inside private `SharedPreferences` (`SecureVault`). Exported `.opencult` archives use `PBKDF2WithHmacSHA256` (`310,000` iterations, 16-byte random salt), `AES-256-GCM` (12-byte random IV, `OPENCULT_BACKUP_V2` AAD, 128-bit tag), and constant-time SHA-256 verification (`INV-61`). Only one selected Primary Member syncs with Google Health Connect or Samsung Health (`INV-46`), while release builds set `allowBackup="false"`, disable cleartext traffic (`usesCleartextTraffic="false"`), and declare `neverForLocation` on `BLUETOOTH_SCAN` (`INV-24`) so no GPS permission is requested.
