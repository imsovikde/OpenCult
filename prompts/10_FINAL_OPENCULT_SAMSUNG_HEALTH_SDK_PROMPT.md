# OpenCult Final Native Samsung Health Data SDK Integration & Dual-Scale Adaptation Prompt

Execute an autonomous end-to-end Android engineering build to integrate the **Samsung Health Data SDK (`com.samsung.android.sdk.health.data`, `v1.1.0`)** into OpenCult (`org.opencult.scale`). This task mandates deep SDK and platform reverse engineering using `reverse-engineer-anything` (`rea`), intelligent hardware detection and option auto-hiding between **Cult Smart Scale** (`4-electrode`) and **Cult Smart Scale Pro** (`8-electrode`), complete parameter routing across profile height plus all 61 body composition metrics (`M-01..M-61`) and 13 inbound Samsung Health types, native theme-consistent consent and settings UI across Daylight and Obsidian palettes, deterministic simulation across all 19 SDK error codes, Room `Migration(1, 2)`, cross-platform recovery deduplication, and continuous Ralph-loop verification across unit tests, Compose UI tests, Android CLI checks, lint, and R8 analysis.

Never declare completion while any unit test, Compose UI test, Room migration test, lint check, or R8 verification fails. If an external runtime asset is absent on the build host (proprietary `.aar` binary, Samsung Health Partner production write approval, or an attached physical Samsung device), implement and verify the entire module against both `sdkEnabled` and `sdkStub` build modes plus the simulation client, then state the exact external blocker with verbatim command output and exit codes.

## Pre-execution governance and verified codebase anchors

Before editing any Kotlin source, Gradle script, Room schema, or Markdown ledger, read and obey these documents in strict precedence order:
1. `AGENTS.md` (Global and project honesty contract: zero fabricated terminal output, zero confidence laundering, explicit `Verified`, `Unverified`, and `Unknown` boundaries)
2. `TRD.md` and `PRD.md`
3. `INVARIANTS.md` (`INV-01` through `INV-41`)
4. `HALL_OF_SHAME.md` (`SHAME-001` through `SHAME-032`)
5. `MICROENGINEERING.md`, `MOTIONENGINEERING.md`, and `DRD.md`

Observed workspace ground truth at prompt inception:
- `settings.gradle.kts` includes 15 modules: `:app`, 7 `:core:*` (`designsystem`, `bia`, `ble`, `audio`, `database`, `healthconnect`, `sync-supabase`), and 7 `:feature:*` (`onboarding`, `home`, `weighin`, `bodymap`, `reports`, `profiles`, `inspector`). Adding `:core:samsunghealth` yields 16 Gradle subprojects.
- `gradle/libs.versions.toml` pins `agp = "9.5.1"`, `kotlin = "2.4.21"`, `ksp = "2.3.14"`, `hilt = "2.60.1"`, `room = "2.8.4"`, `work = "2.11.1"`, `healthConnect = "1.1.0"`, `securityCrypto = "1.1.0"`, `robolectric = "4.18.1"`, `junit = "4.13.2"`, `truth = "1.4.5"`, and `turbine = "1.2.1"`. `gson` (`2.13.2`) is not yet defined in `gradle/libs.versions.toml`.
- `app/build.gradle.kts` configures `applicationId = "org.opencult.scale"`, `minSdk = 31`, `compileSdk = 36`, `targetSdk = 36`, `JavaVersion.VERSION_17`, debug `.debug` suffix, and release `isMinifyEnabled = true`, `isShrinkResources = true`.
- `BodyMetricsEngine.kt` (`core/bia`) emits all 61 metrics `M-01..M-61` across `ScaleTier` (`CULT_PRO_8E`, `CULT_PRO_FEET_ONLY`, `CULT_BF01_4E`, `MANUAL_OR_IMPORT`), annotated with `MetricProvenance` (`DIRECT_HARDWARE`, `DERIVED_8E_BIA`, `DERIVED_4E_BIA`, `ANTHROPOMETRIC_ESTIMATE`, `UNAVAILABLE_ON_TIER`) and `resolveScaleCapabilityMode()` / `filterForCapability()` in `BiaModels.kt`.
- `CultBleConstants.kt` restricts consumer scale names to `"Cult Smart Scale"` (`CULT_BF01_4E`), `"Cult Smart Scale Pro"` (`CULT_PRO_8E`), and `"Cult Smart Scale Pro (Foot Sensors)"` (`CULT_PRO_FEET_ONLY`).
- `OpenCultDatabase.kt` (`core/database`) sits at `version = 1`, `exportSchema = true`, 6 entities. `OpenCultRepository.kt` persists `MeasurementEntity.metricsJson` as `Json.encodeToString<Map<String, Double?>>` (`metric.id` keys) and `MeasurementEntity.provenanceJson` as `Json.encodeToString<Map<String, String>>` (`metric.provenance.name` values).
- `WeighInCommitCoordinator.kt` (`core/sync-supabase`) is the shared `Mutex`-guarded commit coordinator called by both `MainViewModel` background auto-commit and `WeighInViewModel`.

Non-negotiable honesty, binary hygiene, and data integrity contracts:
1. **Binary exclusion (`INV-15`):** Keep `Both/`, `.env*`, keystores, `.apk`, `.dex`, and `samsung-health-data-api*.aar` excluded in `.gitignore` (`GPL-3.0-or-later`). Add `core/samsunghealth/libs/*.aar` to `.gitignore` before placing any local SDK archive.
2. **Authentic partner and emulator constraints:** Official Samsung Health Data SDK (`v1.1.0`) supports `Data Read` locally under Samsung Health Developer Mode (enabled via 10 taps on Settings > About Samsung Health), while `Data Write` outside Developer Mode `Access Code` verification strictly requires an approved Samsung Health partnership bound to `packageName = "org.opencult.scale"` and its release APK `SHA-256` signature. Samsung Health Data SDK also rejects Android emulators at Binder connect time. Never bypass access controls, spoof signatures, or fake partner write verification.
3. **Strict raw sensor fidelity (zero fake BIA exports):** When raw scale impedance is missing or fails `INV-03` plausibility (`CULT_PRO_FEET_ONLY` or socks worn), `BodyMetricsEngine` labels composition metrics `MetricProvenance.ANTHROPOMETRIC_ESTIMATE`. When exporting that measurement to Samsung Health, omit every BIA field (`BODY_FAT`, `BODY_FAT_MASS`, `FAT_FREE`, `FAT_FREE_MASS`, `MUSCLE_MASS`, `SKELETAL_MUSCLE`, `SKELETAL_MUSCLE_MASS`, `TOTAL_BODY_WATER`, `BASAL_METABOLIC_RATE`) and transmit verified `WEIGHT` (`M-01`), `HEIGHT` (`P-01`), and hardware-captured `HEART_RATE` (`M-06`) only.
4. **Separate atomic `InsertDataRequest` writes:** Official Samsung Health SDK docs state that an `InsertDataRequest` iterates points sequentially and aborts every item if any item fails. Always execute `DataTypes.BODY_COMPOSITION` and `DataTypes.HEART_RATE` in separate `insertData` transactions with separate `SamsungHealthSyncLedgerEntity` rows so a revoked `HEART_RATE` permission cannot roll back body composition storage.
5. **Consumer-pure UI (`INV-41`):** Consumer UI shows plain names (`"Cult Smart Scale"`, `"Cult Smart Scale Pro"`, `"Samsung Health"`, `"Health Connect"`) using strictly `OpenCultTheme` Daylight and Obsidian tokens. Keep `M-XX` IDs, `ErrorCode` numbers, Binder status, and debug error simulation strictly inside the 7-tap About inspector screen.

## Phase 0: Understanding and executing REA (`reverse-engineer-anything`) at full depth

Read `reverse-engineer-anything` `SKILL.md` and `references/android-applications.md` completely before calling any analysis tool. Understand REA's operating model first so zero tool calls fail or misattribute findings:
- **Content-addressed Evidence store:** Every REA tool returns an Evidence record (`ev_<64hex>`) tagged by authority (`shipped-artifact`, `controlled-replay`, `analyst-inference`) and confidence (`observed`, `derived`, `inferred`). Never drop limitations or treat static decompilation as runtime execution.
- **Strict archive vs Android APK tool routing:** Archive and `.aar` inspection runs through `open_binary` + `inspect_artifact` + `extract_artifact` + `close_binary`. Android APK inspection (`inspect_android_package`, `search_android_classes`, `inspect_android_class`, `inspect_android_method`, `trace_android_references`) takes its own local `.apk` file path and explicit selectors (using `REA_JADX_MCP_JAR` and `JAVA_HOME` JDK 17+); never open a native Ghidra/Hopper session before inspecting an APK, and never pass an `.aar` directly to `inspect_android_package`.
- **Summary-first view paging:** Whenever `inspect_artifact` or `inspect_android_package` returns `normalized_result.parent_evidence_id`, page large manifests or inventories through `inspect_analysis_view` instead of repeating heavy calls. Always pass absolute paths (relative paths are rejected).

### Step 0A: Session probe and device discovery

Execute these two non-mutating probes first:
1. Call `binary_session({})` to inspect active tool availability and provider bindings.
2. Call `list_adb_devices({})` to inspect attached Android targets and verify whether a `physical` Samsung handset is connected (do not test Samsung Health Binder IPC against an emulator).

### Step 0B: Full bytecode and AIDL dissection of `samsung-health-data-api*.aar`

Search `core/samsunghealth/libs/` and `$env:USERPROFILE\Downloads` for `samsung-health-data-api*.aar`. When present:
1. Open the `.aar` ZIP container: `open_binary({ "path": "<abs_path>/samsung-health-data-api-1.1.0.aar" })`.
2. Index archive members: `inspect_artifact({ "detail": "summary", "integrity_policy": "fail" })` and materialize files into REA's managed temporary directory via `extract_artifact({ "integrity_policy": "fail" })`.
3. Dissect EVERY extracted component (`AndroidManifest.xml`, `aidl/`, `proguard.txt`, and `classes.jar` via JDK `javap -p -c` / JADX headless inspection) to extract verified contracts for:
   - Every `const val` integer inside `com.samsung.android.sdk.health.data.error.ErrorCode` (confirming `1000..1002`, `2000..2005`, `3000..3003`, `9000..9007`, and any extra `v1.1.0` codes).
   - Exact method signatures on `Device`, `Device.AccessoryBuilder` (verifying exact setter names for device name, model, manufacturer, and `AccessoryType.WEIGHT_SCALE`), `DeviceGroup`, `DeviceRegistrationRequest.registerDevice`, `HealthDataPoint.Builder`, `InsertDataRequest`, `UpdateDataRequest`, `DeleteDataRequest`, `ChangedDataRequest`, and `AssociatedReadRequest`.
   - Exact Binder/AIDL client stub package (`com.samsung.android.sdk.health.data.internal.*`), bound service action targeting `com.sec.android.app.shealth`, minimum supported platform `versionCode`, emulator rejection predicate, and `ResolvablePlatformException.resolve(activity)` resolution Intent payload.
   - Exact client-side field validation bounds inside `DataType.BodyCompositionType` and `DataType.HeartRateType`, including exact handling of `SKELETAL_MUSCLE` vs `MUSCLE_MASS` vs `FAT_FREE`.
   - Exact `proguard.txt` keep directives needed for R8 shrink parity.
4. Close cleanly when done: `close_binary({ "overwrite": false })`.

### Step 0C: Platform interoperability dissection of `com.sec.android.app.shealth` over ADB

When `list_adb_devices({})` reports an attached physical Samsung phone:
1. Verify installed package metadata without modifying device state:
   - `list_adb_packages({ "serial": "<serial>", "scope": "all" })`
   - `inspect_adb_package({ "serial": "<serial>", "package": "com.sec.android.app.shealth" })`
2. Pull base and split APKs into an untracked folder outside the repository:
   - `pull_adb_package({ "serial": "<serial>", "package": "com.sec.android.app.shealth", "output_directory": "<temp_dir>/shealth" })`
3. Parse manifest declarations using `inspect_android_package({ "path": "<temp_dir>/shealth/com.sec.android.app.shealth/base.apk", "detail": "summary" })` and page retained manifest text with:
   ```json
   {
     "source": { "kind": "retained-evidence", "evidence_id": "<parent_evidence_id>" },
     "view": { "kind": "android", "facet": "manifest", "offset": 0, "limit": 16384 }
   }
   ```
   Verify exported Binder service components, permission enforcement attributes, and Health Connect metadata declarations.
4. Run targeted symbol discovery with `search_android_classes({ "path": "<base_apk>", "query": "<term>" })` across `"BodyComposition"`, `"AccessControl"`, `"DeveloperMode"`, `"Accessory"`, `"HealthConnect"`, `"DataService"`, and `"ErrorCode"`, then trace incoming callers via `trace_android_references` and decompile exact overload indices with `inspect_android_class` and `inspect_android_method` (`class_name`, `method_name`, `overload_index`) to establish four verified platform facts:
   - **Critical ambiguity check (`SKELETAL_MUSCLE`):** Official API documentation states `SKELETAL_MUSCLE` is *"total mass of skeletal muscle divided by the total muscle mass multiplied by 100"*, while `MUSCLE_MASS` is *"total muscle mass divided by the total body mass multiplied by 100"*. Inspect `com.sec.android.app.shealth` server storage/UI code to confirm whether Samsung Health interprets incoming `SKELETAL_MUSCLE` as `% of weightKg` (`M-30`) or `% of total muscle mass` (`M-29 / M-32 * 100`), or computes ratio derivation internally.
   - **Health Connect import filtering inside Samsung Health:** Inspect Samsung Health's Health Connect sync handler to confirm exact record filtering (why `WeightRecord` and `BodyFatRecord` mirror into Samsung Health while `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, and `BasalMetabolicRateRecord` are ignored by Health Connect import).
   - **Access control & Developer Mode gate:** Trace exact `ERR_ACCESS_CONTROL` (`2003`) package/signature verification and Developer Mode `Access Code` bypass so `AuthorizationException` UI guidance reflects real platform rules.
   - **Live IPC verification:** Run `read_adb_logcat({ "serial": "<serial>", "buffer": "main", "count": 500 })` during test weigh-in writes and link static class findings with runtime traces via `correlate_static_and_runtime`.

### Step 0D: Residual unknowns and closure ledger

If no `.aar` or physical Samsung phone is connected on the host, invoke `record_unknown(...)` (`domain = "samsung-health-ipc"`, naming concrete `recommended_probes`). When artifacts exist, verify closure via `verify_unknown_resolution`, `build_reconstruction_obligation_ledger`, and `evaluate_reconstruction_coverage`. Store non-proprietary findings in `docs/SAMSUNG_HEALTH_REA_REPORT.md` (zero copyrighted source dumps or secrets).

## Phase 1: Intelligent scale detection, option auto-hiding, and complete metric routing

### Automatic hardware capability coordinator (`SamsungHealthCapabilityCoordinator`)

Implement a `@Singleton` reactive coordinator fusing:
- `MainViewModel.capabilityMode` (`ScaleCapabilityMode.STANDARD` vs `ScaleCapabilityMode.PRO`)
- Live BLE session `WeighInSessionSnapshot.detectedTier` and `effectiveTier`
- Paired `ScaleDeviceEntity` inventory in Room
- Primary member flag (`HouseholdProfileEntity.isPrimaryHcUser`)
- Granted Samsung Health permissions and `SamsungHealthWriteAccessState` (`UNKNOWN`, `GRANTED`, `CONSENT_MISSING`, `WRITE_APPROVAL_REQUIRED`, `BLOCKED`)

Automatic scale behaviors (zero manual toggles required):
1. **Standard Scale Mode (`Cult Smart Scale`, `CULT_BF01_4E`, `ScaleCapabilityMode.STANDARD`):**
   - Registers device attribution strictly under `"Cult Smart Scale"` (`4-electrode`).
   - **Auto-hides Pro options across Samsung Health UI:** Automatically removes every `isProOnly = true` and `standardConsumerVisible = false` row (`M-05`, `M-08`, `M-09..M-11`, `M-24..M-28`, `M-35`, `M-46..M-56`), segmental limb/trunk breakdowns, and handle-electrode badges from Onboarding copy, Profiles Samsung Health card, and Measurement Detail sync drawer.
   - Requests and displays Standard whole-body permission scopes cleanly (`Body Composition` write/read, `Heart Rate` write/read when hardware HR captured, plus activity/sleep context).
2. **Pro Scale Mode (`Cult Smart Scale Pro`, `CULT_PRO_8E`, `ScaleCapabilityMode.PRO`):**
   - Automatically elevates device registration to `"Cult Smart Scale Pro"` (`8-electrode`).
   - Automatically reveals full Pro capability summaries distinguishing native Samsung Health sync (12 `BodyCompositionType` fields + `Heart Rate`), Health Connect sync (8 schemas including `BoneMassRecord`), and OpenCult full-body storage (61 metrics including 5-segment muscle/fat, ECW/ICW cellular water, Cole modeling, and bilateral symmetry).
   - **Automatic permission refresh on hardware upgrade:** When a user pairs or steps onto a `Cult Smart Scale Pro` after starting with a `Cult Smart Scale`, `SamsungHealthCapabilityCoordinator` re-evaluates `getGrantedPermissions(requiredPermissionsFor(ScaleTier.CULT_PRO_8E))` immediately and surfaces any ungranted scopes without forcing Settings digging.
3. **Color & Accessibility Adaptation (`OpenCultTheme`):**
   - Bind every status chip, progress indicator, and sync icon strictly to `OpenCultTheme.colors` tokens (`brandCobalt`, `bentoSageSurface`, `bentoSageMuted`, `bentoPeachSurface`, `bentoPeachFlame`, `coralAlert`, `textPrimary`, `textSecondary`) across both **Daylight** and **Obsidian** themes with zero hardcoded `Color(0x...)` literals (`INV-10`).

### Exact Samsung Health permission sets (`Permission`)

Define typed builders inside `SamsungHealthPermissions.kt`:
- **Scale Outbound Permissions:**
  - `Permission.of(DataTypes.BODY_COMPOSITION, AccessType.WRITE)`
  - `Permission.of(DataTypes.HEART_RATE, AccessType.WRITE)`
- **Core Inbound Sync & Recovery Permissions:**
  - `Permission.of(DataTypes.BODY_COMPOSITION, AccessType.READ)`
  - `Permission.of(DataTypes.HEART_RATE, AccessType.READ)`
  - `Permission.of(DataTypes.STEPS, AccessType.READ)`
  - `Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ)`
  - `Permission.of(DataTypes.SLEEP, AccessType.READ)`
  - `Permission.of(DataTypes.EXERCISE, AccessType.READ)`
  - `Permission.of(DataTypes.USER_PROFILE, AccessType.READ)`
  - `Permission.of(DataTypes.ENERGY_SCORE, AccessType.READ)`
  - `Permission.of(DataTypes.BLOOD_OXYGEN, AccessType.READ)`
  - `Permission.of(DataTypes.SKIN_TEMPERATURE, AccessType.READ)`
- **Optional Supplementary Context Permissions (never block core onboarding if declined/unsupported):**
  - `Permission.of(DataTypes.WATER_INTAKE, AccessType.READ)`
  - `Permission.of(DataTypes.BLOOD_PRESSURE, AccessType.READ)`
  - `Permission.of(DataTypes.FLOORS_CLIMBED, AccessType.READ)`

### Complete 62-row parameter table: anthropometry plus all 61 metrics (`M-01..M-61`)

Every single OpenCult parameter MUST map explicitly without collapsing any row:

| Code | OpenCult Key | Consumer Label (Unit) | 4E (`CS-BF01`) | 8E (`Cult Pro`) | Auto-Hide Std? | Samsung Health Target (`DataType`, Field, Kotlin Type, Bounds) | Health Connect Record | Provenance Guard & Notes |
|---|---|---|---|---|---|---|---|---|
| `P-01` | `profile.heightCm` | Height (`cm`) | Yes | Yes | No | `BodyCompositionType.HEIGHT` (`Float`, `20f..300f`, opt) | `HeightRecord` | Updates SH user profile height when changed. |
| `M-01` | `weight_kg` | Weight (`kg`) | Yes | Yes | No | `BodyCompositionType.WEIGHT` (`Float`, `2f..500f`, mand) | `WeightRecord` | Mandatory root field; updates SH profile weight. |
| `M-02` | `bmi` | Body Mass Index (`kg/m2`) | Yes | Yes | No | `BodyCompositionType.BODY_MASS_INDEX` (`Float`, `0f..90f`, read-only) | None | Do NOT set on insert (ignored per SH docs); read inbound. |
| `M-03` | `who_bmi_category` | Body Mass Category | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-04` | `ideal_weight_kg` | Healthy Ideal Weight (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-05` | `weight_delta_to_target_kg` | Weight Difference to Goal (`kg`) | Internal | Yes | Yes | None | None | `standardConsumerVisible = false`; hidden in Std. |
| `M-06` | `heart_rate_bpm` | Heart Rate (Pulse) (`bpm`) | Yes (HR) | Yes (HR) | No | `DataTypes.HEART_RATE` / `HeartRateType.HEART_RATE` (`Float`, `0f..300f`) | `HeartRateRecord` | Separate atomic write when `heartRateBpm in 35..220`. |
| `M-07` | `cardiac_index_score` | Heart Health Score (`/100`) | Yes (HR) | Yes (HR) | No | None | None | OpenCult Room + Supabase only. |
| `M-08` | `impedance_50khz_ohm` | Whole-Body Resistance (`ohm`) | Internal | Yes | Yes | None | None | Raw impedance archived in Room + `raw_ble_packets`. |
| `M-09` | `impedance_high_ohm` | High-Frequency Resistance (`ohm`) | No | Yes | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-10` | `cole_r0_ohm` | Extracellular Resistance (`ohm`) | No | Yes | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-11` | `cole_rinf_ohm` | Intracellular Resistance (`ohm`) | No | Yes | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-12` | `body_fat_pct` | Body Fat Percentage (`%`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.BODY_FAT` (`Float`, `0f..100f`, opt) | `BodyFatRecord` | Omit if provenance is `ANTHROPOMETRIC_ESTIMATE`. |
| `M-13` | `fat_mass_kg` | Body Fat Mass (`kg`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.BODY_FAT_MASS` (`Float`, `2f..500f`, opt) | None | Requires verified BIA and value in `2f..500f`. |
| `M-14` | `fmi_kg_m2` | Fat Mass Index (`kg/m2`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-15` | `fat_free_mass_kg` | Fat-Free Body Mass (`kg`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.FAT_FREE_MASS` (`Float`, `2f..500f`) + `FAT_FREE` (`(M-15/M-01)*100f`, `0f..100f`) | `LeanBodyMassRecord` | Writes both mass (`kg`) and percentage (`FAT_FREE`) when BIA verified. |
| `M-16` | `ffmi_kg_m2` | Fat-Free Mass Index (`kg/m2`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-17` | `subcutaneous_fat_pct` | Subcutaneous Fat Percentage (`%`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-18` | `subcutaneous_fat_mass_kg` | Subcutaneous Fat Mass (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-19` | `visceral_fat_index` | Visceral Fat Level (`level`) | Yes | Yes | No | None | None | No SH `BodyCompositionType` field; OpenCult only. |
| `M-20` | `obesity_degree_pct` | Obesity Degree (`%`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-21` | `tbw_pct` | Total Body Water Percentage (`%`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only (SH accepts liters). |
| `M-22` | `tbw_kg` | Total Body Water Mass (`kg`) | Yes | Yes | No | None | `BodyWaterMassRecord` | Written to Health Connect (`kg`); see `M-23` for SH (`L`). |
| `M-23` | `tbw_liters` | Total Body Water Volume (`L`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.TOTAL_BODY_WATER` (`Float`, `2f..500f`, liters) | None | Write exact liter volume when BIA verified and in `2f..500f`. |
| `M-24` | `ecw_liters` | Extracellular Water (`L`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-25` | `ecw_pct` | Extracellular Water Percentage (`%`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-26` | `icw_liters` | Intracellular Water (`L`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-27` | `icw_pct` | Intracellular Water Percentage (`%`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-28` | `ecw_tbw_ratio` | Water Fluid Balance Ratio (`ratio`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-29` | `skeletal_muscle_mass_kg` | Skeletal Muscle Mass (`kg`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.SKELETAL_MUSCLE_MASS` (`Float`, `2f..500f`, opt) | None | Requires verified BIA and value in `2f..500f`. |
| `M-30` | `skeletal_muscle_pct` | Skeletal Muscle Percentage (`%`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.SKELETAL_MUSCLE` (`Float`, `0f..100f`, opt) | None | Set exact formula verified in Step 0C against `com.sec.android.app.shealth`. |
| `M-31` | `smi_kg_m2` | Skeletal Muscle Index (`kg/m2`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-32` | `muscle_mass_kg` | Total Muscle Mass (`kg`) | Yes | Yes | No | None | None | Feeds `M-33` (`MUSCLE_MASS` `%`); stored in OpenCult. |
| `M-33` | `muscle_rate_pct` | Total Muscle Percentage (`%`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.MUSCLE_MASS` (`Float`, `10f..99f`, `(M-32/M-01)*100f`) | None | Requires verified BIA and value in `10f..99f`. |
| `M-34` | `muscle_to_fat_ratio` | Muscle-to-Fat Ratio (`ratio`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-35` | `bcm_kg` | Body Cell Mass (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-36` | `bone_mass_kg` | Bone Mass (`kg`) | Yes | Yes | No | None (unsupported by SH) | `BoneMassRecord` | Exported to Health Connect + OpenCult Room + Supabase. |
| `M-37` | `bone_mineral_pct` | Bone Mass Percentage (`%`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-38` | `protein_mass_kg` | Protein Mass (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-39` | `protein_pct` | Protein Percentage (`%`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-40` | `mineral_mass_kg` | Mineral Mass (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-41` | `bmr_kcal` | Basal Metabolic Rate (`kcal/day`) | Yes (BIA) | Yes (BIA) | No | `BodyCompositionType.BASAL_METABOLIC_RATE` (`Int`, `100..12000`, opt) | `BasalMetabolicRateRecord` | Omit if provenance is `ANTHROPOMETRIC_ESTIMATE` or outside bounds. |
| `M-42` | `tdee_sedentary_kcal` | Resting Daily Calories (`kcal/day`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-43` | `tdee_kcal` | Active Daily Calories (`kcal/day`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-44` | `metabolic_age_years` | Metabolic Body Age (`years`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-45` | `composite_score` | Overall Body Score (`/100`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-46` | `left_arm_muscle_kg` | Left Arm Muscle (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-47` | `right_arm_muscle_kg` | Right Arm Muscle (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-48` | `trunk_muscle_kg` | Trunk Muscle (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-49` | `left_leg_muscle_kg` | Left Leg Muscle (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-50` | `right_leg_muscle_kg` | Right Leg Muscle (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-51` | `left_arm_fat_kg` | Left Arm Fat (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-52` | `right_arm_fat_kg` | Right Arm Fat (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-53` | `trunk_fat_kg` | Trunk Fat (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-54` | `left_leg_fat_kg` | Left Leg Fat (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-55` | `right_leg_fat_kg` | Right Leg Fat (`kg`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-56` | `bilateral_muscle_symmetry_idx` | Bilateral Muscle Symmetry (`% gap`) | No | Yes (8E) | Yes | None | None | `isProOnly = true`; OpenCult only. |
| `M-57` | `weight_control_kg` | Weight Control (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-58` | `fat_control_kg` | Fat Control (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-59` | `muscle_control_kg` | Muscle Control (`kg`) | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-60` | `body_type_code` | Body Type | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |
| `M-61` | `fat_grade` | Fat Grade | Yes | Yes | No | None | None | OpenCult Room + Supabase only. |

### Inbound Samsung Health read types (`DataTypes`)

Read and fuse all 13 Samsung Health readable types when consented:

| `DataTypes.*` | SDK Read Operation | Extracted Fields | OpenCult Target & Deduplication Rule |
|---|---|---|---|
| `USER_PROFILE` | `readDataRequestBuilder` | `GENDER`, `DATE_OF_BIRTH`, `HEIGHT`, `WEIGHT`, `NICKNAME` | Onboarding / Add Member 1-tap prefill for blank fields only. |
| `BODY_COMPOSITION` | `changedDataRequestBuilder` (`readChanges`) | `WEIGHT`, `BODY_FAT`, `BODY_MASS_INDEX`, `SKELETAL_MUSCLE`, `TOTAL_BODY_WATER`, `BASAL_METABOLIC_RATE` | Saves `source = "samsung_health_import"`; skips records where `dataSource.appId == context.packageName`; dedups within +/- 60s and +/- 0.05 kg against `health_connect_import`. |
| `HEART_RATE` | `readData` / `readChanges` | `HeartRateType.HEART_RATE` | Resting morning pulse baseline fallback when HC RHR missing; skip self `appId`. |
| `STEPS` | `aggregateData` (`TOTAL`) | Step count per local date | Fuses daily steps via `max(healthConnectSteps, samsungHealthSteps)` without summing. |
| `ACTIVITY_SUMMARY` | `aggregateData` | Total active time, active calories, total calories, distance | Populates `DailyHealthContext` when HC calorie sums are missing. |
| `SLEEP` | `readData` / `readChanges` | Start/end instants plus stages (`AWAKE`, `LIGHT`, `DEEP`, `REM`) | Merged into `RecoveryHealthContext`; dedups against HC `SleepSessionRecord` when window `IoU >= 0.65`. |
| `BLOOD_OXYGEN` | `SLEEP.associatedReadRequestBuilder` (`readAssociatedData`) | `BloodOxygenType.OXYGEN_SATURATION` | Sleep nightly SpO2 average displayed in Recovery Breakdown modal. |
| `SKIN_TEMPERATURE` | `SLEEP.associatedReadRequestBuilder` (`readAssociatedData`) | `SkinTemperatureType.SKIN_TEMPERATURE` | Sleep nighttime skin temperature delta in Recovery Breakdown modal. |
| `EXERCISE` | `readData` | Workout type, timestamps, duration | Merged into `workoutsLast48h`; dedups against HC `ExerciseSessionRecord` by `IoU >= 0.65`. |
| `ENERGY_SCORE` | `readDataRequestBuilder` (LocalDate) | Galaxy readiness score and contributors | Shown alongside OpenCult readiness score as attributed reference without altering weights. |
| `WATER_INTAKE` | `readData` / `aggregateData` | `WaterIntakeType.AMOUNT` (`mL`) | Daily fluid intake context beside `M-23` TBW card. |
| `BLOOD_PRESSURE` | `readData` | Systolic, diastolic, pulse | Optional cardiovascular badge inside Recovery sheet when granted. |
| `FLOORS_CLIMBED` | `readData` | Floors count | Daily elevation note on Recovery Breakdown when granted. |

## Phase 2: Gradle module setup (`sdkEnabled` vs `sdkStub`), manifest, and R8 hygiene

Create library module `:core:samsunghealth` so OpenCult compiles cleanly everywhere without checking Samsung proprietary `.aar` binaries into Git:

1. **`gradle/libs.versions.toml`:**
   Add `gson = "2.13.2"`, `gson = { group = "com.google.code.gson", name = "gson", version.ref = "gson" }`, and `kotlin-parcelize = { id = "org.jetbrains.kotlin.plugin.parcelize", version.ref = "kotlin" }`.
2. **`.gitignore`:**
   Append `core/samsunghealth/libs/*.aar` and track `core/samsunghealth/libs/README.md` describing where developers drop `samsung-health-data-api-*.aar` locally.
3. **`settings.gradle.kts`:**
   Include `":core:samsunghealth"`.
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
5. **Manifest queries (`app/src/main/AndroidManifest.xml` & `core/samsunghealth/src/main/AndroidManifest.xml`):**
   Add inside `<queries>`:
   ```xml
   <package android:name="com.sec.android.app.shealth" />
   ```
   Add zero dangerous OS permissions so release manifest hygiene (`INV-24`) holds cleanly.
6. **R8 rules (`core/samsunghealth/consumer-rules.pro`):**
   Keep only verified `com.samsung.android.sdk.health.data.**` AIDL/Parcelable/Gson targets observed in Phase 0 `proguard.txt`. Keep zero wildcard rules over `org.opencult.scale.**` (`INV-28`).
7. **GitHub Actions workflow (`android-intelligent-release.yml`):**
   Add an optional step decoding `${{ secrets.SAMSUNG_HEALTH_SDK_AAR_BASE64 }}` to `core/samsunghealth/libs/${{ secrets.SAMSUNG_HEALTH_SDK_AAR_FILENAME }}` when present so private CI releases embed the real `.aar`, while public PR runs pass under `sdkStub`.

## Phase 3: Verified Kotlin contracts, SDK gateway, error translator, and coordination

### Validated field mapper contract (`SamsungHealthBodyCompositionMapper.kt`)

Implement exact Kotlin validation matching `OpenCultRepository.kt` JSON serialization and official `v1.1.0` Samsung Health field specifications:

```kotlin
object SamsungHealthBodyCompositionMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun mapOutbound(
        measurement: MeasurementEntity,
        profile: HouseholdProfileEntity,
        scaleModelName: String,
    ): SamsungHealthOutboundPayload? {
        if (measurement.source == "samsung_health_import" || measurement.source == "health_connect_import") return null
        if (measurement.assignmentState != "confirmed" || measurement.deletedAtMs != null) return null

        val weightKg = measurement.weightKg.toFloat()
        if (!weightKg.isFinite() || weightKg !in 2f..500f) return null

        val metrics = json.decodeFromString<Map<String, Double?>>(measurement.metricsJson)
        val provenance = json.decodeFromString<Map<String, String>>(measurement.provenanceJson)
        val bfProvenance = provenance["body_fat_pct"]
        val hasMeasuredBia = bfProvenance == MetricProvenance.DERIVED_8E_BIA.name ||
            bfProvenance == MetricProvenance.DERIVED_4E_BIA.name

        fun floatInRange(key: String, min: Float, max: Float): Float? {
            if (!hasMeasuredBia) return null
            val v = metrics[key]?.toFloat() ?: return null
            return v.takeIf { it.isFinite() && it in min..max }
        }

        val heightCm = profile.heightCm.toFloat().takeIf { it.isFinite() && it in 20f..300f }
        val fatFreeMassKg = floatInRange("fat_free_mass_kg", 2f, 500f)
        val fatFreePct = fatFreeMassKg?.let { ((it / weightKg) * 100f).takeIf { p -> p in 0f..100f } }
        val totalMuscleKg = floatInRange("muscle_mass_kg", 0.5f, 300f)
        val musclePct = totalMuscleKg?.let { ((it / weightKg) * 100f).takeIf { p -> p in 10f..99f } }
            ?: floatInRange("muscle_rate_pct", 10f, 99f)
        val smmKg = floatInRange("skeletal_muscle_mass_kg", 2f, 500f)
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
            bodyFatPct = floatInRange("body_fat_pct", 0f, 100f),
            bodyFatMassKg = floatInRange("fat_mass_kg", 2f, 500f),
            fatFreePct = fatFreePct,
            fatFreeMassKg = fatFreeMassKg,
            muscleMassPct = musclePct,
            skeletalMusclePct = /* lock exact verified formula from Step 0C */,
            skeletalMuscleMassKg = smmKg,
            totalBodyWaterLiters = floatInRange("tbw_liters", 2f, 500f),
            basalMetabolicRateKcal = bmrKcal,
            heartRateBpm = heartRate,
        )
    }
}
```

In `SamsungHealthSdkPlatformClient.kt` (`src/sdkEnabled/kotlin`), construct two separate requests inside `Dispatchers.IO`:
1. Build `HealthDataPoint.builder()` with `setStartTime(instant)`, `setEndTime(instant)`, `setZoneOffset(zoneOffset)`, `setDeviceId(registeredDeviceId)`, `setClientDataId(payload.bodyCompClientId)`, attach each non-null `DataType.BodyCompositionType.*` field (`WEIGHT`, `HEIGHT`, `BODY_FAT`, `BODY_FAT_MASS`, `FAT_FREE`, `FAT_FREE_MASS`, `MUSCLE_MASS`, `SKELETAL_MUSCLE`, `SKELETAL_MUSCLE_MASS`, `TOTAL_BODY_WATER`, `BASAL_METABOLIC_RATE`), omit `BODY_MASS_INDEX`, and call `healthDataStore.insertData(DataTypes.BODY_COMPOSITION.insertDataRequestBuilder.addData(point).build())`.
2. When `payload.heartRateBpm != null` and `HEART_RATE` write is granted, construct a second independent `HealthDataPoint` with `setClientDataId(payload.heartRateClientId)`, `addFieldData(DataType.HeartRateType.HEART_RATE, hr)`, and execute `healthDataStore.insertData(...)` independently.

### Device registration (`DeviceManager`)

Register logical scale accessories without exposing raw BLE MAC strings:
- Compute `seedHash = sha256("${accountId}:${modelTier}:${normalizedMacOrUuid}")`.
- Query `deviceManager.getDevices(DeviceGroup.ACCESSORY)` first; if unregistered, construct `Device.accessoryBuilder().addType(AccessoryType.WEIGHT_SCALE)` (adding verified name/model/manufacturer setters from Step 0B) and call `deviceManager.registerDevice(DeviceRegistrationRequest.registerDevice(device, seedHash))`.
- Persist the returned Samsung `deviceId` in `SecureVault` keyed by `accountId` and `modelTier` so `"Cult Smart Scale"` and `"Cult Smart Scale Pro"` maintain separate hardware attribution inside Samsung Health!

### Exhaustive 19-code SDK exception and recovery matrix

Translate every `HealthDataException` inside `SamsungHealthErrorTranslator` (`src/main/kotlin`):

| Exception Subclass | `ErrorCode` Constant (`Int`) | Category | Auto-Retry? | Handling & Consumer State Transition |
|---|---|---|---|---|
| `InvalidRequestException` | `ERR_INVALID_UID` (`1000`) | `INVALID_REQUEST` | No | Mark ledger `"failed"` with `error_code = 1000`; drop stale cached `shd_uid`. |
| `InvalidRequestException` | `ERR_INVALID_INPUT` (`1001`) | `INVALID_REQUEST` | No | Log diagnostic details; mapper bounds guard should prevent occurrence in production. |
| `InvalidRequestException` | `ERR_INVALID_CALLER` (`1002`) | `INVALID_REQUEST` | No | Stop Binder transaction cleanly and surface terminal diagnostic state. |
| `AuthorizationException` | `ERR_NO_USER_PERMISSION` (`2000`) | `AUTHORIZATION` | No | Set `ConsentMissing`; UI offers 1-tap `Connect Samsung Health`. |
| `AuthorizationException` | `ERR_UNSUPPORTED_OPERATION` (`2001`) | `AUTHORIZATION` | No | Mark specific type unsupported while allowing other consented types to proceed. |
| `AuthorizationException` | `ERR_ACCESS_CONTROL` (`2003`) | `AUTHORIZATION` | No | Transition to `WRITE_APPROVAL_REQUIRED`, keep `Data Read` and Health Connect sync running, set ledger `"approval_required"`, never block Room save. |
| `AuthorizationException` | `ERR_CHILD_ACCOUNT_ACCESS` (`2005`) | `AUTHORIZATION` | No | Set `SamsungHealthAvailability.CHILD_ACCOUNT_BLOCKED`; disable automated writes cleanly. |
| `ResolvablePlatformException` | `ERR_PLATFORM_NOT_INSTALLED` (`3000`) | `RESOLVABLE_PLATFORM` | After resolution | Run `exception.resolve(activity)` or launch Play Store / Galaxy Store package `com.sec.android.app.shealth`. |
| `ResolvablePlatformException` | `ERR_OLD_VERSION_PLATFORM` (`3001`) | `RESOLVABLE_PLATFORM` | After update | Run `exception.resolve(activity)` to prompt Samsung Health app update (`6.30.2+`). |
| `ResolvablePlatformException` | `ERR_PLATFORM_DISABLED` (`3002`) | `RESOLVABLE_PLATFORM` | After enable | Run `exception.resolve(activity)` so user re-enables Samsung Health. |
| `ResolvablePlatformException` | `ERR_PLATFORM_NOT_INITIALIZED` (`3003`) | `RESOLVABLE_PLATFORM` | After setup | Run `exception.resolve(activity)` to let user accept Samsung Health terms. |
| `PlatformInternalException` | `ERR_DB_ERROR` (`9000`) | `PLATFORM_INTERNAL` | No | Record `"failed"` with `error_code = 9000`; keep Room row intact. |
| `PlatformInternalException` | `ERR_INVALID_ENCRYPTION_KEY` (`9001`) | `PLATFORM_INTERNAL` | No | Record `"failed"`; surface account re-sign-in tip. |
| `PlatformInternalException` | `ERR_OUT_OF_SPACE` (`9002`) | `PLATFORM_INTERNAL` | No | Record `"failed"`; surface device storage notice. |
| `PlatformInternalException` | `ERR_INTERNAL_ERROR` (`9003`) | `PLATFORM_INTERNAL` | No | Record `"failed"` directly per SDK spec (non-recoverable via blind retry). |
| `PlatformInternalException` | `ERR_CONNECTION_FAIL` (`9004`) | `PLATFORM_INTERNAL` | **Yes** | Set ledger `"retry_scheduled"` and enqueue `SamsungHealthRetryWorker` backoff! |
| `PlatformInternalException` | `ERR_INTERRUPTED` (`9005`) | `PLATFORM_INTERNAL` | **Yes** | Set `"retry_scheduled"` and re-enqueue idempotent retry via `client_data_id`. |
| `PlatformInternalException` | `ERR_CONNECTION_TIMEOUT` (`9006`) | `PLATFORM_INTERNAL` | **Yes** | Set `"retry_scheduled"` and re-enqueue `SamsungHealthRetryWorker`. |
| `PlatformInternalException` | `ERR_PLATFORM_DISCONNECTED` (`9007`) | `PLATFORM_INTERNAL` | **Yes** | Set `"retry_scheduled"` and refresh `HealthDataStore` instance on retry. |

### Coordinator, reassignment, tombstone deletes, and wearable recovery merger

1. Update `WeighInCommitCoordinator`:
   - Keep Room commit `< 50 ms` (`INV-06`).
   - Run `healthConnectGateway.syncMeasurement(...)` AND `samsungHealthGateway.syncMeasurement(...)` concurrently when `targetProfile.isPrimaryHcUser` is `true` and assignment is `"confirmed"`. Failures stay completely isolated per platform.
   - Update `resolveAmbiguousMember` (`INV-05`) and measurement soft-delete flows (`INV-16`) to execute `deleteSyncedRecordsForMeasurement(measurementId)` on BOTH `HealthConnectGateway` and `SamsungHealthGateway` before recalculating Member B metrics and conditionally re-exporting.
2. Implement `SamsungHealthRetryWorker` (`@HiltWorker`):
   - Runs via WorkManager exponential backoff across `sync_status = "retry_scheduled"` rows (max 5 attempts) without blocking interactive foreground threads.
3. Implement `RecoverySignalMerger`:
   - Deduplicate `SleepSession` and `ExerciseSession` intervals across Health Connect and Samsung Health using temporal `IoU >= 0.65`, retaining the richest session stages and sleep associates (`BLOOD_OXYGEN`, `SKIN_TEMPERATURE`).
   - Take `max(healthConnectSteps, samsungHealthSteps)` per calendar day and enforce dynamic `RecoveryScoreEngine` missing-signal honesty (`INV-40`).

## Phase 4: Room database migration (`version = 1` to `version = 2`)

Execute a lossless migration (never use `fallbackToDestructiveMigration()`):

1. Define `SamsungHealthSyncLedgerEntity` (`tableName = "samsung_health_sync_ledger"`) in `Entities.kt` (`16` columns):
   `id`, `account_id`, `measurement_id`, `shd_data_type`, `client_data_id`, `shd_uid`, `scale_model_name`, `provenance_mode`, `synced_fields_json`, `sync_status`, `error_code`, `last_error`, `attempt_count`, `synced_at_ms`, `updated_at_ms` with unique index on `(account_id, client_data_id)` and secondary indices on `(measurement_id)` and `(sync_status, updated_at_ms)`.
2. Define `SamsungHealthLedgerDao` in `Daos.kt` with reactive Flow queries (`observeForMeasurement`, `observeLatestSummary`) and WorkManager retry queries (`getRetryableRows`).
3. Increment `@Database(..., version = 2, exportSchema = true)` in `OpenCultDatabase.kt`, wire `MIGRATION_1_2` SQL `CREATE TABLE IF NOT EXISTS samsung_health_sync_ledger ...` + index DDL inside `DatabaseModule`, and generate/verify `core/database/schemas/org.opencult.scale.core.database.OpenCultDatabase/2.json`.

## Phase 5: Consumer-pure UI and live visual parity

Follow `OpenCultTheme`, `OpenCultMotion`, `MICROENGINEERING.md`, and `DRD.md` strictly:
1. **Onboarding Permissions Page (`OnboardingScreen.kt` + `MainActivity.kt`):**
   - Place the **Samsung Health** Bento card alongside **Bluetooth** and **Health Connect** in a responsive layout safe at `360dp @ 1.5x` fontScale and `320dp` width (`>= 48.dp` hitboxes, zero ellipsis truncation).
   - Tapping **Connect Samsung Health** invokes `HealthDataStore.requestPermissions(permSet, activity)` directly so Samsung Health's native consent UI opens immediately, with automatic `ResolvablePlatformException.resolve(activity)` and Play Store / Galaxy Store fallback.
   - Surface adaptive scope descriptions from `SamsungHealthCapabilityCoordinator` (auto-hiding Pro lines when `"Cult Smart Scale"` is selected/paired).
2. **Onboarding Anthropometry Prefill:**
   - Offer 1-tap `"Fill from Samsung Health"` using `DataTypes.USER_PROFILE` for blank fields only, with zero prefilled demo defaults (`INV-33`).
3. **Settings (`ProfilesScreen.kt`):**
   - Render `"Connected Health Apps"` containing **Samsung Health** and **Google Health Connect** cards with honest status badges (`Connected`, `Read Only`, `Partner Approval Needed`, `Update App`, `Off`), scale-adapted field summary (auto-hiding Pro-only entries in `STANDARD` mode), **Manage Access**, and **Sync Past Readings** backfill button.
4. **Home & Measurement Detail (`HomeScreen.kt`, `MeasurementDetailScreen.kt`):**
   - Display consumer-safe `"Samsung Health"` and `"Health Connect"` attribution badges and combined `RecoveryReadinessGaugeCanvas` provenance without technical IDs or error codes.
5. **Hidden Developer Diagnostics (`InspectorScreen.kt`, 7-tap About gate):**
   - Add `"Samsung Health IPC"` section reporting `SAMSUNG_HEALTH_SDK_BUNDLED` (`sdkEnabled` vs `sdkStub`), availability enum, registered accessory device IDs, ledger rows, last `errorCode`, inbound cursor, and debug-only fault trigger buttons across all `ErrorCode` categories.

## Phase 6: Deterministic fault injection and automated verification suites

Build `FakeSamsungHealthPlatformClient` inside `:core:samsunghealth` test sources exposing `enum class SimulatedSamsungHealthFault` covering every SDK error path cleanly without external network or physical hardware dependencies:

1. **`SamsungHealthBodyCompositionMapperTest`:**
   - Verifies exact population of all 11 written `BodyCompositionType` fields + independent `HeartRateType.HEART_RATE` across `Cult Smart Scale` (`CULT_BF01_4E`) and `Cult Smart Scale Pro` (`CULT_PRO_8E`).
   - Verifies `BODY_MASS_INDEX` is omitted outbound.
   - Verifies `CULT_PRO_FEET_ONLY` (`ANTHROPOMETRIC_ESTIMATE`) omits every BIA field and `BASAL_METABOLIC_RATE`, sending `WEIGHT`, `HEIGHT`, and `HEART_RATE` only.
   - Verifies out-of-range (`weight < 2f` / `> 500f`, `bmr < 100` / `> 12000`, `muscle < 10f` / `> 99f`, `NaN`, `Infinity`) clamping/rejection before Binder calls.
2. **`SamsungHealthErrorSimulationTest`:**
   - Deterministically injects every single error code: `1000`, `1001`, `1002`, `2000` (including partial grant where `BODY_COMPOSITION` succeeds and `HEART_RATE` fails!), `2001`, `2003`, `2005`, `3000`, `3001`, `3002`, `3003`, `9000`, `9001`, `9002`, `9003`, `9004`, `9005`, `9006`, and `9007`.
   - Verifies `WorkManagerTestInitHelper` executes `SamsungHealthRetryWorker` retries for `9004..9007` and converges idempotently on `client_data_id` with zero duplicate UIDs.
3. **`SamsungHealthCapabilityAndDedupTest`:**
   - Tests dynamic switching between `Cult Smart Scale` (`STANDARD`) and `Cult Smart Scale Pro` (`PRO`): confirms UI models auto-hide Pro entries under Standard mode, auto-enable under Pro mode, and refresh required scopes on switch.
   - Tests Member A to Member B reassignment (`INV-05`), tombstone deletion (`INV-16`), self-`appId` inbound echo prevention, and wearable recovery deduplication (`IoU >= 0.65`, `max(steps)`).
4. **`OpenCultDatabaseMigrationTest`:**
   - Runs Room `MigrationTestHelper` across `1.json` and `2.json` confirming zero data loss across existing profiles, scales, measurements, raw frames, and outbox rows.
5. **Compose & Accessibility UI Tests (`OnboardingScreenTest`, `ProfilesScreenTest`, `MeasurementDetailScreenTest`, `EndToEndAppAndVisualTest`):**
   - Verifies **Daylight** and **Obsidian** themes, `360dp @ 1.5x` fontScale and `320dp` width zero clipping, `>= 48.dp` hitboxes, `ANIMATOR_DURATION_SCALE == 0` reduced-motion parity, auto-hidden Pro items in Standard mode, and zero leaked developer identifiers on consumer screens.

## Phase 7: Living ledger closure and Ralph-loop release verification

Run the full verification loop until every gate passes with exit code `0`:

1. Update `INVARIANTS.md` (`INV-42` through `INV-47`: raw-only BIA write integrity, dual `sdkEnabled`/`sdkStub` buildability, graceful `ERR_ACCESS_CONTROL` read-plus-HC fallback, dual-scale auto-hide sync parity, cross-platform wearable deduplication, and `Migration(1, 2)` durability). Append any discovered bugs to `HALL_OF_SHAME.md` (`SHAME-033+`), and update `MICROENGINEERING.md` / `MOTIONENGINEERING.md` where visual cards or motion changed.
2. Execute the complete Android CLI and Gradle verification pipeline:
   - Windows PowerShell: `.\gradlew.bat testDebugUnitTest :app:assembleDebug :app:lintDebug :app:analyzeReleaseR8Config --no-daemon`
   - When release signing credentials are configured (`keystore.properties` or environment variables):
     `.\gradlew.bat :app:assembleRelease :app:bundleRelease --no-daemon`
     followed by Android SDK build-tool checks:
     `aapt2 dump permissions app/build/outputs/apk/release/app-release.apk`
     and `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`
   - Hygiene audit: run `git status --short` and `git diff --cached --name-only` confirming zero `.aar`, `.apk`, `.env`, keystore, or `Both/` leaks.
3. When a physical Android device or emulator is attached over `adb`:
   - Install APK cleanly (`adb install -r ...`), launch `org.opencult.scale`, trigger Onboarding Samsung Health button and Settings Connected Health card, and check `adb logcat -d` for `0` fatal crashes and `0` `SecurityException` errors.
   - Label IPC runtime proof explicitly as `PHYSICAL_SAMSUNG_VERIFIED` or `FAKE_SIMULATION_ONLY` when no physical Samsung phone is attached.
4. Commit atomically authored and signed strictly by `Souvik Dey <imsovikde@gmail.com>` (`-S`, zero agent trailers), push cleanly, and report explicit `Verified`, `Unverified`, and `Unknown` boundaries quoting exact exit codes and observed test counts.
