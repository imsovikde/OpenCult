# Samsung Health Data SDK Reverse-Engineering & Interoperability Report

## 1. Scope and Provenance

This report documents the static and device-backed inspection of Samsung Health Data SDK (`com.samsung.android.sdk.health.data`, `v1.1.0`) surfaces inside the official Samsung Health APK pulled from the connected test handset (`SM_S721B`, Android `17` SDK `37`) and maps them to OpenCult's `:core:samsunghealth` integration.

- Package inspected: `com.sec.android.app.shealth` (`versionName = 7.1.4.003`, `versionCode = 7014003`, `minSdk = 29`, `targetSdk = 36`)
- APK SHA-256: `32a77680dcffe34c86c6fc7d496196086023a3a50108c5a7be7634b40bd67640`
- REA summary evidence ID: `ev_1381ae9cc5e0121aaf11c6235821ebdf57bbc82ee78458f034ac6fd98a55d2af` (`parent_evidence_id`: `ev_9bd5ebcb196580919ea9116ce516878a20b99f37f901d5dc57d486d360c237e5`)
- Archive graph counts: `15838` nodes, `20806` file occurrences, `20805` edges, `0` integrity contradictions

## 2. Verified SDK Class and API Surface (`com.samsung.android.sdk.health.data`)

Inspection of the embedded SDK classes in `base.apk` established the exact signatures implemented by `SdkEnabledPlatformBridge` in [`core/samsunghealth/src/sdkEnabled/kotlin/org/opencult/scale/core/samsunghealth/SdkEnabledPlatformBridge.kt`](../core/samsunghealth/src/sdkEnabled/kotlin/org/opencult/scale/core/samsunghealth/SdkEnabledPlatformBridge.kt):

- Store & Device Management:
  - `HealthDataService.getStore(Context): HealthDataStore`
  - `HealthDataStore`: `getGrantedPermissions`, `requestPermissions`, `insertData`, `updateData`, `deleteData`, `readData`, `readChanges`, `aggregateData`, `getDeviceManager(): DeviceManager`
  - `DeviceManager.registerDevice(DeviceRegistrationRequest): Device` using `Device.builder().setDeviceGroup(DeviceGroup.ACCESSORY).setAccessoryType(AccessoryType.WEIGHT_SCALE)` (there is no `BODY_COMPOSITION` entry on `AccessoryType`)
- Write Semantics (`InsertDataRequest`):
  - `HealthDataStore.insertData` wraps `AsyncCompletableFuture` (`Unit` return; no UID list returned on insert)
  - Post-insert server UIDs are resolved via `ReadDataRequest` with `IdFilter.fromClientDataId(clientDataId)`
- Error Codes (`ErrorCode`):
  - `1000` `ERR_INVALID_UID`, `1001` `ERR_INVALID_INPUT`, `1002` `ERR_INVALID_CALLER`
  - `2000` `ERR_NO_USER_PERMISSION`, `2001` `ERR_UNSUPPORTED_OPERATION`, `2002` `ERR_NO_OWNERSHIP_TO_WRITE`, `2003` `ERR_ACCESS_CONTROL`, `2004` `ERR_INVALID_PLATFORM_SIGNATURE`, `2005` `ERR_CHILD_ACCOUNT_ACCESS`
  - `3000` `ERR_PLATFORM_NOT_INSTALLED`, `3001` `ERR_OLD_VERSION_PLATFORM`, `3002` `ERR_PLATFORM_DISABLED`, `3003` `ERR_PLATFORM_NOT_INITIALIZED`
  - `9000` `ERR_DB_ERROR`, `9001` `ERR_INVALID_ENCRYPTION_KEY`, `9002` `ERR_OUT_OF_SPACE`, `9003` `ERR_INTERNAL_ERROR`, `9004` `ERR_CONNECTION_FAIL`, `9005` `ERR_INTERRUPTED`, `9006` `ERR_CONNECTION_TIMEOUT`, `9007` `ERR_PLATFORM_DISCONNECTED`
  - `ResolvablePlatformException` exposes `hasResolution: Boolean` and `resolve(Activity)`

## 3. Verified Data Schemas (`datamanifest`) and Validation Bounds

From `com.samsung.health.weight.xml` inside `base.apk`:

- `weight`: `2..500` kg (`Float`)
- `body_fat`: `0..100` % (`Float`)
- `skeletal_muscle`: `0..100` % (`Float`)
- `muscle_mass`: `10..99` % (`Float`)
- `basal_metabolic_rate`: `100..12000` kcal/day (`Int`)
- `body_fat_mass`: `2..500` kg (`Float`)
- `fat_free_mass`: `2..500` kg (`Float`)
- `fat_free`: `0..100` % (`Float`)
- `skeletal_muscle_mass`: `2..500` kg (`Float`)
- `total_body_water`: `2..500` L (`Float`)
- `client_data_id`: string length `1..36` characters

From `com.samsung.health.heart_rate.xml` inside `base.apk`:

- `heart_rate`: `0..300` bpm (`Float`)
- `min`, `max`: `0..300` bpm (`Float`)
- `heart_beat_count`: `>= 0`
- `client_data_id`: string length `1..36` characters

OpenCult's `SamsungHealthBodyCompositionMapper` clamps and formats every field to these ranges, generates 30-character compact client IDs (`oc:<24-hex>:<bc|hr>`) within the 36-character cap, and separates Body Composition writes from Heart Rate writes so `ERR_ACCESS_CONTROL (2003)` on one datatype never blocks or corrupts the other.

## 4. Open Blocker & Unverified Scope

- Residual unknown ID: `unk_5ca8011fc934e2284b9fccfb1ec9dc6fc292abb390e46561b8ee5bfbb7eb0e0b` (`severity: high`, `status: open`)
- Reason: Samsung's proprietary `samsung-health-data-api-1.1.0.aar` library is excluded from public Maven repositories and is absent from `core/samsunghealth/libs/` and `Downloads` on the build host.
- Impact:
  - Verified: `sdkStub` compilation, all `SamsungHealthBodyCompositionMapper` conversions, all 21 `SamsungHealthErrorTranslator` mappings, `SamsungHealthRetryWorker` convergence, `PrimaryOwnershipPolicy` isolation, and APK `dex`/XML schema alignment.
  - Unverified: Gradle compilation of `:core:samsunghealth:compileSdkEnabledDebugKotlin` against the physical `.aar` binary and live on-device AIDL IPC (`requestPermissions`, `insertData`, `readChanges`) against `com.sec.android.app.shealth` (`v7.1.4.003`).
