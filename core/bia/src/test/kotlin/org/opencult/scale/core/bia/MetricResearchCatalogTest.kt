package org.opencult.scale.core.bia

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MetricResearchCatalogTest {

    @Test
    fun every_single_metric_and_recovery_signal_has_complete_plain_english_research_entry() {
        val maleUser = UserAnthropometry(BiologicalSex.MALE, 30, 178.0, targetWeightKg = 72.0)
        val femaleUser = UserAnthropometry(BiologicalSex.FEMALE, 54, 160.0, targetWeightKg = 56.0)
        val fullReport = BodyMetricsEngine.calculate(
            anthropometry = maleUser,
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 74.8,
            heartRateBpm = 64,
            dualFreqImpedance = DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        )
        assertThat(fullReport.metrics).hasSize(61)

        fullReport.metrics.forEach { metric ->
            listOf(maleUser, femaleUser).forEach { user ->
                val entry = MetricResearchCatalog.forMetric(metric.id, user, metric.unit)
                assertThat(entry.metricId).isEqualTo(metric.id)
                assertThat(entry.plainTitle).isNotEmpty()
                assertThat(entry.whatItTellsYou.length).isAtLeast(30)
                assertThat(entry.suitableRangeExplanation.length).isAtLeast(25)
                assertThat(entry.suitableZones.size).isAtLeast(3)
                assertThat(entry.habitsBelowRange).isNotEmpty()
                assertThat(entry.habitsInRange).isNotEmpty()
                assertThat(entry.habitsAboveRange).isNotEmpty()
                assertThat(entry.wellnessNote).contains("do not replace")
                assertThat(entry.citations).isNotEmpty()
                entry.citations.forEach { cite ->
                    assertThat(cite.authorsOrBody).isNotEmpty()
                    assertThat(cite.year).isAtLeast(1975)
                }
            }
        }

        RecoverySignalKey.entries.forEach { signal ->
            val recEntry = MetricResearchCatalog.forRecoverySignal(signal, maleUser)
            assertThat(recEntry.plainTitle).isNotEmpty()
            assertThat(recEntry.suitableZones.size).isAtLeast(3)
            assertThat(recEntry.citations).isNotEmpty()
        }

        val maleBf = MetricResearchCatalog.forMetric("body_fat_pct", maleUser, "percent")
        val femaleBf = MetricResearchCatalog.forMetric("body_fat_pct", femaleUser, "percent")
        assertThat(femaleBf.referenceRange.lowOptimal).isGreaterThan(maleBf.referenceRange.lowOptimal)
        assertThat(femaleBf.suitableRangeExplanation).contains("women")

        val tallWeight = MetricResearchCatalog.forMetric("weight_kg", UserAnthropometry(BiologicalSex.MALE, 30, 185.0), "kilograms")
        val shortWeight = MetricResearchCatalog.forMetric("weight_kg", UserAnthropometry(BiologicalSex.MALE, 30, 162.0), "kilograms")
        assertThat(tallWeight.referenceRange.highOptimal).isGreaterThan(shortWeight.referenceRange.highOptimal)
    }
}
