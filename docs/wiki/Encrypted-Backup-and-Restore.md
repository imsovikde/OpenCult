# Encrypted Backup, Export & Restore

With cloud accounts removed in OpenCult, portable local backups keep all household data safe when upgrading phones, clearing storage, or archiving history (`INV-61`).

---

## Export Options (Settings -> Backup & Data Portability)

OpenCult uses the native **Android Storage Access Framework (SAF)** (`CreateDocument` / `OpenDocument`), meaning zero broad `MANAGE_EXTERNAL_STORAGE` or legacy storage permissions are ever requested.

### 1. Encrypted Portable Archive (`.opencult`, Default Recommended)

- **Key Derivation:** `PBKDF2WithHmacSHA256` with `310,000` iterations and a fresh cryptographic random 16-byte salt per export.
- **Cipher & Integrity:** `AES-256-GCM` with a fresh 12-byte random IV, `OPENCULT_BACKUP_V2` Associated Authenticated Data (AAD), and an inner constant-time SHA-256 digest of the serialized payload.
- **Cross-Device Portability:** Never relies on hardware-bound Android Keystore keys. You can move `.opencult` files across phones, cloud drives (Google Drive, Syncthing, Nextcloud), or offline USB storage and restore with your passphrase years later.
- **1-Tap Share:** Use **Share Encrypted** to generate an encrypted `.opencult` file via `FileProvider` directly into your chosen file manager or cloud drive.

### 2. Verified Plain File Export (`.json`)

- Unencrypted human-inspectable JSON wrapped in `OPENCULT_PLAIN_BACKUP` with SHA-256 tamper verification.
- Useful for developers or personal scripts inspecting raw sensor packets. Also backward-compatible with legacy v1 exports.

### 3. Spreadsheet Export (`.csv`)

- Exports every active weigh-in with localized date, member name, weight, heart rate, dual-frequency impedance values, body fat %, skeletal muscle mass, total body water %, visceral fat, BMR, and notes.
- Applies RFC-4180 quoting and neutralizes spreadsheet formula injection triggers (`=`, `+`, `-`, `@`, `\t`, `\r`) cleanly.

---

## Complete Data Scope Captured in V2 Backups

Every `.opencult` and v2 `.json` export preserves **100%** of local state:

- `household_profiles` (all 17 columns including soft-delete tombstones & Primary flag)
- `scale_devices` (all 12 columns including MAC/ID, tier, electrode count, firmware notes, battery)
- `measurements` (all 19 columns including raw impedance ohms, full 75-metric JSON, provenance JSON, notes)
- `raw_ble_packets` (all 10 columns of raw `0xCF` / `0xBE` / `0xDF` hex frames)
- `health_connect_sync_ledger` and `samsung_health_sync_ledger`
- Portable `SecureVault` preferences (`themeMode`, `activeProfileId`, `memberLockEnabled`, `soundFeedbackEnabled`, `restingHrOptInEnabled`, `backgroundHcReadEnabled`, `preferredScaleModel`, `onboardingCompleted`)

---

## Restoring Backups (`Restore from Backup`)

You can restore directly from **Onboarding Step 1** on a brand-new install, or anytime from **Settings -> Backup & Data Portability**:

1. **Smart Merge (Default):**
   - Automatically detects and removes an untouched fresh-install `"Primary Member"` placeholder so restored households match your backup cleanly.
   - On non-empty devices, preserves existing local members and readings while safely inserting missing rows, remapping `scale_device_id` foreign keys on BLE MAC conflicts, enforcing the 10-profile limit, and preserving single-Primary Health Connect ownership.
2. **Replace All (Settings option):**
   - Atomically replaces local Room tables inside one database transaction with the verified backup snapshot, then re-syncs preferences and purges stale external ledger references cleanly.
