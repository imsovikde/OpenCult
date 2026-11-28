package org.opencult.scale.core.bia

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RecoveryScoreEngineTest {

    @Test
    fun all_signals_available_produces_bounded_score_with_normalized_weights_summing_to_one() {
        val now = 1_760_000_000_000L
        val report = RecoveryScoreEngine.evaluate(
            RecoveryInput(
                measuredAtEpochMillis = now,
                sleepDurationMinutes = 465,
                sleepStages = RecoverySleepStageSummary(
                    deepMinutes = 98,
                    remMinutes = 92,
                    lightMinutes = 250,
                    awakeMinutes = 20,
                ),
                hrvRmssdMs = 68.0,
                hrvBaseline30dMs = 58.0,
                restingHrBpm = 53,
                restingHrBaseline30dBpm = 56.0,
                workoutsLast48h = listOf(
                    RecoveryWorkoutSummary(
                        startEpochMillis = now - 30L * 3_600_000L,
                        endEpochMillis = now - 29L * 3_600_000L,
                        title = "Zone 2 Run",
                        category = "Running",
                        durationMinutes = 45,
                    ),
                ),
                hasWorkoutHistoryAccess = true,
                ecwTbwRatio = 0.379,
                sexIsMale = true,
            ),
        )

        assertThat(report.overallScore).isNotNull()
        assertThat(report.overallScore!!).isAtLeast(80)
        assertThat(report.tier).isEqualTo(RecoveryReadinessTier.PEAK)
        assertThat(report.missingSignals).isEmpty()
        assertThat(report.components.sumOf { it.normalizedWeight }).isWithin(0.0001).of(1.0)
    }

    @Test
    fun missing_hrv_and_workout_access_reweights_remaining_signals_truthfully() {
        val report = RecoveryScoreEngine.evaluate(
            RecoveryInput(
                measuredAtEpochMillis = 1_760_000_000_000L,
                sleepDurationMinutes = 330,
                hrvRmssdMs = null,
                restingHrBpm = null,
                scaleHrBpm = 64,
                hasWorkoutHistoryAccess = false,
                tbwPct = 56.5,
            ),
        )

        assertThat(report.overallScore).isNotNull()
        assertThat(report.availableSignals).containsExactly(
            RecoverySignalKey.SLEEP_DURATION,
            RecoverySignalKey.RESTING_HR,
            RecoverySignalKey.HYDRATION_ECW_TBW,
        )
        assertThat(report.missingSignals).contains(RecoverySignalKey.TRAINING_STRAIN)
        assertThat(report.missingSignals).contains(RecoverySignalKey.AUTONOMIC_HRV)
        assertThat(report.components.filter { it.available }.sumOf { it.normalizedWeight })
            .isWithin(0.0001)
            .of(1.0)
    }

    @Test
    fun empty_signals_returns_null_score_without_fabrication() {
        val report = RecoveryScoreEngine.evaluate(
            RecoveryInput(measuredAtEpochMillis = 1_760_000_000_000L),
        )

        assertThat(report.overallScore).isNull()
        assertThat(report.tier).isNull()
        assertThat(report.availableSignals).isEmpty()
        assertThat(report.missingSignals).hasSize(6)
    }
}
