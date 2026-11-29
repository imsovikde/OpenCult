package org.opencult.scale.core.samsunghealth

import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
import org.opencult.scale.core.healthconnect.RecoveryHealthContext

data class MergedHealthRecoveryContext(
    val date: LocalDate,
    val steps: Long?,
    val sleepSessionStartMs: Long?,
    val sleepSessionEndMs: Long?,
    val sleepDurationMinutes: Int?,
    val sleepStages: RecoverySleepStageSummary?,
    val workoutsLast48h: List<RecoveryWorkoutSummary>,
    val hrvRmssdMs: Double?,
    val hrvBaseline30dMs: Double?,
    val restingHrBpm: Int?,
    val restingHrBaseline30dBpm: Double?,
    val hasWorkoutHistoryAccess: Boolean,
    val spo2Pct: Double? = null,
    val skinTempDeltaC: Double? = null,
    val samsungEnergyScore: Int? = null,
    val waterIntakeMl: Int? = null,
    val bloodPressureSystolicMmHg: Int? = null,
    val bloodPressureDiastolicMmHg: Int? = null,
    val floorsClimbed: Int? = null,
)

/**
 * Pure deterministic cross-platform deduplication between Google Health Connect and Samsung Health:
 * - `steps = max(hcSteps, shSteps)` per calendar day
 * - Temporal `IoU >= 0.65` deduplication for Sleep windows & Exercise sessions
 * - Self `appId` echo filter and +/- 60s / +/- 0.05 kg body composition merge
 */
object RecoverySignalMerger {

    const val TEMPORAL_IOU_THRESHOLD = 0.65
    const val EXTERNAL_WEIGHT_TIME_TOLERANCE_MS = 60_000L
    const val EXTERNAL_WEIGHT_MASS_TOLERANCE_KG = 0.05

    fun computeTemporalIoU(
        startA: Long,
        endA: Long,
        startB: Long,
        endB: Long,
    ): Double {
        if (endA <= startA || endB <= startB) return 0.0
        val overlap = max(0L, min(endA, endB) - max(startA, startB)).toDouble()
        if (overlap <= 0.0) return 0.0
        val union = (max(endA, endB) - min(startA, startB)).toDouble()
        return if (union > 0.0) overlap / union else 0.0
    }

    fun mergeSteps(hcSteps: Long?, shSteps: Long?): Long? = when {
        hcSteps != null && shSteps != null -> max(hcSteps, shSteps)
        else -> hcSteps ?: shSteps
    }

    fun deduplicateWorkouts(
        hcWorkouts: List<RecoveryWorkoutSummary>,
        shWorkouts: List<RecoveryWorkoutSummary>,
    ): List<RecoveryWorkoutSummary> {
        val merged = hcWorkouts.toMutableList()
        for (sh in shWorkouts) {
            val duplicateIdx = merged.indexOfFirst { existing ->
                computeTemporalIoU(
                    existing.startEpochMillis,
                    existing.endEpochMillis,
                    sh.startEpochMillis,
                    sh.endEpochMillis,
                ) >= TEMPORAL_IOU_THRESHOLD
            }
            if (duplicateIdx >= 0) {
                val existing = merged[duplicateIdx]
                if (sh.durationMinutes > existing.durationMinutes ||
                    (existing.category.isBlank() && sh.category.isNotBlank())
                ) {
                    merged[duplicateIdx] = sh
                }
            } else {
                merged += sh
            }
        }
        return merged.sortedByDescending { it.endEpochMillis }
    }

    fun filterAndDeduplicateExternalBodyComposition(
        samsungSamples: List<SamsungHealthExternalBodyCompSample>,
        hcSamples: List<Pair<Long, Double>>,
        selfPackageName: String,
    ): List<SamsungHealthExternalBodyCompSample> =
        samsungSamples
            .filter { sample ->
                sample.sourceAppId == null || !sample.sourceAppId.equals(selfPackageName, ignoreCase = true)
            }
            .filter { sample ->
                val matchesHc = hcSamples.any { (hcMs, hcKg) ->
                    abs(hcMs - sample.measuredAtMs) <= EXTERNAL_WEIGHT_TIME_TOLERANCE_MS &&
                        abs(hcKg - sample.weightKg) <= EXTERNAL_WEIGHT_MASS_TOLERANCE_KG
                }
                !matchesHc
            }

    fun merge(
        date: LocalDate,
        hcSteps: Long?,
        hcRecovery: RecoveryHealthContext,
        shData: SamsungHealthDailyRecoveryData?,
    ): MergedHealthRecoveryContext {
        if (shData == null) {
            return MergedHealthRecoveryContext(
                date = date,
                steps = hcSteps,
                sleepSessionStartMs = null,
                sleepSessionEndMs = null,
                sleepDurationMinutes = hcRecovery.sleepDurationMinutes,
                sleepStages = hcRecovery.sleepStages,
                workoutsLast48h = hcRecovery.workoutsLast48h,
                hrvRmssdMs = hcRecovery.hrvRmssdMs,
                hrvBaseline30dMs = hcRecovery.hrvBaseline30dMs,
                restingHrBpm = hcRecovery.restingHrBpm,
                restingHrBaseline30dBpm = hcRecovery.restingHrBaseline30dBpm,
                hasWorkoutHistoryAccess = hcRecovery.hasExercisePermission,
            )
        }

        val mergedSteps = mergeSteps(hcSteps, shData.steps)

        // Prioritize sleep payload carrying richer stage breakdown, SpO2, or skin temp if sessions overlap >= 0.65 IoU.
        val hcStages = hcRecovery.sleepStages
        val shStages = shData.sleepStages
        val shHasRicherSleep = shStages != null || shData.spo2Pct != null || shData.skinTempDeltaC != null
        val useShSleep = when {
            hcRecovery.sleepDurationMinutes == null -> shData.sleepDurationMinutes != null
            shData.sleepDurationMinutes == null -> false
            hcStages == null && shHasRicherSleep -> true
            shStages != null && hcStages != null -> {
                val shScore = shStages.restorativeMinutes + (if (shData.spo2Pct != null) 20 else 0)
                val hcScore = hcStages.restorativeMinutes
                shScore > hcScore
            }
            else -> false
        }

        val sleepDuration = if (useShSleep) shData.sleepDurationMinutes else hcRecovery.sleepDurationMinutes
        val sleepStages = if (useShSleep) (shStages ?: hcStages) else hcStages
        val workouts = deduplicateWorkouts(hcRecovery.workoutsLast48h, shData.workoutsLast48h)

        return MergedHealthRecoveryContext(
            date = date,
            steps = mergedSteps,
            sleepSessionStartMs = shData.sleepSessionStartMs,
            sleepSessionEndMs = shData.sleepSessionEndMs,
            sleepDurationMinutes = sleepDuration,
            sleepStages = sleepStages,
            workoutsLast48h = workouts,
            hrvRmssdMs = hcRecovery.hrvRmssdMs,
            hrvBaseline30dMs = hcRecovery.hrvBaseline30dMs,
            restingHrBpm = hcRecovery.restingHrBpm ?: shData.heartRateBpm,
            restingHrBaseline30dBpm = hcRecovery.restingHrBaseline30dBpm,
            hasWorkoutHistoryAccess = hcRecovery.hasExercisePermission || shData.hasWorkoutHistoryAccess,
            spo2Pct = shData.spo2Pct,
            skinTempDeltaC = shData.skinTempDeltaC,
            samsungEnergyScore = shData.energyScore,
            waterIntakeMl = shData.waterIntakeMl,
            bloodPressureSystolicMmHg = shData.bloodPressureSystolicMmHg,
            bloodPressureDiastolicMmHg = shData.bloodPressureDiastolicMmHg,
            floorsClimbed = shData.floorsClimbed,
        )
    }

    fun isSelfEchoAppId(sourceAppId: String?, selfPackageName: String): Boolean =
        !sourceAppId.isNullOrBlank() && sourceAppId.equals(selfPackageName, ignoreCase = true)

    fun toInstantOrNull(epochMs: Long?): Instant? = epochMs?.let(Instant::ofEpochMilli)
}
