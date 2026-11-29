package org.opencult.scale.core.samsunghealth

import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import org.opencult.scale.core.bia.MetricProvenance
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity

/**
 * Maps verified primary-member measurements into native Samsung Health `BODY_COMPOSITION`
 * (`11` writable fields, omitting read-only server-calculated `BODY_MASS_INDEX`) and an
 * independent atomic `HEART_RATE` record (`13` total native SDK parameters).
 *
 * Verified against `com.samsung.health.weight.xml` (v12) and `com.samsung.health.heart_rate.xml` (v10):
 * - `client_data_id` validates `minLength = 1, maxLength = 36` -> deterministic 34-char IDs.
 * - `skeletal_muscle` validates `0..100` as `(skeletal_muscle_mass / total_muscle_mass) * 100`.
 * - `total_body_water` validates `2..500` in **liters** (`tbw_liters`).
 */
object SamsungHealthBodyCompositionMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun compactClientId(measurementId: String, suffix: String): String {
        val compact = measurementId.replace("-", "").lowercase().take(28)
        return "oc:$compact:$suffix"
    }

    fun mapOutbound(
        measurement: MeasurementEntity,
        profile: HouseholdProfileEntity,
        singlePrimaryProfileId: String?,
        scaleModelName: String,
    ): SamsungHealthOutboundPayload? {
        if (!profile.isPrimaryHcUser || singlePrimaryProfileId == null || profile.id != singlePrimaryProfileId) {
            return null
        }
        if (measurement.profileId != profile.id) return null
        if (measurement.source == "samsung_health_import" || measurement.source == "health_connect_import") {
            return null
        }
        if (measurement.assignmentState != "confirmed" || measurement.deletedAtMs != null) {
            return null
        }

        val weightKg = measurement.weightKg.toFloat()
        if (!weightKg.isFinite() || weightKg !in 2f..500f) return null

        val metrics = runCatching {
            json.decodeFromString<Map<String, Double?>>(measurement.metricsJson)
        }.getOrDefault(emptyMap())
        val provenance = runCatching {
            json.decodeFromString<Map<String, String>>(measurement.provenanceJson)
        }.getOrDefault(emptyMap())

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
        val fatFreePct = fatFreeMassKg?.let { ffm ->
            ((ffm / weightKg) * 100f).takeIf { it.isFinite() && it in 0f..100f }
        }
        val totalMuscleKg = biaFloat("muscle_mass_kg", 0.5f, 300f)
        val musclePct = totalMuscleKg?.let { tm ->
            ((tm / weightKg) * 100f).takeIf { it.isFinite() && it in 10f..99f }
        } ?: biaFloat("muscle_rate_pct", 10f, 99f)

        val smmKg = biaFloat("skeletal_muscle_mass_kg", 2f, 500f)
        // Locked via Samsung Health APK datamanifest (`com.samsung.health.weight.xml` + BodyCompositionDataTypeHandler):
        // SKELETAL_MUSCLE = (skeletalMuscleMassKg / totalMuscleMassKg) * 100f.
        val skeletalMusclePct = if (hasMeasuredBia && smmKg != null && totalMuscleKg != null && totalMuscleKg > 0.5f) {
            ((smmKg / totalMuscleKg) * 100f).takeIf { it.isFinite() && it in 0f..100f }
        } else {
            null
        }

        val bmrKcal = if (hasMeasuredBia) {
            metrics["bmr_kcal"]?.roundToInt()?.takeIf { it in 100..12000 }
        } else {
            null
        }

        val heartRate = measurement.heartRateBpm?.takeIf { it in 35..220 }?.toFloat()

        return SamsungHealthOutboundPayload(
            measurementId = measurement.id,
            measuredAtInstant = Instant.ofEpochMilli(measurement.measuredAtMs),
            scaleModelName = scaleModelName,
            hasMeasuredBia = hasMeasuredBia,
            bodyCompClientId = compactClientId(measurement.id, "bc"),
            heartRateClientId = compactClientId(measurement.id, "hr"),
            weightKg = weightKg,
            heightCm = heightCm,
            bodyFatPct = biaFloat("body_fat_pct", 0f, 100f),
            bodyFatMassKg = biaFloat("fat_mass_kg", 2f, 500f),
            fatFreePct = fatFreePct,
            fatFreeMassKg = fatFreeMassKg,
            muscleMassPct = musclePct,
            skeletalMusclePct = skeletalMusclePct,
            skeletalMuscleMassKg = smmKg,
            totalBodyWaterLiters = biaFloat("tbw_liters", 2f, 500f),
            basalMetabolicRateKcal = bmrKcal,
            heartRateBpm = heartRate,
        )
    }

    fun writtenFieldNames(payload: SamsungHealthOutboundPayload): List<String> = buildList {
        add("WEIGHT")
        if (payload.heightCm != null) add("HEIGHT")
        if (payload.bodyFatPct != null) add("BODY_FAT")
        if (payload.bodyFatMassKg != null) add("BODY_FAT_MASS")
        if (payload.fatFreePct != null) add("FAT_FREE")
        if (payload.fatFreeMassKg != null) add("FAT_FREE_MASS")
        if (payload.muscleMassPct != null) add("MUSCLE_MASS")
        if (payload.skeletalMusclePct != null) add("SKELETAL_MUSCLE")
        if (payload.skeletalMuscleMassKg != null) add("SKELETAL_MUSCLE_MASS")
        if (payload.totalBodyWaterLiters != null) add("TOTAL_BODY_WATER")
        if (payload.basalMetabolicRateKcal != null) add("BASAL_METABOLIC_RATE")
    }
}
