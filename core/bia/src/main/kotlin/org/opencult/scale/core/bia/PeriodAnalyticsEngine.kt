/*
 * OpenCult Period Aggregation & Comparison Engine (GPL-3.0-or-later)
 * Copyright (C) 2026 OpenCult Contributors (org.opencult.scale)
 */
package org.opencult.scale.core.bia

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

enum class TimeGranularity(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    LIFETIME("Lifetime"),
}

data class TimestampedMetricSample(
    val measurementId: String,
    val measuredAtMs: Long,
    val value: Double,
)

data class PeriodBucketSummary(
    val id: String,
    val fullLabel: String,
    val shortTickLabel: String,
    val periodStartMs: Long,
    val periodEndMs: Long,
    val average: Double,
    val lowest: Double,
    val highest: Double,
    val startValue: Double,
    val endValue: Double,
    val readingCount: Int,
    val netChange: Double,
    val samples: List<TimestampedMetricSample>,
)

data class PeriodComparisonResult(
    val periodALabel: String,
    val periodBLabel: String,
    val periodA: PeriodBucketSummary,
    val periodB: PeriodBucketSummary,
    val averageDelta: Double,
    val averageDeltaPct: Double?,
    val lowestDelta: Double,
    val highestDelta: Double,
    val summarySentence: String,
)

object PeriodAnalyticsEngine {

    fun filterValidSamples(samples: List<TimestampedMetricSample>): List<TimestampedMetricSample> =
        samples.filter { it.value.isFinite() }

    fun fromNullableValues(entries: List<Triple<String, Long, Double?>>): List<TimestampedMetricSample> =
        entries.mapNotNull { (id, ms, value) ->
            value?.takeIf { it.isFinite() }?.let { TimestampedMetricSample(id, ms, it) }
        }

    fun aggregateBuckets(
        samples: List<TimestampedMetricSample>,
        granularity: TimeGranularity,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<PeriodBucketSummary> {
        val sorted = filterValidSamples(samples).sortedBy { it.measuredAtMs }
        if (sorted.isEmpty()) return emptyList()

        return when (granularity) {
            TimeGranularity.WEEKLY -> groupSamples(sorted) { ms ->
                val date = Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()
                val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val mShort = monday.month.getDisplayName(TextStyle.SHORT, Locale.US)
                val mFull = monday.month.getDisplayName(TextStyle.FULL, Locale.US)
                Triple(
                    monday.toString(),
                    "Week of $mFull ${monday.dayOfMonth}, ${monday.year}",
                    "$mShort ${monday.dayOfMonth}",
                )
            }
            TimeGranularity.MONTHLY -> {
                val multiYear = sorted.map { Instant.ofEpochMilli(it.measuredAtMs).atZone(zoneId).year }.distinct().size > 1
                groupSamples(sorted) { ms ->
                    val date = Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()
                    val ym = YearMonth.from(date)
                    val mFull = ym.month.getDisplayName(TextStyle.FULL, Locale.US)
                    val mShort = ym.month.getDisplayName(TextStyle.SHORT, Locale.US)
                    val tick = if (multiYear) "$mShort ${ym.year}" else mShort
                    Triple(
                        ym.toString(),
                        "$mFull ${ym.year}",
                        tick,
                    )
                }
            }
            TimeGranularity.YEARLY -> groupSamples(sorted) { ms ->
                val year = Instant.ofEpochMilli(ms).atZone(zoneId).year
                Triple(year.toString(), year.toString(), year.toString())
            }
            TimeGranularity.LIFETIME -> {
                if (sorted.size <= 12) {
                    sorted.map { sample ->
                        val date = Instant.ofEpochMilli(sample.measuredAtMs).atZone(zoneId).toLocalDate()
                        val mShort = date.month.getDisplayName(TextStyle.SHORT, Locale.US)
                        val mFull = date.month.getDisplayName(TextStyle.FULL, Locale.US)
                        summarizeBucket(
                            id = sample.measurementId,
                            fullLabel = "$mFull ${date.dayOfMonth}, ${date.year}",
                            shortTickLabel = "$mShort ${date.dayOfMonth}",
                            bucketSamples = listOf(sample),
                        )
                    }
                } else {
                    val distinctMonths = sorted.map {
                        YearMonth.from(Instant.ofEpochMilli(it.measuredAtMs).atZone(zoneId).toLocalDate())
                    }.distinct().size
                    if (distinctMonths <= 18) {
                        groupSamples(sorted) { ms ->
                            val date = Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()
                            val ym = YearMonth.from(date)
                            val mFull = ym.month.getDisplayName(TextStyle.FULL, Locale.US)
                            val mShort = ym.month.getDisplayName(TextStyle.SHORT, Locale.US)
                            Triple(ym.toString(), "$mFull ${ym.year}", "$mShort ${ym.year}")
                        }
                    } else {
                        groupSamples(sorted) { ms ->
                            val date = Instant.ofEpochMilli(ms).atZone(zoneId).toLocalDate()
                            val quarter = ((date.monthValue - 1) / 3) + 1
                            Triple(
                                "${date.year}-Q$quarter",
                                "Quarter $quarter ${date.year}",
                                "Q$quarter ${date.year}",
                            )
                        }
                    }
                }
            }
        }
    }

    fun overallSummary(
        samples: List<TimestampedMetricSample>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): PeriodBucketSummary? {
        val sorted = filterValidSamples(samples).sortedBy { it.measuredAtMs }
        if (sorted.isEmpty()) return null
        val firstDate = Instant.ofEpochMilli(sorted.first().measuredAtMs).atZone(zoneId).toLocalDate()
        val mShort = firstDate.month.getDisplayName(TextStyle.SHORT, Locale.US)
        return summarizeBucket(
            id = "lifetime",
            fullLabel = "Since $mShort ${firstDate.dayOfMonth}, ${firstDate.year}",
            shortTickLabel = "All Time",
            bucketSamples = sorted,
        )
    }

    fun compareBuckets(
        periodA: PeriodBucketSummary,
        periodB: PeriodBucketSummary,
        metricLabel: String,
        unit: String,
    ): PeriodComparisonResult {
        val averageDelta = periodA.average - periodB.average
        val averageDeltaPct = if (abs(periodB.average) > 1e-6) {
            (averageDelta / periodB.average) * 100.0
        } else {
            null
        }
        val unitText = if (unit.isNotBlank()) " $unit" else ""
        val formattedDelta = formatDeltaMagnitude(abs(averageDelta), unitText)
        val summarySentence = when {
            abs(averageDelta) < 0.05 ->
                "Average $metricLabel stayed nearly level compared with ${periodB.fullLabel}."
            averageDelta < 0.0 ->
                "Lower average $metricLabel than ${periodB.fullLabel} by $formattedDelta."
            else ->
                "Higher average $metricLabel than ${periodB.fullLabel} by $formattedDelta."
        }
        return PeriodComparisonResult(
            periodALabel = periodA.fullLabel,
            periodBLabel = periodB.fullLabel,
            periodA = periodA,
            periodB = periodB,
            averageDelta = averageDelta,
            averageDeltaPct = averageDeltaPct,
            lowestDelta = periodA.lowest - periodB.lowest,
            highestDelta = periodA.highest - periodB.highest,
            summarySentence = summarySentence,
        )
    }

    fun compareDefaultPeriods(
        samples: List<TimestampedMetricSample>,
        granularity: TimeGranularity,
        metricLabel: String,
        unit: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): PeriodComparisonResult? {
        val sorted = filterValidSamples(samples).sortedBy { it.measuredAtMs }
        if (sorted.size < 2) return null

        if (granularity != TimeGranularity.LIFETIME) {
            val buckets = aggregateBuckets(sorted, granularity, zoneId)
            if (buckets.size < 2) return null
            return compareBuckets(
                periodA = buckets.last(),
                periodB = buckets[buckets.lastIndex - 1],
                metricLabel = metricLabel,
                unit = unit,
            )
        }

        val latestMs = sorted.last().measuredAtMs
        val earliestMs = sorted.first().measuredAtMs
        val thirtyDaysMs = 30L * 86_400_000L
        return if (latestMs - earliestMs >= 14L * 86_400_000L) {
            val recentWindow = sorted.filter { it.measuredAtMs >= latestMs - thirtyDaysMs }
            val openingWindow = sorted.filter { it.measuredAtMs <= earliestMs + thirtyDaysMs }
            if (recentWindow.isEmpty() || openingWindow.isEmpty()) return null
            compareBuckets(
                periodA = summarizeBucket("recent_30", "Recent 30 Days", "Recent", recentWindow),
                periodB = summarizeBucket("opening_30", "Opening 30 Days", "Start", openingWindow),
                metricLabel = metricLabel,
                unit = unit,
            )
        } else {
            val mid = (sorted.size / 2).coerceAtLeast(1)
            val early = sorted.take(mid)
            val recent = sorted.drop(mid)
            if (early.isEmpty() || recent.isEmpty()) return null
            compareBuckets(
                periodA = summarizeBucket("recent_half", "Recent Half", "Recent", recent),
                periodB = summarizeBucket("early_half", "Earlier Half", "Earlier", early),
                metricLabel = metricLabel,
                unit = unit,
            )
        }
    }

    private fun groupSamples(
        sortedSamples: List<TimestampedMetricSample>,
        keySelector: (Long) -> Triple<String, String, String>,
    ): List<PeriodBucketSummary> {
        val grouped = LinkedHashMap<String, Pair<Pair<String, String>, MutableList<TimestampedMetricSample>>>()
        for (sample in sortedSamples) {
            val (id, fullLabel, shortTick) = keySelector(sample.measuredAtMs)
            val entry = grouped.getOrPut(id) { (fullLabel to shortTick) to mutableListOf() }
            entry.second.add(sample)
        }
        return grouped.entries.map { (id, payload) ->
            val (labels, list) = payload
            summarizeBucket(id, labels.first, labels.second, list)
        }
    }

    fun summarizeBucket(
        id: String,
        fullLabel: String,
        shortTickLabel: String,
        bucketSamples: List<TimestampedMetricSample>,
    ): PeriodBucketSummary {
        val ordered = bucketSamples.sortedBy { it.measuredAtMs }
        val values = ordered.map { it.value }
        val avg = values.average()
        val low = values.minOrNull() ?: 0.0
        val high = values.maxOrNull() ?: 0.0
        val first = values.firstOrNull() ?: 0.0
        val last = values.lastOrNull() ?: 0.0
        return PeriodBucketSummary(
            id = id,
            fullLabel = fullLabel,
            shortTickLabel = shortTickLabel,
            periodStartMs = ordered.first().measuredAtMs,
            periodEndMs = ordered.last().measuredAtMs,
            average = avg,
            lowest = low,
            highest = high,
            startValue = first,
            endValue = last,
            readingCount = ordered.size,
            netChange = last - first,
            samples = ordered,
        )
    }

    private fun formatDeltaMagnitude(absValue: Double, unitSuffix: String): String {
        val digits = if (absValue >= 100.0) 0 else if (absValue >= 10.0) 1 else 2
        return String.format(Locale.US, "%.${digits}f%s", absValue, unitSuffix)
    }
}
