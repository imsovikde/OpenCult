# OpenCult Local-First & Bring-Your-Own-Database (BYOD) Architecture

OpenCult ships as a **100% local-first Android application**. Official builds include zero maintainer cloud URLs, zero hosted API keys, zero account screens, and zero background synchronization traffic (`INV-60`).

All household members, paired scales, weigh-ins, raw Bluetooth Low Energy (`0xCF` / `0xBE` / `0xDF`) packets, Health Connect sync records, Samsung Health sync records, and user preferences live exclusively on-device inside Room SQLite (`OpenCultDatabase`) and EncryptedSharedPreferences (`SecureVault`).

---

## 1. Why Official Builds Disconnect Maintainer Cloud Storage

1. **Zero maintainer infrastructure dependency:** OpenCult never relies on a central developer database, preventing quota exhaustion, service shutdowns, or third-party custody of household biometric records.
2. **Zero account friction:** You install the APK, pair your Cult Smart Scale (`CS-BF01`) or Cult Smart Scale Pro (`8E`), and start logging metrics immediately.
3. **Complete offline portability:** Export or restore all database tables and preferences at any time via passphrase-encrypted `.opencult` archives (`PBKDF2WithHmacSHA256` with `310,000` iterations + `AES-256-GCM`), integrity-checked plain JSON envelopes, or spreadsheet-safe CSV exports (`INV-61`).

---

## 2. How Dormant Mode Is Enforced in Code

- **Build Configuration (`app/build.gradle.kts` & `AppConfigModule.kt`):**
  - `BuildConfig.CLOUD_SYNC_ENABLED` is locked to `false`.
  - Release and debug APK manifests omit external cloud OAuth deep-link filters.
  - `AppConfigModule.provideSupabaseConfig()` provides `SupabaseConfig.Dormant`.
- **Database Outbox Gating (`core/database`):**
  - `@CloudOutboxEnabled` injects `false` into `OpenCultRepository`.
  - Normal writes (`commitMeasurementAtomic`, profile edits, device pairing, soft deletes) skip `sync_outbox` enqueueing cleanly (`0` dormant outbox rows) while remaining ready when `cloudOutboxEnabled = true` is explicitly configured in tests or a future BYOD runtime.
- **Sync Boundary (`core/sync-supabase`):**
  - `ByodSyncContracts.kt` defines `ByodBackendKind` (`NONE`, `SUPABASE`, `CLOUDFLARE_D1`), `ByodEndpointConfig`, and `CloudSyncProvider`.
  - `SupabaseSyncEngine` implements `CloudSyncProvider`, keeps `client == null` and `isCloudSyncActive == false` when dormant, and guards `currentAccountIdOrGuest()`, `enqueueOutboxDrain()`, `handleIncomingIntent()`, and `disconnectAndClearCredentials()` against unintended network activity.
  - `SecureVault` stores future `ByodEndpointConfig` values encrypted inside Android Keystore-backed `EncryptedSharedPreferences`.

---

## 3. Ready Self-Hosted Backend Templates

Developers or advanced users who want personal cloud backup/sync across their own devices can provision their own isolated backend using either template included in this repository:

### Option A: Self-Hosted Supabase Postgres (Row-Level Security)

Located under [`supabase/`](../supabase/):

- `supabase/migrations/20261126000001_opencult_initial_schema.sql`: Core relational schema (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, `health_connect_ledger`, `samsung_health_ledger`) with strict PostgreSQL RLS policies.
- `supabase/migrations/20261126000002_auth_email_guard.sql`: Database-level email hygiene hook and guardrails.
- `supabase/functions/before-user-created/index.ts`: Edge Function for disposable domain filtering, constant-time HMAC webhook verification, and DNS MX/A checks.

### Option B: Self-Hosted Cloudflare Workers + D1 (SQLite Edge)

Located under [`cloudflare/`](../cloudflare/):

- `cloudflare/d1/schema.sql`: SQLite-dialect D1 schema mirroring Room tables (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`) with indexed `updated_at_ms` delta pull queries.
- `cloudflare/worker/src/index.ts`: Stateless Cloudflare Worker exposing:
  - `GET /health`
  - `GET /v1/sync/pull?accountId=...&sinceMs=...` (`env.DB.batch([...])` indexed pulls)
  - `POST /v1/sync/push` (`ON CONFLICT(id) DO UPDATE ... WHERE excluded.updated_at_ms >= ...` monotonic LWW upserts)
  - Constant-time bearer secret verification (`OPENCULT_BYOD_TOKEN` via `wrangler secret put`).
- `cloudflare/worker/wrangler.toml.example`: Non-secret configuration template.

---

## 4. Why 1-Click Supabase Management API OAuth Is Not Built into a Standalone APK

Official Supabase Management API OAuth 2.0 applications (`https://api.supabase.com/v1/oauth/token`) require a confidential `client_secret` on the token exchange request. A standalone open-source Android APK has no confidential runtime storage, so embedding an OAuth `client_secret` directly inside an APK would leak the application secret. Future 1-click BYOD provisioning in OpenCult can either pair with a user-run local CLI helper or let users paste their own HTTPS project URL + public anon key / Cloudflare Worker bearer endpoint once an opt-in BYOD configuration screen is enabled.
