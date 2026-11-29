package org.opencult.scale.core.bia

import kotlinx.serialization.Serializable

@Serializable
data class RecoverySleepStageSummary(
    val deepMinutes: Int,
    val remMinutes: Int,
    val lightMinutes: Int,
    val awakeMinutes: Int,
) {
    val totalSleepMinutes: Int get() = (deepMinutes + remMinutes + lightMinutes).coerceAtLeast(0)
    val inBedTotalMinutes: Int get() = (totalSleepMinutes + awakeMinutes).coerceAtLeast(0)
    val restorativeMinutes: Int get() = (deepMinutes + remMinutes).coerceAtLeast(0)
    val restorativePct: Double
        get() = if (totalSleepMinutes > 0) (restorativeMinutes.toDouble() / totalSleepMinutes) * 100.0 else 0.0
    val efficiencyPct: Double
        get() = if (inBedTotalMinutes > 0) (totalSleepMinutes.toDouble() / inBedTotalMinutes) * 100.0 else 0.0
}

@Serializable
data class RecoveryWorkoutSummary(
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val title: String,
    val category: String,
    val durationMinutes: Int,
)

@Serializable
data class RecoveryInput(
    val measuredAtEpochMillis: Long,
    val targetSleepMinutes: Int = 450,
    val sleepDurationMinutes: Int? = null,
    val sleepStages: RecoverySleepStageSummary? = null,
    val hrvRmssdMs: Double? = null,
    val hrvBaseline30dMs: Double? = null,
    val restingHrBpm: Int? = null,
    val restingHrBaseline30dBpm: Double? = null,
    val scaleHrBpm: Int? = null,
    val workoutsLast48h: List<RecoveryWorkoutSummary> = emptyList(),
    val hasWorkoutHistoryAccess: Boolean = false,
    val ecwTbwRatio: Double? = null,
    val tbwPct: Double? = null,
    val sexIsMale: Boolean = true,
)

@Serializable
enum class RecoverySignalKey(val displayName: String) {
    SLEEP_DURATION("Sleep Duration"),
    SLEEP_ARCHITECTURE("Deep & Rapid Eye Movement Sleep"),
    AUTONOMIC_HRV("Heart Rate Variability Trend"),
    RESTING_HR("Resting Heart Rate"),
    TRAINING_STRAIN("Past 48 Hours of Training"),
    HYDRATION_ECW_TBW("Body Water Balance"),
}

@Serializable
enum class RecoveryReadinessTier(val label: String) {
    PEAK("Primed"),
    BALANCED("Balanced"),
    STRAINED("Moderate Strain"),
    RECOVER("Recover"),
}

@Serializable
data class RecoveryComponentScore(
    val key: RecoverySignalKey,
    val title: String,
    val score0To100: Int?,
    val baseWeight: Double,
    val normalizedWeight: Double,
    val available: Boolean,
    val summaryText: String,
)

@Serializable
data class RecoveryReadinessReport(
    val overallScore: Int?,
    val tier: RecoveryReadinessTier?,
    val summaryHeadline: String,
    val actionGuidance: String,
    val components: List<RecoveryComponentScore>,
    val availableSignals: Set<RecoverySignalKey>,
    val missingSignals: Set<RecoverySignalKey>,
)
