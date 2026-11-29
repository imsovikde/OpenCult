package org.opencult.scale.feature.reports

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import com.google.common.truth.Truth.assertThat
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.DualFreqImpedance
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class ReportsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleProfile(): HouseholdProfileEntity = HouseholdProfileEntity(
        id = "p-1",
        accountId = "acc-1",
        displayName = "Souvik",
        avatarColor = "#2185F7",
        biologicalSex = "male",
        birthDate = "1995-05-14",
        heightCm = 178.0,
        activityLevel = "moderate",
        athleteMode = false,
        targetWeightKg = 72.0,
        createdAtMs = 1L,
        updatedAtMs = 1L,
    )

    private fun sampleMeasurements(): List<MeasurementEntity> {
        val dates = listOf(
            LocalDate.of(2024, 11, 5) to 82.0,
            LocalDate.of(2025, 2, 10) to 79.4,
            LocalDate.of(2025, 9, 14) to 76.2,
            LocalDate.of(2026, 10, 2) to 74.5,
            LocalDate.of(2026, 11, 18) to 73.1,
        )
        return dates.mapIndexed { idx, (date, w) ->
            val ms = date.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            MeasurementEntity(
                id = "m-$idx",
                accountId = "acc-1",
                profileId = "p-1",
                scaleDeviceId = null,
                measuredAtMs = ms,
                localDate = date.toString(),
                source = ScaleTier.CULT_BF01_4E.sourceWireName,
                assignmentState = "confirmed",
                weightKg = w,
                heartRateBpm = 64,
                impedance50KhzOhm = 505.0,
                metricsJson = """{"weight_kg":$w,"body_fat_pct":${22.0 - idx * 1.1},"skeletal_muscle_mass_kg":${31.0 + idx * 0.2},"visceral_fat_index":8.0}""",
                provenanceJson = "{}",
                mutationId = "mut-$idx",
                createdAtMs = ms,
                updatedAtMs = ms,
            )
        }
    }

    private fun lookupFromJson(m: MeasurementEntity, key: String): Double? = when (key) {
        "weight_kg" -> m.weightKg
        "body_fat_pct" -> {
            val idx = m.id.removePrefix("m-").toIntOrNull() ?: 0
            22.0 - idx * 1.1
        }
        "skeletal_muscle_mass_kg" -> {
            val idx = m.id.removePrefix("m-").toIntOrNull() ?: 0
            31.0 + idx * 0.2
        }
        "visceral_fat_index" -> 8.0
        else -> null
    }

    @Test
    fun analysis_empty_state_uses_plain_english_without_abbreviations_at_15x_font_scale() {
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    ReportsScreenContent(
                        state = ReportsUiState(),
                        metricLookup = { _, _ -> null },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Analysis").assertIsDisplayed()
        composeRule.onNodeWithText("No Readings").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly").assertIsDisplayed()
        composeRule.onNodeWithText("Monthly").assertIsDisplayed()
        composeRule.onNodeWithText("Yearly").assertIsDisplayed()
        composeRule.onNodeWithText("Lifetime").assertIsDisplayed()
        composeRule.onNodeWithText("--%").assertDoesNotExist()
        composeRule.onNodeWithText("0 pts").assertDoesNotExist()
        composeRule.onNodeWithText("7D").assertDoesNotExist()
    }

    @Test
    fun analysis_standard_mode_hides_pro_filters_and_segment_categories_while_showing_comparison_and_lifetime_timeline() {
        val measurements = sampleMeasurements()
        val profile = sampleProfile()
        val stdSelectable = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 31, 178.0),
            ScaleTier.CULT_PRO_8E,
            73.1,
            64,
            DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        ).metrics
        var openedMetricId: String? = null
        var openedMeasurementId: String? = null

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                ReportsScreenContent(
                    state = ReportsUiState(
                        profiles = listOf(profile),
                        activeProfile = profile,
                        allMeasurements = measurements.reversed(),
                        selectableMetrics = stdSelectable,
                    ),
                    metricLookup = ::lookupFromJson,
                    capabilityMode = ScaleCapabilityMode.STANDARD,
                    onOpenMetricDetail = { openedMetricId = it },
                    onOpenMeasurementDetail = { openedMeasurementId = it },
                )
            }
        }

        composeRule.onNodeWithText("Cult Smart Scale").assertIsDisplayed()
        composeRule.onNodeWithText("Cult Smart Scale Pro").assertDoesNotExist()

        composeRule.onNodeWithText("Yearly").performClick()
        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("Period Comparison"))
        composeRule.onNodeWithText("Period Comparison").assertIsDisplayed()

        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("All Body Metrics"))
        composeRule.onNodeWithText("All Body Metrics").assertIsDisplayed()
        composeRule.onNodeWithText("Arms, Legs & Trunk").assertDoesNotExist()
        composeRule.onNodeWithText("Left Arm Muscle").assertDoesNotExist()
        composeRule.onNodeWithText("Cellular Water Balance").assertDoesNotExist()

        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("Body Mass Index"))
        composeRule.onNodeWithText("Body Mass Index").performClick()
        assertThat(openedMetricId).isEqualTo("bmi")

        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("Lifetime Weigh-In Timeline"))
        composeRule.onNodeWithText("5 total readings from Day 1").assertIsDisplayed()
        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("82.00 kilograms"))
        composeRule.onNodeWithText("82.00 kilograms").performClick()
        assertThat(openedMeasurementId).isEqualTo("m-0")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp")
    fun metric_analytics_detail_renders_dashboard_comparison_and_research_guide_in_obsidian() {
        val state = MetricDetailViewModel.buildMetricDetailUiState(
            metricId = "body_fat_pct",
            profiles = listOf(sampleProfile()),
            allMeasurements = sampleMeasurements().reversed(),
            activeProfileId = "p-1",
            recoveryContext = null,
            repository = null,
        ).copy(
            // Supply samples directly since repository mock is null in headless test
            samples = sampleMeasurements().mapIndexed { idx, m ->
                org.opencult.scale.core.bia.TimestampedMetricSample(m.id, m.measuredAtMs, 22.0 - idx * 1.1)
            },
            latestValue = 17.6,
            latestFormatted = "17.6",
            latestUnit = "percent",
            latestStatusLabel = "Healthy Range",
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                MetricAnalyticsDetailContent(
                    state = state,
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText("Body Fat Percentage").assertIsDisplayed()
        composeRule.onNodeWithText("17.6").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly").assertIsDisplayed()
        composeRule.onNodeWithText("Monthly").assertIsDisplayed()
        composeRule.onNodeWithText("Yearly").assertIsDisplayed()
        composeRule.onNodeWithText("Lifetime").assertIsDisplayed()

        composeRule.onNodeWithTag("metric_detail_list").performScrollToNode(hasText("Period Comparison"))
        composeRule.onNodeWithText("Period Comparison").assertIsDisplayed()

        composeRule.onNodeWithTag("metric_detail_list").performScrollToNode(hasText("What This Number Tells You"))
        composeRule.onNodeWithText("What This Number Tells You").assertIsDisplayed()

        composeRule.onNodeWithTag("metric_detail_list").performScrollToNode(hasText("Most Suitable Range For You"))
        composeRule.onNodeWithText("Most Suitable Range For You").assertIsDisplayed()

        composeRule.onNodeWithTag("metric_detail_list").performScrollToNode(hasText("What To Do Next"))
        composeRule.onNodeWithText("What To Do Next").assertIsDisplayed()

        composeRule.onNodeWithTag("metric_detail_list").performScrollToNode(hasText("Research & Clinical Sources"))
        composeRule.onNodeWithText("Research & Clinical Sources").assertIsDisplayed()
        composeRule.onNodeWithText("Healthy percentage body fat ranges: an approach for developing guidelines based on body mass index").assertIsDisplayed()
    }

    @Test
    fun format_reading_count_handles_singular_and_plural_cleanly() {
        assertThat(formatReadingCount(0)).isEqualTo("0 readings")
        assertThat(formatReadingCount(1)).isEqualTo("1 reading")
        assertThat(formatReadingCount(6)).isEqualTo("6 readings")
    }

    @Test
    fun analysis_and_metric_detail_display_private_scale_profile_notice_only_for_secondary_members() {
        val primary = sampleProfile().copy(isPrimaryHcUser = true)
        val secondary = primary.copy(
            id = "p-sec",
            displayName = "Sam",
            isPrimaryHcUser = false,
            sortOrder = 1,
        )
        val secondaryMeasurements = sampleMeasurements().map { it.copy(profileId = "p-sec") }

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                ReportsScreenContent(
                    state = ReportsUiState(
                        profiles = listOf(primary, secondary),
                        activeProfile = secondary,
                        allMeasurements = secondaryMeasurements.reversed(),
                    ),
                    metricLookup = ::lookupFromJson,
                    capabilityMode = ScaleCapabilityMode.PRO,
                )
            }
        }

        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("Private Scale Profile"))
        composeRule.onNodeWithText("Private Scale Profile").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Health Connect and Samsung Health stay linked exclusively to ${primary.displayName}. Sam's charts use OpenCult scale history only.",
        ).assertIsDisplayed()
    }

    @Test
    fun metric_detail_displays_private_scale_profile_notice_for_secondary_member() {
        val primary = sampleProfile()
        val secondary = primary.copy(
            id = "p-sec",
            displayName = "Sam",
            isPrimaryHcUser = false,
            sortOrder = 1,
        )
        val secondaryMeasurements = sampleMeasurements().map { it.copy(profileId = "p-sec") }
        val secMetricState = MetricDetailViewModel.buildMetricDetailUiState(
            metricId = "body_fat_pct",
            profiles = listOf(primary, secondary),
            allMeasurements = secondaryMeasurements.reversed(),
            activeProfileId = secondary.id,
            recoveryContext = null,
            repository = null,
        ).copy(
            isPrimaryMember = false,
            primaryMemberName = primary.displayName,
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                MetricAnalyticsDetailContent(
                    state = secMetricState,
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("metric_detail_list").performScrollToNode(hasText("Private Scale Profile"))
        composeRule.onNodeWithText("Private Scale Profile").assertIsDisplayed()
    }

    @Test
    fun analysis_shows_weight_only_chip_when_body_fat_is_null() {
        val ms = LocalDate.of(2026, 11, 29).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val woMeas = MeasurementEntity(
            id = "m-wo-1",
            accountId = "acc-1",
            profileId = "p-1",
            scaleDeviceId = null,
            measuredAtMs = ms,
            localDate = "2026-11-29",
            source = ScaleTier.CULT_BF01_4E.sourceWireName,
            assignmentState = "confirmed",
            weightKg = 18.70,
            heartRateBpm = null,
            impedance50KhzOhm = null,
            metricsJson = """{"weight_kg":18.7}""",
            provenanceJson = """{"weight_kg":"DIRECT_HARDWARE","body_fat_pct":"UNAVAILABLE_ON_TIER"}""",
            mutationId = "mut-wo",
            createdAtMs = ms,
            updatedAtMs = ms,
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                ReportsScreenContent(
                    state = ReportsUiState(
                        profiles = listOf(sampleProfile()),
                        activeProfile = sampleProfile(),
                        allMeasurements = listOf(woMeas),
                    ),
                    metricLookup = { _, key -> if (key == "weight_kg") 18.70 else null },
                    capabilityMode = ScaleCapabilityMode.STANDARD,
                )
            }
        }

        composeRule.onNodeWithTag("analysis_list").performScrollToNode(hasText("Weight Only"))
        composeRule.onNodeWithText("Weight Only").assertIsDisplayed()
        composeRule.onNodeWithTag("analysis_list").performScrollToNode(
            hasText("Weight Only readings recorded for this filter. Step barefoot onto the electrodes to capture Body Fat."),
        )
        composeRule.onNodeWithText("Weight Only readings recorded for this filter. Step barefoot onto the electrodes to capture Body Fat.")
            .assertIsDisplayed()
    }
}
