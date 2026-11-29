package org.opencult.scale

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.opencult.scale.core.bia.ActivityLevel
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.DualFreqImpedance
import org.opencult.scale.core.bia.MetricResearchCatalog
import org.opencult.scale.core.bia.PeriodAnalyticsEngine
import org.opencult.scale.core.bia.RecoveryInput
import org.opencult.scale.core.bia.RecoveryReadinessTier
import org.opencult.scale.core.bia.RecoveryScoreEngine
import org.opencult.scale.core.bia.RecoverySignalKey
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.TimeGranularity
import org.opencult.scale.core.bia.TimestampedMetricSample
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.ble.CultBleConstants
import org.opencult.scale.core.designsystem.components.OpenCultDestination
import org.opencult.scale.core.samsunghealth.SamsungHealthCapabilityCoordinator
import org.opencult.scale.core.samsunghealth.SamsungHealthConsentState
import org.opencult.scale.core.samsunghealth.SamsungHealthErrorTranslator
import org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus
import org.opencult.scale.feature.reports.ReportRange
import org.opencult.scale.feature.reports.ReportSourceFilter

class ConsumerCopyPolicyTest {

    private val bannedTokensRegex = Regex(
        """\b(BMI|BMR|TDEE|HRV|RMSSD|RHR|ECW|ICW|TBW|SMM|SMI|FFM|FFMI|FMI|BLE|GATT|UUID|CS-BF\d*|4E|8E|idx|pts|avg|eff|std|kcal|bpm|ms|JSON|Anthropometry|30d|48h|HC|7D|30D|90D|1Y)\b|Fat\s*%|->|\u2014|\u2013""",
    )

    private fun assertCleanCopy(surface: String, text: String) {
        val match = bannedTokensRegex.find(text)
        assertWithMessage("$surface matched banned token '${match?.value}' in: $text").that(match).isNull()
        assertWithMessage("$surface contains curly quote").that(text).doesNotContain("\u2018")
        assertWithMessage("$surface contains curly quote").that(text).doesNotContain("\u2019")
        assertWithMessage("$surface contains curly quote").that(text).doesNotContain("\u201C")
        assertWithMessage("$surface contains curly quote").that(text).doesNotContain("\u201D")
    }

    @Test
    fun all_consumer_facing_metrics_recovery_ble_navigation_and_research_text_have_zero_jargon_or_short_forms() {
        val users = listOf(
            UserAnthropometry(BiologicalSex.MALE, 30, 178.0, targetWeightKg = 72.0),
            UserAnthropometry(BiologicalSex.FEMALE, 42, 162.0, targetWeightKg = 57.0),
        )

        users.forEach { user ->
            val proReport = BodyMetricsEngine.calculate(
                anthropometry = user,
                requestedTier = ScaleTier.CULT_PRO_8E,
                weightKg = 74.8,
                heartRateBpm = 66,
                dualFreqImpedance = DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
            )
            val stdReport = BodyMetricsEngine.calculate(
                anthropometry = user,
                requestedTier = ScaleTier.CULT_BF01_4E,
                weightKg = 74.8,
                heartRateBpm = 66,
                singleFreq50KhzOhm = 485.0,
            )

            listOf(proReport, stdReport).forEach { report ->
                report.metrics.forEach { item ->
                    assertCleanCopy("BodyMetricItem(${item.id}).label", item.label)
                    assertCleanCopy("BodyMetricItem(${item.id}).unit", item.unit)
                    assertCleanCopy("BodyMetricItem(${item.id}).statusLabel", item.statusLabel)
                    assertCleanCopy("BodyMetricItem(${item.id}).description", item.description)
                    assertCleanCopy("BodyMetricItem(${item.id}).category", item.category.title)

                    val research = MetricResearchCatalog.forMetric(item.id, user, item.unit)
                    assertCleanCopy("Research(${item.id}).plainTitle", research.plainTitle)
                    assertCleanCopy("Research(${item.id}).whatItTellsYou", research.whatItTellsYou)
                    assertCleanCopy("Research(${item.id}).suitableRangeExplanation", research.suitableRangeExplanation)
                    assertCleanCopy("Research(${item.id}).wellnessNote", research.wellnessNote)
                    research.suitableZones.forEach { z ->
                        assertCleanCopy("Research(${item.id}).zone.label", z.label)
                        assertCleanCopy("Research(${item.id}).zone.valueRangeText", z.valueRangeText)
                        assertCleanCopy("Research(${item.id}).zone.note", z.note)
                    }
                    (research.habitsBelowRange + research.habitsInRange + research.habitsAboveRange).forEach { h ->
                        assertCleanCopy("Research(${item.id}).habit", h)
                    }
                }
            }

            RecoverySignalKey.entries.forEach { signal ->
                assertCleanCopy("RecoverySignalKey(${signal.name})", signal.displayName)
                val research = MetricResearchCatalog.forRecoverySignal(signal, user)
                assertCleanCopy("ResearchRecovery(${signal.name}).what", research.whatItTellsYou)
                assertCleanCopy("ResearchRecovery(${signal.name}).range", research.suitableRangeExplanation)
            }
        }

        val recoveryCases = listOf(
            RecoveryScoreEngine.evaluate(
                RecoveryInput(
                    measuredAtEpochMillis = 1_760_000_000_000L,
                    sleepDurationMinutes = 465,
                    sleepStages = RecoverySleepStageSummary(95, 90, 250, 30),
                    hrvRmssdMs = 66.0,
                    hrvBaseline30dMs = 58.0,
                    restingHrBpm = 56,
                    restingHrBaseline30dBpm = 58.0,
                    workoutsLast48h = listOf(RecoveryWorkoutSummary(0L, 2_700_000L, "Run", "Run", 45)),
                    hasWorkoutHistoryAccess = true,
                    ecwTbwRatio = 0.379,
                ),
            ),
            RecoveryScoreEngine.evaluate(
                RecoveryInput(
                    measuredAtEpochMillis = 1_760_000_000_000L,
                    sleepDurationMinutes = 340,
                    tbwPct = 55.2,
                ),
            ),
            RecoveryScoreEngine.evaluate(RecoveryInput(measuredAtEpochMillis = 1_760_000_000_000L)),
        )
        recoveryCases.forEach { rec ->
            assertCleanCopy("RecoveryReport.summaryHeadline", rec.summaryHeadline)
            assertCleanCopy("RecoveryReport.actionGuidance", rec.actionGuidance)
            rec.components.forEach { c ->
                assertCleanCopy("RecoveryComponent(${c.key}).title", c.title)
                assertCleanCopy("RecoveryComponent(${c.key}).summaryText", c.summaryText)
            }
        }

        RecoveryReadinessTier.entries.forEach { assertCleanCopy("RecoveryTier", it.label) }
        ActivityLevel.entries.forEach { assertCleanCopy("ActivityLevel", it.label) }
        TimeGranularity.entries.forEach { assertCleanCopy("TimeGranularity", it.label) }
        OpenCultDestination.entries.forEach { assertCleanCopy("OpenCultDestination", it.label) }
        ReportRange.entries.forEach { assertCleanCopy("ReportRange", it.label) }
        ReportSourceFilter.entries.forEach { assertCleanCopy("ReportSourceFilter", it.label) }

        ScaleTier.entries.forEach { tier ->
            assertCleanCopy("CultBleConstants.model", CultBleConstants.consumerModelName(tier))
            assertCleanCopy("CultBleConstants.discovery", CultBleConstants.consumerDiscoveryName("GenericScale", tier))
        }

        val cmp = PeriodAnalyticsEngine.compareDefaultPeriods(
            samples = listOf(
                TimestampedMetricSample("1", 1_700_000_000_000L, 76.0),
                TimestampedMetricSample("2", 1_705_000_000_000L, 73.5),
            ),
            granularity = TimeGranularity.LIFETIME,
            metricLabel = "Weight",
            unit = "kilograms",
        )
        if (cmp != null) {
            assertCleanCopy("PeriodComparison.summarySentence", cmp.summarySentence)
        }

        listOf(ScaleCapabilityMode.STANDARD, ScaleCapabilityMode.PRO).forEach { mode ->
            val modelName = SamsungHealthCapabilityCoordinator.scaleModelName(mode)
            assertCleanCopy("SamsungHealthCapabilityCoordinator.scaleModel($mode)", modelName)
            SamsungHealthCapabilityCoordinator.buildConsumerParameterScope(mode).forEach { item ->
                assertCleanCopy("SamsungHealthVisibleMetric(${item.key}).label", item.label)
                assertCleanCopy("SamsungHealthVisibleMetric(${item.key}).dest", item.destinationSummary)
            }
        }
        SamsungHealthPlatformStatus.entries.forEach { assertCleanCopy("SamsungHealthPlatformStatus", it.label) }
        SamsungHealthConsentState.entries.forEach { assertCleanCopy("SamsungHealthConsentState", it.label) }
        SamsungHealthErrorTranslator.allKnownCodes.forEach { code ->
            val spec = SamsungHealthErrorTranslator.translate(code)
            assertCleanCopy("SamsungHealthErrorTranslator($code).recoveryAction", spec.recoveryAction)
            assertCleanCopy("SamsungHealthErrorTranslator($code).consumerSummary", spec.consumerSummary)
        }
        assertCleanCopy(
            "SecondaryMemberNotice",
            "Private Scale Profile. Health Connect and Samsung Health stay linked exclusively to the primary member.",
        )
    }
}
