# Body Composition Math & 75 Metrics

All body composition math lives in the pure-Kotlin JVM module `:core:bia` (`BodyMetricsEngine`), with zero Android framework dependencies so every equation executes in sub-millisecond JVM unit tests.

---

## Tier Capability Modes (`ScaleCapabilityMode`)

1. **`STANDARD` (`CS-BF01`, 4-Electrode):**
   - Uses verified `50 kHz` foot-to-foot impedance (`ohm`), weight (`kg`), height (`cm`), age, biological sex, and activity/athlete profile.
   - Surfaces **25 consumer-visible metrics** across whole-body composition, hydration, bone/protein mass, metabolic rate, cardiac resting indicators, and weight-control guidance.
   - Hides 8-electrode handle-only segmental outputs rather than guessing arm or trunk ratios.
2. **`PRO` (`Cult Smart Scale Pro`, 8-Electrode):**
   - Incorporates dual-frequency `20 kHz` / `100 kHz` 10-channel impedance arrays from `0xBE` packets.
   - Resolves **75 total metrics (`M-01`..`M-75`)** including Left Arm, Right Arm, Trunk, Left Leg, and Right Leg lean mass, muscle percentage, fat mass, and extracellular vs intracellular water balance.

---

## Strict Zero-Fabrication Contract (`INV-54`)

- If you step on the scale wearing socks, step off before bioimpedance settles, or press Early Save before valid contact stabilizes (`hasMeasuredBia == false`), OpenCult records only your **measured weight (and confirmed hardware heart rate if present)** while leaving BMI, WHO category, ideal weight, standard weight, obesity degree, cardiac index score, and every bioimpedance metric `null` (`MetricProvenance.UNAVAILABLE_ON_TIER`, `INV-63`).
- OpenCult **never falls back** to synthetic anthropometric regressions (height/age-only formulas) when bioimpedance is absent.
- Period analytics (`PeriodAnalyticsEngine`) automatically filter out weight-only rows when computing body fat, skeletal muscle, and hydration trends so gaps never skew moving averages.

---

## Complete Parameter Categories

- **Core Weight & Mass:** Weight, BMI (consumer label: Body Mass Ratio / Weight Index), Ideal Weight, Weight Control, Fat Control, Muscle Control.
- **Body Fat & Adiposity:** Body Fat Percentage, Body Fat Mass, Visceral Fat Index, Subcutaneous Fat Percentage & Mass, Lean Body Mass, Obesity Degree, WHR / Body Shape estimation when BIA confirmed.
- **Muscle & Tissue:** Skeletal Muscle Percentage & Mass, Soft Lean Mass, Muscle Mass, Bone Mineral Mass, Protein Mass.
- **Fluid & Hydration:** Total Body Water (TBW %), Intracellular Water (ICW), Extracellular Water (ECW), ECW/ICW Balance Ratio.
- **Metabolism & Scoring:** Basal Metabolic Rate (kcal/day), Total Daily Energy Expenditure (activity-weighted), Body Age estimate, Composite Body Score (`0..100`), Body Type classification.
- **Segmental Analysis (Pro 8E Only):** Separate muscle and fat mass & percentage across Right Arm, Left Arm, Trunk, Right Leg, and Left Leg.
- **Readiness Context:** Resting Heart Rate (`bpm` captured on-scale), Heart Rate Variability, Sleep stage summary, and Workouts imported cleanly from Health Connect or Samsung Health.
