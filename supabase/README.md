# OpenCult Self-Hosted Supabase BYOD Template

This directory contains optional PostgreSQL migrations, Row-Level Security (RLS) policies, and Auth hooks for users who choose to self-host their own **Bring-Your-Own-Database (BYOD)** Supabase project for OpenCult.

Official OpenCult Android releases **do not connect** to any maintainer-hosted Supabase instance (`BuildConfig.CLOUD_SYNC_ENABLED = false`, `SupabaseConfig.Dormant`). See [`docs/BYOD_ARCHITECTURE.md`](../docs/BYOD_ARCHITECTURE.md) for architecture details and Cloudflare D1 alternatives.
