# Changelog

All notable changes to OpenCult are documented in this file.

## [Unreleased]

## [0.7.0] - 2026-12-01

### Added
- **Original OpenCult Brand Mark & Launcher Icons (`INV-64`):** Added adaptive foreground, background, API 33+ monochrome vector (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml`), legacy mipmaps (`mdpi..xxxhdpi`), shared Compose `OpenCultBrandMark` (`:core:designsystem`), and dual-theme PNG/SVG web assets.
- **Passive Wakeup, Off-Sensor Honesty, & Weight-Jump Confirmation (`INV-63`):** Added live-settling passive BLE reconnect gating (`requireLiveMotionBeforeStaticLock`), blank derived fields (`bmi`, `idealWeightKg`, `cardiac_index_score`, and ranges set to `null`) when `hasMeasuredBia == false`, and `> 1.0 kg` 7-day weight-jump confirmation (`pending_review`).
- **Lossless Portable Backup & Restore (`INV-61`):** Added `OpenCultBackupCrypto` (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM` with AAD + constant-time inner SHA-256) and `OpenCultBackupEngine` supporting 100% export and restore across all 6 Room tables (`household_profiles`, `scale_devices`, `measurements`, `raw_ble_packets`, `health_connect_sync_ledger`, `samsung_health_sync_ledger`) plus portable `SecureVault` preferences.
- **Multiple Export Formats via Android SAF:** One-tap save and share of passphrase-encrypted `.opencult` backups, SHA-256-verified plain JSON envelopes, backward-compatible legacy v1 JSON imports, and RFC-4180 formula-injection-safe CSV spreadsheets.
- **Onboarding Backup Recovery & Smart Merge:** Added `"Restore from Backup"` directly on Onboarding Step 1; Smart Merge automatically replaces an untouched fresh-install `"Primary Member"` placeholder, remaps BLE MAC IDs cleanly on conflict, enforces the 10-profile limit, and preserves single-Primary Health Connect ownership, alongside an explicit `"Replace All"` option in Settings.
- **Bring-Your-Own-Database (BYOD) Templates:** Added `ByodBackendKind`, `ByodEndpointConfig`, and `CloudSyncProvider` in `:core:sync-supabase`, plus ready self-hosted `cloudflare/d1/schema.sql` + `cloudflare/worker/` and documented `supabase/` migration templates (`docs/BYOD_ARCHITECTURE.md`).
- **GitHub Readiness, SEO/AEO, & Hygiene Guardrails (`INV-62`):** Added `scripts/audit_repo_hygiene.py`, full community health documentation, YAML issue forms, 7-page Wiki (`docs/wiki/`), and GitHub Pages AEO site (`docs/`).

### Changed
- **100% Local-First Release Mode (`INV-60`):** Removed maintainer `.env.local` Supabase/Turnstile `BuildConfig` injection and OAuth deep-link filters; locked `BuildConfig.CLOUD_SYNC_ENABLED = false` and `SupabaseConfig.Dormant`; disabled default `sync_outbox` queuing when dormant (`@CloudOutboxEnabled = false`).
- **3-Step Zero-Account Onboarding & Inspector Refresh:** Removed all Account / Email / Turnstile screens from Onboarding (`4 -> 3` steps) and replaced the Inspector Supabase tab with a read-only `Local-First & BYOD` diagnostic view.
- **Repository Sanitization:** Removed internal prompt transcripts, personal device identifiers, LAN IPs, real test hardware MACs, and maintainer cloud references from repository history HEAD.

## [0.6.0] - 2026-11-30

### Added & Fixed
- **Hardware-True BLE State Machine (`INV-53..INV-59`):** Implemented BH11 24-bit `0xCF` impedance decoding, `4E` open-circuit/partial-contact truth, sequential GATT handshake serialization (`FD 37`, `F1`, `FE 01`, `F2 00`), Phase 2 heart-rate wait with early confirmation tick, and single-brush BIA protection (`SHAME-050`).
- **75 Body Composition Metrics & Dual Themes:** Full `M-01..M-75` calculation suite (`:core:bia`), 8-electrode 5-segment Body Map (`:feature:bodymap`), Health Connect & dual-flavor Samsung Health integration, and Obsidian Night / Daylight Clinical Pastel visual design system.
