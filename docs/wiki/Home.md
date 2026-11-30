# OpenCult Wiki

OpenCult is an unofficial open-source, zero-account, local-first Android companion application for **Cult Smart Scale (`CS-BF01`, 4-electrode)** and **Cult Smart Scale Pro (`8E`, 8-electrode)** smart body composition scales.

All measurements, raw Bluetooth Low Energy sensor packets, multi-profile records, and preference settings remain strictly on your device inside Room SQLite and Android Keystore-backed storage.

---

## Documentation Map

1. **[Supported Scales & BLE Protocols](Supported-Scales-and-BLE-Protocols.md)**
   GATT UUIDs, `0xCF` weight and BH11 24-bit impedance decoding, `0xBE` 10-channel dual-frequency frames, `0xDF` frames, handshake commands (`FD 37`, `F1`, `FE 01`, `F2 00`), and hardware-truth protections.
2. **[Body Composition Math & 75 Metrics](Body-Composition-Math-and-75-Metrics.md)**
   Single-frequency vs dual-frequency BIA modeling, 5-segment anatomical distribution, `STANDARD` (25 metrics) vs `PRO` (75 catalog metrics), and zero-fabrication rules when feet leave electrodes.
3. **[Health Connect & Samsung Health Sync](Health-Connect-and-Samsung-Health.md)**
   Two-way Google Health Connect integration, strict Primary Member isolation across up to 10 household profiles, and dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health bridge architecture.
4. **[Encrypted Backup, Export & Restore](Encrypted-Backup-and-Restore.md)**
   Passphrase-encrypted `.opencult` exports (`PBKDF2WithHmacSHA256` 310,000 iterations + `AES-256-GCM`), verified plain JSON, formula-safe CSV spreadsheets, Smart Merge fresh-install recovery, and Replace All mode.
5. **[Bring-Your-Own-Database (BYOD)](Bring-Your-Own-Database-BYOD.md)**
   Why official builds lock `CLOUD_SYNC_ENABLED = false` (`SupabaseConfig.Dormant`), plus self-hosted templates under `supabase/` and `cloudflare/` implementing `CloudSyncProvider`.
6. **[Contributing & Module Architecture](Contributing-and-Architecture.md)**
   15-module Gradle layout, verification commands, `btsnoop_hci.log` contribution rules, design tokens, and repository hygiene gates.

---

## Nominative Trademark Notice

OpenCult is an independent open-source interoperability project licensed under `GPL-3.0-or-later`. It is not affiliated with, endorsed by, or sponsored by Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport.
