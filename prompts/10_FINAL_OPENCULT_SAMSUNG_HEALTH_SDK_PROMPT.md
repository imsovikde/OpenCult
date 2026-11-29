# OpenCult Final Native Samsung Health Data SDK Integration, Primary-Member Isolation, & Complete 25/57-Parameter Specification

Execute an autonomous end-to-end Android engineering build for OpenCult (`org.opencult.scale`) to integrate the **Samsung Health Data SDK (`com.samsung.android.sdk.health.data`, `v1.1.0`)** alongside **Google Health Connect** under three mandatory engineering pillars:
1. **Strict Single-Primary-Member Isolation (Zero Cross-Member Data Leakage):** Only the single designated Primary Household Member (`HouseholdProfileEntity.isPrimaryHcUser == true`, enforced atomic singleton per account) may READ from OR WRITE to Google Health Connect and Samsung Health. Secondary household members MUST NEVER read, import, blend, backfill, or export health data through either external platform. Any weigh-in captured for the Primary Member writes immediately and automatically in the background to Room, Google Health Connect, and Samsung Health without manual button taps.
2. **100% Parameter Retention & UI Visibility Across Both Cult Scales:** Close every parameter gap observed against the **Cult Smart Scale (`4-electrode`, 25 parameters)** and **Cult Smart Scale Pro (`8-electrode`, 56/57 parameters)** specification tables (expanding `BodyMetricsEngine` backward-compatibly from `M-01..M-61` to `M-01..M-75`), populate all **13 native Samsung Health SDK fields** cleanly without omission, populate all **8 Google Health Connect schemas**, retain **every remaining parameter 100% losslessly** in OpenCult Room + Supabase + JSON backup + consumer UI, and auto-hide Pro-only 8-electrode options when Standard hardware is active.
3. **Deep Bytecode & APK Reverse Engineering via `reverse-engineer-anything` (`rea`) & Exhaustive Simulation:** Dissect both `samsung-health-data-api*.aar` and `com.sec.android.app.shealth` using exact `rea` MCP tools, verify AIDL/SDK field bounds, simulate all **19** SDK `ErrorCode` values (`1000..9007`) and every household leak scenario, apply lossless Room `Migration(1, 2)`, and verify in a tight Ralph loop across Gradle, JUnit/Robolectric, Compose UI, Android CLI (`adb`, `aapt2`, `apksigner`), lint, and R8 checks.

Never stop early or mark the task finished while any privacy test, migration test, unit test, Compose UI test, lint check, or R8 verification fails. If proprietary host inputs (`samsung-health-data-api*.aar`, Samsung Health Partner write approval, or a physical Samsung phone) are missing on the host, build and verify both `sdkEnabled` and `sdkStub` variants plus the full fault-injection test suite, then report the exact blocker with raw command output and exit codes.

## Pre-execution governance and verified audit findings on disk

Read and follow every governing file in precedence order prior to source edits: `AGENTS.md`, `TRD.md`, `PRD.md`, `INVARIANTS.md` (`INV-01..INV-41`), `HALL_OF_SHAME.md` (`SHAME-001..SHAME-032`), `MICROENGINEERING.md`, `MOTIONENGINEERING.md`, and `DRD.md`.

Verified privacy leak vectors and parameter gaps found on disk that this build MUST resolve:
1. **Concurrent Dual-Primary Leak (`OpenCultRepository.kt:89-130`, `ProfilesScreen.kt:172-200`):** `createOrUpdateProfile(profile)` and `addMember(..., isPrimaryHc)` upsert `HouseholdProfileEntity(isPrimaryHcUser = true)` without atomically clearing `isPrimaryHcUser = false` across sibling rows in `household_profiles`. Result: two members can become primary simultaneously and leak secondary weigh-ins into Health Connect.
2. **Zero-Primary Import Leak (`HealthConnectGateway.kt:882`):** `pollAndImportExternalWeights()` computes `val target = profiles.firstOrNull { it.isPrimaryHcUser } ?: profiles.firstOrNull()`. When no profile enables Health Connect sync, it still imports external phone/watch weights into Member #1 instead of aborting.
3. **Secondary-Member Context Read Leak (`MainViewModel.kt:138`, `HomeScreen.kt:278-292`, `MetricAnalyticsDetailScreen.kt:132`):** Passive BLE anthropometry, Home recovery readiness, and Analytics loading read Health Connect steps, sleep, workouts, HRV, and calories without checking `activeProfile.isPrimaryHcUser == true`, blending the phone owner's wearable telemetry into secondary household members.
4. **Cold-Start Unbaselined Household Auto-Match Leak (`HouseholdMatcher.kt:42-48`):** When Member #1 (`Primary`) has a baseline weight and Secondary Member #2 has `null` rolling baseline yet weighs within Member #1's `autoMatchWindowKg` (default `2.5 kg`), `HouseholdMatcher.matchProfile()` returns `HouseholdMatchOutcome.Unique(Member #1)` and `WeighInCommitCoordinator` pushes Member #2's private weigh-in directly to external health stores without prompting disambiguation.
5. **Cult 25 & Pro 56/57 Missing or Subtitle-Only Parameters (`BodyMetricsEngine.kt`):**
   - `Health Evaluation` (`ppBodyHealth`, #24 in 4E / #54 in 8E Pro) is missing (`M-45` exposes numeric `/100` score only).
   - `Recommended Calorie Intake (DCI)` (`ppDCI`, #50 in 8E Pro) is missing (`M-42`/`M-43` expose sedentary/active TDEE only).
   - `Standard Weight` (`ppBodyStandardWeightKg`, #20 in 4E / #47 in 8E Pro) is collapsed into `M-04` (`ideal_weight_kg`).
   - `Waist-Hip Ratio (WHR)` (`ppWHR`, #56 in 8E Pro) was removed when `M-56` became bilateral symmetry.
   - All `10` segmental ratio percentages (`#24`, `#26`, `#28`, `#30`, `#32`, `#34`, `#36`, `#38`, `#40`, `#42` in Pro) are formatted only as display strings inside `M-46..M-55` subtitles instead of typed, queryable `BodyMetricItem` entries.

Verified Native Samsung Health Data SDK (`v1.1.0`) ceiling (`AGENTS.md §0` honesty guarantee):
- Official Samsung Health Data SDK (`com.samsung.android.sdk.health.data`, `v1.1.0`) exposes **12 fields total** on `DataType.BodyCompositionType` (`WEIGHT`, `HEIGHT`, `BODY_FAT`, `BODY_FAT_MASS`, `BODY_MASS_INDEX` [server-computed and ignored on insert], `FAT_FREE`, `FAT_FREE_MASS`, `MUSCLE_MASS`, `SKELETAL_MUSCLE`, `SKELETAL_MUSCLE_MASS`, `TOTAL_BODY_WATER`, `BASAL_METABOLIC_RATE`) plus `HEART_RATE` on `DataType.HeartRateType` = **13 native Samsung Health parameters maximum**. `HealthDataPoint.Builder` provides only `addFieldData(Field<T>, T?)` with zero free-form custom attribute bundles.
- Never claim or fake native Samsung Health storage for Visceral Fat, Bone Mass, Protein, Subcutaneous Fat, ECW/ICW, Body Cell Mass, Minerals, Segmental Arm/Leg/Trunk fat or muscle, Body Age, Body Type, Health Evaluation, WHR, or Control Targets. Every parameter natively supported by Samsung Health (`13`) writes to Samsung Health; every parameter supported by Google Health Connect (`8` schemas including `BoneMassRecord`) writes to Health Connect; and **every single parameter (`25` on Cult Smart Scale + `56/57+` on Cult Smart Scale Pro)** is computed, stored losslessly in Room + Supabase, exported in JSON backup, and rendered in the UI cleanly.

## Phase 0: Understanding and executing `reverse-engineer-anything` (`rea`) at full depth

Read `reverse-engineer-anything` `SKILL.md` and `references/android-applications.md` first. Understand REA's exact operating discipline so every tool call succeeds and obeys evidence provenance rules:
- **Content-addressed Evidence records:** Every REA tool returns `ev_<64hex>` with explicit `authority` (`shipped-artifact`, `controlled-replay`, `analyst-inference`) and `confidence` (`observed`, `derived`, `inferred`). Never claim static decompilation proves runtime execution, and never drop partial-coverage limitations.
- **Strict archive vs Android APK tool split:** Use `open_binary`, `inspect_artifact`, `extract_artifact`, and `close_binary` for `.aar` ZIP archives. Use `inspect_android_package`, `inspect_analysis_view`, `search_android_classes`, `inspect_android_class`, `inspect_android_method`, and `trace_android_references` on local `.apk` paths (`REA_JADX_MCP_JAR` + `JAVA_HOME` JDK 17+). Never pass `.aar` files directly to `inspect_android_package`, never start native Ghidra/Hopper sessions before APK inspection, and always supply absolute paths.
- **Summary-first view paging:** Whenever `inspect_artifact` or `inspect_android_package` returns `normalized_result.parent_evidence_id`, page large manifests via `inspect_analysis_view` instead of repeating full extractions.

### Step 0A: Probe REA readiness and connected hardware

1. Call `binary_session({})` to verify available providers and capabilities.
2. Call `list_adb_devices({})` to inspect connected devices (`kind == "physical"` required for live Samsung Health IPC; emulators reject Binder connections).

### Step 0B: Complete `.aar` reverse engineering (`samsung-health-data-api*.aar`)

Inspect `core/samsunghealth/libs/` and local Downloads for `samsung-health-data-api*.aar`. When present:
1. Open archive: `open_binary({ "path": "<abs_path>/samsung-health-data-api-1.1.0.aar" })`.
2. Index and extract cleanly: `inspect_artifact({ "detail": "summary", "integrity_policy": "fail" })` and `extract_artifact({ "integrity_policy": "fail" })`.
3. Dissect extracted `AndroidManifest.xml`, `aidl/`, `proguard.txt`, and `classes.jar` (`javap -p -c` or JADX inspection) to lock down:
   - Whether any undocumented `Field<T>` or extension setter exists on `DataType.BodyCompositionType` or `HealthDataPoint.Builder` in `v1.1.0`.
   - Complete constant table in `com.samsung.android.sdk.health.data.error.ErrorCode` (`1000..1002`, `2000..2005`, `3000..3003`, `9000..9007`, plus any added `v1.1.0` constants).
   - Exact builder signatures on `Device`, `Device.AccessoryBuilder` (`setName`, `setModel`, `setManufacturer`, `addType`), `AccessoryType`, `DeviceGroup`, `DeviceRegistrationRequest`, `InsertDataRequest`, `UpdateDataRequest`, `DeleteDataRequest`, `ChangedDataRequest`, and `AssociatedReadRequest`.
   - Exact AIDL service binding action targeting `com.sec.android.app.shealth`, minimum platform `versionCode`, emulator check predicate, `ResolvablePlatformException.resolve(activity)` Intent construction, and `proguard.txt` keep directives.
4. Always close session cleanly: `close_binary({ "overwrite": false })`.

### Step 0C: Live Samsung Health platform inspection (`com.sec.android.app.shealth`) over ADB

When `list_adb_devices({})` returns an attached physical Samsung device:
1. Check package state safely:
   - `list_adb_packages({ "serial": "<serial>", "scope": "all" })`
   - `inspect_adb_package({ "serial": "<serial>", "package": "com.sec.android.app.shealth" })`
2. Pull base and split APKs into an ignored folder outside the OpenCult workspace:
   - `pull_adb_package({ "serial": "<serial>", "package": "com.sec.android.app.shealth", "output_directory": "<temp_dir>/shealth" })`
3. Parse manifest with `inspect_android_package({ "path": "<temp_dir>/shealth/com.sec.android.app.shealth/base.apk", "detail": "summary" })` and page retained manifest text via `inspect_analysis_view({ "source": { "kind": "retained-evidence", "evidence_id": "<parent_evidence_id>" }, "view": { "kind": "android", "facet": "manifest", "offset": 0, "limit": 16384 } })`.
4. Query target handlers via `search_android_classes` (`"BodyComposition"`, `"AccessControl"`, `"DeveloperMode"`, `"Accessory"`, `"HealthConnect"`, `"ErrorCode"`), resolve callers via `trace_android_references`, and inspect exact method overloads with `inspect_android_class` and `inspect_android_method` to confirm:
   - **`SKELETAL_MUSCLE` denominator rule:** Official API text defines `BodyCompositionType.SKELETAL_MUSCLE` as *"total mass of skeletal muscle divided by the total muscle mass multiplied by 100"*, while `MUSCLE_MASS` is *"total muscle mass divided by the total body mass multiplied by 100"*. Inspect `com.sec.android.app.shealth` ingestion/UI code to confirm whether Samsung Health interprets `SKELETAL_MUSCLE` as `% of weightKg` (`M-30`) or `% of total muscle mass` (`M-29 / M-32 * 100`), and implement the verified contract.
   - **Health Connect import whitelist:** Verify why `com.sec.android.app.shealth` ingests `WeightRecord` and `BodyFatRecord` while dropping `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, and `BasalMetabolicRateRecord`.
   - **Access control & Developer Mode gate:** Trace exact `ERR_ACCESS_CONTROL` (`2003`) package/SHA-256 verification and Developer Mode `Access Code` verification.
   - **Runtime IPC correlation:** Collect logs during live permission + write runs using `read_adb_logcat({ "serial": "<serial>", "buffer": "main", "count": 500 })` and correlate via `correlate_static_and_runtime`.

### Step 0D: Residual unknowns and closure ledger

If `.aar` or physical Samsung hardware is absent, invoke `record_unknown(...)` (`domain = "samsung-health-ipc"`, naming concrete `recommended_probes`). When resolved later, verify closure via `verify_unknown_resolution`, `build_reconstruction_obligation_ledger`, and `evaluate_reconstruction_coverage`, summarizing verified interoperability findings (zero copyrighted binary/source dumps) in `docs/SAMSUNG_HEALTH_REA_REPORT.md`.

## Phase 1: Catastrophic privacy lock (strict single-primary-member isolation)

Prevent EVERY read and write data-leak path across **Google Health Connect** and **Samsung Health**:

### 1A. Database atomic single-primary invariant (`HouseholdProfileDao` + `OpenCultRepository` + `SupabaseSyncEngine`)

Implement atomic primary ownership enforcement in `core/database`:
```kotlin
// HouseholdProfileDao
@Query("UPDATE household_profiles SET is_primary_hc_user = 0, updated_at_ms = :nowMs WHERE account_id = :accountId AND is_primary_hc_user = 1 AND id != :keepProfileId")
suspend fun clearOtherPrimaryFlags(accountId: String, keepProfileId: String, nowMs: Long)

@Query("UPDATE household_profiles SET is_primary_hc_user = CASE WHEN id = :profileId THEN 1 ELSE 0 END, updated_at_ms = :nowMs WHERE account_id = :accountId AND deleted_at_ms IS NULL")
suspend fun setSinglePrimaryProfile(accountId: String, profileId: String, nowMs: Long)

@Query("UPDATE household_profiles SET is_primary_hc_user = 0, updated_at_ms = :nowMs WHERE account_id = :accountId AND deleted_at_ms IS NULL")
suspend fun clearAllPrimaryFlags(accountId: String, nowMs: Long)
```
In `OpenCultRepository`:
- Inside `createOrUpdateProfile(profile)` transaction: when `profile.isPrimaryHcUser == true`, call `clearOtherPrimaryFlags(profile.accountId, profile.id, profile.updatedAtMs)` and enqueue outbox `UPSERT` rows for cleared siblings before upserting `profile`.
- Expose `@Transaction suspend fun setPrimaryHealthProfile(accountId: String, profileId: String)` and `clearAllPrimaryHealthProfiles(accountId: String)`.
- Inside `SupabaseSyncEngine.pullRemoteChanges()`: if remote sync ever yields `>= 2` active rows with `is_primary_hc_user == true`, keep only the newest primary or lowest `sortOrder` locally and repair siblings immediately before updating UI flows.

### 1B. Fail-closed primary-only external READ isolation (fixes existing bugs in 4 files)

1. **Remove fallback in `HealthConnectGateway.pollAndImportExternalWeights()` line 882:**
   Replace `val target = profiles.firstOrNull { it.isPrimaryHcUser } ?: profiles.firstOrNull()` with:
   ```kotlin
   val target = profiles.singleOrNull { it.isPrimaryHcUser } ?: return null
   ```
   (Plus safety normalization if `count { it.isPrimaryHcUser } > 1`). Mirror the exact same guard in `SamsungHealthGateway.pullExternalBodyCompositionChanges()`.
2. **Require `activeProfile.isPrimaryHcUser` on EVERY daily/recovery read:**
   - Overload/update `HealthConnectGateway.readTodayContext(profile: HouseholdProfileEntity, ...)` and `evaluateRecoveryReadiness(profile: HouseholdProfileEntity, ...)`, plus `SamsungHealthGateway.readDailyAndRecoveryContext(profile: HouseholdProfileEntity, ...)`:
     **When `!profile.isPrimaryHcUser`, return empty `DailyHealthContext(date, null, null, null)` and scale-only `RecoveryHealthContext(date)` immediately WITHOUT querying Android Health Connect or Samsung Health IPC!**
   - Update call sites at `MainViewModel.kt:138` (passive BLE anthropometry steps), `HomeScreen.kt:278-292` (`HomeViewModel.refreshHealthContext`), and `MetricAnalyticsDetailScreen.kt:132`: re-run when `activeProfile` changes and show secondary members a clean banner (`"Health Connect & Samsung Health are linked exclusively to <PrimaryName>. This profile stores OpenCult measurements privately."`).
   - Also gate `DataTypes.USER_PROFILE` ("Fill from Samsung Health") strictly to creating/editing the single Primary Member.

### 1C. Fail-closed primary-only automatic WRITE isolation & cold-start ambiguity guard

1. **Fix cold-start multi-member auto-confirm bug in `HouseholdMatcher.kt:42-48`:**
   ```kotlin
   if (activeProfiles.size >= 2) {
       val matching = activeProfiles.filter { profile ->
           val baseline = rollingWeightByProfileId[profile.id] ?: return@filter false
           abs(baseline - measuredWeightKg) <= profile.autoMatchWindowKg
       }
       val unbaselinedOthersExist = activeProfiles.any { p ->
           rollingWeightByProfileId[p.id] == null && p !in matching
       }
       if (matching.size == 1 && !unbaselinedOthersExist) {
           return HouseholdMatchOutcome.Unique(matching.first())
       }
       val candidates = matching.ifEmpty { activeProfiles }
       val fallback = activeProfiles.firstOrNull { it.isPrimaryHcUser } ?: activeProfiles.first()
       return HouseholdMatchOutcome.Ambiguous(candidates, fallback)
   }
   ```
   If Member #2 has no prior baseline yet, OpenCult ALWAYS triggers `pending_review` (`"Who weighed in?"`) instead of misattributing Member #2's first weigh-in to Member #1 (`Primary`) and writing it to Health Connect / Samsung Health!
2. **Double-lock export gate across both platforms:**
   Inside BOTH `HealthConnectGateway.syncMeasurement(...)` AND `SamsungHealthGateway.syncMeasurement(...)`, enforce as the VERY FIRST precondition:
   ```kotlin
   val activePrimaries = db.householdProfileDao().getActiveProfiles().filter { it.isPrimaryHcUser }
   if (activePrimaries.size != 1 || !profile.isPrimaryHcUser || activePrimaries.first().id != profile.id) {
       return WriteSummary(0, 0, "Blocked: only the single primary member links to external health platforms")
   }
   if (measurement.profileId != profile.id || measurement.assignmentState != "confirmed" || measurement.deletedAtMs != null) {
       return WriteSummary(0, 0, "Skipped: measurement belongs to another state or unconfirmed review")
   }
   ```
3. **Automatic immediate write strictly for Primary Member:**
   When `WeighInCommitCoordinator.commitWeighIn(...)` commits a confirmed Primary Member measurement (`isPrimaryHcUser == true`), launch both `healthConnectGateway.syncMeasurement(...)` and `samsungHealthGateway.syncMeasurement(...)` immediately in the background without requiring any manual export tap. When committed for a Secondary Member (`isPrimaryHcUser == false`), write Room + Supabase cleanly and skip both external health stores completely.
4. **Queued retry re-verification & startup orphan purge:**
   - `SamsungHealthRetryWorker` re-fetches `profile` and `measurement` immediately before retrying any queued job; if primary status was revoked or moved away, cancel retry and call `deleteSyncedRecordsForMeasurement`.
   - On app startup and after primary-member reassignment, run `ExternalHealthIsolationAuditor.purgeNonPrimarySyncedRecords()` checking `health_connect_sync_ledger` and `samsung_health_sync_ledger`: delete any external UID/client ID linked to a non-primary, deleted, or pending-review measurement!

## Phase 2: Complete 25 (`Cult Smart Scale`) & 56/57 (`Cult Smart Scale Pro`) parameter retention

### Required `BodyMetricsEngine` additions (`M-62..M-75` + visibility parity)

Keep every `M-01..M-61` identifier backward-compatible in `BodyMetricsEngine.kt` (`core/bia`) and add `M-62..M-75`:
- `M-62` `health_evaluation_grade` (`"Health Evaluation"`, categories `Needs Care` / `Fair` / `Balanced` / `Strong` / `Excellent`, from `ppBodyHealth` `#24` in 4E / `#54` in Pro). Visible in BOTH Standard and Pro.
- `M-63` `dci_kcal` (`"Recommended Daily Calories"`, `kcal/day`, from `ppDCI` `#50` in Pro). Visible cleanly.
- `M-64` `standard_weight_kg` (`"Standard Weight"`, `kg`, from `ppBodyStandardWeightKg` `#20` in 4E / `#47` in Pro) alongside `M-04` (`ideal_weight_kg`). Visible in BOTH Standard and Pro.
- `M-65` `waist_hip_ratio` (`"Waist-Hip Ratio"`, ratio, from `ppWHR` `#56` in Pro, `isProOnly = true`). Derived from optional saved circumferences or labeled `ANTHROPOMETRIC_ESTIMATE`.
- `M-66..M-75` (`10` typed Pro segmental fat/muscle `%` metrics, all `isProOnly = true`, `DERIVED_8E_BIA` on `CULT_PRO_8E`, auto-hidden in Standard):
  `M-66` `left_arm_fat_pct`, `M-67` `left_arm_muscle_pct`, `M-68` `right_arm_fat_pct`, `M-69` `right_arm_muscle_pct`, `M-70` `left_leg_fat_pct`, `M-71` `left_leg_muscle_pct`, `M-72` `right_leg_fat_pct`, `M-73` `right_leg_muscle_pct`, `M-74` `trunk_fat_pct`, `M-75` `trunk_muscle_pct`.
- Verify all `25` items of Cult Smart Scale (`#1..#25`) have `standardConsumerVisible = true, isProOnly = false` (never mark `#19 Weight control` `M-57` or `#21a Protein mass` `M-38` invisible for 4E consumers), while `M-05` (`weight_delta_to_target_kg`) and `M-08` (`impedance_50khz_ohm`) remain hidden/diagnostic only without hiding any of the 25 numbered scale metrics!

### Table A: Complete 25-parameter `Cult Smart Scale` routing (`#1..#25` + Profile Height)

| # | Cult Printed / Lefu Parameter | Lefu Field (`CalculateHelper4`) | OpenCult Metric (`M-XX`) | Visible in Std UI? | Samsung Health Native SDK (`v1.1.0`) | Google Health Connect | Retention Guarantee (Primary vs Secondary) |
|---|---|---|---|---|---|---|---|
| `0` | Profile Height (`cm`) | `BhUser.height` | `P-01` `profile.heightCm` | Yes | `BodyCompositionType.HEIGHT` (`Float`, `20f..300f`) | `HeightRecord` | SH+HC write Primary only. |
| `1` | Weight (`kg`) | `ppWeightKg` (`PPBodyParam_Weight`) | `M-01` `weight_kg` | Yes | `BodyCompositionType.WEIGHT` (`Float`, `2f..500f`, mand) | `WeightRecord` | Mandatory root; SH+HC write Primary only; OpenCult all. |
| `2` | BMI (`kg/m^2`) | `ppBMI` (`PPBodyParam_BMI`) | `M-02` `bmi` | Yes | `BodyCompositionType.BODY_MASS_INDEX` (SH auto-computes; read-only) | None | Omit outbound insert; read inbound Primary only. |
| `3` | BMR (`kcal`) | `ppBMR` (`PPBodyParam_BMR`) | `M-41` `bmr_kcal` | Yes | `BodyCompositionType.BASAL_METABOLIC_RATE` (`Int`, `100..12000`) | `BasalMetabolicRateRecord` | SH+HC write Primary + verified BIA only. |
| `4` | Fat ratio (`%`) | `ppFat` (`PPBodyParam_BodyFat`) | `M-12` `body_fat_pct` | Yes | `BodyCompositionType.BODY_FAT` (`Float`, `0f..100f`) | `BodyFatRecord` | SH+HC write Primary + verified BIA only. |
| `5` | Fat mass (`kg`) | `ppBodyfatKg` (`PPBodyParam_BodyFatKg`) | `M-13` `fat_mass_kg` | Yes | `BodyCompositionType.BODY_FAT_MASS` (`Float`, `2f..500f`) | None | SH write Primary + verified BIA + `2f..500f`. |
| `6` | Muscle mass (`kg`) | `ppMuscleKg` (`PPBodyParam_Mus`) | `M-32` `muscle_mass_kg` | Yes | Exported via `#7` `MUSCLE_MASS` (`%`) | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `7` | Muscle ratio (`%`) | `ppMusclePercentage` (`PPBodyParam_MusRate`) | `M-33` `muscle_rate_pct` | Yes | `BodyCompositionType.MUSCLE_MASS` (`Float`, `10f..99f`) | None | `(M-32 / M-01) * 100f`; SH write Primary + BIA only. |
| `8` | Visceral fat | `ppVisceralFat` (`PPBodyParam_VisFat`) | `M-19` `visceral_fat_index` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `9` | Bone mass (`kg`) | `ppBoneKg` (`PPBodyParam_Bone`) | `M-36` `bone_mass_kg` | Yes | Unsupported in SH SDK `v1.1.0` | `BoneMassRecord` | Exported to HC (Primary); 100% OpenCult. |
| `10` | Heart rate (`bpm`) | `ppHeartRate` (`PPBodyParam_heart`) | `M-06` `heart_rate_bpm` | Yes | `DataTypes.HEART_RATE` / `HeartRateType.HEART_RATE` (`Float`, `0f..300f`) | `HeartRateRecord` | Separate atomic SH write when `35..220 bpm`, Primary only. |
| `11` | Protein ratio (`%`) | `ppProteinPercentage` (`PPBodyParam_proteinPercentage`) | `M-39` `protein_pct` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `12` | Water ratio (`%`) | `ppWaterPercentage` (`PPBodyParam_Water`) | `M-21` `tbw_pct` | Yes | `BodyCompositionType.TOTAL_BODY_WATER` (writes `M-23` **Liters**, `2f..500f`) | `BodyWaterMassRecord` (`M-22` kg) | Accurate unit split: SH gets Liters, HC gets kg, UI shows `%`/`kg`/`L`. |
| `13` | Subcutaneous fat ratio (`%`) | `ppBodyFatSubCutPercentage` | `M-17` `subcutaneous_fat_pct` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `14` | Skeletal muscle ratio (`%`) | `ppBodySkeletal` (`PPBodyParam_BodySkeletal`) | `M-30` `skeletal_muscle_pct` | Yes | `BodyCompositionType.SKELETAL_MUSCLE` (`Float`, `0f..100f`) | None | Formula locked from Step 0C `rea` proof; Primary only. |
| `15` | Skeletal muscle mass (`kg`) | `ppBodySkeletalKg` (`PPBodyParam_SkeletalMuscleKg`) | `M-29` `skeletal_muscle_mass_kg` | Yes | `BodyCompositionType.SKELETAL_MUSCLE_MASS` (`Float`, `2f..500f`) | None | SH write Primary + verified BIA + `2f..500f`. |
| `16` | Obesity level | `ppFatGrade` (`PPBodyParam_FatGrade`) | `M-61` `fat_grade` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `17` | Fat control (`kg`) | `ppFatControlKg` (`PPBodyParam_BodyControlLiang`) | `M-58` `fat_control_kg` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `18` | Muscle control (`kg`) | `ppBodyMuscleControl` (`PPBodyParam_MuscleControl`) | `M-59` `muscle_control_kg` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `19` | Weight control (`kg`) | `ppControlWeightKg` (`PPBodyParam_BodyControl`) | `M-57` `weight_control_kg` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `20` | Standard weight (`kg`) | `ppBodyStandardWeightKg` | `M-64` `standard_weight_kg` | Yes | Unsupported in SH SDK `v1.1.0` | None | Newly promoted explicit item for Cult 25 parity. |
| `21a` | Protein mass (`kg`) | `ppProteinKg` | `M-38` `protein_mass_kg` | Yes | Unsupported in SH SDK `v1.1.0` | None | Computed cleanly on 4E & 8E with honest provenance. |
| `21b` | Ideal weight & Fat-free mass (`kg`) | `ppIdealWeightKg` + `ppLoseFatWeightKg` | `M-04` + `M-15` `fat_free_mass_kg` | Yes | `BodyCompositionType.FAT_FREE_MASS` (`2f..500f`) + `FAT_FREE` (`%`, `0f..100f`) | `LeanBodyMassRecord` | Writes both `FAT_FREE_MASS` & `FAT_FREE` to SH, FFM to HC (Primary). |
| `22` | Body type | `ppBodyType` (`PPBodyParam_BodyType`) | `M-60` `body_type_code` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `23` | Body age (`years`) | `ppBodyAge` (`PPBodyParam_physicalAgeValue`) | `M-44` `metabolic_age_years` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |
| `24` | Health evaluation | `ppBodyHealth` (`PPBodyParam_BodyHealth`) | `M-62` `health_evaluation_grade` | Yes | Unsupported in SH SDK `v1.1.0` | None | Newly added category item for Cult 25 parity. |
| `25` | Health score (`/100`) | `ppBodyScore` (`PPBodyParam_BodyScore`) | `M-45` `composite_score` | Yes | Unsupported in SH SDK `v1.1.0` | None | 100% retained in OpenCult Room + Supabase + JSON. |

### Table B: Complete 57-parameter `Cult Smart Scale Pro` & extended clinical inventory (every individual row)

All 25 metrics in Table A map cleanly to Pro equivalents (`#1..#4`, `#7..#11`, `#12`, `#14..#16`, `#18`, `#44..#49`, `#51..#55`, `#57*`), PLUS these remaining 34 Pro/extended parameters (zero grouped rows, every single parameter itemized):

| Pro # | Group | Parameter Name & Lefu Key | Unit | OpenCult `M-XX` Key | Auto-Hide Std? | Samsung Health / HC Support | OpenCult Retention Policy |
|---|---|---|---|---|---|---|---|
| `5` | Fat | Subcutaneous fat ratio (`ppBodyFatSubCutPercentage`) | `%` | `M-17` `subcutaneous_fat_pct` | No | None | 100% Room + Supabase + UI. |
| `6` | Fat | Subcutaneous fat mass (`ppBodyFatSubCutKg`) | `kg` | `M-18` `subcutaneous_fat_mass_kg` | No | None | 100% Room + Supabase + UI. |
| `9` | Fat | Adiposity / Obesity degree (`ppObesity`) | `%` | `M-20` `obesity_degree_pct` | No | None | 100% Room + Supabase + UI. |
| `13` | Muscle & Bone | Protein mass (`ppProteinKg`) | `kg` | `M-38` `protein_mass_kg` | No | None | 100% Room + Supabase + UI. |
| `17` | Muscle & Bone | Skeletal muscle index (`ppSmi`) | `kg/m^2` | `M-31` `smi_kg_m2` | No | None | 100% Room + Supabase + UI. |
| `19` | Fluid & Cells | Total body water mass (`ppWaterKg`) | `kg` | `M-22` `tbw_kg` | No | **SH:** `TOTAL_BODY_WATER` (`M-23` L); **HC:** `BodyWaterMassRecord` | Full unit-clean retention. |
| `20` | Fluid & Cells | Intracellular water (`ppWaterICWKg`) | `L`, `%` | `M-26` `icw_liters`, `M-27` `icw_pct` | **Yes** | None | `DERIVED_8E_BIA`; auto-hidden in Std. |
| `21` | Fluid & Cells | Extracellular water (`ppWaterECWKg`) | `L`, `%` | `M-24` `ecw_liters`, `M-25` `ecw_pct` | **Yes** | None | `DERIVED_8E_BIA`; auto-hidden in Std. |
| `22` | Fluid & Cells | Body cell mass (`ppCellMassKg`) | `kg` | `M-35` `bcm_kg` | **Yes** | None | `DERIVED_8E_BIA`; auto-hidden in Std. |
| `23` | Fluid & Cells | Inorganic minerals (`ppMineralKg`) | `kg` | `M-40` `mineral_mass_kg` | No | None | 100% Room + Supabase + UI. |
| `24` | Left Arm | Left arm fat ratio (`ppBodyFatRateLeftArm`) | `%` | `M-66` `left_arm_fat_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `25` | Left Arm | Left arm fat mass (`ppBodyFatKgLeftArm`) | `kg` | `M-51` `left_arm_fat_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `26` | Left Arm | Left arm muscle rate (`ppMuscleRateLeftArm`) | `%` | `M-67` `left_arm_muscle_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `27` | Left Arm | Left arm muscle mass (`ppMuscleKgLeftArm`) | `kg` | `M-46` `left_arm_muscle_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `28` | Right Arm | Right arm fat ratio (`ppBodyFatRateRightArm`) | `%` | `M-68` `right_arm_fat_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `29` | Right Arm | Right arm fat mass (`ppBodyFatKgRightArm`) | `kg` | `M-52` `right_arm_fat_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `30` | Right Arm | Right arm muscle rate (`ppMuscleRateRightArm`) | `%` | `M-69` `right_arm_muscle_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `31` | Right Arm | Right arm muscle mass (`ppMuscleKgRightArm`) | `kg` | `M-47` `right_arm_muscle_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `32` | Left Leg | Left leg fat ratio (`ppBodyFatRateLeftLeg`) | `%` | `M-70` `left_leg_fat_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `33` | Left Leg | Left leg fat mass (`ppBodyFatKgLeftLeg`) | `kg` | `M-54` `left_leg_fat_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `34` | Left Leg | Left leg muscle rate (`ppMuscleRateLeftLeg`) | `%` | `M-71` `left_leg_muscle_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `35` | Left Leg | Left leg muscle mass (`ppMuscleKgLeftLeg`) | `kg` | `M-49` `left_leg_muscle_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `36` | Right Leg | Right leg fat ratio (`ppBodyFatRateRightLeg`) | `%` | `M-72` `right_leg_fat_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `37` | Right Leg | Right leg fat mass (`ppBodyFatKgRightLeg`) | `kg` | `M-55` `right_leg_fat_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `38` | Right Leg | Right leg muscle rate (`ppMuscleRateRightLeg`) | `%` | `M-73` `right_leg_muscle_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `39` | Right Leg | Right leg muscle mass (`ppMuscleKgRightLeg`) | `kg` | `M-50` `right_leg_muscle_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `40` | Trunk | Trunk fat ratio (`ppBodyFatRateTrunk`) | `%` | `M-74` `trunk_fat_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `41` | Trunk | Trunk fat mass (`ppBodyFatKgTrunk`) | `kg` | `M-53` `trunk_fat_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `42` | Trunk | Trunk muscle rate (`ppMuscleRateTrunk`) | `%` | `M-75` `trunk_muscle_pct` | **Yes** | None | Promoted typed metric (`DERIVED_8E_BIA`). |
| `43` | Trunk | Trunk muscle mass (`ppMuscleKgTrunk`) | `kg` | `M-48` `trunk_muscle_kg` | **Yes** | None | `DERIVED_8E_BIA`; Body Map + Detail. |
| `50` | Control & Energy | Recommended calorie intake (`ppDCI`) | `kcal` | `M-63` `dci_kcal` | No | None | Added alongside `M-42`/`M-43`. |
| `54` | Assessment | Health evaluation (`ppBodyHealth`) | category | `M-62` `health_evaluation_grade` | No | None | Added alongside `M-45`. |
| `56` | Assessment | Waist-hip ratio (`ppWHR`) | `ratio` | `M-65` `waist_hip_ratio` | **Yes** | None | Added (`ANTHROPOMETRIC_ESTIMATE` unless measured). |
| `Ext` | Extended Clinical | `M-07` Heart Score, `M-08..M-11` Impedances, `M-14` FMI, `M-16` FFMI, `M-28` ECW/TBW, `M-34` Muscle/Fat, `M-37` Bone %, `M-56` Symmetry | varied | `M-07..M-11`, `M-14`, `M-16`, `M-28`, `M-34`, `M-37`, `M-56` | Pro-only on `09..11`, `28`, `56` | SH `M-23` TBW L & HC `Height`/`Bone` | Preserves existing OpenCult clinical depth alongside Cult 25/57 parity. |

### Inbound Samsung Health readable types (`DataTypes`, primary member ONLY)

Gate every inbound SDK call strictly inside `if (activeProfile.isPrimaryHcUser)`:
- **Core Consent Set:** `BODY_COMPOSITION` (R/W), `HEART_RATE` (R/W), `STEPS` (R), `ACTIVITY_SUMMARY` (R), `SLEEP` (R + associated `BLOOD_OXYGEN` & `SKIN_TEMPERATURE`), `EXERCISE` (R), `USER_PROFILE` (R), `ENERGY_SCORE` (R), `BLOOD_OXYGEN` (R), `SKIN_TEMPERATURE` (R).
- **Opt-In Set:** `WATER_INTAKE` (R), `BLOOD_PRESSURE` (R), `FLOORS_CLIMBED` (R).
- **Cross-Source Deduplication (`RecoverySignalMerger`):** `steps = max(hcSteps, shSteps)` per calendar day; Sleep and Exercise sessions deduplicated by temporal window `IoU >= 0.65` prioritizing richer stage/SpO2/skin-temp payloads; `BODY_COMPOSITION` `readChanges` ignores `dataSource.appId == context.packageName` (echo prevention) and merges with `health_connect_import` within +/- 60s and +/- 0.05 kg.

## Phase 3: Modular Gradle setup (`sdkEnabled` vs `sdkStub`), manifest, CI, and R8

Create `:core:samsunghealth` cleanly without committing proprietary Samsung `.aar` binaries (`INV-15`):
1. **`gradle/libs.versions.toml`:** Add `gson = "2.13.2"`, `gson` coordinate, and `kotlin-parcelize` plugin alias.
2. **`.gitignore`:** Add `core/samsunghealth/libs/*.aar` and track `core/samsunghealth/libs/README.md` documenting local `.aar` staging.
3. **`settings.gradle.kts`:** Include `":core:samsunghealth"`.
4. **`core/samsunghealth/build.gradle.kts`:**
   ```kotlin
   val aarFiles = fileTree("libs") { include("samsung-health-data-api*.aar") }
   val hasSamsungSdkAar = !aarFiles.isEmpty

   plugins {
       alias(libs.plugins.android.library)
       alias(libs.plugins.kotlin.serialization)
       alias(libs.plugins.ksp)
       alias(libs.plugins.hilt)
       alias(libs.plugins.kotlin.parcelize)
   }

   android {
       namespace = "org.opencult.scale.core.samsunghealth"
       compileSdk = 36
       defaultConfig {
           minSdk = 31
           consumerProguardFiles("consumer-rules.pro")
           buildConfigField("boolean", "SAMSUNG_HEALTH_SDK_BUNDLED", hasSamsungSdkAar.toString())
       }
       buildFeatures { buildConfig = true }
       compileOptions {
           sourceCompatibility = JavaVersion.VERSION_17
           targetCompatibility = JavaVersion.VERSION_17
       }
       sourceSets {
           named("main") {
               kotlin.srcDir(if (hasSamsungSdkAar) "src/sdkEnabled/kotlin" else "src/sdkStub/kotlin")
           }
       }
   }

   dependencies {
       implementation(project(":core:bia"))
       implementation(project(":core:database"))
       implementation(project(":core:healthconnect"))
       if (hasSamsungSdkAar) {
           implementation(aarFiles)
           implementation(libs.gson)
       }
       implementation(libs.hilt.android)
       ksp(libs.hilt.compiler)
       implementation(libs.androidx.work.runtime.ktx)
       implementation(libs.androidx.hilt.work)
       ksp(libs.androidx.hilt.compiler)
       implementation(libs.kotlinx.coroutines.android)
       implementation(libs.kotlinx.serialization.json)
       testImplementation(libs.junit)
       testImplementation(libs.truth)
       testImplementation(libs.robolectric)
       testImplementation(libs.kotlinx.coroutines.test)
       testImplementation(libs.androidx.work.testing)
   }
   ```
5. **`AndroidManifest.xml` (`:app` & `:core:samsunghealth`):** Declare `<queries><package android:name="com.sec.android.app.shealth" /></queries>` with zero new OS permissions (`INV-24`).
6. **`core/samsunghealth/consumer-rules.pro`:** Keep only verified `com.samsung.android.sdk.health.data.**` AIDL/Parcelable/Gson classes from Step 0B `proguard.txt`; avoid broad `org.opencult.scale.**` wildcard keeps (`INV-28`).
7. **CI (`android-intelligent-release.yml`):** Decode optional `${{ secrets.SAMSUNG_HEALTH_SDK_AAR_BASE64 }}` into `core/samsunghealth/libs/` when configured in private CI while public PR checks compile cleanly under `sdkStub`.

## Phase 4: Kotlin SDK gateway, error matrix, Room `Migration(1, 2)`, and automatic sync

### Validated field mapper (`SamsungHealthBodyCompositionMapper.kt`) & atomic insert separation

```kotlin
object SamsungHealthBodyCompositionMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun mapOutbound(
        measurement: MeasurementEntity,
        profile: HouseholdProfileEntity,
        singlePrimaryProfileId: String?,
        scaleModelName: String,
    ): SamsungHealthOutboundPayload? {
        if (!profile.isPrimaryHcUser || profile.id != singlePrimaryProfileId) return null
        if (measurement.profileId != profile.id) return null
        if (measurement.source == "samsung_health_import" || measurement.source == "health_connect_import") return null
        if (measurement.assignmentState != "confirmed" || measurement.deletedAtMs != null) return null

        val weightKg = measurement.weightKg.toFloat()
        if (!weightKg.isFinite() || weightKg !in 2f..500f) return null

        val metrics = json.decodeFromString<Map<String, Double?>>(measurement.metricsJson)
        val provenance = json.decodeFromString<Map<String, String>>(measurement.provenanceJson)
        val bfProvenance = provenance["body_fat_pct"]
        val hasMeasuredBia = bfProvenance == MetricProvenance.DERIVED_8E_BIA.name ||
            bfProvenance == MetricProvenance.DERIVED_4E_BIA.name

        fun biaFloat(key: String, min: Float, max: Float): Float? {
            if (!hasMeasuredBia) return null
            val v = metrics[key]?.toFloat() ?: return null
            return v.takeIf { it.isFinite() && it in min..max }
        }

        val heightCm = profile.heightCm.toFloat().takeIf { it.isFinite() && it in 20f..300f }
        val fatFreeMassKg = biaFloat("fat_free_mass_kg", 2f, 500f)
        val fatFreePct = fatFreeMassKg?.let { ((it / weightKg) * 100f).takeIf { it in 0f..100f } }
        val totalMuscleKg = biaFloat("muscle_mass_kg", 0.5f, 300f)
        val musclePct = totalMuscleKg?.let { ((it / weightKg) * 100f).takeIf { it in 10f..99f } }
            ?: biaFloat("muscle_rate_pct", 10f, 99f)
        val smmKg = biaFloat("skeletal_muscle_mass_kg", 2f, 500f)
        val bmrKcal = if (hasMeasuredBia) metrics["bmr_kcal"]?.roundToInt()?.takeIf { it in 100..12000 } else null
        val heartRate = measurement.heartRateBpm?.takeIf { it in 35..220 }?.toFloat()

        return SamsungHealthOutboundPayload(
            measurementId = measurement.id,
            measuredAtInstant = Instant.ofEpochMilli(measurement.measuredAtMs),
            scaleModelName = scaleModelName,
            hasMeasuredBia = hasMeasuredBia,
            bodyCompClientId = "opencult:${measurement.id}:shd_bc",
            heartRateClientId = "opencult:${measurement.id}:shd_hr",
            weightKg = weightKg,
            heightCm = heightCm,
            bodyFatPct = biaFloat("body_fat_pct", 0f, 100f),
            bodyFatMassKg = biaFloat("fat_mass_kg", 2f, 500f),
            fatFreePct = fatFreePct,
            fatFreeMassKg = fatFreeMassKg,
            muscleMassPct = musclePct,
            skeletalMusclePct = /* lock exact verified formula from Step 0C */,
            skeletalMuscleMassKg = smmKg,
            totalBodyWaterLiters = biaFloat("tbw_liters", 2f, 500f),
            basalMetabolicRateKcal = bmrKcal,
            heartRateBpm = heartRate,
        )
    }
}
```
Notice the mandatory **two separate `insertData` requests** on `Dispatchers.IO`: `DataTypes.BODY_COMPOSITION` (with `setClientDataId("opencult:${measurement.id}:shd_bc")`, omitting `BODY_MASS_INDEX`) and `DataTypes.HEART_RATE` (with `setClientDataId("opencult:${measurement.id}:shd_hr")`). Sequential-batch failures inside Samsung Health rollback the whole batch, so keeping them isolated protects Body Composition writes if `HEART_RATE` consent is missing. Register `"Cult Smart Scale"` and `"Cult Smart Scale Pro"` separately via `DeviceRegistrationRequest.registerDevice(device, sha256Seed)` without leaking BLE MAC strings.

### Exhaustive 19-code SDK exception matrix (`SamsungHealthErrorTranslator`)

| Exception Class | `ErrorCode` (`Int`) | Category | Auto-Retry? | Deterministic Recovery Action |
|---|---|---|---|---|
| `InvalidRequestException` | `ERR_INVALID_UID` (`1000`), `ERR_INVALID_INPUT` (`1001`), `ERR_INVALID_CALLER` (`1002`) | `INVALID_REQUEST` | No | Mark ledger `"failed"` with exact `error_code`; evict stale `shd_uid` on `1000`. |
| `AuthorizationException` | `ERR_NO_USER_PERMISSION` (`2000`) | `AUTHORIZATION` | No | Set `CONSENT_MISSING`; offer 1-tap `Connect Samsung Health`. |
| `AuthorizationException` | `ERR_UNSUPPORTED_OPERATION` (`2001`), `ERR_CHILD_ACCOUNT_ACCESS` (`2005`) | `AUTHORIZATION` | No | Disclose capability or account limit without blocking Health Connect or Room. |
| `AuthorizationException` | `ERR_ACCESS_CONTROL` (`2003`) | `AUTHORIZATION` | No | Transition to `WRITE_APPROVAL_REQUIRED`, keep `Data Read` + Health Connect active, set `"approval_required"`, never delay Room save. |
| `ResolvablePlatformException` | `ERR_PLATFORM_NOT_INSTALLED` (`3000`), `ERR_OLD_VERSION_PLATFORM` (`3001`), `ERR_PLATFORM_DISABLED` (`3002`), `ERR_PLATFORM_NOT_INITIALIZED` (`3003`) | `RESOLVABLE_PLATFORM` | After resolution | Call `exception.resolve(activity)` or open Galaxy Store / Play Store `com.sec.android.app.shealth`. |
| `PlatformInternalException` | `ERR_DB_ERROR` (`9000`), `ERR_INVALID_ENCRYPTION_KEY` (`9001`), `ERR_OUT_OF_SPACE` (`9002`), `ERR_INTERNAL_ERROR` (`9003`) | `PLATFORM_INTERNAL` | No | Mark `"failed"` with exact `error_code`; manual retry allowed later. |
| `PlatformInternalException` | `ERR_CONNECTION_FAIL` (`9004`), `ERR_INTERRUPTED` (`9005`), `ERR_CONNECTION_TIMEOUT` (`9006`), `ERR_PLATFORM_DISCONNECTED` (`9007`) | `PLATFORM_INTERNAL` | **Yes** | Mark `"retry_scheduled"`, enqueue `SamsungHealthRetryWorker` exponential backoff (which re-checks `isPrimaryHcUser` first!). |

### Room `Migration(1, 2)` DDL & DAO specification

```sql
CREATE TABLE IF NOT EXISTS `samsung_health_sync_ledger` (
    `id` TEXT NOT NULL,
    `account_id` TEXT NOT NULL,
    `measurement_id` TEXT NOT NULL,
    `shd_data_type` TEXT NOT NULL,
    `client_data_id` TEXT NOT NULL,
    `shd_uid` TEXT,
    `scale_model_name` TEXT NOT NULL,
    `provenance_mode` TEXT NOT NULL,
    `synced_fields_json` TEXT NOT NULL,
    `sync_status` TEXT NOT NULL,
    `error_code` INTEGER,
    `last_error` TEXT,
    `attempt_count` INTEGER NOT NULL DEFAULT 0,
    `synced_at_ms` INTEGER,
    `updated_at_ms` INTEGER NOT NULL,
    PRIMARY KEY(`id`)
);
CREATE UNIQUE INDEX IF NOT EXISTS `index_samsung_health_sync_ledger_account_id_client_data_id` ON `samsung_health_sync_ledger` (`account_id`, `client_data_id`);
CREATE INDEX IF NOT EXISTS `index_samsung_health_sync_ledger_measurement_id` ON `samsung_health_sync_ledger` (`measurement_id`);
CREATE INDEX IF NOT EXISTS `index_samsung_health_sync_ledger_sync_status_updated_at_ms` ON `samsung_health_sync_ledger` (`sync_status`, `updated_at_ms`);
```
Bump `OpenCultDatabase` to `version = 2, exportSchema = true`, register `MIGRATION_1_2` in `DatabaseModule`, and generate/commit `core/database/schemas/org.opencult.scale.core.database.OpenCultDatabase/2.json` without `fallbackToDestructiveMigration()`.

## Phase 5: Consumer-pure UI, dual-theme adaptation, and intelligent auto-hiding

Enforce `OpenCultTheme` (both **Daylight** and **Obsidian** color tokens, zero hardcoded `Color(0x...)`), `OpenCultMotion`, `MICROENGINEERING.md`, `>= 48.dp` touch targets, and zero single-line truncation (`INV-10..INV-13`, `INV-18..INV-20`, `INV-39`, `INV-41`):
1. **Onboarding Page 2 ("Permissions"):** Render the **Samsung Health** card beside **Bluetooth** and **Health Connect**. Tapping **Connect Samsung Health** invokes `HealthDataStore.requestPermissions(permSet, activity)` directly to launch Samsung Health's native consent UI (plus `ResolvablePlatformException.resolve(activity)` fallback). Show plain copy disclosing that Samsung Health and Health Connect exchange data **only** for the single Primary Member, and adapt displayed parameter scope via `SamsungHealthCapabilityCoordinator` (auto-hiding Pro lines when `"Cult Smart Scale"` is selected/paired).
2. **Settings (`ProfilesScreen.kt`):** Provide `"Connected Health Apps"` housing **Samsung Health** and **Google Health Connect**, displaying clear primary-owner attribution (`"Active for Primary Member: <Name>"`), single-primary selector toggle per member (atomically moving primary ownership), scale-adapted parameter preview (auto-hiding Pro entries under `STANDARD`), **Manage Access**, and Primary-only **Sync Past Readings** backfill button.
3. **Full Parameter Visibility (`HomeScreen`, `MeasurementDetailScreen`, `BodyMapScreen`, `ReportsScreen`):** Ensure all `25` parameters on **Cult Smart Scale** (`STANDARD`) and all `56/57+` (`M-01..M-75` Pro visible set) parameters on **Cult Smart Scale Pro** (`PRO`) appear clearly, trend smoothly, and keep raw `M-XX`, `ErrorCode`, and debug controls restricted behind the 7-tap About gesture inside `InspectorScreen`.

## Phase 6: Catastrophic leak suite, error simulation tests, and UI gates (`INV-42..INV-48`)

Implement `FakeSamsungHealthPlatformClient` with `enum class SimulatedSamsungHealthFault` inside `:core:samsunghealth` test sources and make EVERY test pass under `./gradlew testDebugUnitTest`:

1. **`PrimaryMemberIsolationLeakTest` (zero-leak guarantee across BOTH Health Connect & Samsung Health):**
   - Adding or editing members to `isPrimaryHcUser = true` clears every sibling row atomically in Room; concurrent dual-primary states pulled from Supabase coerce deterministically to a single primary owner.
   - Weigh-ins committed for a Secondary Member (`isPrimaryHcUser == false`) succeed in Room + Supabase while triggering `0` Health Connect inserts and `0` Samsung Health inserts.
   - Cold-start household test: when Member #1 (`Primary`) has a baseline and Member #2 (`Secondary`) has `null` baseline yet steps on at matching weight, `HouseholdMatcher` emits `Ambiguous` (`pending_review`) and performs `0` automatic Health Connect or Samsung Health writes until confirmed.
   - Zero-primary household poll (`pollAndImportExternalWeights` and `pullExternalBodyCompositionChanges`) executes `0` platform reads and `0` Room imports.
   - Active Secondary Member dashboard/analytics/passive-BLE checks perform `0` Health Connect and `0` Samsung Health reads (`DailyHealthContext` & `RecoveryHealthContext` stay empty/null with private notice).
   - Reassigning a measurement from Primary A to Secondary B (`INV-05`) deletes A's records from BOTH Health Connect and Samsung Health and writes `0` records for B.
   - Queued `SamsungHealthRetryWorker` job waking after primary ownership moved from A to B aborts retry and purges A's stale record instead of writing.
2. **`SamsungHealthMapperAndRetentionTest`:**
   - Verifies all `11` writable `BodyCompositionType` fields + independent `HeartRateType.HEART_RATE` request; verifies `BODY_MASS_INDEX` omitted outbound.
   - Verifies socks-on (`ANTHROPOMETRIC_ESTIMATE`) omits every BIA and BMR field, exporting `WEIGHT`, `HEIGHT`, and `HEART_RATE` only.
   - Verifies all `25` **Cult Smart Scale** parameters compute and pass `ScaleCapabilityMode.STANDARD` filter, and all `56/57+` **Cult Smart Scale Pro** parameters (including `M-62..M-75`: `Health Evaluation`, `DCI`, `Standard Weight`, `WHR`, and all `10` segmental ratio `%` metrics) compute and pass `ScaleCapabilityMode.PRO` filter while staying hidden under `STANDARD`.
3. **`SamsungHealthErrorSimulationTest`:**
   - Fault-injects all `19` `ErrorCode` values (`1000..1002`, `2000` partial grant, `2001`, `2003`, `2005`, `3000..3003`, `9000..9003`, `9004..9007` with `WorkManagerTestInitHelper` backoff + idempotent convergence).
4. **`SamsungHealthCapabilityAndDedupTest`:**
   - Tests switching `Cult Smart Scale` to `Cult Smart Scale Pro` (auto-hide toggle + permission scope refresh), tombstone delete (`INV-16`), self-`appId` echo prevention, and wearable recovery deduplication (`IoU >= 0.65`, `max(steps)`).
5. **`OpenCultDatabaseMigrationTest` & Compose Dual-Theme Tests:**
   - Runs Room `MigrationTestHelper` (`1.json` through `2.json`) with zero data loss.
   - Runs **Daylight** and **Obsidian** Compose tests across `360dp @ 1.5x` fontScale and `320dp` width (`>= 48.dp` hitboxes, `0` ellipsis clipping, `ANIMATOR_DURATION_SCALE == 0` parity, zero developer identifiers leaked).

## Phase 7: Living governance update and Ralph-loop verification gate

Execute this Ralph loop until every check returns exit code `0`:
1. Append `INV-42..INV-48` to `INVARIANTS.md` (strict single-primary Health Connect + Samsung Health read/write isolation, cold-start household ambiguity safety, full 25/57+ metric retention with Standard auto-hiding, raw-only BIA write integrity, dual `sdkEnabled`/`sdkStub` compilation, `ERR_ACCESS_CONTROL` read+HC fallback, and `Migration(1, 2)` durability). Append any discovered bugs to `HALL_OF_SHAME.md` (`SHAME-033+`), and update `MICROENGINEERING.md` / `MOTIONENGINEERING.md` where visual cards or motion changed.
2. Run full Gradle + Android CLI checks on Windows PowerShell:
   `.\gradlew.bat testDebugUnitTest :app:assembleDebug :app:lintDebug :app:analyzeReleaseR8Config --no-daemon`
   When release signing credentials are present, run `.\gradlew.bat :app:assembleRelease :app:bundleRelease --no-daemon` plus `aapt2 dump permissions` and `apksigner verify --print-certs`.
   Run `git status --short` and `git diff --cached --name-only` confirming zero `.aar`, `.apk`, `.env`, keystore, or `Both/` leaks.
3. When a physical Android device or emulator is attached via `adb`, install and launch `org.opencult.scale`, inspect `adb logcat -d` for `0` fatal crashes and `0` `SecurityException` errors, and state runtime IPC verification honestly (`PHYSICAL_SAMSUNG_VERIFIED` or `FAKE_SIMULATION_ONLY`).
4. Commit signed strictly by `Souvik Dey <imsovikde@gmail.com>` (`-S`, zero agent trailers), push cleanly to `origin/main`, and present explicit `Verified`, `Unverified`, and `Unknown` boundaries quoting exact exit codes and observed test counts.
