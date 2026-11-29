package org.opencult.scale.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.opencult.scale.core.bia.PeriodBucketSummary
import org.opencult.scale.core.bia.PeriodComparisonResult
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.theme.OpenCultTheme

internal fun formatMetricWithUnit(formattedVal: String, unit: String): String =
    if (unit.isBlank()) formattedVal else "$formattedVal $unit"

@Composable
internal fun PeriodBucketStatsGrid(
    bucket: PeriodBucketSummary,
    formatValue: (Double) -> String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val netSign = if (bucket.netChange >= 0) "+" else ""
    OpenCultBentoCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = bucket.fullLabel,
                style = OpenCultTheme.typography.sectionTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            OpenCultStatusChip(label = formatReadingCount(bucket.readingCount))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StatCell(
                label = "Average",
                value = formatMetricWithUnit(formatValue(bucket.average), unit),
                align = Alignment.Start,
                modifier = Modifier.weight(1f),
            )
            StatCell(
                label = "Lowest",
                value = formatMetricWithUnit(formatValue(bucket.lowest), unit),
                align = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            )
            StatCell(
                label = "Highest",
                value = formatMetricWithUnit(formatValue(bucket.highest), unit),
                align = Alignment.End,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StatCell(
                label = "Start Value",
                value = formatMetricWithUnit(formatValue(bucket.startValue), unit),
                align = Alignment.Start,
                modifier = Modifier.weight(1f),
            )
            StatCell(
                label = "End Value",
                value = formatMetricWithUnit(formatValue(bucket.endValue), unit),
                align = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f),
            )
            StatCell(
                label = "Net Change",
                value = "$netSign${formatMetricWithUnit(formatValue(bucket.netChange), unit)}",
                align = Alignment.End,
                highlightColor = colors.brandCobalt,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun PeriodComparisonCard(
    comparison: PeriodComparisonResult,
    formatValue: (Double) -> String,
    unit: String,
    canPickCustomPeriods: Boolean,
    onPickCustomPeriods: () -> Unit,
    onResetDefaultComparison: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val deltaSign = if (comparison.averageDelta >= 0) "+" else ""
    val pctText = comparison.averageDeltaPct?.let { pct ->
        val sign = if (pct >= 0) "+" else ""
        String.format(Locale.US, "%s%.1f percent", sign, pct)
    }

    OpenCultBentoCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = colors.elevatedSurface,
        borderColor = colors.brandCobalt.copy(alpha = 0.25f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Period Comparison",
                    style = OpenCultTheme.typography.sectionTitle,
                    color = colors.textPrimary,
                )
                Text(
                    text = "${comparison.periodALabel} compared with ${comparison.periodBLabel}",
                    style = OpenCultTheme.typography.editorialCaption,
                    color = colors.textSecondary,
                )
            }
            if (canPickCustomPeriods) {
                OpenCultStatusChip(
                    label = "Choose Periods",
                    containerColor = colors.cobaltSubtle,
                    contentColor = colors.brandCobalt,
                    modifier = Modifier.openCultMicroPress(role = Role.Button, onClick = onPickCustomPeriods),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(OpenCultTheme.shapes.chipSquircle)
                .background(colors.cardSurface)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(comparison.periodALabel, style = OpenCultTheme.typography.microLabel, color = colors.textMuted)
                Text(
                    text = formatMetricWithUnit(formatValue(comparison.periodA.average), unit),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textPrimary,
                )
                Text(
                    text = formatReadingCount(comparison.periodA.readingCount),
                    style = OpenCultTheme.typography.editorialCaption,
                    color = colors.textMuted,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Difference", style = OpenCultTheme.typography.microLabel, color = colors.textMuted)
                Text(
                    text = "$deltaSign${formatMetricWithUnit(formatValue(comparison.averageDelta), unit)}",
                    style = OpenCultTheme.typography.comparisonDelta,
                    color = colors.brandCobalt,
                    textAlign = TextAlign.Center,
                )
                if (pctText != null) {
                    Text(
                        text = pctText,
                        style = OpenCultTheme.typography.editorialCaption,
                        color = colors.brandCobalt,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            ) {
                Text(comparison.periodBLabel, style = OpenCultTheme.typography.microLabel, color = colors.textMuted)
                Text(
                    text = formatMetricWithUnit(formatValue(comparison.periodB.average), unit),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textSecondary,
                )
                Text(
                    text = formatReadingCount(comparison.periodB.readingCount),
                    style = OpenCultTheme.typography.editorialCaption,
                    color = colors.textMuted,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Lowest: ${formatValue(comparison.periodA.lowest)} vs ${formatValue(comparison.periodB.lowest)}",
                style = OpenCultTheme.typography.editorialCaption,
                color = colors.textSecondary,
            )
            Text(
                text = "Highest: ${formatValue(comparison.periodA.highest)} vs ${formatValue(comparison.periodB.highest)}",
                style = OpenCultTheme.typography.editorialCaption,
                color = colors.textSecondary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = comparison.summarySentence,
            style = OpenCultTheme.typography.body,
            color = colors.textPrimary,
        )
        if (onResetDefaultComparison != null) {
            Spacer(Modifier.height(8.dp))
            OpenCultStatusChip(
                label = "Reset to Automatic Comparison",
                modifier = Modifier.openCultMicroPress(role = Role.Button, onClick = onResetDefaultComparison),
            )
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    align: Alignment.Horizontal,
    modifier: Modifier = Modifier,
    highlightColor: androidx.compose.ui.graphics.Color? = null,
) {
    val colors = OpenCultTheme.colors
    Column(modifier = modifier, horizontalAlignment = align) {
        Text(
            text = label,
            style = OpenCultTheme.typography.microLabel,
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = OpenCultTheme.typography.numericInline,
            color = highlightColor ?: colors.textPrimary,
        )
    }
}

internal fun formatReadingCount(count: Int): String = if (count == 1) "1 reading" else "$count readings"
