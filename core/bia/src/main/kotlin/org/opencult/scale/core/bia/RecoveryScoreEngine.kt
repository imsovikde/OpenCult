package org.opencult.scale.core.bia

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Computes a truthful 0..100 Recovery Readiness score by combining bidirectional Android
 * Health Connect signals (Sleep stages, 48h Exercise sessions, 30d HRV / RHR rolling baselines)
 * with scale BIA fluid balance (`ECW/TBW` or `TBW %`).
 *
 * Weights dynamically normalize across only the signals currently available; missing permissions
 * or unmeasured sensors are surfaced in [RecoveryReadinessReport.missingSignals] and never
 * fabricated as neutral scores.
 */
object RecoveryScoreEngine {

    private const val WEIGHT_SLEEP_DURATION = 0.30
    private const val WEIGHT_SLEEP_ARCH = 0.15
    private const val WEIGHT_HRV = 0.25
    private const val WEIGHT_RHR = 0.10
    private const val WEIGHT_STRAIN = 0.12
    private const val WEIGHT_HYDRATION = 0.08
    private const val MS_PER_HOUR = 3_600_000.0

    fun evaluate(input: RecoveryInput): RecoveryReadinessReport {
        val rawComponents = listOf(
            scoreSleepDuration(input),
            scoreSleepArchitecture(input),
            scoreHrv(input),
            scoreRestingHr(input),
            scoreTrainingStrain(input),
            scoreHydration(input),
        )

        val availableWeight = rawComponents.filter { it.available }.sumOf { it.baseWeight }
        val normalized = if (availableWeight > 0.0) {
            rawComponents.map { c ->
                if (c.available) c.copy(normalizedWeight = c.baseWeight / availableWeight) else c
            }
        } else {
            rawComponents
        }

        val availableSet = normalized.filter { it.available }.map { it.key }.toSet()
        val missingSet = RecoverySignalKey.entries.filterNot { it in availableSet }.toSet()

        if (availableSet.isEmpty()) {
            return RecoveryReadinessReport(
                overallScore = null,
                tier = null,
                summaryHeadline = "Awaiting Recovery Signals",
                actionGuidance = "Allow sleep, workouts, and Heart Rate Variability in Health Connect, or step onto your scale.",
                components = normalized,
                availableSignals = emptySet(),
                missingSignals = missingSet,
            )
        }

        val weightedScore = normalized
            .filter { it.available && it.score0To100 != null }
            .sumOf { (it.score0To100 ?: 0) * it.normalizedWeight }
            .roundToInt()
            .coerceIn(0, 100)

        val tier = when {
            weightedScore >= 80 -> RecoveryReadinessTier.PEAK
            weightedScore >= 60 -> RecoveryReadinessTier.BALANCED
            weightedScore >= 40 -> RecoveryReadinessTier.STRAINED
            else -> RecoveryReadinessTier.RECOVER
        }

        val missingNote = if (missingSet.isNotEmpty()) {
            " Weighted across ${availableSet.size} of 6 live signals."
        } else {
            ""
        }

        val (headline, guidance) = when (tier) {
            RecoveryReadinessTier.PEAK -> "High Readiness (${tier.label})" to
                "Recovery markers support higher intensity training today.$missingNote"
            RecoveryReadinessTier.BALANCED -> "Steady Readiness (${tier.label})" to
                "Balanced body stress and pulse load. A normal workout fits well.$missingNote"
            RecoveryReadinessTier.STRAINED -> "Elevated Fatigue (${tier.label})" to
                "Keep sessions easy or technique focused and aim for earlier sleep.$missingNote"
            RecoveryReadinessTier.RECOVER -> "Recovery Needed (${tier.label})" to
                "Favor gentle mobility, steady hydration, and rest before hard effort.$missingNote"
        }

        return RecoveryReadinessReport(
            overallScore = weightedScore,
            tier = tier,
            summaryHeadline = headline,
            actionGuidance = guidance,
            components = normalized,
            availableSignals = availableSet,
            missingSignals = missingSet,
        )
    }

    private fun scoreSleepDuration(input: RecoveryInput): RecoveryComponentScore {
        val mins = input.sleepDurationMinutes
        if (mins == null || mins <= 0) {
            return RecoveryComponentScore(
                key = RecoverySignalKey.SLEEP_DURATION,
                title = RecoverySignalKey.SLEEP_DURATION.displayName,
                score0To100 = null,
                baseWeight = WEIGHT_SLEEP_DURATION,
                normalizedWeight = 0.0,
                available = false,
                summaryText = "No recent sleep session",
            )
        }
        val target = input.targetSleepMinutes.coerceIn(300, 600)
        val ratio = mins.toDouble() / target.toDouble()
        val score = when {
            ratio >= 1.0 -> (92.0 + ((ratio - 1.0) / 0.15).coerceIn(0.0, 1.0) * 8.0)
            ratio >= 0.75 -> (68.0 + ((ratio - 0.75) / 0.25) * 24.0)
            else -> (18.0 + ((ratio - 0.35).coerceIn(0.0, 0.40) / 0.40) * 50.0)
        }.roundToInt().coerceIn(15, 100)
        val hrs = String.format(Locale.US, "%.1f", mins / 60.0)
        return RecoveryComponentScore(
            key = RecoverySignalKey.SLEEP_DURATION,
            title = RecoverySignalKey.SLEEP_DURATION.displayName,
            score0To100 = score,
            baseWeight = WEIGHT_SLEEP_DURATION,
            normalizedWeight = 0.0,
            available = true,
            summaryText = "$hrs hours logged vs ${String.format(Locale.US, "%.1f", target / 60.0)} hours goal",
        )
    }

    private fun scoreSleepArchitecture(input: RecoveryInput): RecoveryComponentScore {
        val stages = input.sleepStages
        if (stages == null || stages.totalSleepMinutes < 60) {
            return RecoveryComponentScore(
                key = RecoverySignalKey.SLEEP_ARCHITECTURE,
                title = RecoverySignalKey.SLEEP_ARCHITECTURE.displayName,
                score0To100 = null,
                baseWeight = WEIGHT_SLEEP_ARCH,
                normalizedWeight = 0.0,
                available = false,
                summaryText = "Sleep stage breakdown unavailable",
            )
        }
        val restorative = stages.restorativePct
        val efficiency = stages.efficiencyPct
        val restScore = (100.0 - abs(restorative - 40.0) * 2.2).coerceIn(30.0, 100.0)
        val effScore = ((efficiency - 68.0) / 28.0 * 100.0).coerceIn(25.0, 100.0)
        val combined = (restScore * 0.6 + effScore * 0.4).roundToInt().coerceIn(20, 100)
        return RecoveryComponentScore(
            key = RecoverySignalKey.SLEEP_ARCHITECTURE,
            title = RecoverySignalKey.SLEEP_ARCHITECTURE.displayName,
            score0To100 = combined,
            baseWeight = WEIGHT_SLEEP_ARCH,
            normalizedWeight = 0.0,
            available = true,
            summaryText = "Deep ${stages.deepMinutes} minutes, Rapid Eye Movement ${stages.remMinutes} minutes (${efficiency.roundToInt()} percent sleep efficiency)",
        )
    }

    private fun scoreHrv(input: RecoveryInput): RecoveryComponentScore {
        val hrv = input.hrvRmssdMs
        if (hrv == null || hrv <= 0.0) {
            return RecoveryComponentScore(
                key = RecoverySignalKey.AUTONOMIC_HRV,
                title = RecoverySignalKey.AUTONOMIC_HRV.displayName,
                score0To100 = null,
                baseWeight = WEIGHT_HRV,
                normalizedWeight = 0.0,
                available = false,
                summaryText = "No Heart Rate Variability reading",
            )
        }
        val baseline = input.hrvBaseline30dMs
        val (score, detail) = if (baseline != null && baseline > 5.0) {
            val ratio = hrv / baseline
            val deltaPct = ((ratio - 1.0) * 100.0).roundToInt()
            val mapped = (78.0 + (ratio - 1.0) * 110.0).roundToInt().coerceIn(15, 100)
            val sign = if (deltaPct >= 0) "+" else ""
            mapped to "${hrv.roundToInt()} milliseconds (${sign}$deltaPct percent vs ${baseline.roundToInt()} milliseconds 30-day average)"
        } else {
            val mapped = (48.0 + (hrv - 30.0) * 0.65).roundToInt().coerceIn(35, 92)
            mapped to "${hrv.roundToInt()} milliseconds (building 30-day average)"
        }
        return RecoveryComponentScore(
            key = RecoverySignalKey.AUTONOMIC_HRV,
            title = RecoverySignalKey.AUTONOMIC_HRV.displayName,
            score0To100 = score,
            baseWeight = WEIGHT_HRV,
            normalizedWeight = 0.0,
            available = true,
            summaryText = detail,
        )
    }

    private fun scoreRestingHr(input: RecoveryInput): RecoveryComponentScore {
        val rhr = input.restingHrBpm ?: input.scaleHrBpm
        if (rhr == null || rhr !in 30..160) {
            return RecoveryComponentScore(
                key = RecoverySignalKey.RESTING_HR,
                title = RecoverySignalKey.RESTING_HR.displayName,
                score0To100 = null,
                baseWeight = WEIGHT_RHR,
                normalizedWeight = 0.0,
                available = false,
                summaryText = "No resting or standing heart rate recorded",
            )
        }
        val sourceLabel = if (input.restingHrBpm != null) "Health Connect" else "Scale Pulse"
        val baseline = input.restingHrBaseline30dBpm
        val (score, detail) = if (baseline != null && baseline > 30.0) {
            val diff = rhr.toDouble() - baseline
            val mapped = (84.0 - diff * 5.0).roundToInt().coerceIn(20, 100)
            mapped to "$rhr beats per minute ($sourceLabel vs ${baseline.roundToInt()} beats per minute 30-day average)"
        } else {
            val mapped = (76.0 + (68.0 - rhr) * 1.4).roundToInt().coerceIn(35, 95)
            mapped to "$rhr beats per minute ($sourceLabel)"
        }
        return RecoveryComponentScore(
            key = RecoverySignalKey.RESTING_HR,
            title = RecoverySignalKey.RESTING_HR.displayName,
            score0To100 = score,
            baseWeight = WEIGHT_RHR,
            normalizedWeight = 0.0,
            available = true,
            summaryText = detail,
        )
    }

    private fun scoreTrainingStrain(input: RecoveryInput): RecoveryComponentScore {
        if (!input.hasWorkoutHistoryAccess) {
            return RecoveryComponentScore(
                key = RecoverySignalKey.TRAINING_STRAIN,
                title = RecoverySignalKey.TRAINING_STRAIN.displayName,
                score0To100 = null,
                baseWeight = WEIGHT_STRAIN,
                normalizedWeight = 0.0,
                available = false,
                summaryText = "Grant Read Exercise access",
            )
        }
        val now = input.measuredAtEpochMillis
        val workouts = input.workoutsLast48h.filter { it.durationMinutes > 0 }
        val totalMinutes = workouts.sumOf { it.durationMinutes }
        val weightedLoad = workouts.sumOf { w ->
            val hoursAgo = ((now - w.endEpochMillis).coerceAtLeast(0L) / MS_PER_HOUR).coerceIn(0.0, 48.0)
            w.durationMinutes * exp(-hoursAgo / 28.0)
        }
        val score = (94.0 - weightedLoad * 0.34).roundToInt().coerceIn(25, 98)
        val summary = if (workouts.isEmpty()) {
            "Fresh (no workouts in 48 hours)"
        } else {
            "${workouts.size} sessions ($totalMinutes minutes total in past 48 hours)"
        }
        return RecoveryComponentScore(
            key = RecoverySignalKey.TRAINING_STRAIN,
            title = RecoverySignalKey.TRAINING_STRAIN.displayName,
            score0To100 = score,
            baseWeight = WEIGHT_STRAIN,
            normalizedWeight = 0.0,
            available = true,
            summaryText = summary,
        )
    }

    private fun scoreHydration(input: RecoveryInput): RecoveryComponentScore {
        val ratio = input.ecwTbwRatio
        if (ratio != null && ratio in 0.25..0.55) {
            val score = (96.0 - abs(ratio - 0.380) * 850.0).roundToInt().coerceIn(30, 100)
            val status = if (ratio in 0.36..0.40) "Fluid ratio balanced" else "Fluid ratio outside target"
            return RecoveryComponentScore(
                key = RecoverySignalKey.HYDRATION_ECW_TBW,
                title = RecoverySignalKey.HYDRATION_ECW_TBW.displayName,
                score0To100 = score,
                baseWeight = WEIGHT_HYDRATION,
                normalizedWeight = 0.0,
                available = true,
                summaryText = "$status (${String.format(Locale.US, "%.3f", ratio)})",
            )
        }
        val tbw = input.tbwPct
        if (tbw != null && tbw in 30.0..75.0) {
            val idealMid = if (input.sexIsMale) 57.0 else 52.0
            val score = (92.0 - abs(tbw - idealMid) * 3.0).roundToInt().coerceIn(35, 96)
            return RecoveryComponentScore(
                key = RecoverySignalKey.HYDRATION_ECW_TBW,
                title = RecoverySignalKey.HYDRATION_ECW_TBW.displayName,
                score0To100 = score,
                baseWeight = WEIGHT_HYDRATION,
                normalizedWeight = 0.0,
                available = true,
                summaryText = "Whole-body hydration ${String.format(Locale.US, "%.1f", tbw)} percent",
            )
        }
        return RecoveryComponentScore(
            key = RecoverySignalKey.HYDRATION_ECW_TBW,
            title = RecoverySignalKey.HYDRATION_ECW_TBW.displayName,
            score0To100 = null,
            baseWeight = WEIGHT_HYDRATION,
            normalizedWeight = 0.0,
            available = false,
            summaryText = "Awaiting body water weigh-in",
        )
    }
}
