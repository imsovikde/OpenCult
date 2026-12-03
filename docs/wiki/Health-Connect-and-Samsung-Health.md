# Health Connect and Samsung Health sync

OpenCult supports up to 10 household profiles on a single phone while ensuring one person's weigh-ins never leak into another family member's Android Health Connect or Samsung Health timeline (`INV-05`, `INV-46`).

## How does OpenCult isolate household members?

Because Android Health Connect and Samsung Health represent one signed-in person per phone, OpenCult enforces `PrimaryOwnershipPolicy` inside every database transaction. At most one household profile holds `isPrimaryHcUser = true` at any time. Selecting a new Primary Member atomically clears prior flags and runs `ExternalHealthIsolationAuditor` to purge synced external ledger records belonging to secondary profiles (`SHAME-016`, `INV-05`). Secondary members still keep full local history, charts, configurable weight-window auto-matching (`+/-2.5 kg` with `> 1.0 kg` 7-day jump review), and encrypted `.opencult` backups.

## How does Google Health Connect integration work?

Inside `:core:healthconnect`, outbound writes run only for confirmed Primary Member sessions (`WeightRecord`, `HeightRecord`, plus hardware `HeartRateRecord` when captured, and `BodyFatRecord`, `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, and `BasalMetabolicRateRecord` gated strictly on `hasMeasuredBia == true`, `INV-54`). Each record uses deterministic `clientRecordId` and increments `clientRecordVersion` on reassignment or deletion to prevent duplicate entries. Optional two-way reads import Steps, Sleep Sessions and Stages, Exercise Sessions, Resting Heart Rate, and Heart Rate Variability (`RecoveryScoreEngine`), with partial-grant recovery inside Onboarding and Settings (`SHAME-046`).

## How does dual-flavor Samsung Health integration work?

Because Samsung's partner SDK (`com.samsung.android.sdk.health.data`) cannot be redistributed inside a `GPL-3.0-or-later` repository, `:core:samsunghealth` separates into two Gradle product flavors (`INV-47`). Public open-source builds compile cleanly using `sdkStub` (`StubSamsungHealthPlatformBridge`), showing `"Direct SDK Not Included (Health Connect Sync Active)"` in UI settings so users sync via Android Health Connect cleanly. If you obtain an approved partner `samsung-health-data-api-1.1.0.aar` binary and place it in the gitignored `core/samsunghealth/libs/` directory (or configure `SAMSUNG_HEALTH_SDK_AAR_BASE64` in a private build), `:core:samsunghealth` activates `sdkEnabled`, separates `BODY_COMPOSITION` (`11` writable fields) and `HEART_RATE` writes using compact 34-character `client_data_id` strings (`<= 36` character schema limit), handles all 21 SDK error codes (`1000..9007`), and deduplicates 48-hour workout intervals across Health Connect and Samsung Health (`RecoverySignalMerger`).
