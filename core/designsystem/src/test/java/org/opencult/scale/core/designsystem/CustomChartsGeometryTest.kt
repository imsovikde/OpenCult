package org.opencult.scale.core.designsystem

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.opencult.scale.core.designsystem.components.MetricTrendPoint
import org.opencult.scale.core.designsystem.components.computeStippledChartGeometry
import org.opencult.scale.core.designsystem.components.downsampleTrendPoints
import org.opencult.scale.core.designsystem.components.findTappedStippledBarIndex

class CustomChartsGeometryTest {

    @Test
    fun stippled_chart_geometry_never_clips_and_maps_taps_accurately_from_1_to_24_bars() {
        val viewportWidth = 900f
        val minBarWidth = 60f
        val maxBarWidth = 120f
        val gap = 24f

        for (count in listOf(1, 3, 7, 12, 24)) {
            val geom = computeStippledChartGeometry(
                viewportWidth = viewportWidth,
                entryCount = count,
                minBarWidthPx = minBarWidth,
                maxBarWidthPx = maxBarWidth,
                gapPx = gap,
            )
            assertThat(geom.startX).isAtLeast(0f)
            assertThat(geom.barWidth).isAtLeast(minBarWidth)
            assertThat(geom.contentWidth).isAtLeast(viewportWidth)

            val lastBarRight = geom.startX + (count - 1) * (geom.barWidth + geom.gap) + geom.barWidth
            assertThat(lastBarRight).isAtMost(geom.contentWidth + 0.01f)

            for (expectedIdx in 0 until count) {
                val centerTapX = geom.startX + expectedIdx * (geom.barWidth + geom.gap) + geom.barWidth * 0.5f
                assertThat(findTappedStippledBarIndex(centerTapX, count, geom)).isEqualTo(expectedIdx)
            }
        }
    }

    @Test
    fun trend_downsampler_preserves_endpoints_extremes_and_mapped_selected_index() {
        val total = 1_200
        val points = (0 until total).map { idx ->
            val value = when (idx) {
                123 -> 60.2f // global minimum
                789 -> 95.8f // global maximum
                else -> 75.0f + (idx % 7) * 0.3f
            }
            MetricTrendPoint("P$idx", value, "$value")
        }

        val selectedOrigIdx = 456
        val sampled = downsampleTrendPoints(points, selectedIndex = selectedOrigIdx, maxRenderPoints = 60)

        assertThat(sampled.points.size).isAtMost(60)
        assertThat(sampled.originalIndices.first()).isEqualTo(0)
        assertThat(sampled.originalIndices.last()).isEqualTo(total - 1)
        assertThat(sampled.originalIndices.toList()).contains(123)
        assertThat(sampled.originalIndices.toList()).contains(789)
        assertThat(sampled.originalIndices.toList()).contains(selectedOrigIdx)
        assertThat(sampled.originalIndices[sampled.mappedSelectedIndex]).isEqualTo(selectedOrigIdx)
    }
}
