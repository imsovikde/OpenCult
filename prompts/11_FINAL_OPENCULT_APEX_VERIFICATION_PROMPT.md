# OpenCult Final Reverse Engineering, Mathematical Meta-Analysis, Micro-Engineering, Motion-Engineering, and Granular Verification Prompt (Prompt 11)

Use this document as the final autonomous audit, verification, hardware trace, and hardening prompt for `OpenCult` (`c:\Users\imsov\OneDrive\Desktop\Open Scale project`). Execute this prompt after `Prompt 09` (Lifetime Analytics & Consumer Plain Language) and `Prompt 10` (Native Samsung Health Data SDK & Single-Primary Isolation) are in the workspace. Run a strict `/goal` Ralph loop until every mathematical formula, raw scale frame, Daily/Weekly/Monthly/Yearly/Lifetime comparison flow, single-primary privacy boundary, 120 Hz frame budget check, dual-theme Compose preview, Android CLI diagnostic, R8 release package, and granular atomic commit passes with observed exit code `0`.

Never edit or stage changes inside `Both/`, never weaken assertions to make a failing check pass, and never report a check unless you executed it after your final code change and observed its exact exit code.

## Phase 0: Pre-verification governance, live research, and PR audit setup

1. **Mandatory Pre-Edit Read Gate (`AGENTS.md §5`):**
   Read in exact precedence order: `AGENTS.md`, `TRD.md`, `PRD.md`, `INVARIANTS.md`, `HALL_OF_SHAME.md`, `MICROENGINEERING.md`, `MOTIONENGINEERING.md`, and `DRD.md`.
2. **Second Brain Recall Gate (`project="opencult"`):**
   Run `list_recent(n=5)`, `list_projects()`, `recall("verification bia motion analytics samsung health", project="opencult", topK=8)`, `recall("failure regression leak", project="opencult", tag="failure", hops=1)`, and `brief(project="opencult")`. Whenever any memory result reports `truncated: true`, call `get(id)` before quoting or acting on it.
3. **Mandatory Skills (`C:\Users\imsov\.gemini\config\skills\`):**
   Load and apply `reverse-engineer-anything`, `android-cli`, `apex-bug-hunter`, `requesting-code-review`, `r8-analyzer`, `jetpack-compose-performance`, `android-permissions-security`, `a11y-debugging`, `humanizer`, `ralph-loop`, `systematic-debugging`, and `verification-before-completion`.
4. **Honesty Contract & Three-Boundary Reporting (`AGENTS.md §0`):**
   Every report must state exact commands, exact exit codes, and explicit `Verified: ...`, `Unverified: ...`, and `Unknown: ...` boundaries. Remove all em dashes, en dashes, curly quotes, ASCII arrow separators inside consumer strings or prose, confidence hedging, and AI filler terms listed in `AGENTS.md §0.7` and `humanizer`.
5. **Adversarial PR Differential & Live Clinical Literature Audit (`apex-bug-hunter` + `requesting-code-review` + `browser` subagent):**
   - Review the entire diff (`git diff origin/main...HEAD` plus uncommitted workspace changes) hunk by hunk as an independent reviewer checking for hidden row limits, async race conditions, unclosed primary-member leak paths, R8 reflection/serialization gaps, formula regressions, and UI token bypasses.
   - Delegate live web verification to the **`browser` subagent** (or search primary clinical and Android developer portals directly) whenever verifying peer-reviewed body composition papers, Samsung Health Partner SDK constraints, or Android Health Connect API details. Only cite URLs, field limits, or clinical thresholds verified directly from primary documentation.

## Phase 1: Deep Reverse Engineering (`rea` MCP + Android CLI `analyze` + Raw Hardware Traces)

Use **`reverse-engineer-anything` (`rea`)** and **Android CLI (`C:\ProgramData\AndroidCLI\android.exe`)** together across compiled APKs, vendor `.aar` archives, native `.so` binaries if bundled, and live `adb` Binder IPC telemetry. Follow `rea`'s strict tool discipline: use `open_binary`, `inspect_artifact`, `extract_artifact`, and `close_binary` for `.aar`/`.zip` archives; use `inspect_android_package`, `inspect_analysis_view`, `search_android_classes`, `inspect_android_class`, and `inspect_android_method` for `.apk` artifacts with absolute file paths; never pass an `.aar` directly to `inspect_android_package`.

### 1A. Compiled APK, AAR, and R8 Bytecode Dissection

1. Verify local tooling readiness via `binary_session({})` and `list_adb_devices({})`.
2. Build OpenCult debug and release outputs, locate exact paths with `C:\ProgramData\AndroidCLI\android.exe describe`, and analyze both with Android CLI and `rea`:
   ```powershell
   .\gradlew.bat :app:assembleDebug :app:analyzeReleaseR8Config --no-daemon
   C:\ProgramData\AndroidCLI\android.exe analyze app\build\outputs\apk\debug\app-debug.apk
   & "$env:ANDROID_HOME\build-tools\36.0.0\aapt2.exe" dump permissions app\build\outputs\apk\debug\app-debug.apk
   ```
   When signing properties exist (`local.properties` or release env vars), build `:app:assembleRelease :app:bundleRelease --no-daemon` and inspect `app-release.apk` with `C:\ProgramData\AndroidCLI\android.exe analyze` and `apksigner verify --print-certs`.
3. Dissect `app-debug.apk` (and `app-release.apk`) inside `rea`:
   - Run `inspect_android_package({ "path": "<abs_path>/app-debug.apk", "detail": "summary" })` and page merged manifest XML with `inspect_analysis_view` (`view = { "kind": "android", "facet": "manifest", "offset": 0, "limit": 16384 }`).
   - Confirm merged manifest enforces `neverForLocation` on `BLUETOOTH_SCAN`, removes legacy `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`, includes `<queries>` for both `com.google.android.apps.healthdata` and `com.sec.android.app.shealth`, exposes `ViewPermissionUsageActivity` and `ACTION_SHOW_PERMISSIONS_RATIONALE`, sets `android:allowBackup="false"`, and declares all Health Connect read/write permissions (`READ_SLEEP`, `READ_EXERCISE`, `READ_HEART_RATE_VARIABILITY`, `READ_RESTING_HEART_RATE`, `READ_STEPS`, `READ_TOTAL_CALORIES_BURNED`, `READ_ACTIVE_CALORIES_BURNED`, `READ_WEIGHT`, `READ_HEALTH_DATA_HISTORY`, `READ_HEALTH_DATA_IN_BACKGROUND`, plus all 8 `WRITE_*` permissions).
   - Run `search_android_classes` on `app-release.apk` (when built) to verify R8 preserved all `@Entity`/`@Dao`/`@Database` Room classes, `Migration(1, 2)`, `@Serializable` Supabase DTOs and `FullBodyCompositionReport`, Health Connect permissions/records, `SamsungHealth*` AIDL interfaces/parcelables, and custom `Canvas` chart classes.
4. When `samsung-health-data-api-*.aar` and/or a physical Samsung phone running `com.sec.android.app.shealth` are present:
   - Unpack `samsung-health-data-api-*.aar` via `open_binary` / `inspect_artifact` / `extract_artifact` / `close_binary`, inspect its `aidl/`, `proguard.txt`, and `classes.jar` to lock all `12` `DataType.BodyCompositionType` fields, `HeartRateType.HEART_RATE`, exact `SKELETAL_MUSCLE` denominator (`skeletalMuscleMassKg / totalMuscleMassKg * 100` vs `/ weightKg * 100`), `Device.AccessoryBuilder`, `ErrorCode` constants (`1000..9007`), and `ERR_ACCESS_CONTROL` (`2003`) signature rules.
   - Pull `com.sec.android.app.shealth` into an untracked folder outside the workspace via `pull_adb_package` and correlate live permission/insert runs with `read_adb_logcat` + `correlate_static_and_runtime`.
   - Record missing hardware or `.aar` access explicitly via `record_unknown(...)`; close resolved items cleanly with `verify_unknown_resolution`, `build_reconstruction_obligation_ledger`, and `evaluate_reconstruction_coverage`, summarizing verified IPC facts in `docs/SAMSUNG_HEALTH_REA_REPORT.md` with zero copyrighted source/binary dumps.

### 1B. Hardware Wire Decoding & Complete 25 / 56-57 Parameter Retention Matrix

Cross-check `core/ble/src/main/kotlin/org/opencult/scale/core/ble/ScaleFrameParser.kt`, `ChipseaFrameAssembler.kt`, and `ScaleSessionStateMachine.kt` against `Both/occult/research/cult_scale_protocol.md`, `Both/occult/daemon/internal/protocol/session.go`, `Both/openscale/.../CultSmartScaleProHandler.kt`, `OneByoneHandler.kt`, `RunstarR6Handler.kt`, `Wla25BodyComposition.kt`, and `ScaleFrameParserTest.kt`:

1. **Fix Verified Chipsea (`0xCA`) Metric Loss Bug (`ScaleSessionStateMachine.kt:269-274`):**
   `ScaleFrameParser` and `ChipseaFrameAssembler` parse `bodyFatPct`, `waterPct`, `musclePct`, `bmrKcal`, `visceralFat`, and `boneKg` from locked `0xCA` single (`0x10`) and assembled chunked (`0x11`) notifications, yet `ScaleSessionStateMachine.handleChipseaFrame()` currently ignores every decoded body-composition value and invokes `BodyMetricsEngine.calculate(requestedTier = ScaleTier.CULT_PRO_FEET_ONLY, weightKg = frame.weightKg)`. Fix this so locked `0xCA` scale telemetry transfers hardware-measured values into `FullBodyCompositionReport` cleanly (marking hardware-supplied values with explicit `HARDWARE` / 4-electrode provenance and deriving remaining consistent 4-electrode values without inventing raw impedance), and add single-frame, multi-chunk `0x11`, and unsettled-then-settled unit tests in `ScaleFrameParserTest.kt`.
2. **Audit All `0xCF` Foot-Only Variants (`CS-BF01`, `OneByone`, History, and 20-Byte Coalesced Frames):**
   - Verify `u16le(bytes, 3) / 100.0` weight extraction, XOR checksum over `bytes[0..9]`, coalesced 20-byte duplicate suppression (`bytes.size >= 18 && liveChecksumOk && (bytes[11].toInt() and 0xFF) == 0xCF`, `INV-21`), 18-byte `0xCF` offline history ISO timestamp parsing, single-frame/2-frame/3-frame Phase 2 heart-rate stability without premature disconnection, and post-lock `onDisconnected` recovery (`confirmFeetOnlyAfterTimeout()`).
   - Verify noisy Phase 2 impedance bursts (`[5..7]` garbage bytes from `Both/occult` captures) are rejected unless consistent samples fall within `CS_BF01_IMPEDANCE_TOLERANCE_OHM`, falling back honestly to anthropometric estimation when sensors do not stabilize.
3. **Audit All `0xBE` Dual-Frequency 10-Channel (`Cult Smart Scale Pro`) & `0xFFB0` (`Runstar / WLA25`) Streams:**
   - Verify `0xBE` `0x00` (low freq) and `0x01` (high freq) maps `[0..4]` to `[RA, LA, Trunk, RL, LL]`, handles both deci-ohm (`any > 1000` scaled by `0.1`) and direct 1-ohm firmware packets, waits for all `4 x 17`-byte `0xDF` frames OR the 1200 ms grace deadline after both `0xBE` sets arrive (`INV-01`), and persists every `0xDF` frame verbatim in `raw_ble_packets` with zero fabricated decodes unless confirmed by real `btsnoop_hci.log` evidence (`INV-02`).
   - Verify `0xFFB0` two-part `0xA3` reassembly maps `[Trunk, RA, LA, RL, LL]` (`imps[0]` and `imps[5]` trunk `>= 1.0 ohm`, limbs `>= 100.0 ohm` matching `Wla25BodyComposition.impedancesValid`) into `DualFreqImpedance` without swapping trunk and right arm.
4. **End-to-End 25 (`Cult Smart Scale`) & 56/57+ (`Cult Smart Scale Pro`) Retention Audit:**
   Verify every single metric (`M-01..M-75` once Prompt 10 expansion lands) flows cleanly through all 6 layers without silent drops:

| Scale Tier | Required Metrics & Derived Groups | Persistence & Export Layers | UI & Capability Filter Rules |
|---|---|---|---|
| **Cult Smart Scale** (`CULT_BF01_4E`, 25+ parameters) | Weight, BMI (`M-02`), WHO/Asia-Pacific Category (`M-03`), Ideal Weight (`M-04`), Standard Weight (`M-62`), Weight Delta (`M-05`), Weight Control (`M-06`), Obesity Degree (`M-07`), Heart Rate (`M-12`), BF% (`M-13`), Fat Mass (`M-14`), FFM (`M-15`), FFMI (`M-16`), SLM (`M-17`), Muscle Mass (`M-32`) & Rate% (`M-33`), SMM (`M-29`) & SMM% (`M-30`), TBW% (`M-21`), TBW kg (`M-22`), TBW L (`M-23`), Bone Mass (`M-19`), Protein% (`M-35`), Protein kg (`M-34`), Visceral Fat (`M-37`), Subcutaneous Fat% (`M-39`) & kg (`M-38`), BMR (`M-41`), Sedentary/Active Calories (`M-42`/`M-43`), DCI (`M-63`), Body Age (`M-44`), Body Score (`M-45`), Health Evaluation (`M-64`), Physique Type (`M-60`), Fat Grade (`M-61`) | Room `metricsJson` (`OpenCultRepository`), un-capped Supabase PostgREST paginated sync, un-capped JSON backup export, `HealthConnectGateway` (8 record types), `SamsungHealthGateway` (13 native fields where available) | `ScaleCapabilityMode.STANDARD`: 100% visible on Home, Measurement Detail, Analysis, and Advanced Metric Dashboard; 3 dock tabs (`BODY_MAP` hidden); all Pro-only 8E items, fluid splits, and handle hints hidden |
| **Cult Smart Scale Pro** (`CULT_PRO_8E`, 56/57+ parameters) | Every item above **plus** Whole-Body Low/High Signals (`M-08`/`M-09`), ECW/ICW Resistance (`M-10`/`M-11`), Total Minerals (`M-18`) & Inorganic Salt% (`M-20`), ECW (`M-24`/`M-25`), ICW (`M-26`/`M-27`), ECW/TBW Ratio (`M-28`), ASMI (`M-31`), BCM (`M-36`), Visceral Fat Area est. (`M-40`), 5x Segmental Muscle Mass kg (`M-46..M-50`) & 5x Segmental Muscle Ratio % (`M-66..M-70`), 5x Segmental Fat Mass kg (`M-51..M-55`) & 5x Segmental Fat Ratio % (`M-71..M-75`), Bilateral Muscle & Fat Symmetry Indices (`M-56`/`M-57`), Muscle & Fat Control Targets (`M-58`/`M-59`), WHR est. (`M-65`) | Room `metricsJson`, Supabase `measurements` + `raw_ble_packets` (`0xBE` + `4 x 0xDF` verbatim), JSON export, Health Connect (8 schemas), Samsung Health (13 native fields + verified `SKELETAL_MUSCLE` denominator) | `ScaleCapabilityMode.PRO`: 4 dock tabs including interactive 5-region `BodyMapScreen`; tapping any segmental metric or whole-body parameter opens Advanced Metric Dashboard |

## Phase 2: Clinical Meta-Analysis, Equation Proof, and Longitudinal Statistical Audit

Audit every equation in `core/bia` (`BodyMetricsEngine.kt`, `PeriodAnalyticsEngine.kt`, `RecoveryScoreEngine.kt`, `MetricResearchCatalog.kt`) and `core/designsystem` (`CustomCharts.kt`) against primary clinical publications and `Both/openscale` reference libraries (`S400BodyComposition.kt`, `Wla25BodyComposition.kt`, `StandardImpedanceLib.kt`, `OneByoneNewLib.kt`).

### 2A. Biomedical & Cole-Cole Mathematical Verification Table (`BodyMetricsEngine.kt` & `MetricResearchCatalog.kt`)

Verify and fix every coefficient, physiological limit, and clinical reference band below:

1. **Core-Temperature Body Water Density Defect (`BodyMetricsEngine.kt:26`):**
   `WATER_DENSITY_36C = 0.99513` represents water near `32 C`, whereas physiological human core temperature (`36.5..37.0 C`) has pure water density `~0.9935..0.9937 kg/L`. Update `WATER_DENSITY_37C` to `0.9937`, verify `tbwLiters = tbwKg / WATER_DENSITY_37C`, and tighten conversion unit tests.
2. **Trunk Impedance Sensitivity Bug in Segmental Fat (`BodyMetricsEngine.kt:392`):**
   Currently `fTrRaw = 0.53` stays hardcoded constant even when `dualFreqImpedance.highTrunkOhm` changes across users or scans, whereas limb fat terms respond to conductance. Modulate trunk distribution cleanly using `highTrunkOhm` while preserving strict conservation (`segmentalFat.sumKg` within `0.001 kg` of `fatMassKg`, `segmentalMuscle.sumKg` within `0.001 kg` of `skeletalMuscleMassKg`) and asymmetric left-vs-right leg/arm response (`RL > LL` muscle when `Z_RL < Z_LL`).
3. **Published Equation Conformance & Plausibility Gates (Cross-Checked Against `S400BodyComposition.kt` & Peer-Reviewed Literature):**
   - **Cole Two-Band Inversion (`f_low / f_high`, `alpha`, `f_c`):** Verify NHANES 1999-2002 Xitron fits (`COLE_FC_KHZ_M = 40.0`, `COLE_FC_KHZ_F = 48.0`, `COLE_ALPHA_M = 0.676`, `COLE_ALPHA_F = 0.664`) invert monotonically to `< 1e-6` relative tolerance across `[0.001, 5.0]` so `coleR0 > wholeBodyLowOhm > wholeBodyHighOhm > coleRinf`, handle inverted band inputs gracefully (swap check or safe clamp with diagnostic warning), and suppress fluid splits when dry-contact gate triggers (`abs(Z_low - Z_high) / Z_high < 0.01`).
   - **Deurenberg (1991 BIA) vs Deurenberg (1991 BMI) Cross-Check:**
     Verify FFM (`0.340*(H_cm^2/Z_50) + 15.34*(H_cm/100) + 0.273*W - 0.127*age + 4.56*sexM - 12.44`), Pace & Rathbun (1945) `TBW = 0.732 * FFM`, and anthropometric cross-check (`1.20*BMI + 0.23*age - 10.8*sexM - 5.4`, flagging bad contact when divergence exceeds `12.0` percentage points per `S400BodyComposition.kt:305-367`).
   - **De Lorenzo (1997) `ECW` Eq. B2 + Matthie (2005) Eqs. 5 & 14 Cross-Check:**
     Verify `ECW = k_ECW * ((H_cm^2 * sqrt(W)) / R_0)^(2/3)` (`k_ECW = 0.306` M / `0.316` F), `ICW = TBW - ECW`, `Wang (2004)` `BCM = ICW / 0.70`, and expose Matthie (2005) TBW cross-check diagnostic (`rho_ECW = 174.32 / 167.80`, `rho_ICW = 1177.94 / 1139.34`) in developer diagnostics for research verification (`ECW/TBW` plausible within `[0.30, 0.55]`).
   - **4-Compartment Closure & Muscle Hierarchy:**
     Verify across 100+ randomized synthetic and real fixtures (adults `18..85`, heights `145..205 cm`, weights `40..160 kg`, both sexes):
     - `SMM (Janssen 2000 MRI: 0.401*(H_cm^2/Z_50) + 3.825*sexM - 0.071*age + 5.102) <= SoftLeanMuscle (FFM - Bone) < FFM <= WeightKg`
     - `abs((fatMassKg + tbwKg + proteinKg + mineralMassKg) - weightKg) <= 0.05`
     - `abs((ecwKg + icwKg) - tbwKg) <= 0.001`
     - `abs(segmentalMuscle.sumKg - smmKg) <= 0.001` and `abs(segmentalFat.sumKg - fatMassKg) <= 0.001`
   - **Clinical Reference Cutoffs & Meta-Analysis Disclosure (`Kyle 2004 ESPEN I/II`, `Gallagher 2000`, `AWGS 2019`, `WHO 2004 Asia-Pacific`, `O'Neill 2023`):**
     - `MetricResearchCatalog` documents **WHO (1995/2000 TR 894)** BMI (`18.5..24.9` healthy) alongside **WHO (2004) / South Asian consensus (`>= 23.0` increased risk / overweight, `>= 25.0` regional obesity, `>= 27.5` high-risk action point)**, **Gallagher (2000)** age-stratified body fat brackets (`20-39`, `40-59`, `60-79`), **AWGS 2019** BIA `ASMI` sarcopenia cutoffs (`< 7.0 kg/m^2` men, `< 5.7 kg/m^2` women), and notes clearly when **Cunningham (1980/1991)** lean-mass energy formulas diverge from **Mifflin-St Jeor (1990)** in non-athletic vs muscular individuals, plus hydration sensitivity caveats (`Kyle 2004`: post-exercise fluid shift, `BMI > 34`, edema).
   - **Visceral Fat Continuity & Recovery Normalization (`RecoveryScoreEngine.kt`):**
     Verify visceral fat contains zero discontinuous step jumps (testing every `1 kg` step from `45..150 kg` across `150..200 cm` for monotonic continuity) and `RecoveryScoreEngine.evaluate()` reweights strictly across live available signals (`sum(normalizedWeight) == 1.0`, `overallScore == null` when all 6 inputs absent, `exp(-dt / 28h)` decay verified numerically).

### 2B. Longitudinal Analytics & Period-Comparison Verification (`PeriodAnalyticsEngine.kt`, `ReportsScreen.kt`, `MetricAnalyticsDetailScreen.kt`, `CustomCharts.kt`)

Verify and fix EVERY time-series defect found on disk so **Daily, Weekly, Monthly, Yearly, Lifetime, and Period-to-Period comparisons** are mathematically sound:

1. **Add First-Class `TimeGranularity.DAILY` (`PeriodAnalyticsEngine.kt:17-22`):**
   `TimeGranularity` currently defines ONLY `WEEKLY`, `MONTHLY`, `YEARLY`, and `LIFETIME`. Add `TimeGranularity.DAILY` across `PeriodAnalyticsEngine`, `ReportsScreen` ("Analysis"), and `MetricAnalyticsDetailScreen` ("Advanced Metric Dashboard") so users can view day-by-day buckets, intra-day high/low ranges when weighing multiple times a day, and compare any two days (`Today vs Yesterday`, or any custom Day A vs Day B).
2. **Day-Equalized Multi-Day Bucket Averages (Eliminate Sampling Density Bias):**
   In `PeriodAnalyticsEngine.summarizeBucket()` (`L263`), raw `values.average()` overweights days with repeated weigh-ins against single-weigh-in days (a 4-weigh Monday skews a week 4:1). For `WEEKLY`, `MONTHLY`, `YEARLY`, and multi-day `LIFETIME` buckets, first aggregate each calendar day (`LocalDate`) to its daily mean/anchor value, then compute the period mean across active days, while also reporting `readingCount`, `activeDayCount`, `lowest`, `highest`, `startValue`, `endValue`, **sample standard deviation (`sd`)**, **OLS linear rate of change per week**, and continuous-time **EWMA (`(1 - lambda)^deltaDays`)** trend smoothing for weight/body fat.
3. **Eliminate Overlapping Lifetime Default Windows (`PeriodAnalyticsEngine.kt:215-225`):**
   In `compareDefaultPeriods(LIFETIME)`, for spans between `14` and `59` days (e.g., 35 days), `[latestMs - 30d]` and `[earliestMs + 30d]` currently overlap across `[day 5..day 30]` and double-count shared readings in both halves. Enforce strictly disjoint windows: use `Recent 30 Days` vs `Opening 30 Days` ONLY when total span is `>= 60` days; split cleanly at the chronological midpoint (`[earliest .. mid]` vs `(mid .. latest]`) for shorter spans (`14..59` days).
4. **Metric-Calibrated Stability Tolerance & Incomplete Period Disclosure (`PeriodAnalyticsEngine.kt:170-177`):**
   Replace the hardcoded `abs(averageDelta) < 0.05` noise threshold (`L171`) with relative scale-aware tolerance (`maxOf(absMinNoiseFloor, abs(periodB.average) * 0.003)`) so small-magnitude ratios (`ECW/TBW = 0.380`) and large-magnitude counts (`BMR = 1,850 calories`) classify stability proportionally, and surface a plain-English completeness badge when Period A covers fewer active days than Period B (for example `"3 days logged this week vs 7 days last week"`).
5. **Multi-Point Aligned Period Comparison Curves (`ReportsScreen.kt:309-318`, `MetricAnalyticsDetailScreen.kt:429-441`):**
   Replace the current flat 2-point constant `periodB.average` line with true **time-aligned Period B comparison series** mapped by relative position (hour-of-day for `DAILY`, day-of-week `1..7` for `WEEKLY`, day-of-month `1..31` for `MONTHLY`, month-of-year `1..12` for `YEARLY`) so dashed comparison lines reveal Period B's real trajectory alongside Period A's solid curve.
6. **Recovery Historical Time Series & Unwarped Trend X-Axis (`MetricAnalyticsDetailScreen.kt:227-235`, `CustomCharts.kt:703-743`):**
   - Query multi-day Health Connect history for **all 6 recovery signals** (`Sleep Duration`, `Sleep Architecture`, `Heart Rate Variability`, `Resting Heart Rate`, `Recent Training Load`, and `ECW/TBW` or `Body Water %`) in `MetricDetailViewModel` so tapping any Recovery metric renders full Daily, Weekly, Monthly, Yearly, and Lifetime charts + period comparisons cleanly instead of showing `samples = emptyList()`.
   - Fix `downsampleTrendPoints()` (`CustomCharts.kt:703-743`) so inserting min/max extrema never shifts uniform `stepX` X-axis calendar alignment: downsample using per-bucket min-max envelopes over equal time slices (or normalized elapsed timestamps `(t - t_min) / (t_max - t_min)`), verified with unit tests in `CustomChartsGeometryTest.kt`.

## Phase 3: Catastrophic Primary-Member Privacy & Cross-Platform Sync Audit

Verify BOTH **Google Health Connect (`core/healthconnect`)** and **Samsung Health (`core/samsunghealth`)** plus **Room (`core/database`)**, **Supabase (`core/sync-supabase`)**, and UI consumers satisfy strict zero-leak isolation:

1. **Database & Sync Isolation:** Confirm `HouseholdProfileDao` and `OpenCultRepository` enforce `<= 1` row with `isPrimaryHcUser == true` atomically per account (`createOrUpdateProfile`, `setPrimaryHealthProfile`), and `SupabaseSyncEngine.pullRemoteChanges()` reconciles concurrent remote primary conflicts deterministically before publishing Room flows.
2. **Primary-Only Read & Write Enforcers:**
   - Reassigning a reading from Primary Member A to Secondary Member B (`INV-05`) deletes A's Health Connect AND Samsung Health records (`clientDataId`) and writes `0` records for B.
   - Logging a reading for a locked Secondary Member (`memberLockEnabled == true`) OR an unbaselined cold-start matching Secondary Member (`Ambiguous` / `pending_review`) produces `0` Health Connect inserts and `0` Samsung Health inserts.
   - Zero-primary household external sync polls (`pollAndImportExternalWeights`, Samsung Health change reads) and Secondary-member dashboard/analytics/passive-BLE sessions execute `0` external platform reads (`0` calls recorded against platform test doubles!).
   - Queued `WorkManager` retries waking after primary ownership moved from Member A to Member B re-check `HouseholdProfileEntity.isPrimaryHcUser`, abort export for A, and purge A's stale external records cleanly.
3. **Full Simulation Suites:** Run `PrimaryMemberIsolationLeakTest`, `SamsungHealthErrorSimulationTest` (all 19 SDK `ErrorCode` values `1000..9007` plus exponential retry convergence via `WorkManagerTestInitHelper`), `SamsungHealthMapperAndRetentionTest` (all 13 native Samsung fields + `BODY_MASS_INDEX` omission + socks-on BIA/BMR stripping + all 25/57+ metrics), `HealthConnectGatewayTest` (`8` record schemas + `1.1.0` dedup `IoU >= 0.65` + self-app echo exclusion), and `OpenCultDatabaseMigrationTest` (`Migration(1, 2)` via `MigrationTestHelper` upgrading schema version 1 to schema version 2 with zero row loss).

## Phase 4: Micro-Engineering, Motion-Engineering, 120 Hz Performance, and Consumer Purity Verification

Audit every screen, Canvas widget, animation spec, touch target, and consumer string strictly against `MICROENGINEERING.md`, `MOTIONENGINEERING.md`, `DRD.md`, and `INV-41`:

### 4A. Code, Token, Hitbox, and 120 Hz Render Audit

1. **Zero Token Bypass (`INV-10`, `INV-19`):** Verify via repo search that `:app` and `:feature:*` contain `0` hardcoded `Color(0x...)` literals, `0` inline `spring(...)` / `tween(...)` durations outside `core/designsystem`, `0` Material default `NavigationBar`/`FloatingActionButton` widgets, `0` `HorizontalDivider` bars between sections, and strict `fontFeatureSettings = "tnum"` on every numeric metric, delta, and scale weight.
2. **Stippled Bar Chart Per-Frame Render Optimization (`CustomCharts.kt:543-560`):**
   Audit `StippledBarChart` nested `while (y...) { while (x...) { drawCircle(...) } }` inside `Canvas`. Replace inner per-frame `drawCircle` calls with precomputed `Offset` point lists keyed to `(barW, chartBottom, dotRadius, pitch, oddShift)` drawn via a single GPU-friendly `drawPoints(points, PointMode.Points, color = ..., strokeWidth = dotRadius * 2f, cap = StrokeCap.Round)` clipped cleanly per bar so 120 Hz scroll flings and bar reveals stay comfortably within the `8.33 ms` frame budget.
3. **4-Stage Micro-Action, Polar Arc Math & Reduced-Motion Snap Audit:**
   - Verify `OpenCultMotion` (`Motion.kt`): `SpatialDefault` (`420f / 0.82f`), `PressFeedback` (`560f / 0.78f`), `TelemetryGlide` (`280f / 0.90f`), `SheetEnter` (`260ms`), `SheetExit` (`190ms`), `ScrimFade` (`200ms`), `StageRise` (`220ms`), `AmbientRadarCycleMs` (`2600ms`), `MaxStaggerCapMs` (`160ms`), and exact `snap()` / `EnterTransition.None togetherWith ExitTransition.None` when `OpenCultMotion.isSystemReducedMotion` sees `ANIMATOR_DURATION_SCALE == 0.0f`.
   - Verify `BodyFatArcGauge` maintains `clearGapDeg = 4f + 2f * capExtendDeg` with `StrokeCap.Round` and exact polar `cx + radius * cos/sin` thumb motion.
   - Verify `DetachedObsidianDock` translates a single active pill via GPU `graphicsLayer { translationX }`, every interactive target (`openCultMicroPress`, bar tap regions, 5 body-map segments `+ 8.dp` inflation, back/calendar circular buttons) meets `>= 48.dp`, scroll containers maintain `>= 116.dp` bottom clearance behind the dock, and ambient animations run inside `LifecycleResumeEffect`.
4. **Consumer Plain-English Verification (`ConsumerCopyPolicyTest`):**
   Confirm automated unit tests fail on ANY occurrence of short forms, tech terms, arrows, or model IDs across consumer strings (`BMI`, `BMR`, `TDEE`, `HRV`, `RMSSD`, `RHR`, `ECW`, `ICW`, `TBW`, `SMM`, `SMI`, `FFM`, `FFMI`, `FMI`, `BLE`, `GATT`, `UUID`, `CS-BF`, `4E`, `8E`, `kcal`, `bpm`, `ms\b`, `pts`, `idx`, `avg`, `eff`, `std)`, `30d`, `48h`, `JSON`, `Anthropometry`, `HC `, or ASCII hyphen-greater-than arrows). Confirm only `"Cult Smart Scale"` and `"Cult Smart Scale Pro"` (plus `"Cult Smart Scale Pro (Foot Sensors)"`) ever appear in consumer screens.

### 4B. Android CLI Previews, Live Emulator/Device Verification, and 120 Hz Frame Telemetry

1. **Dual-Theme Headless Preview Inspection (`android preview`):**
   Ensure `@Preview` suites render `Home`, `Analysis`, `Advanced Metric Dashboard`, `Body Map`, `Weigh-In`, `Profiles/Settings`, and `Onboarding` across:
   - `Daylight Clinical Pastel` and `Obsidian Night Mode`
   - `Cult Smart Scale` (`STANDARD`) and `Cult Smart Scale Pro` (`PRO`)
   - `320dp` narrow phone (`fontScale = 1.0f`) and `360dp` compact phone (`fontScale = 1.5f`)
   Run `C:\ProgramData\AndroidCLI\android.exe preview` to export rendered PNGs and component tree JSONs, then inspect the generated PNG images via `read_file` to verify zero ellipsis truncation (`...`), zero overlapped dock pills, zero clipped numbers, comfortable long-form editorial line height on Samsung Health style research docs, and clean visual hiding of Pro panels in Standard mode.
2. **Live Android Runtime, Hierarchy & 120 Hz Jank Profiling:**
   ```powershell
   C:\ProgramData\AndroidCLI\android.exe device list
   # If no physical Android phone is attached, boot Medium_Phone_API_37.0 via android emulator
   C:\ProgramData\AndroidCLI\android.exe run
   C:\ProgramData\AndroidCLI\android.exe layout
   C:\ProgramData\AndroidCLI\android.exe screen
   adb shell dumpsys gfxinfo org.opencult.scale reset
   # Exercise tab switching, Analysis Daily/Weekly/Monthly/Yearly/Lifetime toggles, chart taps, and scroll flings via android input
   adb shell dumpsys gfxinfo org.opencult.scale framestats
   adb shell settings put global animator_duration_scale 0.0
   C:\ProgramData\AndroidCLI\android.exe screen
   adb shell settings put global animator_duration_scale 1.0
   adb logcat -d | Select-String -Pattern "FATAL EXCEPTION|AndroidRuntime|SecurityException|OpenCult|HealthConnect|SamsungHealth"
   ```
   Verify `90th percentile <= 8ms` and `99th percentile <= 12ms` (`120 Hz` `8.33 ms` frame target), `0` `FATAL EXCEPTION`, `0` `ANR`, `0` `SecurityException`, and zero visual regressions with `animator_duration_scale = 0.0`.

## Phase 5: Full Gradle + Android CLI Ralph Gate and Regression Ledger Closure

Execute the complete suite after every final edit (zero skipped tests, zero stale cached pass claims):

```powershell
.\gradlew.bat testDebugUnitTest lintDebug :app:assembleDebug :app:analyzeReleaseR8Config --no-daemon
C:\ProgramData\AndroidCLI\android.exe analyze app\build\outputs\apk\debug\app-debug.apk
& "$env:ANDROID_HOME\build-tools\36.0.0\aapt2.exe" dump permissions app\build\outputs\apk\debug\app-debug.apk
```
When signing keys exist, run `.\gradlew.bat :app:assembleRelease :app:bundleRelease --no-daemon` plus `apksigner verify --print-certs`.

For **every** bug, formula error, leak vector, chart geometry issue, or frame-budget issue resolved:
1. Append a structured row (`ID`, `Bug`, `Root Cause`, `File`, `INV / Rule`, `Fix`, `Date`) to `HALL_OF_SHAME.md`.
2. Add or tighten a binary invariant in `INVARIANTS.md`.
3. Update `MICROENGINEERING.md` and/or `MOTIONENGINEERING.md` if visuals, hitboxes, Canvas batching, or motion curves changed.
4. Keep an automated unit or Compose UI regression test failing before the fix and passing after it.
If any step exits non-zero, diagnose from raw output, fix cleanly, log per above, and repeat the loop until every check exits `0`.

## Phase 6: Granular Atomic Signed Commits & Clean Final Handoff

Split verified changes into clean, single-concern **granular atomic commits** in dependency order (zero mixed unrelated modules in one commit):
1. **Commit 1 (BLE Wire Protocol & Retention):** `0xCA` Chipsea metric preservation, `0xBE`/`0xFFB0` channel alignment, `0xDF` verbatim ledger, and `ScaleFrameParserTest` vectors.
2. **Commit 2 (Clinical BIA Math & Time-Series Analytics):** `BodyMetricsEngine` core-temp water density & trunk fat impedance sensitivity, Deurenberg/Matthie/cole-inversion validation, `TimeGranularity.DAILY`, day-equalized aggregation, disjoint lifetime comparison windows, scale-aware stability thresholds, EWMA/velocity stats, and `MetricResearchCatalog` clinical citations + `PeriodAnalyticsEngineTest` / `BodyMetricsEngineTest`.
3. **Commit 3 (Single-Primary Privacy & Health Connect / Samsung Health Sync):** Atomic `HouseholdProfileDao` primary lock, fail-closed Health Connect + Samsung Health read/write gates, Room `Migration(1, 2)`, Worker primary-ownership re-verification, and `PrimaryMemberIsolationLeakTest` + 19-`ErrorCode` simulation tests.
4. **Commit 4 (Micro-Engineering, 120 Hz Canvas Perf, Consumer UI & Analysis Comparison Views):** `StippledBarChart` `drawPoints` optimization, `MetricTrendLineChart` multi-point Period B overlay & X-axis bucket integrity, Recovery historical samples inside `MetricAnalyticsDetailScreen`, Standard-tier auto-hiding, consumer plain-language compliance (`ConsumerCopyPolicyTest`), and dual-theme UI tests.
5. **Commit 5 (Living Governance & REA Evidence Reports):** `HALL_OF_SHAME.md`, `INVARIANTS.md`, `MICROENGINEERING.md`, `MOTIONENGINEERING.md`, and clean non-copyrighted `docs/*_REA_REPORT.md` summaries.

Git commit and security hygiene (`AGENTS.md §7`):
- Commit strictly as **Souvik Dey `<imsovikde@gmail.com>`** with SSH/GPG signing (`git commit -S`, never `--no-gpg-sign`).
- Zero `Co-Authored-By`, zero `Generated with`, zero AI/agent trailers anywhere in any commit message.
- Every commit message body includes: **(1) Root cause**, **(2) Change made**, and **(3) Exact verification command + observed exit code and counts**.
- Run `git status --short` and `git diff --cached --name-only` before each commit to verify `0` `.apk`, `.aab`, `.aar`, `local.properties`, `.env`, keystore, or `Both/` files staged.
- Push verified commits cleanly to `origin/main`, confirm remote commits (`gh api` / `git log origin/main -n 5`), update Second Brain (`project="opencult"`) with a verified session handoff (`part_of_project`), and finish with explicit **Verified**, **Unverified**, and **Unknown** boundaries quoting exact commands, exit codes, and observed counts.
