# OpenCult Native Samsung Health Data SDK Integration Prompt (Prompt 10)

Use this file verbatim as the self-contained engineering prompt for integrating the official **Samsung Health Data SDK** (`com.samsung.android.sdk.health.data`, `v1.1.0`) into `OpenCult` on top of verified `main` (`6a9e69c`, built on `b02f678` `v0.4.0` + Prompt 09).

Do not modify `prompts/01_*.md` through `prompts/09_*.md`.

```text
You are acting as a principal Android systems architect, Samsung Health Data SDK engineer, Google Health Connect specialist, and biomedical data engineer inside `c:\Users\imsov\OneDrive\Desktop\Open Scale project`.

Your mission is to design and implement a native, bidirectional **Samsung Health Data SDK** (`com.samsung.android.sdk.health.data`, latest `v1.1.0`, March 12, 2026) module (`:core:samsunghealth`) alongside the existing Health Connect gateway, so `OpenCult` reads recovery and profile signals directly from Samsung Health, writes every Samsung-supported body metric and pulse measurement for both **Cult Smart Scale** and **Cult Smart Scale Pro**, launches the native Samsung Health permission sheet inside Samsung Health `6.30.2+`, and renders cleanly inside **Samsung Health, Settings, Connected Apps** while strictly preserving open-source CI builds, GPL-3.0 license compliance, zero fabrication, and consumer-friendly plain English.

Preserve all existing comments and docstrings unrelated to your edits.

### 0. Verified Samsung Health Platform Ground Truth and Hard Constraints

Before writing a single line of Kotlin or Gradle code, anchor every architectural decision on these verified facts from official Samsung Developer documentation (`developer.samsung.com/health/data/`):

1. **Why Health Connect Missed Body Composition Metrics:**
   - OpenCult (`HealthConnectGateway.kt`) already writes 8 record schemas to Google Health Connect (`WeightRecord`, `BodyFatRecord`, `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, `BasalMetabolicRateRecord`, `HeartRateRecord`, `HeightRecord`).
   - Samsung Health selectively filters third-party Health Connect records and commonly ignores third-party `BodyFatRecord`, `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, and `BasalMetabolicRateRecord` entries when populating its native Body Composition timeline. Direct **Samsung Health Data SDK** integration fixes that ingestion path wherever Samsung Health authorization is active.

2. **Mandatory Partner & Access Code Requirement for Data Write (No Silent Bypass Exists):**
   - **Data Read in Developer Mode works without partnership approval:** Tapping the Samsung Health app version 10 times reveals **Developer mode (Samsung Health Data SDK)**, where toggling **Developer Mode for Data Read** permits local read testing on a developer's physical phone.
   - **Data Write requires Samsung Partnership approval and an Access Code even locally:** Per official Samsung documentation (`guide/developer-mode.html`, `process.html`, `faq.html`, `release-note.html`), inserting, updating, or deleting records in Developer Mode requires entering your package name (`Client ID`) alongside a Samsung-issued **Access Code** obtained by submitting a **Samsung Health Partnership Request**.
   - **Production distribution across end-user devices:** Samsung Health verifies the calling app's `packageName` (`org.opencult.scale`) and release signing certificate `SHA-256` against Samsung's registered partner allowlist. Unregistered APKs throw `AuthorizationException` (policy error `2003`) on connected production calls and will not appear under Samsung Health's Connected Apps screen without valid partner registration or an active Developer Mode entry.
   - **Honesty rule in code and UI:** Never fake a successful Samsung Health write, never silence `AuthorizationException`, and never expose hidden workarounds. Surface clear, honest setup states in the UI so users and maintainers know immediately whether Samsung Health is ready, read-only, waiting on Samsung Partner approval/Access Code, or unavailable on the host device.

3. **Exact Schema Ceiling of Samsung Health Data SDK (`v1.1.0`):**
   - `DataTypes.BODY_COMPOSITION` (`DataType.BodyCompositionType`) exposes **12 measurement fields** plus timestamp, zone offset, `uid`, and `dataSource`:
     1. `WEIGHT` (`Field<Float>`, kilograms, mandatory, range `2.0..500.0`, also updates Samsung Health user profile weight when inserted)
     2. `HEIGHT` (`Field<Float>`, centimeters)
     3. `BODY_FAT` (`Field<Float>`, percent)
     4. `BODY_FAT_MASS` (`Field<Float>`, kilograms)
     5. `BODY_MASS_INDEX` (`Field<Float>`, kilograms per square meter)
     6. `FAT_FREE` (`Field<Float>`, percent)
     7. `FAT_FREE_MASS` (`Field<Float>`, kilograms)
     8. `MUSCLE_MASS` (`Field<Float>`, percent)
     9. `SKELETAL_MUSCLE` (`Field<Float>`, percent)
     10. `SKELETAL_MUSCLE_MASS` (`Field<Float>`, kilograms)
     11. `TOTAL_BODY_WATER` (`Field<Float>`, liters)
     12. `BASAL_METABOLIC_RATE` (`Field<Int>`, calories per day, range `100..12000`)
   - `DataTypes.HEART_RATE` (`DataType.HeartRateType`) adds `HEART_RATE` (beats per minute, `Float`), yielding **13 writable scale parameters maximum** across the official Samsung Health Data SDK (`12 BodyCompositionType fields + 1 HeartRateType field`).
   - **Unsupported by Samsung Health Data SDK:** Visceral fat level, bone mass, protein mass, mineral mass, metabolic age, extracellular water, intracellular water, body cell mass, and segmental left/right arm, leg, and trunk metrics do **not** exist in any Samsung Health Data SDK schema. Keep calculating and persisting all 61 metrics in Room, Supabase, and Health Connect (`BoneMassRecord`), and display an honest summary explaining that OpenCult writes all 13 Samsung-supported metrics directly into Samsung Health while retaining the extended metrics in OpenCult and Health Connect.
   - **Permission granularity:** Samsung Health Data SDK permissions use `Permission.of(DataType, AccessType)` at the `DataType` level (`BODY_COMPOSITION`, `HEART_RATE`, `SLEEP`, `STEPS`, `EXERCISE`, `ENERGY_SCORE`, `BLOOD_OXYGEN`, `SKIN_TEMPERATURE`, `WATER_INTAKE`, `USER_PROFILE`), rendering Samsung Health's native permission sheet (`All permissions` toggle, `Allowed to write`, `Allowed to read`, `Cancel` / `Done`). Do not promise 56 separate toggles in Samsung Health's permission dialog.

4. **SDK Packaging, Physical-Device Constraint, and GPL-3.0 Compliance:**
   - The official library `samsung-health-data-api.aar` (`v1.1.0`) is proprietary, closed-source, and distributed manually through the Samsung Developers portal (`developer.samsung.com/health/data`), not via Maven Central or public repositories.
   - Samsung's SDK license prohibits redistributing the `.aar` in public repositories, and `OpenCult` is licensed under `GPL-3.0-or-later`. Therefore:
     - **NEVER commit `samsung-health-data-api*.aar` into Git.** Add `*.aar` / `core/samsunghealth/libs/*.aar` to `.gitignore` and verify via `git check-ignore`.
     - Design `:core:samsunghealth` so both FOSS/GitHub CI builds (without the proprietary `.aar` file) and local SDK-enabled builds (when the developer places `samsung-health-data-api*.aar` inside `core/samsunghealth/libs/`) compile cleanly and pass all Gradle verification tasks!
   - System requirements for runtime IPC: Android 10 (API 29+) (OpenCult already targets `minSdk = 31`, `compileSdk = 36`, Java 17), Samsung Health `6.30.2+`, Gson (`2.13.2` or `2.9.0+`), and `kotlin-parcelize`. **Android emulators do not support Samsung Health Data SDK IPC; live SDK testing requires a physical Android smartphone with Samsung Health `6.30.2+` installed.**

### 1. Mandatory Pre-Edit Reads, Decompilation Check, and Governance Gates

1. **Pre-Edit Read & Memory Gate (`AGENTS.md §2, §5`):**
   - Read `AGENTS.md`, `TRD.md`, `PRD.md`, `INVARIANTS.md`, `HALL_OF_SHAME.md`, `MICROENGINEERING.md`, and `MOTIONENGINEERING.md` before changing files.
   - Run the `second-brain` Recall Gate (`project="opencult"`): `list_recent(n=5)`, `list_projects()`, `recall(query, project="opencult", topK=8)`, `recall(query, tag="failure", hops=1)`, `brief(project="opencult")`, and `get(id)` for every truncated entry.
   - Load and follow these skills: `context7-mcp` (query `/websites/developer_samsung_health` when confirming any method signature), `r8-analyzer`, `android-permissions-security`, `jetpack-compose-performance`, `humanizer`, `ralph-loop`, `systematic-debugging`, and `verification-before-completion`.
2. **Mechanical `.aar` Verification via `javap` (Zero API Guessing):**
   - Check whether `core/samsunghealth/libs/samsung-health-data-api*.aar` exists locally on the developer workstation.
   - Whenever an `.aar` is present, extract `classes.jar` to a temporary directory outside git and run `javap -cp classes.jar` on `HealthDataService`, `HealthDataStore`, `DataTypes`, `DataType$BodyCompositionType`, `DataType$BodyCompositionType$Companion`, `DataType$HeartRateType`, `DataType$SleepType`, `DataType$StepsType`, `DataType$ExerciseType`, `DataType$EnergyScoreType`, `DataType$UserProfileDataType` (confirm exact class name inside the `.aar`), `HealthDataPoint`, `HealthDataPoint$Builder`, `DeviceManager`, `Device`, `DeviceGroup`, `DeviceRegistrationRequest`, `Permission`, `AccessType`, `HealthDataException`, `ResolvablePlatformException`, `AuthorizationException`, `PlatformInternalException`, `InvalidRequestException`, and `ErrorCode` so 100% of Kotlin calls match the compiled SDK bytecode with zero invented method names.

### 2. Clean Modular Architecture (`:core:samsunghealth`) With Zero CI Breakage

Create a dedicated Gradle library module `:core:samsunghealth` wired into `settings.gradle.kts`, `app/build.gradle.kts`, and Hilt DI:

1. **Gitignore & Conditional SDK Wiring (FOSS + SDK Dual-Build Pattern):**
   - Update `.gitignore` to ignore `core/samsunghealth/libs/*.aar` and `*.aar` (never stage proprietary binaries).
   - Inside `core/samsunghealth/build.gradle.kts`:
     - Enable `id("org.jetbrains.kotlin.plugin.parcelize")` and `com.google.code.gson:gson`.
     - Detect local SDK binaries in `libs/` (matching `samsung-health-data-api*.aar`).
     - Use clean Gradle source-set separation (`src/main` pure domain interfaces + pure Kotlin mappers + Hilt bindings + Room ledger logic; `src/sdkEnabled` containing `SdkBackedSamsungHealthGateway` compiled strictly when a matching `.aar` exists in `core/samsunghealth/libs/`, and `src/sdkStub` providing `MissingAarSamsungHealthGateway` compiled when no `.aar` exists so CI, F-Droid/FOSS clones, and contributors always compile and pass unit tests cleanly!). Document the exact one-step local SDK setup (`core/samsunghealth/README.md`) showing where developers place the downloaded `samsung-health-data-api.aar` and how to inspect their release SHA-256 via `keytool`.
2. **Manifest & R8 Rules:**
   - Update `app/src/main/AndroidManifest.xml` `<queries>` block to declare `<package android:name="com.sec.android.app.shealth" />` right alongside `com.google.android.apps.healthdata`. Do not add deprecated legacy Samsung Health `meta-data` tags from the pre-2025 SDK unless verified inside the staged `.aar` manifest.
   - Update `core/samsunghealth/consumer-rules.pro` and `app/proguard-rules.pro` with explicit keep rules for `com.samsung.android.sdk.health.data.**`, Parcelable classes, and Gson serialized models, verified via `r8-analyzer` Path A (`isMinifyEnabled = true`) when building release APKs.

### 3. Complete Bidirectional Mapping & State Engine

1. **Samsung Health Domain Models & Status Machine (`SamsungHealthStatus`):**
   - Model clean status states:
     - `READY_CONNECTED` (Samsung Health installed, `6.30.2+`, requested Read/Write permissions active)
     - `PERMISSIONS_NEEDED` (installed and initialized, waiting on user consent inside native Samsung Health dialog)
     - `WRITE_APPROVAL_REQUIRED` (Read permissions or connection work, while write requests threw `AuthorizationException`, clearly indicating Partner Approval or Developer Mode Client ID + Access Code is needed for writes)
     - `PLATFORM_UPDATE_REQUIRED` / `PLATFORM_NOT_INITIALIZED` / `PLATFORM_NOT_INSTALLED` / `PLATFORM_DISABLED` (paired with `ResolvablePlatformException` handler allowing one-tap resolution via `Activity`)
     - `SDK_BINARY_NOT_BUNDLED` (AAR not present in this open-source build; Health Connect sync remains active)
   - Track exact read & write permission granularity across:
     - **Body & Pulse Write Set (requested together cleanly):** `DataTypes.BODY_COMPOSITION` (`WRITE`, `READ`) and `DataTypes.HEART_RATE` (`WRITE`, `READ`).
     - **Wellness & Profile Read Set (opt-in / recovery context):** `DataTypes.SLEEP` (`READ`), `DataTypes.STEPS` (`READ`), `DataTypes.EXERCISE` (`READ`), `DataTypes.ENERGY_SCORE` (`READ`), `DataTypes.BLOOD_OXYGEN` (`READ`), `DataTypes.SKIN_TEMPERATURE` (`READ`), `DataTypes.WATER_INTAKE` (`READ`), and user profile data type (`READ` only, checked via `javap`).
   - Do not fail the entire permission request if optional wearables/data types like `ENERGY_SCORE` or `SKIN_TEMPERATURE` vary by Samsung Health version: resolve dynamically and report cleanly which types are active.

2. **All-Parameter Outbound Mapper (`SamsungHealthMeasurementMapper`, pure JVM + unit tested):**
   - Accepts `MeasurementEntity`, `HouseholdProfileEntity`, `FullBodyCompositionReport`, and scale hardware tier (`Cult Smart Scale` vs `Cult Smart Scale Pro`).
   - Builds validated outbound payload mapping **all 12 `BodyCompositionType` fields** within SDK bounds (`WEIGHT` `2f..500f`, `HEIGHT` `cm`, `BODY_FAT` `%`, `BODY_FAT_MASS` `kg`, `BODY_MASS_INDEX`, `FAT_FREE` `%`, `FAT_FREE_MASS` `kg`, `MUSCLE_MASS` `%`, `SKELETAL_MUSCLE` `%`, `SKELETAL_MUSCLE_MASS` `kg`, `TOTAL_BODY_WATER` `L`, `BASAL_METABOLIC_RATE` `100..12000 kcal/day`), plus discrete `DataTypes.HEART_RATE` pulse sample when `heartRateBpm` is valid (`30..240`).
   - **Hardware capability awareness (`Cult Smart Scale` vs `Cult Smart Scale Pro`):**
     - Only write for the designated primary user (`profile.isPrimaryHcUser` or explicit active Samsung Health profile toggle matching single-person privacy rules like `INV-05`) when `assignmentState == "confirmed"` and `deletedAtMs == null`.
     - **Cult Smart Scale (`4-electrode`):** Writes all `12` `BodyCompositionType` fields derived from whole-body single-frequency foot sensors plus `HEART_RATE` (`13` Samsung Health fields total when pulse is captured), while storing its full ~28 consumer parameters in OpenCult Room/Cloud and all 8 standard schemas in Health Connect.
     - **Cult Smart Scale Pro (`8-electrode`):** Computes higher-precision whole-body skeletal muscle, total body water, and fat-free mass from dual-frequency handle channels before writing all `12` `BodyCompositionType` fields plus `HEART_RATE` (`13` Samsung Health fields total), while keeping all 61 full-suite parameters (including visceral fat, bone mass, extracellular/intracellular water, and segmental arms/legs/trunk breakdown) in OpenCult and supported schemas in Health Connect.
     - Record accurate scale source device metadata (`Cult Smart Scale` vs `Cult Smart Scale Pro`) via `DeviceManager` accessory registration (`DeviceGroup.ACCESSORY`, seeded consistently by device ID/MAC hash, cached in `SecureVault`) with safe fallback to `deviceManager.getLocalDevice()` whenever custom device registration is unavailable.
     - Honor **`INV-05` & `INV-16` idempotency and reassignment cleanup:** Store Samsung Health record UIDs / measurement mapping in Room (`ExternalSyncLedgerEntity` via clean Room migration `AutoMigration` or tested explicit `Migration(1, 2)` with schema JSON exported under `core/database/schemas/`!). When a measurement is reassigned from Member A (Primary) to Member B (Guest) or soft-deleted, invoke `HealthDataStore.deleteData(...)` on Samsung Health for previously written UIDs!

3. **Bidirectional Inbound Sync (`SamsungHealthRecoveryAndWeightImporter`):**
   - Read changes/latest records from Samsung Health on app foreground (`ON_START`) and recovery refresh, filtering out self-written entries (`dataSource.appId != context.packageName` to eliminate echo loops!):
     - Import external `BODY_COMPOSITION` weigh-ins (weight, body fat, timestamp, source app/Galaxy Watch) cleanly into OpenCult with clear source label (`"Samsung Health"` or source device name).
     - Import Samsung Health `SLEEP` sessions + sleep stages, `STEPS`, `EXERCISE` workouts, `HEART_RATE` resting context, `BLOOD_OXYGEN`, `SKIN_TEMPERATURE`, `WATER_INTAKE`, and `ENERGY_SCORE` directly into OpenCult's `RecoveryScoreEngine` context (merging cleanly with Health Connect inputs so Galaxy Watch / Galaxy Ring users see full recovery readiness even if Health Connect lacks Samsung-only metrics like Energy Score or Skin Temperature!).
     - Optionally pre-fill height / sex / birth date from Samsung Health `UserProfileDataType` (`READ`-only) cleanly during Onboarding Step 4 when permissions are already granted!

### 4. Connection Design Guide UX & Plain-English Settings Flow

Implement Samsung Health integration cleanly across Onboarding and Settings while strictly following Prompt 09's plain full-form consumer language rules (zero abbreviations, zero hex/SDK jargon shown to users):

1. **Onboarding Step 3 (Connected Health Platforms):**
   - Add a **Samsung Health** permission card right alongside **Google Health Connect** (clean, optional, two taps maximum):
     - Subtitle: *"Automatically share weight, body composition, and heart rate with Samsung Health, and read sleep, activity, and energy scores."*
     - Single primary action button (`Connect Samsung Health`) that calls `HealthDataStore.requestPermissions(permissions, activity)`, launching Samsung Health's native permission popup (`All permissions` toggle + `Allowed to write` + `Allowed to read`).
     - If Samsung Health requires an update or setup, invoke `resolvableException.resolve(activity)` cleanly. If running an unbundled open build (`SDK_BINARY_NOT_BUNDLED`) or missing Partner Write Access Code, state the exact reason calmly in plain English without dead links.
2. **Settings (`ProfilesScreen` Connected Health Services Card):**
   - Show live Samsung Health status badge (`Connected`, `Permissions Needed`, `Read Only Pending Partner Approval`, `Setup Required`, or `Not Available`), toggles for automatic read/write (`samsungHealthSyncEnabled`), a single **"Manage Permissions"** button launching `requestPermissions`, and an **"Open Samsung Health"** action launching `com.sec.android.app.shealth` (so the user can verify OpenCult under Samsung Health Settings, **Connected Apps** / **Apps** or access **About Samsung Health** Developer Mode during testing).
   - Provide a clean, plain-English **What Syncs With Samsung Health** summary modal listing all 13 writable scale metrics (Weight, Height, Body Fat Percentage, Body Fat Mass, Body Mass Index, Lean Body Weight Percentage, Lean Body Weight, Muscle Mass Percentage, Skeletal Muscle Percentage, Skeletal Muscle Weight, Total Body Water Volume, Resting Daily Calorie Burn, Heart Rate Pulse) and readable recovery metrics, clearly noting why visceral fat, bone mass, cellular water split, and segmental arm/leg metrics stay inside OpenCult & Health Connect.
3. **Zero Short Forms & Zero Regressions:**
   - Extend `ConsumerCopyPolicyTest` to verify every new string in `:core:samsunghealth`, Onboarding, and Settings follows Prompt 09 plain-English full-form rules.

### 5. End-to-End Verification, Living Regression Protocol, and Git Release Gate

Do not stop until every build, test, analyzer, physical-device/emulator check, prose audit, ledger update, and CI workflow passes:

1. **Automated Unit & UI Verification:**
   - Unit tests for `SamsungHealthMeasurementMapper` (all 12 `BodyCompositionType` bounds & clamping, `HEART_RATE` valid range, missing impedance null-safety, `Cult Smart Scale` vs `Cult Smart Scale Pro` provenance, zero NaN/Infinity writes).
   - Unit tests for Room `Migration(1, 2)` (exported schema JSON verification via Room `MigrationTestHelper` with zero destructive fallback!), echo-loop suppression (`appId == packageName`), reassignment delete cleanup (`INV-05`), and recovery signal merging (`Samsung Health` + `Health Connect`).
   - Dual-variant build verification:
     - Verify FOSS/CI build WITHOUT `.aar` present: `./gradlew testDebugUnitTest :app:lintRelease :app:assembleDebug :app:assembleRelease --no-daemon --max-workers=2 --console=plain` exits `0`.
     - If `samsung-health-data-api*.aar` is present locally inside `core/samsunghealth/libs/`, run full SDK-enabled unit tests + R8 Path A release check (`r8-analyzer` keeping all `com.samsung.android.sdk.health.data.**` classes cleanly) + install debug/release APK onto a connected physical Android phone (`adb devices`) with Samsung Health `6.30.2+`, verify Samsung Health Developer Mode (`Data Read` + Partner `Access Code` if issued), trigger the native Samsung Health permission sheet, verify bidirectional sync in `logcat`, and capture screenshots cleanly. (Remember: emulators cannot execute Samsung Health Data SDK IPC; run standard Compose screenshot/hierarchy verification on `Medium_Phone_API_37.0` and report physical-device SDK boundaries accurately!)
2. **Hygiene, Living Ledgers, Git Push & Second Brain:**
   - Run `humanizer` and PowerShell banlist/secret/`git check-ignore` checks confirming `*.aar` and `Both/` stay strictly untracked and ignored (`exit 0`).
   - Update `HALL_OF_SHAME.md`, `INVARIANTS.md`, `MICROENGINEERING.md`, and `MOTIONENGINEERING.md` atomically.
   - Commit GPG/SSH-signed strictly as `Souvik Dey <imsovikde@gmail.com>` with zero trailers, push to `origin main`, confirm `Android Verification & Intelligent Release` + `CodeQL` GitHub Actions green, and record final `second-brain` capsule & linked handoff.
```
