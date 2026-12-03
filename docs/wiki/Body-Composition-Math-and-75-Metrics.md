# Body composition math and 75 metrics

All body composition equations reside inside the pure-Kotlin JVM module `:core:bia` (`BodyMetricsEngine`) with no Android framework dependencies, allowing sub-millisecond JVM verification in unit tests.

## How do Standard and Pro capability modes differ?

OpenCult adapts visible screens and outputs dynamically based on `ScaleCapabilityMode` and measured electrode signals. In `STANDARD` mode (`CS-BF01` or handle-stowed Pro 8E), OpenCult computes whole-body composition from `50 kHz` foot impedance (`ohm`), weight (`kg`), height (`cm`), age, biological sex, and activity profile, surfacing **42 consumer-visible metrics** (out of **44** non-Pro catalog entries, keeping raw impedance and timestamp hidden from consumer lists) while omitting arm and trunk estimates. In `PRO` mode (`Cult Smart Scale Pro 8E` with handle contact), it incorporates dual-frequency `20 kHz` and `100 kHz` 10-channel arrays from `0xBE` packets to resolve **75 total metrics (`M-01..M-75`)**, including 31 Pro-only extracellular/intracellular fluid ratios (`ECW`/`ICW`) and 5-segment muscle and fat metrics across Left Arm, Right Arm, Trunk, Left Leg, and Right Leg.

## What happens when bioelectrical impedance is missing?

OpenCult enforces a zero-fabrication contract (`INV-54`, `INV-63`) whenever `hasMeasuredBia == false`, such as stepping onto the scale wearing socks, lifting feet early, or tapping Early Save before impedance locks. It saves only measured weight (and confirmed hardware heart rate if recorded) while setting BMI, WHO BMI category, ideal weight, standard weight, obesity degree, cardiac index score, reference ranges, and all bioimpedance compartments to `null` (`MetricProvenance.UNAVAILABLE_ON_TIER`). OpenCult never computes body fat from height/age-only formulas, and `PeriodAnalyticsEngine` filters weight-only rows out of body fat and skeletal muscle trend curves.

## What metric categories are included in `M-01..M-75`?

`BodyMetricsEngine` groups outputs into seven categories tailored to consumer readability (`ConsumerCopyPolicyTest`) and `MetricResearchCatalog` sex-, age-, and height-calibrated zone bands:

1. Weight and Balance: Weight, BMI (consumer label: Body Mass Ratio / Weight Index), Ideal Weight, Standard Weight, Weight Control, Fat Control, Muscle Control.
2. Body Fat: Body Fat Percentage, Body Fat Mass, Visceral Fat Index, Subcutaneous Fat Percentage and Mass, Lean Body Mass, Obesity Degree, Waist-Hip Ratio (`PRO` tier).
3. Muscle and Energy: Skeletal Muscle Percentage and Mass, Soft Lean Mass, Muscle Mass, Muscle Rate, Basal Metabolic Rate (`kcal/day`), Active Calorie Need (`TDEE`), Metabolic Age, Composite Body Score (`0..100`), Body Type classification.
4. Body Water: Total Body Water (`%` and `L`), Intracellular Water (`ICW`, `PRO`), Extracellular Water (`ECW`, `PRO`), `ECW/ICW` Balance Ratio (`PRO`).
5. Bone and Protein: Bone Mineral Mass, Bone Mineral Percentage, Protein Mass, Protein Percentage.
6. Arms, Legs, and Trunk (`PRO` 8E Only): Lean mass, skeletal muscle percentage, and fat percentage and mass across Right Arm, Left Arm, Trunk, Right Leg, and Left Leg.
7. Readiness Context: Resting heart rate (`bpm`), heart rate variability (`ms`), sleep stage duration, and recent workouts merged when Primary Health Connect / Samsung Health read permissions are active.
