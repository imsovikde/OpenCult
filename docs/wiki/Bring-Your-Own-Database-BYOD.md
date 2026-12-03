# Bring-Your-Own-Database (BYOD)

Official OpenCult builds do not connect to any maintainer-operated server (`BuildConfig.CLOUD_SYNC_ENABLED = false`, `SupabaseConfig.Dormant`). There is no account creation screen, no analytics SDK, and no central developer database dependency.

## How does dormant mode isolate official builds?

`app/build.gradle.kts` sets `CLOUD_SYNC_ENABLED` to `false` across debug and release builds and ignores maintainer `.env.local` cloud secrets (`INV-60`). Inside `:core:database`, `@CloudOutboxEnabled` injects `false` into `OpenCultRepository` so weigh-ins and profile edits write `0` pending rows to `sync_outbox`. Inside `:core:sync-supabase`, `CloudSyncProvider`, `ByodBackendKind` (`NONE`, `SUPABASE`, `CLOUDFLARE_D1`), and `ByodEndpointConfig` separate repository persistence from optional external backends, while `SecureVault` encrypts any saved self-hosted config with Android Keystore AES-256-GCM (`AES/GCM/NoPadding`) inside private `SharedPreferences`.

## What self-hosted backend templates are available?

Contributors who want private multi-device sync under their own infrastructure quota can deploy either template maintained in this repository:

1. **Supabase Postgres and Row-Level Security (`supabase/`):** Relational schema and strict RLS policies live in `supabase/migrations/20261126000001_opencult_initial_schema.sql`, paired with a disposable email domain check migration and `before-user-created` Edge Function in `supabase/functions/before-user-created/`.
2. **Cloudflare Workers and D1 Edge SQLite (`cloudflare/`):** Matching SQLite schema lives in `cloudflare/d1/schema.sql`, paired with a Worker in `cloudflare/worker/src/index.ts` serving `/health`, `/v1/sync/pull`, and `/v1/sync/push` protected by a constant-time `OPENCULT_BYOD_TOKEN` bearer secret.

## Why is 1-click Supabase OAuth excluded from official APKs?

Supabase Management API OAuth 2.0 requires a confidential `client_secret` during token exchange. Embedding an OAuth client secret inside a public open-source Android APK exposes it to binary inspection. OpenCult keeps cloud sync dormant by default and prepares `SecureVault` + `CloudSyncProvider` for explicit user-supplied HTTPS endpoints. Read the full technical specification in [docs/BYOD_ARCHITECTURE.md](https://github.com/imsovikde/OpenCult/blob/main/docs/BYOD_ARCHITECTURE.md).
