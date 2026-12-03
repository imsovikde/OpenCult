# Contributing and module architecture

OpenCult welcomes Android engineers, Bluetooth Low Energy researchers, exercise scientists, and UI accessibility contributors working under `GPL-3.0-or-later`.

## What commands build and verify OpenCult locally?

Developers can compile debug APKs, run JVM and Robolectric test suites, verify Android debug lint, and check repository hygiene without cloud keys or release signing secrets.

```bash
# 1. Pure-JVM BIA math, BLE parser tests, and Android Robolectric suites
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# 2. Android debug APK and debug lint (release tasks require keystore secrets)
./gradlew :app:assembleDebug :app:lintDebug --no-daemon --max-workers=2 --console=plain

# 3. Repository sanitization and prose hygiene audit
python scripts/audit_repo_hygiene.py
```

You can also run the standalone [OpenCult Build & Verify Gist](https://gist.github.com/imsovikde/a8e7242954afd3adab23eda0b183a5b6) on Linux or macOS.

## How are the 16 Gradle modules organized?

OpenCult isolates hardware I/O, pure-Kotlin body composition equations, persistence, and Compose UI across `:app`, 8 `:core:*` libraries, and 7 `:feature:*` modules.

| Layer | Module | Responsibility |
|---|---|---|
| Shell | `:app` | `MainActivity`, Hilt DI bindings (`AppConfigModule`), `NavHost`, background BLE wakeup coordinator |
| Core Hardware | `:core:ble` | `CultBleController` serialized GATT loop (`OpenCultBleThread`), `0xCF`/`0xBE`/`0xDF` parsers, `ScaleSessionStateMachine` |
| Core Domain | `:core:bia` | Pure-Kotlin `BodyMetricsEngine` (`M-01..M-75`, 42 visible standard / 75 Pro), `PeriodAnalyticsEngine`, `RecoveryScoreEngine`, `MetricResearchCatalog` |
| Core Persistence | `:core:database` | Room v2 schema, `OpenCultRepository`, `HouseholdMatcher`, `PrimaryOwnershipPolicy`, `OpenCultBackupCrypto`, `OpenCultBackupEngine` |
| Core Health | `:core:healthconnect` | Google Health Connect 2-way read/write gateway, deterministic `clientRecordId`, `ChangesToken` sync |
| Core Health | `:core:samsunghealth` | Dual-flavor (`sdkStub` / `sdkEnabled`) Samsung Health Data SDK integration & 21-code recovery |
| Core Sync | `:core:sync-supabase` | `CloudSyncProvider`, `SupabaseSyncEngine` (dormant by default), `SecureVault`, `ActiveMemberSession`, `OpenCultBackupManager` |
| Core UI/Audio | `:core:designsystem`, `:core:audio` | Daylight/Obsidian themes, `OpenCultMotion`, custom Canvas charts (`DRD:C-01..C-06`), 3D scale CAD visualizer, sound engine |
| Features | `:feature:*` (7 modules) | `onboarding` (3-step), `home`, `weighin`, `bodymap` (Pro 8E), `reports`, `profiles` (Settings & Backup), `inspector` (7-tap BLE inspector) |

## How do I contribute a new scale decoder?

1. Capture a real weigh-in using Android Bluetooth HCI snoop (`btsnoop_hci.log`) or copy frames from **Settings > About (7 taps) > BLE Hex**. Test anonymized frames offline with the [OpenCult BLE Frame Decoder Gist](https://gist.github.com/imsovikde/430fb93030f7b9c9f95078f4e050046d).
2. Remove personal Bluetooth MAC addresses and personal weight numbers before attaching logs to GitHub Issues (`INV-62`).
3. Add deterministic hex test vectors in `core/ble/src/test/kotlin/org/opencult/scale/core/ble/ScaleFrameParserTest.kt` (`INV-01`, `INV-02`).
4. Preserve `GPL-3.0-or-later` headers and explicit upstream attribution if adapting decoding code from `openScale`.
