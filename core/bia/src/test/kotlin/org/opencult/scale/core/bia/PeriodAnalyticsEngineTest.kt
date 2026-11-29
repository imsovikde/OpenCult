package org.opencult.scale.core.bia

import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Test

class PeriodAnalyticsEngineTest {

    private val utc: ZoneId = ZoneOffset.UTC

    private fun ms(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atTime(7, 30).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun aggregate_buckets_groups_weekly_monthly_yearly_and_lifetime_accurately() {
        val samples = listOf(
            TimestampedMetricSample("m1", ms(2024, 1, 8), 80.0),
            TimestampedMetricSample("m2", ms(2024, 1, 10), 79.0),
            TimestampedMetricSample("m3", ms(2024, 2, 12), 77.5),
            TimestampedMetricSample("m4", ms(2025, 3, 3), 75.0),
            TimestampedMetricSample("m5", ms(2025, 3, 9), 74.0),
        )

        val weekly = PeriodAnalyticsEngine.aggregateBuckets(samples, TimeGranularity.WEEKLY, utc)
        assertThat(weekly).hasSize(3)
        assertThat(weekly.first().readingCount).isEqualTo(2)
        assertThat(weekly.last().readingCount).isEqualTo(2)
        assertThat(weekly.first().average).isWithin(0.01).of(79.5)
        assertThat(weekly.first().lowest).isWithin(0.01).of(79.0)
        assertThat(weekly.first().highest).isWithin(0.01).of(80.0)
        assertThat(weekly.first().netChange).isWithin(0.01).of(-1.0)

        val monthly = PeriodAnalyticsEngine.aggregateBuckets(samples, TimeGranularity.MONTHLY, utc)
        assertThat(monthly).hasSize(3)
        assertThat(monthly.first().shortTickLabel).isEqualTo("Jan 2024")
        assertThat(monthly.last().fullLabel).isEqualTo("March 2025")

        val yearly = PeriodAnalyticsEngine.aggregateBuckets(samples, TimeGranularity.YEARLY, utc)
        assertThat(yearly.map { it.fullLabel }).containsExactly("2024", "2025").inOrder()
        assertThat(yearly[0].average).isWithin(0.01).of((80.0 + 79.0 + 77.5) / 3.0)
        assertThat(yearly[1].average).isWithin(0.01).of(74.5)

        val lifetime = PeriodAnalyticsEngine.aggregateBuckets(samples, TimeGranularity.LIFETIME, utc)
        assertThat(lifetime).hasSize(5)

        val overall = PeriodAnalyticsEngine.overallSummary(samples, utc)
        assertThat(overall?.readingCount).isEqualTo(5)
        assertThat(overall?.netChange).isWithin(0.01).of(-6.0)
    }

    @Test
    fun compare_buckets_and_default_periods_compute_exact_deltas_and_guard_zero_denominator() {
        val current = PeriodBucketSummary(
            id = "2026-11",
            fullLabel = "November 2026",
            shortTickLabel = "Nov",
            periodStartMs = ms(2026, 11, 1),
            periodEndMs = ms(2026, 11, 20),
            average = 72.0,
            lowest = 71.4,
            highest = 72.8,
            startValue = 72.8,
            endValue = 71.4,
            readingCount = 6,
            netChange = -1.4,
            samples = emptyList(),
        )
        val previous = PeriodBucketSummary(
            id = "2026-10",
            fullLabel = "October 2026",
            shortTickLabel = "Oct",
            periodStartMs = ms(2026, 10, 1),
            periodEndMs = ms(2026, 10, 28),
            average = 75.0,
            lowest = 74.0,
            highest = 76.2,
            startValue = 76.2,
            endValue = 74.0,
            readingCount = 8,
            netChange = -2.2,
            samples = emptyList(),
        )
        val cmp = PeriodAnalyticsEngine.compareBuckets(current, previous, "Weight", "kilograms")
        assertThat(cmp.averageDelta).isWithin(0.01).of(-3.0)
        assertThat(cmp.averageDeltaPct).isWithin(0.01).of(-4.0)
        assertThat(cmp.summarySentence).contains("Lower average Weight than October 2026")
        assertThat(cmp.summarySentence).contains("kilograms")

        val zeroBaseline = previous.copy(average = 0.0)
        val zeroCmp = PeriodAnalyticsEngine.compareBuckets(current, zeroBaseline, "Recommended Weight Change", "kilograms")
        assertThat(zeroCmp.averageDeltaPct).isNull()

        val multiMonthSamples = listOf(
            TimestampedMetricSample("a", ms(2026, 1, 2), 78.0),
            TimestampedMetricSample("b", ms(2026, 1, 15), 77.6),
            TimestampedMetricSample("c", ms(2026, 11, 4), 73.2),
            TimestampedMetricSample("d", ms(2026, 11, 22), 72.8),
        )
        val lifetimeCmp = PeriodAnalyticsEngine.compareDefaultPeriods(
            samples = multiMonthSamples,
            granularity = TimeGranularity.LIFETIME,
            metricLabel = "Weight",
            unit = "kilograms",
            zoneId = utc,
        )
        assertThat(lifetimeCmp?.periodALabel).isEqualTo("Recent 30 Days")
        assertThat(lifetimeCmp?.periodBLabel).isEqualTo("Opening 30 Days")
        assertThat(lifetimeCmp?.averageDelta).isWithin(0.01).of(-4.8)
    }

    @Test
    fun non_bia_null_and_nonfinite_points_are_excluded_without_zero_synthesis() {
        val mixed = PeriodAnalyticsEngine.fromNullableValues(
            listOf(
                Triple("w1", ms(2026, 11, 2), 22.0),
                Triple("w2_off_electrode", ms(2026, 11, 3), null),
                Triple("w3_nan", ms(2026, 11, 4), Double.NaN),
                Triple("w4", ms(2026, 11, 5), 21.0),
            ),
        )
        assertThat(mixed.map { it.measurementId }).containsExactly("w1", "w4").inOrder()
        val buckets = PeriodAnalyticsEngine.aggregateBuckets(
            samples = mixed + TimestampedMetricSample("w5_inf", ms(2026, 11, 6), Double.POSITIVE_INFINITY),
            granularity = TimeGranularity.WEEKLY,
            zoneId = utc,
        )
        assertThat(buckets).hasSize(1)
        assertThat(buckets.single().readingCount).isEqualTo(2)
        assertThat(buckets.single().average).isWithin(0.01).of(21.5)
    }
}
