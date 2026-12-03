# OpenCult local-first and Bring-Your-Own-Database (BYOD) architecture

OpenCult ships as a local-first Android application with official builds disconnected from maintainer servers (`INV-60`). All official builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false`, bundle no cloud URLs or API keys, omit account screens, and avoid background synchronization traffic.

Household profiles, paired scales, measurements, raw Bluetooth Low Energy (`0xCF` / `0xBE` / `0xDF`) packets, Health Connect sync records, Samsung Health sync records, and preferences remain on-device inside Room SQLite (`OpenCultDatabase`) and Android Keystore-encrypted preferences (`SecureVault`).

## Why do official builds disconnect maintainer cloud storage?

Keeping official builds offline avoids central developer database custody, quota limits, and account setup steps. Users install the APK, pair a Cult Smart Scale (`CS-BF01`) or Cult Smart Scale Pro (`8E`), and record weigh-ins directly to device storage. All 6 database tables and portable settings export into passphrase-encrypted `.opencult` archives (`PBKDF2WithHmacSHA256` with `310,000` iterations and `AES-256-GCM`), SHA-256-verified plain JSON files, or formula-safe CSV spreadsheets (`INV-61`).

## How is dormant mode enforced in code?

`app/build.gradle.kts` locks `BuildConfig.CLOUD_SYNC_ENABLED` to `false`, the APK manifests omit cloud OAuth deep-link filters, and `AppConfigModule.provideSupabaseConfig()` supplies `SupabaseConfig.Dormant`. Inside `:core:database`, `@CloudOutboxEnabled` injects `false` into `OpenCultRepository`, so `commitMeasurementAtomic`, profile edits, device pairing, and soft deletes write `0` pending rows to `sync_outbox`. Inside `:core:sync-supabase`, `ByodSyncContracts.kt` defines `ByodBackendKind` (`NONE`, `SUPABASE`, `CLOUDFLARE_D1`), `ByodEndpointConfig`, and `CloudSyncProvider`, while `SupabaseSyncEngine` keeps `client == null` and `isCloudSyncActive == false` when dormant. `SecureVault` encrypts sensitive settings and optional self-hosted `ByodEndpointConfig` values directly with Android Keystore AES-256-GCM (`AES/GCM/NoPadding`) stored inside private `SharedPreferences`.

## What self-hosted backend templates are included?

Contributors and advanced users who want private cross-device sync under their own infrastructure quota can deploy either template maintained in this repository.

### Option A: Self-hosted Supabase Postgres with Row-Level Security (`supabase/`)

`supabase/migrations/20261126000001_opencult_initial_schema.sql` defines the relational tables (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, `health_connect_ledger`, `samsung_health_ledger`) with PostgreSQL Row-Level Security policies. `supabase/migrations/20261126000002_auth_email_guard.sql` and `supabase/functions/before-user-created/index.ts` reject disposable email domains and verify webhook HMAC signatures.

### Option B: Self-hosted Cloudflare Workers and D1 SQLite (`cloudflare/`)

`cloudflare/d1/schema.sql` mirrors the local Room tables in SQLite with indexed `updated_at_ms` queries. `cloudflare/worker/src/index.ts` exposes `GET /health`, `GET /v1/sync/pull`, and `POST /v1/sync/push` (`ON CONFLICT(id) DO UPDATE ... WHERE excluded.updated_at_ms >= ...`) authenticated by a constant-time `OPENCULT_BYOD_TOKEN` secret configured from `cloudflare/worker/wrangler.toml.example`.

## Why is 1-click Supabase Management API OAuth omitted from the APK?

Supabase Management API OAuth 2.0 (`https://api.supabase.com/v1/oauth/token`) requires a confidential `client_secret` on token exchange. Because a public open-source APK has no confidential runtime storage for an app secret, OpenCult avoids embedding one inside client binaries and reserves opt-in BYOD configuration for user-supplied HTTPS endpoints or companion local provisioning tools.
