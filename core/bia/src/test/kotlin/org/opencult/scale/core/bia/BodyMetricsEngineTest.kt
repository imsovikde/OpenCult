package org.opencult.scale.core.bia

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BodyMetricsEngineTest {

    private val defaultUser = UserAnthropometry(
        sex = BiologicalSex.MALE,
        ageYears = 30,
        heightCm = 178.0,
        activityLevel = ActivityLevel.MODERATE,
        athleteMode = false,
        dailyStepsAvg = 7800,
        targetWeightKg = 72.0,
    )

    private val bodyPod10ChannelImpedance = DualFreqImpedance(
        lowRightArmOhm = 307.4,
        lowLeftArmOhm = 311.3,
        lowTrunkOhm = 26.8,
        lowRightLegOhm = 242.1,
        lowLeftLegOhm = 256.2,
        highRightArmOhm = 267.6,
        highLeftArmOhm = 275.5,
        highTrunkOhm = 24.5,
        highRightLegOhm = 219.1,
        highLeftLegOhm = 229.5,
    )

    @Test
    fun emits_all_75_prd_metrics_aligned_with_catalog_and_mass_conservation() {
        val report = BodyMetricsEngine.calculate(
            anthropometry = defaultUser,
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 74.8,
            heartRateBpm = 68,
            dualFreqImpedance = bodyPod10ChannelImpedance,
        )

        assertThat(report.effectiveTier).isEqualTo(ScaleTier.CULT_PRO_8E)
        assertThat(report.plausibility.passed).isTrue()
        assertThat(report.metrics).hasSize(75)
        assertThat(report.metrics.map { it.prdCode }.distinct()).hasSize(75)
        assertThat(report.metrics.map { it.id }.distinct()).hasSize(75)
        assertThat(report.metrics.first().prdCode).isEqualTo("M-01")
        assertThat(report.metrics.first { it.prdCode == "M-03" }.id).isEqualTo("who_bmi_category")
        assertThat(report.metrics.first { it.prdCode == "M-03" }.formattedValue).isEqualTo("Normal")
        assertThat(report.metrics.first { it.prdCode == "M-08" }.id).isEqualTo("impedance_50khz_ohm")
        assertThat(report.metrics.first { it.prdCode == "M-23" }.id).isEqualTo("tbw_liters")
        assertThat(report.metrics.first { it.prdCode == "M-41" }.id).isEqualTo("bmr_kcal")
        assertThat(report.metrics.first { it.prdCode == "M-41" }.formattedValue).doesNotContain(".")
        assertThat(report.metrics[55].prdCode).isEqualTo("M-56")
        assertThat(report.metrics[55].id).isEqualTo("bilateral_muscle_symmetry_idx")
        assertThat(report.metrics.first { it.prdCode == "M-62" }.id).isEqualTo("health_evaluation_grade")
        assertThat(report.metrics.first { it.prdCode == "M-63" }.id).isEqualTo("dci_kcal")
        assertThat(report.metrics.first { it.prdCode == "M-64" }.id).isEqualTo("standard_weight_kg")
        assertThat(report.metrics.first { it.prdCode == "M-65" }.id).isEqualTo("waist_hip_ratio")
        assertThat(report.metrics.last().prdCode).isEqualTo("M-75")
        assertThat(report.metrics.last().id).isEqualTo("trunk_muscle_pct")
        assertThat(report.physiqueType).isNotEmpty()
        assertThat(report.fatGrade).isIn(listOf("Lean", "Healthy", "Overfat", "Obese"))
        assertThat(report.metrics.none { it.id == "whr_estimate" }).isTrue()

        // Cole fluid conservation: ECW + ICW == TBW and R0 > Zlow > Zhigh > Rinf
        assertThat(report.coleR0Ohm!!).isGreaterThan(bodyPod10ChannelImpedance.wholeBodyLowOhm)
        assertThat(report.coleRinfOhm!!).isLessThan(bodyPod10ChannelImpedance.wholeBodyHighOhm)
        assertThat(report.ecwKg).isNotNull()
        assertThat(report.icwKg).isNotNull()
        assertThat(report.ecwKg!! + report.icwKg!!).isWithin(0.001).of(report.tbwKg!!)
        assertThat(report.ecwTbwRatio!!).isIn(com.google.common.collect.Range.closed(0.34, 0.45))

        // 4-compartment mass closure: Fat + TBW + Protein + Mineral == Weight
        val mineralKg = report.metrics.first { it.id == "mineral_mass_kg" }.value!!
        assertThat(report.fatMassKg!! + report.tbwKg + report.proteinKg!! + mineralKg)
            .isWithin(0.05)
            .of(report.weightKg)

        // Segmental 5-part mass conservation (M-46..M-55)
        assertThat(report.segmentalMuscle!!.sumKg).isWithin(0.001).of(report.skeletalMuscleMassKg!!)
        assertThat(report.segmentalFat!!.sumKg).isWithin(0.001).of(report.fatMassKg)
        // Asymmetry sensitivity check: highRightLegOhm (219.1) != highLeftLegOhm (229.5) -> RL > LL muscle
        assertThat(report.segmentalMuscle.rightLegKg).isGreaterThan(report.segmentalMuscle.leftLegKg)
        assertThat(report.heartRateBpm).isEqualTo(68)
    }

    @Test
    fun whole_body_dual_freq_averages_match_bodypod_10_channel_vector() {
        assertThat(bodyPod10ChannelImpedance.wholeBodyLowOhm).isWithin(0.01).of(585.3)
        assertThat(bodyPod10ChannelImpedance.wholeBodyHighOhm).isWithin(0.01).of(520.35)
    }

    @Test
    fun implausible_8e_impedance_downgrades_to_feet_only_and_suppresses_segmental_ecw_claims() {
        val zeroedHandle = bodyPod10ChannelImpedance.copy(
            lowRightArmOhm = 0.0,
            highRightArmOhm = 0.0,
        )

        val report = BodyMetricsEngine.calculate(
            anthropometry = defaultUser,
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 74.8,
            dualFreqImpedance = zeroedHandle,
        )

        assertThat(report.plausibility.passed).isFalse()
        assertThat(report.plausibility.downgradedToFeetOnly).isTrue()
        assertThat(report.effectiveTier).isEqualTo(ScaleTier.CULT_PRO_FEET_ONLY)
        assertThat(report.ecwKg).isNull()
        assertThat(report.icwKg).isNull()
        assertThat(report.segmentalMuscle).isNull()
        val gatedMetric = report.metrics.first { it.prdCode == "M-24" }
        assertThat(gatedMetric.provenance).isEqualTo(MetricProvenance.UNAVAILABLE_ON_TIER)
        assertThat(gatedMetric.value).isNull()
    }

    @Test
    fun bf01_with_valid_impedance_marks_derived_4e_and_suppresses_8e_exclusives() {
        val report = BodyMetricsEngine.calculate(
            anthropometry = defaultUser.copy(sex = BiologicalSex.FEMALE, heightCm = 165.0),
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 61.5,
            heartRateBpm = 72,
            singleFreq50KhzOhm = 540.0,
        )

        assertThat(report.effectiveTier).isEqualTo(ScaleTier.CULT_BF01_4E)
        assertThat(report.ecwKg).isNull()
        assertThat(report.segmentalMuscle).isNull()
        assertThat(report.metrics.first { it.prdCode == "M-12" }.provenance).isEqualTo(MetricProvenance.DERIVED_4E_BIA)
        assertThat(report.metrics.first { it.prdCode == "M-46" }.provenance).isEqualTo(MetricProvenance.UNAVAILABLE_ON_TIER)
        assertThat(report.bmrKcal!!).isGreaterThan(1000)
    }

    @Test
    fun extreme_light_and_heavy_subjects_stay_bounded_and_weight_only_never_fabricates_bia() {
        val lightWeightOnly = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.FEMALE, ageYears = 19, heightCm = 150.0),
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 42.0,
        )
        val heavyMeasured = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.MALE, ageYears = 55, heightCm = 192.0),
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 148.0,
            singleFreq50KhzOhm = 390.0,
        )

        assertThat(lightWeightOnly.hasMeasuredBia).isFalse()
        assertThat(lightWeightOnly.weightKg).isWithin(0.01).of(42.0)
        assertThat(lightWeightOnly.bmi).isNull()
        assertThat(lightWeightOnly.whoBmiCategory).isNull()
        assertThat(lightWeightOnly.idealWeightKg).isNull()
        assertThat(lightWeightOnly.weightDeltaToTargetKg).isNull()
        assertThat(lightWeightOnly.standardWeightKg).isNull()
        assertThat(lightWeightOnly.obesityDegreePct).isNull()
        assertThat(lightWeightOnly.cardiacIndexScore).isNull()
        assertThat(lightWeightOnly.bodyFatPct).isNull()
        assertThat(lightWeightOnly.skeletalMuscleMassKg).isNull()
        assertThat(lightWeightOnly.tbwKg).isNull()
        assertThat(lightWeightOnly.boneMassKg).isNull()
        assertThat(lightWeightOnly.proteinKg).isNull()
        assertThat(lightWeightOnly.bmrKcal).isNull()
        assertThat(lightWeightOnly.metrics.filter { it.value != null }.map { it.id })
            .containsExactly("weight_kg")
        assertThat(lightWeightOnly.metrics.first { it.id == "body_fat_pct" }.statusLabel)
            .isEqualTo("Electrodes Not Touched")

        // Hardware HR on socks/off-electrode never calculates synthetic cardiac score or BMI
        val weightWithHardwareHrOnly = BodyMetricsEngine.calculate(
            anthropometry = defaultUser,
            requestedTier = ScaleTier.CULT_PRO_FEET_ONLY,
            weightKg = 74.8,
            heartRateBpm = 70,
            singleFreq50KhzOhm = null,
        )
        assertThat(weightWithHardwareHrOnly.hasMeasuredBia).isFalse()
        assertThat(weightWithHardwareHrOnly.bmi).isNull()
        assertThat(weightWithHardwareHrOnly.cardiacIndexScore).isNull()
        assertThat(weightWithHardwareHrOnly.metrics.filter { it.value != null }.map { it.id })
            .containsExactly("weight_kg", "heart_rate_bpm")

        assertThat(heavyMeasured.hasMeasuredBia).isTrue()
        assertThat(heavyMeasured.bodyFatPct).isIn(com.google.common.collect.Range.closed(5.0, 58.0))
        assertThat(heavyMeasured.metrics.all { it.formattedValue != "NaN" }).isTrue()
    }

    @Test
    fun recalculate_for_profile_updates_body_composition_when_reassigned_between_sexes() {
        val maleReport = BodyMetricsEngine.recalculateForProfile(
            anthropometry = defaultUser,
            sourceWireName = ScaleTier.CULT_BF01_4E.sourceWireName,
            weightKg = 70.0,
            heartRateBpm = 70,
            impedance50KhzOhm = 510.0,
            dualFreqImpedance = null,
        )
        val femaleReport = BodyMetricsEngine.recalculateForProfile(
            anthropometry = defaultUser.copy(sex = BiologicalSex.FEMALE, heightCm = 162.0),
            sourceWireName = ScaleTier.CULT_BF01_4E.sourceWireName,
            weightKg = 70.0,
            heartRateBpm = 70,
            impedance50KhzOhm = 510.0,
            dualFreqImpedance = null,
        )

        assertThat(femaleReport.bodyFatPct!!).isGreaterThan(maleReport.bodyFatPct!!)
        assertThat(femaleReport.idealWeightKg!!).isLessThan(maleReport.idealWeightKg!!)
    }

    @Test
    fun reversed_cole_impedance_does_not_throw_coerceIn_exception() {
        val invertedArm = DualFreqImpedance(
            lowRightArmOhm = 620.0,
            lowLeftArmOhm = 615.0,
            lowTrunkOhm = 30.0,
            lowRightLegOhm = 580.0,
            lowLeftLegOhm = 575.0,
            highRightArmOhm = 50.0,
            highLeftArmOhm = 50.0,
            highTrunkOhm = 10.0,
            highRightLegOhm = 50.0,
            highLeftLegOhm = 50.0,
        )

        val report = BodyMetricsEngine.calculate(
            anthropometry = defaultUser,
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 74.0,
            dualFreqImpedance = invertedArm,
        )

        assertThat(report.coleR0Ohm).isNotNull()
        assertThat(report.coleRinfOhm).isNotNull()
    }

    @Test
    fun standard_capability_filters_pro_exclusives_and_populates_consumer_descriptions_and_ranges() {
        val stdReport = BodyMetricsEngine.calculate(
            anthropometry = defaultUser,
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 74.8,
            heartRateBpm = 68,
            singleFreq50KhzOhm = 485.0,
        )
        val filtered = stdReport.metrics.filterForCapability(ScaleCapabilityMode.STANDARD)
        assertThat(filtered.none { it.isProOnly }).isTrue()
        assertThat(filtered.count { it.value != null }).isAtLeast(35)
        assertThat(filtered.none { it.id == "ecw_tbw_ratio" || it.id == "seg_muscle_left_arm_kg" }).isTrue()
        assertThat(filtered.all { it.description.isNotBlank() }).isTrue()
        assertThat(filtered.count { it.referenceRange != null }).isAtLeast(15)

        assertThat(
            resolveScaleCapabilityMode(
                pairedModelTiers = listOf("cult_bf01_4e"),
                preferredTierPref = ScaleTier.CULT_PRO_8E.name,
                hasProHistory = true,
            ),
        ).isEqualTo(ScaleCapabilityMode.STANDARD)

        assertThat(
            resolveScaleCapabilityMode(
                pairedModelTiers = listOf("cult_bf01_4e", "cult_pro_8e"),
                preferredTierPref = ScaleTier.CULT_BF01_4E.name,
            ),
        ).isEqualTo(ScaleCapabilityMode.STANDARD)

        assertThat(
            resolveScaleCapabilityMode(
                pairedModelTiers = listOf("cult_bf01_4e", "cult_pro_8e"),
                preferredTierPref = ScaleTier.CULT_PRO_8E.name,
            ),
        ).isEqualTo(ScaleCapabilityMode.PRO)
    }
}
