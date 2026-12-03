# Encrypted backup and restore

With cloud accounts disabled by default in OpenCult (`INV-61`), portable local backups keep household profiles, raw scale telemetry, and health sync state intact when migrating phones or reinstalling the app.

## What export formats does OpenCult support?

Open **Settings > Backup & Data Portability** to save exports through Android Storage Access Framework (`CreateDocument` / `OpenDocument`) without requesting `MANAGE_EXTERNAL_STORAGE`.

### Encrypted portable archive (`.opencult`, recommended)

`.opencult` exports derive keys using `PBKDF2WithHmacSHA256` (`310,000` iterations, 16-byte random salt) and encrypt payloads with `AES-256-GCM` (12-byte random IV, `OPENCULT_BACKUP_V2` AAD, 128-bit tag) over an inner constant-time SHA-256 digest. Because `.opencult` encryption uses passphrase-derived keys and never locks files to hardware Android Keystore keys, you can move archives across Android phones, Nextcloud, Syncthing, Google Drive, or USB drives. Choose **Share Encrypted** to generate and share a protected `.opencult` bundle via `FileProvider`.

### Verified plain JSON (`.json`) and spreadsheet CSV (`.csv`)

Plain `.json` exports (`OPENCULT_PLAIN_BACKUP`) preserve readable raw packets with a SHA-256 integrity hash and remain backward-compatible with legacy v1 imports. CSV exports (`exportMeasurementsCsv`) include localized dates, member names, weights, heart rates, dual-frequency impedance ohms, and key metrics with RFC-4180 quoting and prefix escaping (`'`) for `=`, `+`, `-`, `@`, `\t`, and `\r` formula triggers.

## What data is included in a V2 backup?

Every `.opencult` and v2 `.json` export captures 6 Room tables and portable `SecureVault` preferences (`themeMode`, `activeProfileId`, `memberLockEnabled`, `soundFeedbackEnabled`, `restingHrOptInEnabled`, `backgroundHcReadEnabled`, `preferredScaleModel`, and `onboardingCompleted`):

1. `household_profiles`: 17 columns including soft-delete tombstones and the Primary Member flag.
2. `scale_devices`: 12 columns including device ID, MAC address, hardware tier, electrode count, firmware notes, and battery level.
3. `measurements`: 19 columns including raw impedance ohms, complete 75-metric JSON, provenance JSON, and notes.
4. `raw_ble_packets`: 10 columns preserving original `0xCF` / `0xBE` / `0xDF` hex frames.
5. `health_connect_sync_ledger` and `samsung_health_sync_ledger`: external sync state records.

## How do Smart Merge and Replace All restore work?

You can restore from **Onboarding Step 1** on a fresh installation or anytime under **Settings > Backup & Data Portability**. **Smart Merge** (the default mode) removes an untouched fresh-install `"Primary Member"` placeholder so restored family lists stay clean, preserves existing readings on active devices while adding missing rows, remaps `scale_device_id` foreign keys on BLE MAC collisions, honors the 10-profile cap, and preserves single-Primary Health Connect ownership. Choosing **Replace All** inside Settings replaces Room tables atomically inside a single transaction and purges stale external ledger references.
