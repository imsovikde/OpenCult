# Contributing & Module Architecture

OpenCult welcomes Android engineers, BLE reverse-engineering researchers, exercise scientists, and UI accessibility contributors.

---

## Quick Verification Commands

```bash
# 1. Pure-JVM BIA math + all Android unit/Compose Robolectric suites
./gradlew :core:bia:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# 2. Android Lint & Debug APK
./gradlew :app:lintDebug :app:assembleDebug

# 3. Repository sanitization & prose hygiene audit
python scripts/audit_repo_hygiene.py
```

---

## 15-Module Architecture

| Layer | Module | Responsibility |
|---|---|---|
| Shell | `:app` | `MainActivity`, Hilt DI bindings (`AppConfigModule`), `NavHost`, background BLE wakeup coordinator |
| Core Hardware | `:core:ble` | `CultBleController` serialized GATT loop (`OpenCultBleThread`), `0xCF`/`0xBE`/`0xDF` parsers, `ScaleSessionStateMachine` |
| Core Domain | `:core:bia` | Pure-Kotlin `BodyMetricsEngine` (`M-01..M-75`), `PeriodAnalyticsEngine`, `RecoveryScoreEngine`, `MetricResearchCatalog` |
| Core Persistence | `:core:database` | Room v2 schema, `OpenCultRepository`, `HouseholdMatcher`, `PrimaryOwnershipPolicy`, `OpenCultBackupCrypto`, `OpenCultBackupEngine` |
| Core Health | `:core:healthconnect` | Google Health Connect 2-way read/write gateway, deterministic `clientRecordId`, `ChangesToken` sync |
| Core Health | `:core:samsunghealth` | Dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health Data SDK integration & 21-code recovery |
| Core Sync | `:core:sync-supabase` | `CloudSyncProvider`, `SupabaseSyncEngine` (dormant by default), `SecureVault`, `ActiveMemberSession`, `OpenCultBackupManager` |
| Core UI/Audio | `:core:designsystem`, `:core:audio` | Daylight/Obsidian themes, `OpenCultMotion`, custom Canvas charts (`DRD:C-01..C-06`), 3D scale CAD visualizer, sound engine |
| Features | `:feature:*` | `onboarding` (3-step), `home`, `weighin`, `bodymap` (Pro 8E), `reports`, `profiles` (Settings & Backup), `inspector` (7-tap BLE inspector) |

---

## Contributing New Scale Decoders

1. Record a real weigh-in over Android Bluetooth HCI snoop (`btsnoop_hci.log`) or paste frames from **Settings -> About (7 taps) -> BLE Hex**.
2. **Always scrub personal MAC addresses and personal weights** before committing captures or pasting in issues.
3. Add deterministic hex test vectors in `core/ble/src/test/.../ScaleFrameParserTest.kt` (`INV-01`, `INV-02`).
4. Preserve `GPL-3.0-or-later` attribution if adapting decoding logic from upstream `OpenScale` handlers.
