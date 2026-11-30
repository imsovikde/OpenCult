# Bring-Your-Own-Database (BYOD) Architecture

Official OpenCult builds do **not** connect to any maintainer-operated server (`BuildConfig.CLOUD_SYNC_ENABLED = false`, `SupabaseConfig.Dormant`). There is no account creation flow, no telemetry, and no developer storage dependency.

---

## How Dormant Mode Protects Privacy & Quotas

- **Build Config Isolation (`INV-60`):** `app/build.gradle.kts` locks `CLOUD_SYNC_ENABLED` to `false` and reads zero `.env.local` cloud secrets into release/debug binaries.
- **Database Outbox Guard:** `@CloudOutboxEnabled` injects `false` into `OpenCultRepository`, so weigh-ins and profile edits write `0` pending rows into `sync_outbox` while offline.
- **Pluggable Contract:** `CloudSyncProvider`, `ByodBackendKind` (`NONE`, `SUPABASE`, `CLOUDFLARE_D1`), and `ByodEndpointConfig` in `:core:sync-supabase` decouple UI & database repositories from concrete cloud transport implementations.

---

## Included Self-Hosted Backend Templates

If you want personal multi-device sync under your own infrastructure quota, two ready-to-deploy backend templates are maintained in this repo:

1. **Supabase Postgres + Row-Level Security (`supabase/`):**
   - Initial schema & strict RLS policies in `supabase/migrations/20261126000001_opencult_initial_schema.sql`.
   - Disposable email guard migration + `before-user-created` Edge Function in `supabase/functions/before-user-created/`.
2. **Cloudflare Workers + D1 Edge SQLite (`cloudflare/`):**
   - SQLite schema matching OpenCult tables in `cloudflare/d1/schema.sql`.
   - Minimal stateless sync Worker in `cloudflare/worker/src/index.ts` offering `/health`, `/v1/sync/pull`, and `/v1/sync/push` protected by a constant-time `OPENCULT_BYOD_TOKEN` bearer secret.

---

## Why 1-Click Supabase OAuth Is Not Bundled in an Open-Source APK

Supabase Management API OAuth 2.0 requires a confidential `client_secret` during authorization-code token exchange. Embedding an OAuth client secret inside a public open-source Android APK exposes it to binary inspection. Therefore, OpenCult keeps cloud sync cleanly detached by default and prepares `SecureVault` + `CloudSyncProvider` for explicit self-hosted HTTPS endpoint attachment in a future release or local companion provisioning script.

For full implementation details, read [`docs/BYOD_ARCHITECTURE.md`](../BYOD_ARCHITECTURE.md).
