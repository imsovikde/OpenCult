# OpenCult wiki

OpenCult is an unofficial `GPL-3.0-or-later`, zero-account, local-first Android companion app for the 4-electrode Cult Smart Scale (`CS-BF01`) and 8-electrode Cult Smart Scale Pro (`8E`). It reads raw Bluetooth Low Energy packets directly on your phone and computes up to 75 body composition metrics offline. All measurements, raw sensor packets, up to 10 household profiles, and preferences stay on your device inside Room SQLite and Android Keystore-backed storage.

## What guides are in the OpenCult wiki?

These guides explain APK installation, Bluetooth protocol decoding, body composition math, Health Connect isolation, encrypted backups, and project governance for the active `0.7.x` offline architecture.

1. **[Getting Started](Getting-Started.md):** Install the signed APK, complete 3-step zero-account onboarding, restore an `.opencult` archive, or compile from source.
2. **[Supported Scales & BLE Protocols](Supported-Scales-and-BLE-Protocols.md):** Reference GATT UUIDs, `0xCF` weight and BH11 24-bit impedance decoding, `0xBE` 10-channel dual-frequency frames, `0xDF` frames, handshake commands (`FD 37`, `F1`, `FE 01`, `F2 00`), and stale-packet protections.
3. **[Body Composition Math & 75 Metrics](Body-Composition-Math-and-75-Metrics.md):** Compare single-frequency vs dual-frequency BIA modeling, 5-segment anatomical distribution, `STANDARD` mode (42 consumer-visible of 44 non-Pro metrics) vs `PRO` mode (75 catalog metrics), and zero-fabrication rules when feet leave electrodes.
4. **[Health Connect & Samsung Health Sync](Health-Connect-and-Samsung-Health.md):** Configure two-way Google Health Connect writes, Primary Member isolation across up to 10 household profiles, and dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health builds.
5. **[Encrypted Backup & Restore](Encrypted-Backup-and-Restore.md):** Inspect passphrase-encrypted `.opencult` exports (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM`), verified plain JSON, formula-safe CSV spreadsheets, Smart Merge recovery, and Replace All mode.
6. **[Bring-Your-Own-Database (BYOD)](Bring-Your-Own-Database-BYOD.md):** Review why official builds set `CLOUD_SYNC_ENABLED = false` (`SupabaseConfig.Dormant`) and how to self-host `supabase/` or `cloudflare/` templates implementing `CloudSyncProvider`.
7. **[Contributing & Architecture](Contributing-and-Architecture.md):** Explore the 16-module Gradle layout, verification commands, `btsnoop_hci.log` contribution rules, design tokens, and repository sanitization checks.
8. **[FAQ & Troubleshooting](FAQ-and-Troubleshooting.md):** Read answers for Bluetooth permissions, weigh-ins with socks, `> 1.0 kg` weight-jump confirmation prompts, developer diagnostics, and moving to a new phone.
9. **[Roadmap & Governance](Roadmap-and-Governance.md):** Review public roadmap priorities, contract invariants (`INV-01` to `INV-65`), release provenance attestations, and `GPL-3.0-or-later` attribution.

## Who is OpenCult for and is it affiliated with Curefit?

OpenCult is an independent `GPL-3.0-or-later` interoperability project built for owners of supported smart scale hardware and contributors researching device compatibility. It is not affiliated with, endorsed by, or sponsored by Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport.
