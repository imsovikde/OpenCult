# OpenCult Final Master Prompt: Hardware Truth, Phase 2 Heart Rate, Zero Fabrication, and Honest Samsung Sync

Work from repository `C:\Users\imsov\OneDrive\Desktop\Open Scale project` on branch `main` (building on signed commit `3b3cc23`, after Prompt 11 `25b5e38`, commit `fc586db`, and commit `8e04109`). Do not modify `prompts/01_*.md` through `prompts/12_*.md`, do not stage `.kotlin/`, and never track anything under `Both/` (`git check-ignore -q Both/`).

Physical device evidence captured on Galaxy S24 FE (`SM_S721B`, serial `192.168.31.171:34263`) against Cult Smart Scale (`CF:EA:06:10:52:42`) in `opencult.db` and static reverse engineering of `fit.cure.android` (`classes5.dex` `com.peng.ppscale.business.a.*` + ARM64 `libbh1BodyComposition.so`) exposed five severe production defects:
1. **Fabricated Body Composition Without Electrode Contact:** Standing on the plastic off-electrode edge of `CF:EA:06:10:52:42` (`18.70 kg`, `cf00004e07000000000086`, `bytes[1..2] = 00 00`, `bytes[5..7] = 00 00 00`) produced `z50 = null`, yet `BodyMetricsEngine.calculate()` still computed 42 Deurenberg/Watson/Mifflin/SMM compartments (`body_fat_pct = 5.0%`), saved them into Room, displayed `"Foot Sensors Active"` unconditionally in `WeighInStageContactCard`, and pushed synthetic body composition records into Health Connect.
2. **Broken `0xCF` Impedance Decode & Hallucinated Heart Rate (`44 bpm`):** Barefoot weigh-ins (`78.15 kg`) on `CF:EA:06:10:52:42` actually transmitted real 24-bit encrypted impedance in `bytes[5..7]` (`b4b70b`, `1d14b1`, `02043a`, `2b24e2`) AND matching 14-bit deci-ohm impedance in `bytes[1..2]` (`f094`, `2c95`, `fa94`, `0495`). `ScaleFrameParser.parse0xCf` only checked 16-bit `bytes[5..6]`, dropped all 4 real barefoot impedances (`z50 = null`), and misread `bytes[1] = 0x2c` (`LSB` of `0x152c = 5420 = 542.0 ohm`) during `bytes[2] = 0x95` as `44 bpm` heart rate. Meanwhile `ScaleSessionStateMachine.handleWeightFrame` also failed to filter `frame.isHistory` (`>= 18` bytes) and connect-time cached replay frames (`cf1895...`, `cf00c0...` arriving prior to live settling).
3. **Premature 6-Second Cutoff, Blank Auto-Restart Window, No Early Save Tick Button, & Duplicate DB Commits:** `CultBleController` armed `IDLE_AFTER_LOCK_TIMEOUT_MS = 6_000L` as soon as weight locked, finalizing before Phase 2 Heart Rate finished (~10 to 18 seconds). `WeighInScreen` closed to Home after `1500 ms` and called `clearSessionForIdle()` -> `cancelConnection()` + re-armed passive scan. Trailing Phase 2 frames or scale re-advertisements re-triggered auto-connect and popped open a second blank `--.-- kilograms` weigh-in window. Worse, `MainViewModel` (`sessionFingerprint = "$mac|$w|$count"`) and `WeighInViewModel` (default `"$mac|$w|$tierOrdinal|$count"`) committed every physical weigh-in twice (`~120 to 340 ms` apart).
4. **Tier Corruption in `scale_devices`:** `WeighInCommitCoordinator` wrote `modelTier = if (detectedTier == CULT_BF01_4E) "cult_bf01_4e" else "cult_pro_8e"`, so any `CULT_PRO_FEET_ONLY` downgrade overwrote a paired 4-electrode `Cult Smart Scale` into `cult_pro_8e` (`8` electrodes) and unlocked Pro-only tabs.
5. **Dishonest Samsung Health Popup & Incomplete Health Connect Grants:** Because `core/samsunghealth/libs/` has no `samsung-health-data-api*.aar`, `StubSamsungHealthPlatformBridge` threw `errorCode = 2003` whenever `"Connect Samsung Health"` was tapped, popping an in-app overlay card in `OpenCultRootUi` while leaving OpenCult absent from `Samsung Health -> Settings -> Apps`. Even with `.aar` bundled, `SamsungHealthGateway.requestPermissions` bundled `WRITE` and `READ` together in one call that fails atomically under read-only Developer Mode (`2003 ERR_ACCESS_CONTROL`). Meanwhile `ProfilesScreen` routed partial Health Connect grants (`15/18` missing `READ_EXERCISE` / `READ_HEART_RATE_VARIABILITY`) to settings instead of launching `hcPermissionLauncher`.

Execute all phases below in order. Verify everything empirically before claiming completion.

---

## Phase 0: Mandatory Pre-Flight Read & Environment Gate

1. Read these governance files completely before editing any source or test file:
   - `AGENTS.md`
   - `INVARIANTS.md` (`INV-01`..`INV-52`)
   - `HALL_OF_SHAME.md` (`SHAME-001`..`SHAME-039`)
   - `MICROENGINEERING.md`
   - `MOTIONENGINEERING.md`
   - `TRD.md` and `DRD.md`
   - `docs/SAMSUNG_HEALTH_REA_REPORT.md`
2. If an Android handset is attached via `adb devices`, inspect installed `org.opencult.scale` / `org.opencult.scale.debug`, check Health Connect permission grant status (`dumpsys package`), and inspect whether `core/samsunghealth/libs/` contains any `samsung-health-data-api*.aar`. Record exact findings truthfully. Never claim live Samsung Health AIDL writes or `.aar` compilation if no `.aar` is present on disk.

---

## Phase 1: Exact `0xCF` Protocol Reverse-Engineering Fix (`Cult Smart Scale`)

Reverse engineering of `fit.cure.android` (`com.peng.ppscale.business.a.a$6` & `c.c`) and ARM64 `libbh1BodyComposition.so` (`Bh11DecodeImpedance` at `0x0adc..0x0b18`) established the exact wire specification for `CF:EA:06:10:52:42` and compatible `PPDeviceProtocolTypeV2` / `V3` frames:

1. **Exact 24-Bit Impedance Decode (`Bh11DecodeImpedance`, `bytes[5..7]`):**
   Update `ScaleFrameParser.parse0xCf` (`core/ble/src/main/kotlin/org/opencult/scale/core/ble/ScaleFrameParser.kt`):
   - Compute 24-bit little-endian raw integer `raw24 = (b7 shl 16) or (b6 shl 8) or b5` (`bytes[5..7]`).
   - If `raw24 == 0` or `raw24 == 0x00FFFFFF`, decoded 24-bit impedance is `null` (open circuit / off-electrode / sensor error `65535`).
   - Otherwise compute the exact verified `Bh11DecodeImpedance` integer ohm value:
     ```kotlin
     fun decodeBh11Impedance24Bit(b5: Int, b6: Int, b7: Int): Int? {
         val raw24 = ((b7 and 0xFF) shl 16) or ((b6 and 0xFF) shl 8) or (b5 and 0xFF)
         if (raw24 == 0 || raw24 == 0x00FFFFFF) return null
         val upper = ((b6 and 0x0F) shl 8) or (b7 and 0xFF)
         val lower = ((b5 and 0xFF) shl 2) + ((b6 ushr 4) and 0x0F)
         val diff = upper - lower
         val ohm = diff / 2
         return ohm.takeIf { it in 150..1200 }
     }
     ```
   - Verify these exact real captured packets from `CF:EA:06:10:52:42` in `ScaleFrameParserTest`:
     - `cf00004e07000000000086` (`18.70 kg`, off-electrode) -> `null` (0 ohm)
     - `cf00c04b1460672c00007b07ea0b1d071537` (`51.95 kg` history) -> `723.0 ohm` (`isHistory = true`)
     - `cf00c04b141d161b00004007ea0b1d071618` (`51.95 kg` history) -> `723.0 ohm` (`isHistory = true`)
     - `cf00c0a01e0404440000f507ea0b1d0f111f` (`78.40 kg` history) -> `538.0 ohm` (`isHistory = true`)
     - `cff094871eb4b70b00003a` (`78.15 kg` barefoot) -> `536.0 ohm`
     - `cf2c95871e1d14b1000057` (`78.15 kg` barefoot) -> `542.0 ohm`
     - `cffa94871e02043a000004` (`78.15 kg` barefoot) -> `537.0 ohm`
     - `cf0495871e2b24e200002a` (`78.15 kg` barefoot) -> `538.0 ohm`
     - `cf1895871eaca6f2000023` (`78.15 kg` barefoot) -> `540.0 ohm`
   - Retain legacy plaintext fallback (`bytes[5..6]` in `150..1200` or deci-ohm `1500..12000 / 10.0`, plus `OneByone` `((b2 shl 8) or b1) / 10.0`) ONLY when `decodeBh11Impedance24Bit` returns `null` AND `raw24 != 0` AND `((b2 and 0x80) == 0)` AND the frame is explicitly legacy/non-zero, so `00 00 00` never triggers fallback.
2. **Exact Phase 2 Heart Rate State & `bytes[1..2]` Disambiguation (`isHeartRating` vs Final HR):**
   Per `com.peng.ppscale.business.a.a$6`:
   - In non-history (`bytes.size < 18` or coalesced duplicate truncated to 11B) `0xCF` frames when `statusByte == 0x00` and `weightKg >= 2.0`:
     - Combine `word12 = ((b2 and 0xFF) shl 8) or (b1 and 0xFF)`.
     - **Case A (`(b2 and 0xC0) == 0x80` and `word12 > 12000`):** Scale is actively in **Phase 2 Heart Rate measurement** (`isMeasuringHeartRate = true`, e.g. `b2 = 0x94` or `0x95`). Here `(((b2 and 0x3F) shl 8) or b1) / 10.0` is plaintext deci-ohm impedance matching `decodeBh11Impedance24Bit`. **`bytes[1]` MUST NOT be read as heart rate (`heartRateBpm = null`)**, preventing the fake `44 bpm` bug on `0x2c95`.
     - **Case B (`(b2 and 0xC0) == 0xC0` and `word12 > 12000`):** **Phase 2 Heart Rate phase completed (`isHeartRateCompleteFrame = true`, `isMeasuringHeartRate = false`)**. Now `b1` is the genuine measured heart rate: set `heartRateBpm = b1.takeIf { it in 35..220 }` (`0` means HR failed or user stepped off early -> `null`). `bytes[5..7]` carries final impedance.
     - **Case C (`b2 == 0x00` and `raw24 == 0`):** **Off-electrode / insulated weight-only locked frame** (`hasElectrodeImpedance = false`, `singleFreq50KhzOhm = null`, `heartRateBpm = null`, `isWeightOnlyOffElectrode = true`).
     - **Case D (V3 / explicit `statusByte == 0x36` or Pro `0x05`/`0x08`):** Retain existing V3 HR (`b1 in 35..220` when `statusByte == 0x36` or `statusByte == 0x04` HR complete and `(b2 and 0x80) == 0`) without breaking Runstar `0xA3`, Chipsea `0xCA`, or Pro 8E `0xBE + 0xDF`.
3. **Coalesced 20-Byte Frames, History Contamination Guard, & Stale Replay Rejection:**
   - Update `ScaleFrameParser.parse0xCf` coalesced 20-byte check to mirror `com.peng.ppscale.business.a.c.d`: handle both `bytes.size == 20` (40 hex chars) and `bytes.size >= 18`, ensuring XOR checksum + second `0xCF` header reliably drops coalesced trailing fragments before `parseHistoryTimestamp`.
   - **Critical fix in `ScaleSessionStateMachine.handleWeightFrame`:** Immediately ignore `frame.isHistory` frames (`if (frame.isHistory) return`) so morning history logs sent right after `F2 00` never pollute live `liveWeightKg` or `csBf01ImpedanceCandidates`.
   - **Connect-Time Stale Replay Guard:** Real `CF:EA:06:10:52:42` traces (`10/10` captures) send buffered prior-session frames (`cf 18 95 ...` / `cf 00 c0 ...`, `status == 0x00`) immediately upon connect (`seq = 0..4`) BEFORE the user's live step-on settling stream (`status == 0x01`) begins. Add `hasObservedLiveMotionOrSettling: Boolean` inside `ScaleSessionStateMachine`:
     - Any `status == 0x01` frame or `0xBE` / `0xDF` / `0xA2` / `0xA3` / unlocked `0xCA` frame sets `hasObservedLiveMotionOrSettling = true`.
     - If a `status == 0x00` (including `0x94`/`0x95`/`0xC0`) `0xCF` frame arrives BEFORE `hasObservedLiveMotionOrSettling == true`, store it as a candidate replay timestamp ONLY; do NOT update `liveWeightKg`, do NOT add impedance candidates, and do NOT transition out of `STEP_ON` unless EITHER `status == 0x01` arrives OR the user explicitly stays on the scale in a static pre-locked protocol (`>= 2.0 s` after connect with `>= 4` consecutive identical static non-replay `status == 0x00` frames at valid load). That blocks connect replays completely while preserving zero-settling static fallback if needed.

---

## Phase 2: Strict Zero-Fabrication Body Composition & Tier Protection

1. **Nullable Body Composition Fields (`BiaModels.kt`, `BodyMetricsEngine.kt`):**
   Refactor `FullBodyCompositionReport` so every BIA-derived metric is nullable (`Double?` / `Int?` / `String?`), while keeping only scale-direct and non-BIA geometric metrics non-null:
   - Non-null without BIA: `effectiveTier`, `plausibility`, `weightKg` (`M-01`, `DIRECT_HARDWARE`), `bmi` (`M-02`), `whoBmiCategory` (`M-03`), `idealWeightKg` (`M-04`), `weightDeltaToTargetKg` (`M-05`), `obesityDegreePct` (`M-06`), `standardWeightKg` (`M-64`).
   - Direct sensor optional (no fabrication): `heartRateBpm` (`M-07`) + `cardiacIndexScore` (`M-61`) ONLY when genuine hardware heart rate (`35..220` bpm) was received.
   - **Strict Null When `hasMeasuredBia == false` (no physiological `150..1200 ohm` whole-body 4E impedance and no valid 10-channel `0xBE`/`0xA3` Pro impedance):**
     Make ALL BIA compartments `null`: `bodyFatPct`, `fatMassKg`, `fmiKgPerM2`, `fatFreeMassKg`, `ffmiKgPerM2`, `subcutaneousFatPct`, `visceralFatIndex`, `tbwPct`, `tbwKg`, `tbwLiters`, `skeletalMuscleMassKg`, `smiKgPerM2`, `boneMassKg`, `proteinKg`, `bmrKcal`, `tdeeSedentaryKcal`, `tdeeKcal`, `metabolicAgeYears`, `compositeScore`, `weightControlKg`, `fatControlKg`, `muscleControlKg`, `physiqueType`, `fatGrade`, `dciKcal`, `waistHipRatio`, `healthEvaluation`, and all 4E/8E mineral/protein/segmental/cellular items (`value = null`, `formattedValue = "--"`, `statusLabel = "Electrodes Not Touched"`, `provenance = MetricProvenance.UNAVAILABLE_ON_TIER`).
   - Add a dedicated `hasMeasuredBia: Boolean` property on `FullBodyCompositionReport` (true ONLY when verified impedance `z50` passed plausibility).
   - Remove the old `else` branch in `BodyMetricsEngine.kt` (`lines 255..360`) that synthesized Deurenberg BF%, Watson TBW, `FFM * 0.56` skeletal muscle, bone mass, visceral fat, protein, and Mifflin BMR when `hasBia == false`.
   - Update `BodyMetricsEngineTest` (specifically replacing the `CULT_PRO_FEET_ONLY` fake-BF assertion at line 140) to verify `hasMeasuredBia == false`, `bodyFatPct == null`, `skeletalMuscleMassKg == null`, `tbwKg == null`, `boneMassKg == null`, `proteinKg == null`, `bmrKcal == null`, and non-null `weightKg` + `bmi` only!
2. **External Sync Guard (`HealthConnectGateway` & `SamsungHealthBodyCompositionMapper`):**
   - In `HealthConnectGateway.syncMeasurement`: gate `BodyFatRecord`, `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, and `BasalMetabolicRateRecord` on BOTH `metrics[...] != null` AND `provenance["body_fat_pct"] in setOf(DERIVED_8E_BIA.name, DERIVED_4E_BIA.name)`. For off-electrode / weight-only weigh-ins, write strictly `WeightRecord` + `HeightRecord` (plus `HeartRateRecord` only if `heartRateBpm != null`).
   - Verify `SamsungHealthBodyCompositionMapper.mapOutbound` continues writing weight/height only when `hasMeasuredBia == false`.
3. **Protect `scale_devices.modelTier` Against Weight-Only Corruption (`WeighInCommitCoordinator.kt`, `MainViewModel.kt`, `OpenCultRepository.kt`):**
   - Add an immutable `ScaleTier.isEightElectrodeHardware()` / explicit `hardwareModelTier` field so **`CULT_PRO_FEET_ONLY` from a `Cult Smart Scale` NEVER writes `"cult_pro_8e"` / `electrodeCount = 8` into `scale_devices`**! Only write `"cult_pro_8e"` when the paired/confirmed scale model OR received `0xBE`/`0xA3` frames prove 8-electrode hardware.
   - Preserve an existing `scale_devices` row's confirmed `modelTier` when a later weigh-in is weight-only (`CULT_PRO_FEET_ONLY`) instead of overwriting `cult_bf01_4e` -> `cult_pro_8e`.
   - Add an automatic startup / migration repair (`repairMisclassifiedBf01Devices`) for existing databases where `scale_devices.model_tier == "cult_pro_8e"` while `advertised_name` does NOT indicate Pro and `raw_ble_packets` has ZERO `0xBE` / `0xA3` packets, restoring `"cult_bf01_4e"` (`4` electrodes) so `capabilityMode` accurately reflects `"Cult Smart Scale"`.

---

## Phase 3: BLE Session Hold-for-Heart-Rate, Early Tick Button, No Blank Restarts, & Zero Duplicate Commits

1. **Refine `WeighInPhase` & State Transitions (`ScaleSessionStateMachine.kt`):**
   Extend `WeighInPhase` cleanly so the protocol phase is unambiguous:
   - `IDLE`
   - `SCANNING`
   - `CONNECTING`
   - `STEP_ON`
   - `WEIGHING_SETTLING` (weight stabilizing on scale)
   - `MEASURING_BODY_COMPOSITION` (4E/8E electrode contact detected; awaiting impedance lock or 8E handles)
   - `HOLD_HANDLES_BIA` (8E Pro handle capture + `0xBE` + `4 x 0xDF`)
   - `MEASURING_HEART_RATE` (Weight & impedance locked; scale actively measuring pulse with `(b2 & 0xC0) == 0x80`)
   - `WEIGHT_ONLY_LOCKED` (Weight locked with `0x00` & `bytes[5..7] == 000000`, no electrode contact detected)
   - `LOCKED_COMPLETE`
   - `ERROR`
   Include a single immutable `val sessionId: String = UUID.randomUUID().toString()` and `val hasElectrodeContact: Boolean = false` on `ScaleSessionSnapshot`.
   - On `Cult Smart Scale` (`CULT_BF01_4E`):
     - During `status == 0x01`: `phase = WEIGHING_SETTLING`.
     - As soon as `(b2 and 0xC0) == 0x80` (with valid impedance) arrives: transition immediately to `MEASURING_HEART_RATE`, capture `latestSingleFreqImp`, set `hasElectrodeContact = true`, keep `liveWeightKg` locked, and set `heartRateBpm = null` (measuring in progress).
     - When `(b2 and 0xC0) == 0xC0` (with prior live settling): set `heartRateBpm = frame.heartRateBpm` (if `35..220`, else `null`) and finalize IMMEDIATELY to `LOCKED_COMPLETE` (with weight + decoded 24-bit impedance + final HR if measured).
     - When `b2 == 0x00` and `raw24 == 0` (`status == 0x00`) after live settling: set `phase = WEIGHT_ONLY_LOCKED`, `hasElectrodeContact = false`, `latestSingleFreqImp = null`. If the user later shifts onto all 4 electrodes and `0x01` / `0x80` frames arrive before completion, transition smoothly into `MEASURING_BODY_COMPOSITION` / `MEASURING_HEART_RATE`!
2. **Abolish Premature 6s Cutoff During Heart Rate (`CultBleController.kt` & `CultBleConstants.kt`):**
   - **During `MEASURING_HEART_RATE` (`(b2 & 0xC0) == 0x80`):** DO NOT run `IDLE_AFTER_LOCK_TIMEOUT_MS = 6_000L`! Hold the GATT connection open patiently up to `MAX_POST_LOCK_SESSION_MS = 45_000L` waiting for `(b2 & 0xC0) == 0xC0`. Only finalize early if:
     1. Scale emits `0xC0` final packet,
     2. User taps the **Tick Mark (`✓`) Early Complete button** (`confirmEarlySave()`),
     3. Scale physically disconnects (`onDisconnected` -> finalize locked weight + decoded impedance, with `heartRateBpm = null` unless valid HR was finalized), or
     4. `45_000 ms` ceiling elapses.
   - **During `WEIGHT_ONLY_LOCKED` (`b2 == 0x00, bytes[5..7] == 00 00 00`):** Hold `WEIGHT_ONLY_GRACE_MS = 4_000L` (giving the user 4 seconds to adjust feet onto the metal electrodes or tap `✓` immediately), then finalize strictly Weight Only (`hasMeasuredBia = false`, zero fabricated BIA).
3. **Prevent Blank Auto-Restart Window (`CultBleController.kt`):**
   - Track `private val postCommitCooldownUntilMs = mutableMapOf<String, Long>()` (`POST_COMMIT_MAC_COOLDOWN_MS = 25_000L`) keyed by normalized uppercase MAC.
   - Whenever `clearCompletedSessionForIdle()` or a session commit occurs (especially after tapping `✓` early while the scale is still awake in Phase 2 HR!), record `postCommitCooldownUntilMs[mac] = now + 25_000L`, disconnect cleanly, and ignore passive-reconnect discovery hits for that MAC until cooldown expires OR a new user-initiated manual scan starts.
   - Never open a fresh active `WeighInScreen` (`autoOpenWeighInRequests`) from `MainViewModel` merely on `CONNECTING` before GATT connects or solely for trailing advertisements inside the cooldown window; keep `STEP_ON` -> `WEIGHING_SETTLING` responsive for genuine fresh step-ons while stopping phantom Phase 2 restarts completely.
4. **Fix Duplicate Commits (`WeighInCommitCoordinator.kt`, `MainViewModel.kt`, `WeighInScreen.kt`):**
   - Consolidate hardware session auto-commit to pass `sessionFingerprint = snap.sessionId` (never `$mac|$w|${capturedFrames.size}`!), and retain an in-memory synchronized `committedSessionIds` ring buffer (`LinkedHashSet` capped at 64 entries) inside `WeighInCommitCoordinator` that is NOT wiped by `clearSessionDedup()`.
   - When both `MainViewModel` and `WeighInScreen` observe `LOCKED_COMPLETE`, `commitWeighIn` executes atomically once under `commitMutex` and returns the cached `WeighInCommitResult` on the duplicate caller (`0` duplicate rows in `measurements`, `raw_ble_packets`, `HealthConnect`, or `SamsungHealth`).
   - Hold `WeighInScreen` post-commit display cleanly (or close after `1500 ms` ONLY after recording the post-commit MAC cooldown), and add `onConfirmEarlySave` wired directly to a **Tick Mark (`✓`)** action button.

---

## Phase 4: Honest Detection-Stage UI, Early Save Tick (`✓`), & Plain-English Weight-Only Views

Update `WeighInScreen`, `HomeScreen`, `MeasurementDetailScreen`, `ReportsScreen`, and `ConsumerCopyPolicyTest`:

1. **Unmistakable Live Stage Card (`WeighInScreen.kt`):**
   - **`WEIGHING_SETTLING`:** Pill `"Measuring Weight"`, live rolling kilograms (`tnum`), progress bar `"Hold steady while weight locks"`.
   - **`MEASURING_BODY_COMPOSITION` / `HOLD_HANDLES_BIA`:** Locked weight stays visible (`never --.--`), honest status pill `"Measuring Body Composition"` (or `"Hold Handlebar Grips"` on Pro 8E when handle sensors engage), chip `"Electrode Contact Confirmed"` ONLY when `session.hasElectrodeContact` is true.
   - **`MEASURING_HEART_RATE`:** Locked weight stays pinned in Hero Typography (`78.15 kilograms`), pill `"Measuring Heart Rate"`, animated pulse indicator `"Detecting Heart Rate, Stay Still"`, chip `"Foot Sensors Active"` ONLY when `session.hasElectrodeContact` is true, PLUS a prominent **Tick Mark (`✓`) `"Save Now"`** `>= 48.dp` 4-stage Micro-Action button (`Icons.Rounded.Check` + clear `"Save Without Heart Rate"` or compact `"✓ Save"` label that wraps cleanly at `1.5x` fontScale!) calling `onConfirmFeetOnly` -> immediately locks & saves weight + decoded impedance!
   - **`WEIGHT_ONLY_LOCKED`:** Locked weight stays visible, amber/peach honest chip `"Electrodes Not Touched"`, pill `"Weight Only Ready"`, body `"Step barefoot on all 4 metal sensors for body composition, or tap Save Now for weight only."`, plus the **Tick Mark (`✓`) `"Save Weight Only"`** button (`>= 48.dp`).
   - Do not show `"Foot Sensors Active"` anywhere unless `hasElectrodeContact == true`.
2. **Honest Weight-Only Storage & Display Across Home / Detail / Analysis (`HomeScreen`, `MeasurementDetailScreen`, `ReportsScreen`):**
   - Hero & Bento cards for a Weight-Only reading display exact `weight_kg`, non-fabricated `--` for Body Fat / Muscle / Water, honest status badge `"Weight Only"`, and `"Step barefoot on all 4 electrodes for body composition"` guidance instead of synthetic `5.0%` or `"42 metrics"`.
   - `HomeScreen` / `MeasurementDetailScreen` metric count pill shows only non-null recorded metrics (`"Weight Only (2 measurements)"` or `"Measured: Weight, Body Mass Index"`), never claiming `"42 metrics"` on off-electrode weigh-ins.
   - `PeriodAnalyticsEngine` excludes `null` BIA metrics cleanly from Body Fat / Muscle / Water / BMR trend series (interpolating or skipping absent days cleanly, never plotting `0.0` or synthetic `5.0%` points).

---

## Phase 5: Honest Samsung Health Consent UX, Read Fallback, & Complete Health Connect Grants

1. **Remove Fake In-App Popup Banner (`MainActivity.kt`, `OpenCultRootUi.kt`):**
   - Stop throwing `permissionFeedback` overlay banners over the top of the screen when `!shSnapshot.sdkBundled` (`StubSamsungHealthPlatformBridge`). An in-app popup card must never impersonate or substitute for Samsung Health's native permission prompt.
   - Keep `permissionFeedback` solely for genuine runtime Android system errors (for example, Bluetooth adapter disabled when system prompt fails).
2. **Honest Inline Samsung Health State & Smart Read-Only Fallback (`SamsungHealthGateway.kt`, `ProfilesScreen.kt`, `OnboardingScreen.kt`):**
   - **`When BuildConfig.SAMSUNG_HEALTH_SDK_BUNDLED == false` (`sdkStub`):**
     - Label the card status honestly inline: `"Direct SDK Not Included (Health Connect Sync Active)"`.
     - Replace the misleading `"Connect Samsung Health"` button that triggered a fake popup with:
       - Primary action **"Sync via Health Connect"** (routes to Health Connect consent or Samsung Health app launch), and
       - Secondary inline expandable **"Partner Setup Details"** explaining cleanly: (a) in public open-source builds without Samsung's proprietary `samsung-health-data-api-1.1.0.aar`, Samsung Health receives all OpenCult body composition and heart rate data automatically through Google Health Connect (`Samsung Health -> Settings -> Health Connect`), and (b) Partner developers with the `.aar` stage it in `core/samsunghealth/libs/` and enable Samsung Health Developer Mode (`Settings -> About Samsung Health -> tap Version 10 times`).
   - **`When BuildConfig.SAMSUNG_HEALTH_SDK_BUNDLED == true` (`sdkEnabled`):**
     - In `SamsungHealthGateway.requestPermissions(activity)`: first call `bridge.requestPermissions(activity, coreConsentScopes)` (`READ + WRITE`). If `ERR_ACCESS_CONTROL (2003)` occurs (common when Samsung Health Developer Mode allows Data Read without a Partner Write Access Code), **immediately fall back to `bridge.requestPermissions(activity, readOnlyConsentScopes)`** so Samsung Health's genuine system permission bottom sheet launches cleanly and registers OpenCult inside `Samsung Health -> Settings -> Apps` (`PermissionAppListActivity`), while marking state `WRITE_APPROVAL_REQUIRED` and surfacing inline write-approval notes (keeping Health Connect writes active!).
3. **Complete Health Connect Permission Recovery (`ProfilesScreen.kt`, `OnboardingScreen.kt`, `MainViewModel.kt`, `HealthConnectGateway.kt`):**
   - Expose `hcPermissionSummary: StateFlow<HealthConnectPermissionSummary>` (or `missingCoreCount`) on `MainViewModel`.
   - On both `OnboardingScreen` Step 3 and `ProfilesScreen` Connected Health Apps: whenever **any core Health Connect permission is missing** (for instance `15/16` where `READ_EXERCISE` or `READ_HEART_RATE_VARIABILITY` was added after initial grant), show exact status `"Partial Access (X of Y active)"` and keep the button wired directly to **`onRequestHealthConnectPermissions()` (`hcPermissionLauncher.launch(...)`)** labeled `"Grant All Health Connect Access"` instead of routing to Android Settings. Route to `openHealthConnectSettings()` ONLY after all core requested permissions are granted (plus keep explicit opt-in toggles in Settings for `Resting Heart Rate` and `Background Read` so users can reach `18/18` explicitly).

---

## Phase 6: Ledgers, Verification, Hardware DB Tests, & Atomic SSH-Signed Commits

1. **Governance Ledgers & `MICROENGINEERING` / `MOTIONENGINEERING`:**
   - Append mechanistic entries in `HALL_OF_SHAME.md` (`SHAME-040`+ covering: un-decoded 24-bit `0xCF` impedance + `0x94/0x95` LSB fake HR; off-electrode Deurenberg/Watson BIA fabrication + `"Foot Sensors Active"` lie; 6s Phase 2 HR cutoff + blank restart loop + duplicate commits; `scale_devices` `cult_bf01_4e -> cult_pro_8e` corruption; and stub `2003` popup / atomic RW permission failure).
   - Add binary invariants `INV-53`, `INV-54`, `INV-55` in `INVARIANTS.md` covering Hardware Truth (zero BIA fabrication without physiological impedance), Phase 2 Heart Rate patience + Early Tick Mark + Post-Commit MAC Cooldown + Single-Commit Session ID, and Honest Samsung/HC Consent UX.
   - Update `MICROENGINEERING.md` / `MOTIONENGINEERING.md` for the Early Save `✓` Micro-Action button and `MEASURING_HEART_RATE` / `WEIGHT_ONLY_LOCKED` stage states.
2. **Mandatory Automated Verification (Quote Exact Commands & Exit Codes):**
   - Run `:core:bia:test`, all unit & Robolectric suites `.\gradlew.bat :core:bia:test testDebugUnitTest :app:lintRelease :app:analyzeReleaseR8Config :app:assembleRelease`.
   - Verify automated tests cover:
     - All 10 real captured `CF:EA:06:10:52:42` hex fixtures (`000000`, `60672c`, `1d161b`, `040444`, `46454a`, `aca6f2`, `b4b70b`, `1d14b1`, `02043a`, `2b24e2`).
     - Zero fake `44 bpm` during `(b2 & 0xC0) == 0x80`; true HR parsed on `(b2 & 0xC0) == 0xC0`; history & pre-step stale connect frames ignored.
     - Zero fabricated BIA metrics when `hasMeasuredBia == false` (off-electrode `18.70 kg` emits `bodyFatPct == null`, `skeletalMuscleMassKg == null`, `tbwKg == null`, `bmrKcal == null`, Health Connect writes `WeightRecord` only).
     - `ScaleSessionStateMachine` holds through `(b2 & 0xC0) == 0x80` Past 6s without premature completion, saves on `(b2 & 0xC0) == 0xC0` or `confirmEarlySave()`, ignores trailing MAC hits during 25s post-commit cooldown, and `WeighInCommitCoordinator` deduplicates by `sessionId` across concurrent `MainViewModel` + `WeighInViewModel` callers.
     - `WeighInCommitCoordinator` preserves `"cult_bf01_4e"` on weight-only steps and repairs polluted `cult_pro_8e` rows.
     - Samsung Health stub UX fires no fake in-app popup banner, `sdkEnabled` splits read fallback cleanly on `2003` simulation test, and partial Health Connect grants trigger `onRequestHealthConnectPermissions`.
3. **Live Physical Device Verification on `SM_S721B` + `CF:EA:06:10:52:42`:**
   - Install updated APK cleanly on `SM_S721B` (`192.168.31.171:34263`), test real scale scenarios (if scale is awake with user):
     1. **Off-electrode plastic step:** saves weight only (`bodyFatPct = null`), `0` fake BF/muscle/water/bone, `0` Health Connect `BodyFatRecord`, displays honest `"Weight Only"` + `✓ Save`.
     2. **Barefoot wait through Heart Rate:** holds calmly past 6s during `"Measuring Heart Rate"`, keeps locked weight visible, captures real decoded `~536..542 ohm` BIA + final HR (or clean `null` if stepped off), `1` single DB row (`0` duplicates), `0` blank second weigh-in restart window.
     3. **Early `✓` Tick Save:** tapping `✓` saves weight + BIA cleanly and suppresses blank auto-reopen for trailing Phase 2 frames.
     4. **Settings / Onboarding Health Connect & Samsung Health:** verify `16/16` (or `18/18`) Health Connect permissions prompt cleanly without settings redirect dead-end, and Samsung Health shows truthful inline bridge state with zero fake overlay popup.
   - Report strict boundaries: `Verified: ...`, `Unverified: ...`, `Unknown: ...`.
4. **Git Hygiene (`AGENTS.md §4.3`):**
   - Commit logically separated, SSH-signed (`git commit -S`) commits authored solely by `Souvik Dey <imsovikde@gmail.com>` with zero `Co-Authored-By`, `Generated with`, or AI trailers. Never force-push `main`.
