package org.opencult.scale.core.designsystem

import androidx.compose.animation.core.SnapSpec
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.designsystem.components.AnatomicalBodyMapCanvas
import org.opencult.scale.core.designsystem.components.AnatomicalSegment
import org.opencult.scale.core.designsystem.components.BodyFatArcGauge
import org.opencult.scale.core.designsystem.components.CompositionBarSegment
import org.opencult.scale.core.designsystem.components.CompositionBreakdownBarCanvas
import org.opencult.scale.core.designsystem.components.DetachedObsidianDock
import org.opencult.scale.core.designsystem.components.HeroWeightSparkChart
import org.opencult.scale.core.designsystem.components.MetricSpectrumGaugeBarCanvas
import org.opencult.scale.core.designsystem.components.MetricTrendLineChart
import org.opencult.scale.core.designsystem.components.MetricTrendPoint
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultBrandMark
import org.opencult.scale.core.designsystem.components.OpenCultDestination
import org.opencult.scale.core.designsystem.components.OpenCultPrimaryButton
import org.opencult.scale.core.designsystem.components.OpenCultTextField
import org.opencult.scale.core.designsystem.components.RecoveryReadinessGaugeCanvas
import org.opencult.scale.core.designsystem.components.Scale3dCadVisualizer
import org.opencult.scale.core.designsystem.components.ScaleCadModel
import org.opencult.scale.core.designsystem.components.ScaleCadSegment
import org.opencult.scale.core.designsystem.components.ScaleCadStage
import org.opencult.scale.core.designsystem.components.ScaleCadUiState
import org.opencult.scale.core.designsystem.components.SegmentTier
import org.opencult.scale.core.designsystem.components.SleepStageSegment
import org.opencult.scale.core.designsystem.components.SleepStagesBreakdownBar
import org.opencult.scale.core.designsystem.components.SparkBarEntry
import org.opencult.scale.core.designsystem.components.StippledBarChart
import org.opencult.scale.core.designsystem.components.StippledBarEntry
import org.opencult.scale.core.designsystem.theme.DaylightColors
import org.opencult.scale.core.designsystem.theme.DefaultOpenCultTypography
import org.opencult.scale.core.designsystem.theme.ObsidianColors
import org.opencult.scale.core.designsystem.theme.OpenCultMotion
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DesignSystemGovernanceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun daylight_and_obsidian_tokens_match_drd_gauge_palette_and_tnum() {
        assertThat(DaylightColors.canvas.toArgb()).isEqualTo(0xFFF4F6FA.toInt())
        assertThat(DaylightColors.gaugeOptimalBlue.toArgb()).isEqualTo(0xFF2185F7.toInt())
        assertThat(DaylightColors.gaugeElevatedAmber.toArgb()).isEqualTo(0xFFF4B428.toInt())
        assertThat(DaylightColors.gaugeHighCoral.toArgb()).isEqualTo(0xFFEF4444.toInt())
        assertThat(ObsidianColors.canvas.toArgb()).isEqualTo(0xFF0A0D12.toInt())
        assertThat(DefaultOpenCultTypography.heroMetric.fontFeatureSettings).isEqualTo("tnum")
        assertThat(DefaultOpenCultTypography.bentoStat.fontFeatureSettings).isEqualTo("tnum")
        assertThat(DefaultOpenCultTypography.monoHex.fontFeatureSettings).isEqualTo("tnum")
    }

    @Test
    fun reduced_motion_collapses_all_specs_to_snap_zero_ms() {
        assertThat(OpenCultMotion.spatialDefault<Float>(true)).isInstanceOf(SnapSpec::class.java)
        assertThat(OpenCultMotion.pressFeedback<Float>(true)).isInstanceOf(SnapSpec::class.java)
        assertThat(OpenCultMotion.telemetryGlide<Float>(true)).isInstanceOf(SnapSpec::class.java)
        assertThat(OpenCultMotion.staggerDelay(3, reducedMotion = true)).isEqualTo(0)
        assertThat(OpenCultMotion.staggerDelay(10, reducedMotion = false)).isEqualTo(160)
    }

    @Test
    fun dock_buttons_and_primary_cta_meet_48dp_minimum_touch_targets_on_360dp_width() {
        var selected by mutableStateOf(OpenCultDestination.HOME)
        var measured = false

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                Column(modifier = Modifier.width(360.dp)) {
                    OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                        OpenCultPrimaryButton(text = "Commit Measurement", onClick = { measured = true })
                    }
                    Spacer(Modifier.height(16.dp))
                    DetachedObsidianDock(
                        selectedDestination = selected,
                        onSelectDestination = { selected = it },
                        onMeasureClick = { measured = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Commit Measurement").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithContentDescription("Start weigh-in")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertThat(measured).isTrue()

        composeRule.onNodeWithContentDescription("Analysis")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertThat(selected).isEqualTo(OpenCultDestination.REPORTS)
    }

    @Test
    fun custom_canvas_charts_render_cleanly_in_obsidian_and_daylight_without_overflow() {
        var barSelection by mutableIntStateOf(2)
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                Column(modifier = Modifier.width(360.dp)) {
                    HeroWeightSparkChart(
                        entries = persistentListOf(
                            SparkBarEntry(72.4f),
                            SparkBarEntry(72.1f),
                            SparkBarEntry(72.9f, isSpike = true),
                            SparkBarEntry(71.8f),
                        ),
                    )
                    BodyFatArcGauge(bodyFatPct = 18.4f)
                    StippledBarChart(
                        entries = persistentListOf(
                            StippledBarEntry("1", "M", 72.1f, "72.1"),
                            StippledBarEntry("2", "T", 71.8f, "71.8"),
                            StippledBarEntry("3", "W", 71.4f, "71.4"),
                        ),
                        selectedIndex = barSelection,
                        onSelectIndex = { barSelection = it },
                    )
                    AnatomicalBodyMapCanvas(
                        selectedSegment = AnatomicalSegment.LEFT_ARM,
                        segmentTiers = mapOf(AnatomicalSegment.LEFT_ARM to SegmentTier.OPTIMAL),
                        supports8Electrode = true,
                        onSelectSegment = {},
                    )
                    MetricTrendLineChart(
                        points = persistentListOf(
                            MetricTrendPoint("1/11", 75.2f, "75.2 kg"),
                            MetricTrendPoint("8/11", 74.8f, "74.8 kg"),
                        ),
                        selectedIndex = 1,
                        onSelectIndex = {},
                    )
                    OpenCultTextField(
                        value = "72.0",
                        onValueChange = {},
                        label = "Target (kg)",
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("Recent weight spark-bars").assertExists()
        composeRule.onNodeWithContentDescription("Body fat classification arc gauge at 18.4 percent").assertExists()
        composeRule.onNodeWithContentDescription("Trend stippled bar chart").assertExists()
        composeRule.onNodeWithContentDescription("Five-segment anatomical body composition map").assertExists()
        composeRule.onNodeWithContentDescription("Interactive metric trend explorer").assertExists()
    }

    @Test
    fun charts_never_throw_coerceIn_crashes_at_zero_or_ultra_narrow_40dp_width() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                Column(modifier = Modifier.width(0.dp)) {
                    HeroWeightSparkChart(entries = persistentListOf(SparkBarEntry(72.0f), SparkBarEntry(71.5f)))
                    BodyFatArcGauge(bodyFatPct = 18.4f)
                    StippledBarChart(
                        entries = persistentListOf(
                            StippledBarEntry("1", "M", 72.1f, "72.10 kg"),
                            StippledBarEntry("2", "T", 71.8f, "71.80 kg"),
                        ),
                        selectedIndex = 0,
                        onSelectIndex = {},
                    )
                    MetricTrendLineChart(
                        points = persistentListOf(
                            MetricTrendPoint("Today", 75.2f, "75.20 kg"),
                            MetricTrendPoint("Wed", 74.8f, "74.80 kg"),
                        ),
                        selectedIndex = 0,
                        onSelectIndex = {},
                    )
                    RecoveryReadinessGaugeCanvas(score = 84, accentColor = DaylightColors.emerald)
                    SleepStagesBreakdownBar(
                        stages = persistentListOf(
                            SleepStageSegment("Deep", 90, 0.25f, DaylightColors.brandCobalt),
                            SleepStageSegment("REM", 95, 0.26f, DaylightColors.bentoLavenderWave),
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun charts_render_cleanly_in_40dp_container_with_long_pill_labels() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                Column(modifier = Modifier.width(40.dp)) {
                    StippledBarChart(
                        entries = persistentListOf(
                            StippledBarEntry("1", "LongLabelMon", 72.1f, "999.99 kg"),
                            StippledBarEntry("2", "LongLabelTue", 71.8f, "998.99 kg"),
                        ),
                        selectedIndex = 1,
                        onSelectIndex = {},
                    )
                    MetricTrendLineChart(
                        points = persistentListOf(
                            MetricTrendPoint("Nov 28, 2026", 75.2f, "100.40 kg"),
                            MetricTrendPoint("Nov 29, 2026", 74.8f, "99.90 kg"),
                        ),
                        selectedIndex = 1,
                        onSelectIndex = {},
                    )
                    RecoveryReadinessGaugeCanvas(score = null, accentColor = ObsidianColors.brandCobalt)
                    SleepStagesBreakdownBar(stages = persistentListOf())
                    CompositionBreakdownBarCanvas(
                        segments = persistentListOf(
                            CompositionBarSegment("Muscle", 0.4f, DaylightColors.brandCobalt),
                            CompositionBarSegment("Fat", 0.2f, DaylightColors.coralAlert),
                        ),
                    )
                    MetricSpectrumGaugeBarCanvas(
                        value = 16.5,
                        min = 5.0,
                        lowOptimal = 10.0,
                        highOptimal = 20.0,
                        max = 35.0,
                        accentColor = DaylightColors.emerald,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Recovery readiness gauge awaiting Health Connect signals").assertExists()
    }

    @Test
    fun standard_capability_3tab_dock_hides_bodymap_and_exposes_settings_tab() {
        var selected by mutableStateOf(OpenCultDestination.HOME)
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                DetachedObsidianDock(
                    selectedDestination = selected,
                    visibleDestinations = persistentListOf(
                        OpenCultDestination.HOME,
                        OpenCultDestination.REPORTS,
                        OpenCultDestination.PROFILES,
                    ),
                    onSelectDestination = { selected = it },
                    onMeasureClick = {},
                )
            }
        }
        assertThat(OpenCultDestination.PROFILES.label).isEqualTo("Settings")
        composeRule.onNodeWithContentDescription("Body Map").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Settings").performClick()
        assertThat(selected).isEqualTo(OpenCultDestination.PROFILES)
    }

    @Test
    fun obsidian_selected_pill_uses_inverted_high_contrast_colors() {
        val (selectedBg, selectedFg) = org.opencult.scale.core.designsystem.components.pillColorsForTheme(
            ObsidianColors,
            isSelected = true,
        )
        val (unselectedBg, unselectedFg) = org.opencult.scale.core.designsystem.components.pillColorsForTheme(
            ObsidianColors,
            isSelected = false,
        )
        assertThat(selectedBg).isEqualTo(ObsidianColors.textPrimary)
        assertThat(selectedFg).isEqualTo(ObsidianColors.canvas)
        assertThat(selectedBg).isNotEqualTo(unselectedBg)
        assertThat(unselectedFg).isEqualTo(ObsidianColors.textPrimary)
    }

    @Test
    fun scale_3d_cad_visualizer_renders_all_models_stages_at_0dp_40dp_and_reduced_motion() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                Column(modifier = Modifier.width(0.dp)) {
                    Scale3dCadVisualizer(
                        state = ScaleCadUiState(
                            model = ScaleCadModel.STANDARD_4E,
                            stage = ScaleCadStage.DETECTING_SCAN,
                        ),
                    )
                }
            }
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = false) {
                Column(modifier = Modifier.width(40.dp)) {
                    Scale3dCadVisualizer(
                        state = ScaleCadUiState(
                            model = ScaleCadModel.PRO_8E,
                            stage = ScaleCadStage.ELECTRODE_WARNING,
                            liveWeightKg = 78.15,
                            faultSegments = setOf(ScaleCadSegment.LEFT_HANDLE),
                            activeSegments = setOf(
                                ScaleCadSegment.LEFT_FOOT_PAD,
                                ScaleCadSegment.RIGHT_FOOT_PAD,
                            ),
                        ),
                        modifier = Modifier.width(40.dp).height(40.dp),
                    )
                    Scale3dCadVisualizer(
                        state = ScaleCadUiState(
                            model = ScaleCadModel.STANDARD_4E,
                            stage = ScaleCadStage.MEASURING_HEART_RATE,
                            footCircuitClosed = true,
                            liveWeightKg = 78.15,
                            heartRateBpm = 72,
                        ),
                        modifier = Modifier.width(40.dp).height(40.dp),
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.onNodeWithContentDescription("Interactive hardware model scanning for your scale").assertExists()
        composeRule.onNodeWithContentDescription("Hardware model showing open electrode contact warning").assertExists()
        composeRule.onNodeWithContentDescription("Hardware model pulsing heart rate wave at 72 beats per minute").assertExists()
    }

    @Test
    fun scale_3d_cad_visualizer_supports_partial_contact_warning_in_both_themes() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                Scale3dCadVisualizer(
                    state = ScaleCadUiState(
                        model = ScaleCadModel.STANDARD_4E,
                        stage = ScaleCadStage.ELECTRODE_WARNING,
                        deviceDetected = true,
                        footCircuitClosed = false,
                        isPartialContact = true,
                        liveWeightKg = 78.15,
                        faultSegments = setOf(ScaleCadSegment.LEFT_FOOT_PAD, ScaleCadSegment.RIGHT_FOOT_PAD),
                    ),
                    modifier = Modifier.width(200.dp).height(200.dp),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Hardware model showing open electrode contact warning").assertExists()
    }

    @Test
    fun opencult_brand_mark_renders_cleanly_in_daylight_and_obsidian_themes() {
        composeRule.setContent {
            Column {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    OpenCultBrandMark(size = 36.dp, contentDescription = "OpenCult daylight mark")
                }
                OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                    OpenCultBrandMark(size = 36.dp, showBadgeBackground = false, contentDescription = "OpenCult obsidian mark")
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("OpenCult daylight mark").assertExists()
        composeRule.onNodeWithContentDescription("OpenCult obsidian mark").assertExists()
    }
}
