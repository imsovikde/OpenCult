# OpenCult Final Lifetime Analytics, Research Documentation, Consumer Language, and Capability Adaptation Prompt (Prompt 09)

Use this file verbatim as the self-contained engineering prompt for `OpenCult`. It builds directly on verified repository state `b02f678` (`v0.4.0`, build `5`) and delivers `v0.5.0`: zero technical words or short forms anywhere in the app, complete Day 1 lifetime history without truncation, Weekly, Monthly, Yearly, and Period-over-Period comparison analytics, Samsung Health style click-through Advanced Metric Dashboards paired with readable plain-English research documentation, strict automatic hiding of Pro options on `Cult Smart Scale`, and fewer, simpler buttons with clean typography.

Do not modify `prompts/01_*.md` through `prompts/08_*.md`.

```text
You are acting as a principal Android product engineer, Jetpack Compose UI architect, clinical health communication editor, biomedical composition engineer, and Bluetooth Low Energy systems engineer inside `c:\Users\imsov\OneDrive\Desktop\Open Scale project`.

Your objective is to transform `OpenCult` from `b02f678` (`v0.4.0`, build `5`) into `v0.5.0`, a clear, everyday wellness app for both **Cult Smart Scale** and **Cult Smart Scale Pro** that satisfies six concrete standards:

1. **Zero Technical Words, Zero Short Forms, Zero Internal Identifiers Anywhere in User Facing Screens:** Every label, unit, badge, error, permission card, summary pill, and dialog visible to a user uses plain everyday full-form words. Remove all abbreviations (`BMI`, `BMR`, `TDEE`, `HRV`, `RMSSD`, `RHR`, `HC`, `BLE`, `ECW`, `ICW`, `TBW`, `SMM`, `SMI`, `FFM`, `FFMI`, `FMI`, `WHO`, `HIIT`, `REM`, `kcal`, `bpm`, `ms`, `pts`, `idx`, `avg`, `min`, `max`, `30d`, `48h`, `eff`, `std`, `7D`, `30D`, `90D`, `1Y`, `Fat %`, `JSON`, `Anthropometry`), internal model codes (`CS-BF01`, `4E`, `8E`, `build 5`, `M-01`..`M-61`), and ASCII arrow separators inside visible copy. Only two scale names appear anywhere: **Cult Smart Scale** and **Cult Smart Scale Pro** (plus **Cult Smart Scale Pro (Foot Sensors)** when handles are not held).
2. **Unrestricted Lifetime Data Access (From Day 1 Forever):** Remove every hard slice and query ceiling (`takeLast(7)`, `take(8)`, `take(30)`, `limit = 60`, backup `limit = 1000`, backfill `limit = 500`, and unpaginated Supabase cloud pulls capped at 1,000 rows by PostgREST). Every reading since a user's first weigh-in stays accessible across local storage, cloud sync, analysis charts, metric dashboards, and backups.
3. **Complete Analysis Tab (`Analysis`) With Weekly, Monthly, Yearly, Lifetime, and Period Comparison Views:** Allow comparing Weekly, Monthly, Yearly, and Lifetime progress side by side with previous weeks, previous months, previous years, or starting baselines, alongside interactive multi-bucket charts that never clip or misalign taps.
4. **Samsung Health Style Click-Through Advanced Metric Dashboards & Research Documentation:** Tapping any metric card or parameter row anywhere (Home, Analysis, Measurement Detail, Body Segment Map, or Recovery) opens a dedicated full-screen **Advanced Metric Dashboard** pairing an interactive lifetime and comparison chart at the top with plain-English **Researched Reference Documentation** directly underneath (what it measures, personalized suitable range for your sex, age, and height, safe improvement habits, and real peer-reviewed scientific citations), styled with comfortable reading typography.
5. **Fewer Buttons & Strict Automatic Pro Option Hiding:** Simplify buttons across Home, Weigh-In, Measurement Detail, Analysis, Onboarding, and Settings. Whenever paired with **Cult Smart Scale**, automatically hide all Cult Smart Scale Pro options, filters, tabs, segmental cards, fluid split metrics, handle warnings, and Pro settings cleanly without dead toggles or locked badges. Fix Bluetooth model detection so standard 4-electrode scales are never misclassified as Pro.
6. **Hardware Reliability Verification & Clean Typography:** Fix font weight resource mapping bugs in `Type.kt`, add dedicated editorial reading styles, polish live weigh-in completion edge cases, and prove everything end to end on unit tests, UI tests, Android CLI, R8 release builds, emulator captures, and CI.

Preserve all existing comments and docstrings unrelated to your edits.

### 0. Pre-Edit Gates, Host Environment, and Honesty Contract

1. **Mandatory Pre-Edit Read Gate (`AGENTS.md §5`):**
   - Read `AGENTS.md`, `TRD.md`, `PRD.md`, `INVARIANTS.md`, `HALL_OF_SHAME.md`, `MICROENGINEERING.md`, and `MOTIONENGINEERING.md` before changing source files.
   - Run the `second-brain` Recall Gate (`project="opencult"`): `list_recent(n=5)`, `list_projects()`, `recall(query, project="opencult", topK=8)`, `recall(query, tag="failure", hops=1)`, `brief(project="opencult")`, and `get(id)` for every result with `truncated: true`.
   - Load and follow these skills from `C:\Users\imsov\.gemini\config\skills\`: `reverse-engineer-anything`, `android-cli`, `r8-analyzer`, `jetpack-compose-performance`, `android-permissions-security`, `humanizer`, `ralph-loop`, `systematic-debugging`, and `verification-before-completion`.
2. **Host Tools & Reference Rules:**
   - Android CLI (`C:\ProgramData\AndroidCLI\android.exe`), `adb.exe`, `emulator.exe` (`Medium_Phone_API_37.0`), `apktool.cmd` (`C:\Users\imsov\scoop\shims\apktool.cmd`), reference repositories `Both/occult` (`MIT`) and `Both/openscale` (`GPL-3.0-or-later`, keep `Both/` gitignored), and MCP servers `rea` and `second-brain`.
   - Keep `GPL-3.0-or-later` file headers when touching protocol or composition math modules.
3. **Anti-Sophistry & Regression Loop (`AGENTS.md §0, §5`):**
   - Never fabricate test exit codes, terminal output, file contents, packet decodes, Health Connect capabilities, or clinical references. Report `Verified: ...`, `Unverified: ...`, and `Unknown: ...` accurately in your final summary.
   - Every bug fixed here must be logged atomically in `HALL_OF_SHAME.md` (`SHAME-033+`), locked with binary rules in `INVARIANTS.md` (`INV-42+`), reflected in `MICROENGINEERING.md` and `MOTIONENGINEERING.md`, and backed by automated regression tests.
   - Run `humanizer` before writing any consumer prose, research documentation, release notes, or commit messages. Zero em dashes, zero en dashes, zero curly quotes, zero banned stock words, zero paired contrast filler phrases, and zero shallow participial tails.

### 1. Confirmed Defects and Gaps Found on `b02f678` (Fix Every One)

Audit findings verified verbatim on `b02f678` that MUST be remediated completely:

1. **Multi-Layer Lifetime Data Truncation (Critical Analysis & Sync Gaps):**
   - `feature/reports/src/main/kotlin/org/opencult/scale/feature/reports/ReportsScreen.kt:206-218`: `StippledBarChart` unconditionally runs `val lastSeven = filtered.takeLast(7)`, hiding every measurement beyond the most recent 7 weigh-ins even inside 90-day, 1-year, and All-Time filters, with zero Weekly, Monthly, or Yearly grouping.
   - `feature/home/src/main/kotlin/org/opencult/scale/feature/home/HomeScreen.kt:1248`: tapping a metric inside Home opens a shallow `ModalBottomSheet` taking `.take(30)` records, and the Recent list (`L1098`) stops at `.take(8)` without an inline path into complete lifetime records.
   - `feature/home/src/main/kotlin/org/opencult/scale/feature/home/MeasurementDetailScreen.kt:100`: `getRecentForProfile(m.profileId, limit = 60)` drops trends older than 60 records, and tapping a parameter row (`L488-558`) only opens a tiny bottom sheet.
   - `core/sync-supabase/src/main/kotlin/org/opencult/scale/core/sync/SupabaseSyncEngine.kt:571`: `sb.from("measurements").select().decodeList<MeasurementDto>()` performs one unpaginated PostgREST query, silently dropping lifetime rows past PostgREST's 1,000-row cap on multi-year cloud restores (same risk on `raw_ble_packets` or multi-member pulls). Implement keyset or range pagination (`range(offset, offset + pageSize - 1)` in batches of 500) until the returned page is smaller than `pageSize`.
   - `feature/profiles/src/main/kotlin/org/opencult/scale/feature/profiles/ProfilesScreen.kt:206, 208`: backup export queries `limit = 1000` per member, silently omitting older lifetime records on long-time users. Add an un-capped DAO query `getAllActiveForProfile(profileId)` so backup exports contain 100% of history.
   - `core/healthconnect/src/main/kotlin/org/opencult/scale/core/healthconnect/HealthConnectGateway.kt:900-905`: `backfillRecentMeasurements` caps at `limit = 500` and defaults `scaleModelName = "Cult Smart Scale"`. Paginate through un-synced lifetime measurements or inspect all historical rows accurately, passing the stored scale tier name (`Cult Smart Scale Pro` or `Cult Smart Scale`) on every record.

2. **Canvas Chart Overflow & Misaligned Tap Geometry (`CustomCharts.kt`):**
   - `core/designsystem/src/main/java/org/opencult/scale/core/designsystem/components/CustomCharts.kt:364-399`: `StippledBarChart` computes `barW = (((size.width - gap * (count - 1)) / count)).coerceIn(22.dp.toPx(), 48.dp.toPx())` and centers via `startX = (size.width - totalW) / 2f`. Two bugs break Weekly/Monthly/Yearly charts:
     1. When `count >= 9` on a `360dp` screen (e.g., 12 months or 24 weeks), forcing `barW >= 22.dp` with `10.dp` gap makes `totalW > size.width`, causing negative `startX` and bars clipping outside both canvas bounds.
     2. `detectTapGestures` divides full `size.width / entries.size` instead of mapping taps against `startX + idx * (barW + gap)` (`left .. left + barW`), causing wrong-bar selection whenever fewer than 7 bars exist or bars scroll.
   - Fix `StippledBarChart` by supporting horizontal scrolling inside a clipped container for large bucket counts (keeping readable minimum bar width `24.dp` and spacing while centering cleanly when `totalW <= viewportWidth`), auto-scrolling initially to the newest selected bucket, and computing tap index deterministically from the exact drawn bar hit intervals (plus a pure Kotlin helper function covered by unit tests).
   - Upgrade `MetricTrendLineChart` (`CustomCharts.kt:590-734`) to render optional horizontal healthy reference zone shading (`referenceBandLow .. referenceBandHigh`), optional previous-period comparison dashed curve, clean Y-axis minimum/maximum labels, and smart downsampling when plotting hundreds of lifetime points while always keeping exact first, last, minimum, maximum, and selected points intact.

3. **Hardware Tier Misclassification, Stale Pro Lock-In, and Missing Scale Management:**
   - `core/ble/src/main/kotlin/org/opencult/scale/core/ble/CultBleConstants.kt:106-115`: `suggestedTierForDiscovery` ends with an `else` fallback returning `ScaleTier.CULT_PRO_8E`, and `consumerDiscoveryName` (`L75-78`) labels unknown devices `"Cult Smart Scale Pro"`. Any 4-electrode scale advertising `"Cult Smart Scale"`, `"Cult Scale"`, `"FITDAYS"`, `"YUNMAI"`, or `"RUNSTAR"` (without `"FG2202"`) gets wrongly paired as Pro and enables Pro-only tabs and metrics for a non-Pro user. Reverse this default: classify as `CULT_PRO_8E` ONLY when the advertised name clearly indicates Pro (`"PRO"`, `"BODYPOD"`, `"CF586"`, `"8E"`) or when two-frequency `0xBE` or two-part `0xA3` frames arrive. Classify known standard names (`CS-BF*`, `1BYONE*`, `HEALTH SCALE`, `CHIPSEA*`, `FG2202`, `"CULT SMART SCALE"` without `"PRO"`) as `CULT_BF01_4E`. If an unknown generic device is discovered, ask the user gently once during pairing ("Is this Cult Smart Scale or Cult Smart Scale Pro?") with clear visual descriptions (4 foot sensors vs 8 sensors with pull-up handle).
   - `app/src/main/java/org/opencult/scale/MainViewModel.kt:96-102` and `core/bia/src/main/kotlin/org/opencult/scale/core/bia/BiaModels.kt:129-139`: `hasProHistory` keeps `capabilityMode == ScaleCapabilityMode.PRO` forever even after the user pairs a `Cult Smart Scale`, or if an old test or misclassified row exists. Update capability resolution order: when one or more paired `ScaleDeviceEntity` records exist for the active account, derive capability directly from the active or preferred paired scale (`cult_bf01_4e` maps to `STANDARD`, `cult_pro_8e` maps to `PRO`), respecting an explicit scale selection in Settings or Onboarding. Fall back to measurement history only when no paired scale exists yet.
   - `feature/onboarding/src/main/kotlin/org/opencult/scale/feature/onboarding/OnboardingScreen.kt:1264`: `selectedTier` defaults to `CULT_PRO_8E`, and `L233` avoids saving the chosen model if `preferredScaleModel` already exists. Default to `CULT_BF01_4E` unless Pro is explicitly chosen or paired, always save the user's confirmed scale model, and replace `"Primary Member Anthropometry"` (`L1413`) with `"About You"`.
   - `app/src/main/java/org/opencult/scale/OpenCultRootUi.kt`: add a reactive check so whenever `capabilityMode` changes to `STANDARD`, if `activeTab == OpenCultDestination.BODY_MAP`, switch cleanly to `OpenCultDestination.HOME`.
   - `feature/profiles/src/main/kotlin/org/opencult/scale/feature/profiles/ProfilesScreen.kt:250-474`: add `capabilityMode` parameter, add a clean **Switch Scale / Pair Scale / Remove Scale** action right inside the Connected Scale card (even when one scale is already paired!), and hide all Pro-exclusive settings or descriptions when `capabilityMode == STANDARD`. Add `softDeleteScaleDevice` + `setPreferredScaleModel` cleanly to `OpenCultRepository` and `ProfilesViewModel`.
   - `feature/bodymap/src/main/kotlin/org/opencult/scale/feature/bodymap/BodyMapScreen.kt:130-135`: update `tierForFat` so thresholds adapt cleanly to `BiologicalSex.MALE` vs `BiologicalSex.FEMALE`, and remove `"std"` and `"Fat %"` short forms (`L243, L285, L296`).

4. **Verified Jargon, Short Forms, Arrows, and Model ID Leaks (Audit Hits to Cleanse):**
   - `core/sync-supabase/src/main/kotlin/org/opencult/scale/core/sync/WeighInCommitCoordinator.kt:143-144`: change `"Cult Smart Scale Pro (8E)"` to `"Cult Smart Scale Pro"` and `"Cult Scale CS-BF01 (4E)"` to `"Cult Smart Scale"`.
   - `app/src/main/res/values/strings.xml:4`: rewrite `health_connect_rationale_body` in plain full-form English (`"resting metabolism"`, `"daily calorie balance"`, zero `"BMR"` or `"TDEE"`).
   - `app/src/main/java/org/opencult/scale/MainActivity.kt:58, 164, 238`: replace ASCII hyphen-greater-than arrows in permission messages with plain phrasing (`"Open Settings, select Permissions, then Nearby devices..."`).
   - `app/src/main/java/org/opencult/scale/MainViewModel.kt:91`: remove `"(build ${BuildConfig.VERSION_CODE})"` from consumer `appVersionLabel` (show `"Version ${BuildConfig.VERSION_NAME}"`, keeping build number inside hidden Developer Diagnostics if needed).
   - `core/bia/src/main/kotlin/org/opencult/scale/core/bia/RecoveryModels.kt:49-56` & `RecoveryScoreEngine.kt`: eliminate `"HRV"`, `"RMSSD"`, `"HC RHR"`, `"Scale HR"`, `"REM"`, `"eff"`, `"48h"`, `"30d"`, `"avg"`, `"ECW/TBW"`, `"TBW"`, `"BIA"`, and `"8E Fluid"`. Replace with natural full forms (`"Heart Rate Variability"`, `"Resting Heart Rate"`, `"Past 48 Hours of Training"`, `"Body Water Balance"`, `"30-day average"`, `"Rapid Eye Movement sleep"`, `"sleep efficiency"`, `"Fluid ratio"`, `"Whole-body hydration"`). Keep standard Cult Smart Scale hydration messages strictly whole-body (never mentioning `"ECW/TBW"` or `"8E"`).
   - `feature/home/src/main/kotlin/org/opencult/scale/feature/home/HomeScreen.kt`: replace `"Fat %.1f%%"` (`L1119`) with `"Body Fat 18.2 percent"`, replace `"kcal"` (`L694, L748`) with `"calories"`, replace `"HRV 66 ms"` and `"HRV --"` (`L992`) with `"Heart Rate Variability 66 milliseconds"` or `"Pulse Recovery"`, replace `"/ 48h"` (`L996`) with `"workouts in 48 hours"`, replace `"Deep 95m | REM 90m"` (`L1390`) with full `"minutes"` and `"Rapid Eye Movement"`, and remove `"Full Sheet"` (`L1014`) in favor of `"All Body Metrics"`.
   - `feature/reports/src/main/kotlin/org/opencult/scale/feature/reports/ReportsScreen.kt`: remove `"30D"`/`"7D"`/`"90D"`/`"1Y"` (`L81, L328`), `"Fat %"` (`L382`), `"pts"` (`L413`), `"idx"` (`L414`), `"Range Avg"`/`"Net Delta"` (`L456-476`), and `"Scale Pro"`/`"Smart Scale"` (`L89-90, L340-341`).
   - `feature/profiles/src/main/kotlin/org/opencult/scale/feature/profiles/ProfilesScreen.kt:417-452`: replace `"($hcCount permissions)"` and `"Export My Data (JSON)"` with `"Connected (${hcCount} active)"` and `"Save Personal Data Backup"`.
   - `core/healthconnect/src/main/kotlin/org/opencult/scale/core/healthconnect/HealthConnectGateway.kt:375`: replace `"HIIT"` with `"High-Intensity Interval Training"`.
   - `core/designsystem/src/main/java/org/opencult/scale/core/designsystem/theme/Type.kt:22`: fix `JetBrainsMonoFamily` `SemiBold` pointing to `jetbrains_mono_bold.ttf` (use `jetbrains_mono_medium.ttf` for `SemiBold`, or add proper editorial sans fonts cleanly).

5. **Phase 2 Heart Rate & Disconnect Settlement Verification (`core/ble`):**
   - Audit `ScaleSessionStateMachine.kt` and `CultBleController.kt:954-1002` against `Both/occult` and real captured frames: verify that if **Cult Smart Scale** locks weight in Phase 1, delivers single-frequency body resistance plus only 1 or 2 heart-rate frames (fewer than 3), and then powers off (`onDisconnected`), `confirmFeetOnlyReading()` or disconnect finalization commits the locked weight, computed body composition, and captured heart rate cleanly without dropping pulse or restarting scan mid-weigh-in. Add explicit regression tests for 1-frame, 2-frame, and 3-frame Phase 2 heart-rate captures and post-lock `onDisconnected`.

### 2. Plain-English Language Standard Across All Screens (`humanizer` Enforced)

Enforce this translation across every consumer-visible string in `:app`, `:core:bia`, `:core:healthconnect`, `:feature:onboarding`, `:feature:home`, `:feature:weighin`, `:feature:reports`, `:feature:bodymap`, `:feature:profiles`, and `strings.xml` (while leaving internal Room column names, Supabase columns, `MetricDefinition.id`, and hidden 7-tap Developer Inspector untouched):

1. **Full Forms Only (Zero Short Forms):**
   - Expand `"kcal"` and `"kcal/day"` to `"calories"` and `"calories per day"`.
   - Expand `"bpm"` to `"beats per minute"` and `"ms"` to `"milliseconds"`.
   - Expand `"kg/m2"` to `"Body Mass Index points"` or `"kilograms per square meter"` in full explanations, and show `"kilograms"` (`"kg"` only inside compact chart tick space where space forbids `"kilograms"`, never `"pts"`, `"idx"`, `"avg"`, `"min"`, `"max"`, `"std"`, `"eff"`). Prefer full `"kilograms"`, `"liters"`, `"percent"`, `"minutes"`, `"hours"`, `"days"`, `"years"` in labels, chips, summaries, and cards.
   - Rename `M-02` `"Body Mass Index"` subtitle/explanation cleanly (keep clear name `"Body Mass Index"` with zero `"BMI"` abbreviation anywhere!).
   - Rename `M-41` `"Basal Metabolic Rate"` to `"Resting Daily Calorie Burn"` (mentioning basal metabolism only in plain reading text, zero `"BMR"`).
   - Rename `M-42` `"Resting Daily Calories"` to `"Sedentary Daily Calorie Need"`.
   - Rename `M-43` `"Active Daily Calories"` to `"Active Daily Calorie Need"` (zero `"TDEE"`).
   - Rename `M-21..M-28` cleanly: `"Total Body Water Percentage"`, `"Total Body Water Weight"`, `"Total Body Water Volume"`, `"Water Outside Cells"`, `"Water Outside Cells Percentage"`, `"Water Inside Cells"`, `"Water Inside Cells Percentage"`, `"Cellular Water Balance"` (zero `"TBW"`, `"ECW"`, `"ICW"`).
   - Rename `M-15..M-16` cleanly: `"Lean Body Weight"` and `"Lean Mass Height Ratio"` (zero `"FFM"`, `"FFMI"`).
   - Rename `M-29..M-31` cleanly: `"Skeletal Muscle Weight"`, `"Skeletal Muscle Percentage"`, `"Muscle Height Balance"` (zero `"SMM"`, `"SMI"`).
   - Classify raw electrical resistance values (`M-08..M-11`: `"Whole-Body Resistance"`, `"High-Frequency Resistance"`, `"Extracellular Resistance"`, `"Intracellular Resistance"`) carefully: keep them in `FullBodyCompositionReport` for mathematical integrity and developer verification, mark their `standardConsumerVisible` / UI visibility carefully behind clean non-technical labels (`"Whole-Body Tissue Signal"`, etc., or hide raw electrical impedance metrics on consumer screens unless viewing full sensor details) so non-technical users are never confused by ohms!
2. **Global Verification Guard Test:**
   - Write an automated Kotlin unit test (`ConsumerCopyPolicyTest`) that inspects EVERY consumer UI `MetricDefinition`, `RecoverySignalKey`, `RecoveryScoreEngine` output, `CultBleConstants` display names, `ReportRange`, and `OpenCultDestination` label against an automated ban regex to confirm zero occurrences of `BMI`, `BMR`, `TDEE`, `HRV`, `RMSSD`, `RHR`, `ECW`, `ICW`, `TBW`, `SMM`, `SMI`, `FFM`, `FFMI`, `FMI`, `BLE`, `GATT`, `UUID`, `CS-BF`, `4E`, `8E`, `idx`, `pts`, `avg`, `eff`, `std)`, `kcal`, `bpm`, `ms\b`, `JSON`, `Anthropometry`, `30d`, `48h`, `HC `, or ASCII hyphen-greater-than arrows.

### 3. Complete Lifetime Analysis Page (`Analysis`): Weekly, Monthly, Yearly, Lifetime, and Comparisons

Rebuild `feature/reports` (`ReportsScreen.kt`, renamed tab label `"Analysis"`) into a clean, intuitive, complete analytics hub with zero missing history:

1. **Unconstrained Day-1 Lifetime Data Loading:**
   - Ensure `OpenCultRepository` exposes full un-capped active profile queries (`observeByProfile` and `getAllForProfile` without `LIMIT`), and `ReportsViewModel` consumes 100% of the active member's history from Day 1 (`SupabaseSyncEngine` pulls every remote page cleanly past 1,000 rows).
2. **Pure Period Aggregation & Comparison Engine (`core/bia` or `feature/reports`, unit tested):**
   - Group measurements cleanly along four user-selectable time granularities:
     - **Weekly:** ISO week buckets (`Week of Oct 19`..`Week of Nov 23`, or scrollable across all recorded weeks from Day 1).
     - **Monthly:** Calendar month buckets (`January 2026`, `February 2026`, ..., every month from Day 1).
     - **Yearly:** Calendar year buckets (`2024`, `2025`, `2026`, every year recorded).
     - **Lifetime:** Complete all-time series from the member's very first weigh-in through today.
   - Each aggregated bucket computes exact **Average**, **Lowest**, **Highest**, **Start Value**, **End Value**, **Reading Count**, and **Net Change**.
   - Add an intuitive **Compare Periods** control right inside Analysis:
     - Compare **Current vs Previous Period** automatically (`This Week vs Last Week`, `This Month vs Last Month`, `This Year vs Last Year`, or `Recent 30 Days vs First Recorded 30 Days` inside Lifetime view).
     - Also allow picking any two recorded weeks, months, or years (`Period A` vs `Period B`) using `OpenCultPillSelectorSheet` so users can compare e.g. `November 2026` directly against `June 2026` or `2026` against `2025`.
     - Display a crisp **Comparison Summary Bento Card**: Period A Average vs Period B Average, absolute change (`-2.4 kilograms`), percentage change (`-3.1%`), lowest/highest comparison, and plain-English interpretation (*"Lower average weight than last month"*), accompanied by overlaid visual trend bars or dual-line comparison inside `Canvas`.
3. **Scrollable High-Craft Charts & Metric Explorer:**
   - Replace the broken 7-bar cap (`takeLast(7)`) with horizontally scrollable `StippledBarChart` displaying **all buckets** in the selected granularity (every recorded week, every recorded month, every recorded year, or multi-year lifetime milestones), with accurate tap selection showing full date period, average value, and reading count in the floating dark pill.
   - Keep `BodyFatArcGauge` cleanly calibrated to biological sex (`Male`: Optimal `<= 18%`, Elevated `18..25%`; `Female`: Optimal `<= 25%`, Elevated `25..32%`) and full-form labels (`Optimal`, `Balanced`, `Elevated`, `High`).
   - Show a clean scrollable list of **All Body Metrics** right inside Analysis, grouped cleanly by category (`Weight & Balance`, `Body Fat`, `Muscle & Energy`, `Body Water`, plus `Arms, Legs & Trunk` when on `Cult Smart Scale Pro`). **Every single metric card is clickable** and navigates straight to the full Samsung Health style **Advanced Metric Dashboard**.
   - Also include a **"Lifetime Weigh-In Timeline"** section letting users scroll across all historical weigh-ins by month or year or open any specific weigh-in's `MeasurementDetailScreen`.

### 4. Samsung Health Style Advanced Metric Dashboard & Research Documentation

Create a shared, dedicated full-screen destination (`MetricAnalyticsDetailScreen`, navigated via `OverlayRoute.MetricDetail(metricId)` from **any** clickable metric card, parameter row, Bento card, or Analysis card on Home, Analysis, Measurement Detail, Body Map, or Recovery):

1. **Top Section: Full Interactive Metric Dashboard:**
   - **Plain-English Header:** Back button (`48dp`), full metric name (`"Body Fat Percentage"`), status pill (`"Healthy Range"` / `"Optimal"` / `"Elevated"` / `"Above Healthy Range"`), current headline reading in large tabular typography, unit in full words (`"percent"`, `"kilograms"`, `"calories per day"`), measurement date/time, and scale source (`Cult Smart Scale` or `Cult Smart Scale Pro`).
   - **Weekly / Monthly / Yearly / Lifetime Granularity Pills + Comparison Card:** Reuse the verified period aggregation engine right inside the metric's own dashboard! Users can view their weekly average, monthly average, yearly progression, and Day-1 lifetime curve for that exact metric, turn on **Compare Against Previous Period** (or compare any two periods), and inspect both an overlaid trend line chart (with shaded green/blue healthy target zone band) and the full chronological list of every historical entry for that metric.
2. **Bottom Section: Samsung Health Style Plain-English Research & Suitability Guide:**
   - Directly below the dashboard charts and comparison card, render a calm, well-spaced reading section modeled on Samsung Health's educational metric articles, backed by a verified in-app `MetricResearchCatalog` inside `:core:bia`:
     1. **What This Number Tells You:** Clear 2 to 3 sentence plain-language explanation free of textbook jargon.
     2. **Most Suitable Range For You:** Personalized visual scale bar showing Low, Optimal, Moderate, and High zones with a marker dot showing where the user sits today, plus exact numeric cutoffs adjusted for biological sex, age, and height (including explicit tables or zone rows so users see immediately what is suitable for their body profile).
     3. **What To Do Next (Practical Everyday Habits):** Tailored, practical wellness suggestions keyed to whether the user is currently below, inside, or above their suitable range (covering resistance exercise, steady daily walking, hydration consistency, protein intake, sleep regularity), followed by a brief clear note that home scale readings estimate trends using gentle electrical signals and do not replace medical advice.
     4. **Research & Clinical Sources:** Accurate, real, verifiable scientific references supporting the metric's formula and healthy bands (`World Health Organization Technical Report 894`, `Gallagher et al., American Journal of Clinical Nutrition 2000`, `Janssen et al., Journal of Applied Physiology 2000`, `Mifflin et al., American Journal of Clinical Nutrition 1990`, `Cunningham 1980`, `Kyle et al., Clinical Nutrition 2004`, `De Lorenzo et al., Journal of Applied Physiology 1997`, `Watson et al., American Journal of Clinical Nutrition 1980`, `American Heart Association Target & Resting Heart Rate Guidelines`). Never invent fake journals, years, authors, or DOIs.
   - Verify 100% metric coverage (`M-01..M-61` plus Recovery signals) via unit test so tapping any visible metric ALWAYS displays complete, verified, plain-English research documentation.

### 5. Typography Upgrade, Minimal Buttons, and Strict Pro Auto-Hiding

1. **Refined Reading & Telemetry Typography (`core/designsystem/theme/Type.kt`):**
   - Fix `JetBrainsMonoFamily` `SemiBold` resource mapping (`R.font.jetbrains_mono_medium` or proper font weights).
   - Upgrade local typography assets inside `core/designsystem/src/main/res/font/` and `Type.kt` (pair clean bundled local fonts such as `Plus Jakarta Sans` for crisp UI headings and tabular numbers with legible long-form reading weights and line height, without runtime network font downloads that fail offline).
   - Add dedicated editorial text styles on `OpenCultTypography` (`editorialHeading`, `editorialSubheading`, `editorialBody` with `15.sp` size and `24.sp` line height and comfortable letter spacing, `editorialCaption`, and `comparisonDelta`) designed for comfortable long-form reading on Samsung Health style documentation cards in both **Daylight Clinical Pastel** and **Obsidian Night Mode** at `1.0x` and `1.5x` accessibility font scales (`INV-13`, `INV-19`).
2. **Fewer Buttons & Clutter Reduction Across Every Screen:**
   - **Home:** Remove redundant multi-button rows and `"Full Sheet"` chips. Keep clean header (**Member Pill** + **Calendar Icon**), passive scale status line (`"Step onto your Cult Smart Scale anytime"`), Hero card, Overview Bento Grid, Composition Summary, Body Goals, Health Recovery Card, clickable **Body Metrics** section (all parameters for Cult Smart Scale or Pro in full plain form, tapping any row opens the Advanced Metric Dashboard), and Recent Weigh-Ins with a clean `"See All History"` link into Analysis.
   - **Weigh-In (`WeighInScreen`):** Zero redundant mode/protocol buttons. Calm animated progression, automatic save, automatic sync, and quiet return to Home.
   - **Measurement Detail (`MeasurementDetailScreen`):** Clean top bar, overflow action menu (`Switch Member`, `Delete`), plain full-form parameter groups where every row opens the **Advanced Metric Dashboard**.
   - **Profiles / Settings (`ProfilesScreen`):** Fewer top-level controls, clear **Household Members** list, **My Scale** card showing `"Cult Smart Scale"` or `"Cult Smart Scale Pro"` + battery level + clean `"Switch or Pair Scale"` action (and `"Remove Scale"` inside manage sheet), **Health Connect** status/toggle, **Appearance** (`Daylight`, `Obsidian`, `System`), **Weigh-In Sounds**, and **Personal Backup**. Retain the hidden 7-tap Developer Inspector trigger ONLY on the About text.
3. **Strict Automatic Hiding When Using Cult Smart Scale (`ScaleCapabilityMode.STANDARD`):**
   - Verify end to end across **all screens**:
     - Bottom Dock shows strictly **3 tabs**: `Home`, `Analysis`, `Settings` (`BODY_MAP` completely hidden).
     - `Analysis` hides any `Cult Smart Scale Pro` filter pill, hides `Arms, Legs & Trunk` segment category, hides `Extracellular Water` / `Intracellular Water` / `Body Cell Mass` / segmental metrics, and hides any handle tips.
     - `Home` and `Measurement Detail` show 100% of Cult Smart Scale's complete parameter set cleanly without any empty placeholder dashes (`"--"`) for Pro sensors, without `"Hold handles"` warnings, and with Hydration / Recovery cards showing whole-body hydration balance only.
     - `Settings` hides any Pro-only calibration/segmental options and cleanly reflects `"Cult Smart Scale"`.
     - If a user switches or pairs **Cult Smart Scale Pro**, `BODY_MAP` (`4 tabs`) and all Pro metrics activate automatically on the very next frame!

### 6. Mandatory Ralph-Loop Verification, Real Device/Emulator Proof, and Git Release

Stay inside a disciplined verification loop until 100% of code, UI tests, Android CLI checks, R8 checks, prose audits, living documents, and CI checks pass with zero warnings or regressions:

1. **Automated Unit & UI Verification Suites:**
   - Write thorough JUnit tests covering: lifetime un-capped queries, `SupabaseSyncEngine` multi-page pull past 1,000 rows, Weekly/Monthly/Yearly/Lifetime period aggregation math, Period-over-Period comparison deltas, `StippledBarChart` exact tap coordinate bounds for `1..24` bars, `CultBleConstants` non-Pro default hardware classification, active-device `ScaleCapabilityMode` switching (switching back from Pro to Cult Smart Scale cleanly updates `capabilityMode` to `STANDARD`), sex-aware `BodyMap` tiers, `ConsumerCopyPolicyTest` guaranteeing zero banned short forms/IDs/technical jargon, `MetricResearchCatalogTest` guaranteeing non-empty plain-English documentation & valid citations across 100% of metrics, and `ScaleSessionStateMachine` Phase 2 incomplete-HR disconnect completion.
   - Write Jetpack Compose UI tests verifying:
     - Daylight & Obsidian rendering at `360dp`, `412dp`, `1.0x`, `1.5x` font scale, and `ANIMATOR_DURATION_SCALE == 0`.
     - `STANDARD` (`Cult Smart Scale`) completely hides `Body Map`, Pro filters, Pro settings, and Pro metrics (`assertDoesNotExist`).
     - `PRO` (`Cult Smart Scale Pro`) enables `Body Map` and all Pro metrics.
     - Tapping a metric card opens the Advanced Metric Dashboard with Weekly/Monthly/Yearly/Lifetime tabs, Period Comparison card, and full Research Documentation below.
   - Run full Gradle verification cleanly:
     `./gradlew :app:testDebugUnitTest testDebugUnitTest :app:lintRelease :app:assembleDebug --no-daemon --max-workers=2 --console=plain`
2. **Android CLI (`android.exe`), Emulator, and R8 Verification:**
   - Inspect R8 release config and shrink output via `r8-analyzer` (verify `MetricResearchCatalog` serialization/Compose models and Supabase DTOs survive `isMinifyEnabled = true` cleanly).
   - Use `android.exe` and `adb` on the running Android emulator (`Medium_Phone_API_37.0`) to install the debug APK, exercise Onboarding, Home, Analysis (Weekly, Monthly, Yearly, Lifetime, and Compare), click a metric into the Advanced Dashboard and scroll Research Documentation, and check Settings (Cult Smart Scale auto-hide and Switch Scale). Capture view hierarchy and graphics/jank traces, and visually verify real captured emulator screenshots in both Daylight and Obsidian themes (`width` clipping `== 0`, overlapping text `== 0`, readable editorial typography).
3. **Humanizer & Hygiene Gate:**
   - Run automated PowerShell scan across changed Kotlin/XML/Markdown files checking zero em/en dashes, zero curly quotes, zero AI-telltale phrasing, zero secrets/URLs/tokens leaked, zero tracked files inside `Both/`.
4. **Living Governance, Git Commit, Push, CI, and Second Brain Close:**
   - Update `HALL_OF_SHAME.md`, `INVARIANTS.md`, `MICROENGINEERING.md`, and `MOTIONENGINEERING.md` in the same commit with full evidence.
   - Stage only tracked project deliverables (`git check-ignore` clean on `Both/` and `.env*`), commit GPG/SSH-signed strictly as `Souvik Dey <imsovikde@gmail.com>` with zero `Co-Authored-By` or agent trailers, push to `origin main`, and wait until both `Android Verification & Intelligent Release` and `CodeQL` GitHub Actions workflows finish green.
   - Update `second-brain` (`capsule:project:opencult` `current-state` slot and one canonical `handoff` entry linked via `part_of_project`).
```
