# Security Policy

## Supported Versions

OpenCult is actively maintained on the current `0.6.x` local-first release line:

| Version | Supported | Notes |
|---|---|---|
| `0.6.x` | Yes | Local-first build, AES-256-GCM `.opencult` backups, dormant BYOD boundaries |
| `< 0.6.0` | No | Legacy pre-0.6 builds; upgrade to current release |

---

## Reporting a Vulnerability

Please **do not** report security vulnerabilities through public GitHub Issues or Discussions.

Report vulnerabilities privately using **GitHub Private Vulnerability Reporting**:

- [Open a Private Security Advisory](https://github.com/imsovikde/OpenCult/security/advisories/new)

Include as much of the following as possible:

1. Affected module or component (for example: `core/database/backup`, `core/ble`, `core/sync-supabase`, `app`)
2. Reproduction steps or proof-of-concept test vector
3. Expected vs observed impact on user privacy, backup encryption, Health Connect isolation, or Bluetooth frame parsing
4. Optional suggested fix or patch

We aim to acknowledge reports within **72 hours** and provide a remediation assessment within **7 days**.

---

## Security & Privacy Architecture Summary

- **Zero maintainer cloud telemetry:** Official builds ship with `BuildConfig.CLOUD_SYNC_ENABLED = false` and `SupabaseConfig.Dormant`. No analytics SDKs, crash trackers, or developer-hosted databases are embedded.
- **On-device encryption:** Sensitive preferences (and future BYOD endpoint keys) are stored in Android Keystore-backed `EncryptedSharedPreferences` (`SecureVault`).
- **Portable encrypted backups (`.opencult`):** Exports use `PBKDF2WithHmacSHA256` (`310,000` iterations, 16-byte random salt) paired with `AES-256-GCM` (12-byte random IV, `OPENCULT_BACKUP_V2` AAD, 128-bit tag) and constant-time SHA-256 inner verification (`INV-61`).
- **Primary Member health isolation:** Only one explicit Primary Member can sync to Google Health Connect and Samsung Health; secondary household members (up to 10 total profiles) remain strictly isolated on-device.
- **Permission minimization:** Bluetooth scanning declares `neverForLocation` on Android 12+ (`minSdk 31`), avoiding coarse/fine GPS permission prompts.
