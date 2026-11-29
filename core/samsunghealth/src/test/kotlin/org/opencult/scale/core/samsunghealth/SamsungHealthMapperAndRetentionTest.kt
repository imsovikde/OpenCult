package org.opencult.scale.core.samsunghealth

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Test
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.DualFreqImpedance
import org.opencult.scale.core.bia.MetricProvenance
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.bia.filterForCapability
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import java.util.UUID

class SamsungHealthMapperAndRetentionTest {

    private val json = Json { encodeDefaults = true }

    private fun primaryProfile() = HouseholdProfileEntity(
        id = "p-primary",
        accountId = "acc-1",
        displayName = "Souvik",
        avatarColor = "#2185F7",
        biologicalSex = "male",
        birthDate = "1994-05-10",
        heightCm = 178.0,
        activityLevel = "moderate",
        athleteMode = false,
        isPrimaryHcUser = true,
        createdAtMs = 1000L,
        updatedAtMs = 1000L,
    )

    @Test
    fun maps_all_11_writable_body_comp_fields_plus_atomic_hr_within_36_char_id_limit() {
        val profile = primaryProfile()
        val report = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 32, 178.0),
            ScaleTier.CULT_PRO_8E,
            74.8,
            68,
            DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        )
        val measurementId = UUID.randomUUID().toString()
        val entity = MeasurementEntity(
            id = measurementId,
            accountId = "acc-1",
            profileId = profile.id,
            scaleDeviceId = null,
            measuredAtMs = 1_760_000_000_000L,
            localDate = "2026-11-29",
            source = ScaleTier.CULT_PRO_8E.sourceWireName,
            assignmentState = "confirmed",
            weightKg = report.weightKg,
            heartRateBpm = 68,
            impedance50KhzOhm = report.z50KhzOhm,
            impedanceHighOhm = report.zHighKhzOhm,
            metricsJson = json.encodeToString(report.metrics.associate { it.id to it.value }),
            provenanceJson = json.encodeToString(report.metrics.associate { it.id to it.provenance.name }),
            mutationId = "mut-1",
            createdAtMs = 1000L,
            updatedAtMs = 1000L,
        )

        val payload = SamsungHealthBodyCompositionMapper.mapOutbound(
            measurement = entity,
            profile = profile,
            singlePrimaryProfileId = profile.id,
            scaleModelName = "Cult Smart Scale Pro",
        )!!

        // Samsung Health datamanifest requires 1..36 chars for client_data_id
        assertThat(payload.bodyCompClientId.length).isAtMost(36)
        assertThat(payload.heartRateClientId.length).isAtMost(36)
        assertThat(payload.bodyCompClientId).isNotEqualTo(payload.heartRateClientId)

        val fields = SamsungHealthBodyCompositionMapper.writtenFieldNames(payload)
        assertThat(fields).containsExactly(
            "WEIGHT",
            "HEIGHT",
            "BODY_FAT",
            "BODY_FAT_MASS",
            "FAT_FREE",
            "FAT_FREE_MASS",
            "MUSCLE_MASS",
            "SKELETAL_MUSCLE",
            "SKELETAL_MUSCLE_MASS",
            "TOTAL_BODY_WATER",
            "BASAL_METABOLIC_RATE",
        )
        assertThat(fields).doesNotContain("BODY_MASS_INDEX")
        assertThat(payload.heartRateBpm).isWithin(0.01f).of(68f)

        // Verify APK-locked SKELETAL_MUSCLE = (SMM_kg / Muscle_kg) * 100 and TOTAL_BODY_WATER in liters
        val map = report.metrics.associate { it.id to it.value }
        val expectedSkPct = ((map["skeletal_muscle_mass_kg"]!! / map["muscle_mass_kg"]!!) * 100.0).toFloat()
        assertThat(payload.skeletalMusclePct!!).isWithin(0.05f).of(expectedSkPct)
        assertThat(payload.totalBodyWaterLiters!!).isWithin(0.05f).of(map["tbw_liters"]!!.toFloat())
    }

    @Test
    fun socks_on_estimation_omits_all_bia_fields_exporting_weight_height_and_hr_only() {
        val profile = primaryProfile()
        val socksOn = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 32, 178.0),
            ScaleTier.CULT_PRO_FEET_ONLY,
            74.8,
            70,
        )
        val entity = MeasurementEntity(
            id = UUID.randomUUID().toString(),
            accountId = "acc-1",
            profileId = profile.id,
            scaleDeviceId = null,
            measuredAtMs = 1_760_000_000_000L,
            localDate = "2026-11-29",
            source = ScaleTier.CULT_PRO_FEET_ONLY.sourceWireName,
            assignmentState = "confirmed",
            weightKg = socksOn.weightKg,
            heartRateBpm = 70,
            metricsJson = json.encodeToString(socksOn.metrics.associate { it.id to it.value }),
            provenanceJson = json.encodeToString(socksOn.metrics.associate { it.id to MetricProvenance.ANTHROPOMETRIC_ESTIMATE.name }),
            mutationId = "mut-2",
            createdAtMs = 1000L,
            updatedAtMs = 1000L,
        )

        val payload = SamsungHealthBodyCompositionMapper.mapOutbound(entity, profile, profile.id, "Cult Smart Scale")!!
        val fields = SamsungHealthBodyCompositionMapper.writtenFieldNames(payload)
        assertThat(fields).containsExactly("WEIGHT", "HEIGHT")
        assertThat(payload.bodyFatPct).isNull()
        assertThat(payload.skeletalMuscleMassKg).isNull()
        assertThat(payload.basalMetabolicRateKcal).isNull()
        assertThat(payload.heartRateBpm).isWithin(0.01f).of(70f)
    }

    @Test
    fun retains_all_25_standard_and_75_pro_parameters_with_strict_pro_auto_hiding() {
        val anthro = UserAnthropometry(BiologicalSex.FEMALE, 29, 165.0)
        val stdReport = BodyMetricsEngine.calculate(
            anthropometry = anthro,
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 60.2,
            heartRateBpm = 72,
            singleFreq50KhzOhm = 510.0,
        )
        val proReport = BodyMetricsEngine.calculate(
            anthropometry = anthro,
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 60.2,
            heartRateBpm = 72,
            dualFreqImpedance = DualFreqImpedance(320.0, 326.0, 29.0, 258.0, 270.0, 280.0, 288.0, 26.5, 232.0, 241.0),
        )

        assertThat(stdReport.metrics).hasSize(75)
        assertThat(proReport.metrics).hasSize(75)

        val stdVisibleIds = stdReport.metrics.filterForCapability(ScaleCapabilityMode.STANDARD).map { it.id }.toSet()
        // All 25 Cult Smart Scale consumer parameters + newly promoted M-62/M-63/M-64 must remain visible on Standard
        assertThat(stdVisibleIds).containsAtLeast(
            "weight_kg", "bmi", "bmr_kcal", "body_fat_pct", "fat_mass_kg",
            "muscle_mass_kg", "muscle_rate_pct", "visceral_fat_index", "bone_mass_kg", "heart_rate_bpm",
            "protein_pct", "tbw_pct", "subcutaneous_fat_pct", "skeletal_muscle_pct", "skeletal_muscle_mass_kg",
            "fat_grade", "fat_control_kg", "muscle_control_kg", "weight_control_kg", "standard_weight_kg",
            "protein_mass_kg", "ideal_weight_kg", "fat_free_mass_kg", "body_type_code", "metabolic_age_years",
            "health_evaluation_grade", "composite_score", "dci_kcal",
        )
        // Pro-only 8-electrode metrics & WHR MUST auto-hide in STANDARD
        assertThat(stdVisibleIds).doesNotContain("waist_hip_ratio")
        assertThat(stdVisibleIds).doesNotContain("left_arm_fat_pct")
        assertThat(stdVisibleIds).doesNotContain("trunk_muscle_pct")
        assertThat(stdVisibleIds).doesNotContain("ecw_tbw_ratio")

        // All M-62..M-75 metrics compute and appear in PRO mode
        val proVisible = proReport.metrics.filterForCapability(ScaleCapabilityMode.PRO).associateBy { it.id }
        listOf(
            "health_evaluation_grade", "dci_kcal", "standard_weight_kg", "waist_hip_ratio",
            "left_arm_fat_pct", "left_arm_muscle_pct", "right_arm_fat_pct", "right_arm_muscle_pct",
            "left_leg_fat_pct", "left_leg_muscle_pct", "right_leg_fat_pct", "right_leg_muscle_pct",
            "trunk_fat_pct", "trunk_muscle_pct",
        ).forEach { id ->
            assertThat(proVisible[id]).isNotNull()
            assertThat(proVisible[id]!!.value).isNotNull()
        }
    }
}
