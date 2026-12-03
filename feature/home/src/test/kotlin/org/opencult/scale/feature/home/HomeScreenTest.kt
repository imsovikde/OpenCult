package org.opencult.scale.feature.home

import androidx.compose.runtime.CompositionLocalProvider
import com.google.common.truth.Truth.assertThat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.RecoveryInput
import org.opencult.scale.core.bia.RecoveryScoreEngine
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.healthconnect.DailyHealthContext
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
import org.opencult.scale.core.healthconnect.RecoveryWithContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class HomeScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun home_empty_state_renders_honest_prompt_and_keeps_health_connect_visible() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                HomeScreenContent(
                    state = HomeDashboardUiState(
                        dailyHealthContext = DailyHealthContext(LocalDate.now(), 6100L, 380L, 1850),
                        hcGrantedCount = 10,
                    ),
                    decodeMetric = { _, _ -> null },
                    onSelectDate = {},
                    onSelectProfile = {},
                    onToggleMemberLock = {},
                    onReassignPending = { _, _ -> },
                    onOpenWeighIn = {},
                    onOpenMeasurementDetail = {},
                    onOpenProfiles = {},
                    capabilityMode = ScaleCapabilityMode.STANDARD,
                )
            }
        }

        composeRule.onNodeWithText("No Reading Today").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("--.- kilograms").performScrollTo().assertIsDisplayed()
        assertThat(composeRule.onAllNodesWithText("Start Weigh-In").fetchSemanticsNodes()).isEmpty()
        composeRule.onNodeWithText("6100 steps").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun recovery_meter_renders_and_opens_breakdown_sheet_at_15x_font_scale_360dp() {
        val recCtx = RecoveryHealthContext(
            date = LocalDate.now(),
            sleepDurationMinutes = 465,
            sleepStages = RecoverySleepStageSummary(95, 90, 250, 30),
            hrvRmssdMs = 66.0,
            hrvBaseline30dMs = 58.0,
            workoutsLast48h = listOf(
                RecoveryWorkoutSummary(0L, 2_700_000L, "Threshold Run", "Run", 45),
            ),
            hasSleepPermission = true,
            hasExercisePermission = true,
            hasHrvPermission = true,
        )
        val recReport = RecoveryScoreEngine.evaluate(
            RecoveryInput(
                measuredAtEpochMillis = 3_600_000L,
                sleepDurationMinutes = recCtx.sleepDurationMinutes,
                sleepStages = recCtx.sleepStages,
                hrvRmssdMs = recCtx.hrvRmssdMs,
                hrvBaseline30dMs = recCtx.hrvBaseline30dMs,
                workoutsLast48h = recCtx.workoutsLast48h,
                hasWorkoutHistoryAccess = true,
            ),
        )
        var requestedMissing = false

        val primaryProfile = HouseholdProfileEntity(
            id = "p-rec",
            accountId = "acc",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1995-01-01",
            heightCm = 178.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    HomeScreenContent(
                        state = HomeDashboardUiState(
                            activeProfile = primaryProfile,
                            profiles = listOf(primaryProfile),
                            dailyHealthContext = DailyHealthContext(LocalDate.now(), 8100L, 465L, 2100),
                            recoveryWithContext = RecoveryWithContext(recCtx, recReport),
                            missingHcPermissionsCount = 2,
                            hcGrantedCount = 12,
                        ),
                        decodeMetric = { _, _ -> null },
                        onSelectDate = {},
                        onSelectProfile = {},
                        onToggleMemberLock = {},
                        onReassignPending = { _, _ -> },
                        onOpenWeighIn = {},
                        onOpenMeasurementDetail = {},
                        onOpenProfiles = {},
                        onRequestHealthConnectPermissions = { requestedMissing = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Recovery Readiness").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sleep 7 hours 45 minutes").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Heart Rate Variability 66 milliseconds").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Grant 2 missing Health Connect signals").performScrollTo().performClick()
        assertThat(requestedMissing).isTrue()

        composeRule.onNodeWithText("Recovery Readiness").performScrollTo().performClick()
        composeRule.onNodeWithText("Recovery & Strain Breakdown").assertIsDisplayed()
        composeRule.onNodeWithText("Sleep Stages").assertIsDisplayed()
        composeRule.onNodeWithText("Run: Threshold Run").assertIsDisplayed()
    }

    @Test
    fun standard_mode_renders_composition_bar_goals_and_all_active_metrics_at_15x_without_jargon() {
        val profile = HouseholdProfileEntity(
            id = "p-home",
            accountId = "acc",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1995-01-01",
            heightCm = 178.0,
            activityLevel = "moderate",
            athleteMode = false,
            targetWeightKg = 72.0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val report = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.MALE, 31, 178.0, targetWeightKg = 72.0),
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 74.8,
            heartRateBpm = 66,
            singleFreq50KhzOhm = 485.0,
        )
        val today = LocalDate.now()
        val measurement = MeasurementEntity(
            id = "m-home",
            accountId = "acc",
            profileId = "p-home",
            scaleDeviceId = null,
            measuredAtMs = 1_764_250_000_000L,
            localDate = today.toString(),
            source = ScaleTier.CULT_BF01_4E.sourceWireName,
            assignmentState = "confirmed",
            weightKg = 74.8,
            heartRateBpm = 66,
            metricsJson = "{}",
            provenanceJson = "{}",
            mutationId = "mut",
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )

        var openedMetricId: String? = null
        var openedAnalysis = false

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    HomeScreenContent(
                        state = HomeDashboardUiState(
                            profiles = listOf(profile),
                            activeProfile = profile,
                            selectedDate = today,
                            measurements = listOf(measurement),
                            latestReport = report,
                            dailyHealthContext = DailyHealthContext(today, 6840L, 450L, 2040),
                            hcGrantedCount = 13,
                        ),
                        decodeMetric = { _, key -> report.metrics.firstOrNull { it.id == key }?.value },
                        onSelectDate = {},
                        onSelectProfile = {},
                        onToggleMemberLock = {},
                        onReassignPending = { _, _ -> },
                        onOpenWeighIn = {},
                        onOpenMeasurementDetail = {},
                        onOpenProfiles = {},
                        onOpenMetricDetail = { openedMetricId = it },
                        onOpenAnalysis = { openedAnalysis = true },
                        capabilityMode = ScaleCapabilityMode.STANDARD,
                    )
                }
            }
        }

        composeRule.onNodeWithText("Cult Smart Scale").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Body Composition Breakdown").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            String.format(java.util.Locale.US, "Body Fat %.1f kilograms", report.fatMassKg),
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Weight & Body Goals").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("All Body Metrics").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Full Sheet").assertDoesNotExist()
        assertThat(composeRule.onAllNodesWithText("8E Only").fetchSemanticsNodes()).isEmpty()
        assertThat(composeRule.onAllNodesWithText("Requires 8E").fetchSemanticsNodes()).isEmpty()
        assertThat(composeRule.onAllNodesWithContentDescription("Healthy reference spectrum range indicator").fetchSemanticsNodes())
            .isNotEmpty()

        composeRule.onNodeWithText("Body Mass Index").performScrollTo().performClick()
        assertThat(openedMetricId).isEqualTo("bmi")

        composeRule.onNodeWithText("See All History").performScrollTo().performClick()
        assertThat(openedAnalysis).isTrue()
    }

    @Test
    fun secondary_member_home_displays_private_scale_profile_and_hides_external_sleep_workouts() {
        val secondary = HouseholdProfileEntity(
            id = "p-sec",
            accountId = "acc",
            displayName = "Sam",
            avatarColor = "#E98258",
            biologicalSex = "female",
            birthDate = "1998-04-12",
            heightCm = 165.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = false,
            sortOrder = 1,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                HomeScreenContent(
                    state = HomeDashboardUiState(
                        activeProfile = secondary,
                        profiles = listOf(secondary),
                        dailyHealthContext = DailyHealthContext(LocalDate.now(), 9500L, 480L, 2200),
                        hcGrantedCount = 12,
                    ),
                    decodeMetric = { _, _ -> null },
                    onSelectDate = {},
                    onSelectProfile = {},
                    onToggleMemberLock = {},
                    onReassignPending = { _, _ -> },
                    onOpenWeighIn = {},
                    onOpenMeasurementDetail = {},
                    onOpenProfiles = {},
                )
            }
        }

        composeRule.onNodeWithText("Private Scale Profile").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("External sleep and workout feeds are hidden to keep your household data separate.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun weight_only_measurement_displays_honest_weight_only_labels_and_zero_fake_body_fat() {
        val today = LocalDate.now()
        val profile = HouseholdProfileEntity(
            id = "p1",
            accountId = "acc",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1995-05-14",
            heightCm = 176.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val weightOnlyReport = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.MALE, 31, 176.0),
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = 18.70,
            singleFreq50KhzOhm = null,
        )
        val meas = MeasurementEntity(
            id = "m-wo",
            accountId = "acc",
            profileId = profile.id,
            scaleDeviceId = null,
            measuredAtMs = 1_764_150_000_000L,
            localDate = today.toString(),
            source = ScaleTier.CULT_BF01_4E.sourceWireName,
            assignmentState = "confirmed",
            weightKg = 18.70,
            heartRateBpm = null,
            impedance50KhzOhm = null,
            metricsJson = "{}",
            provenanceJson = "{}",
            mutationId = "mut",
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                HomeScreenContent(
                    state = HomeDashboardUiState(
                        profiles = listOf(profile),
                        activeProfile = profile,
                        selectedDate = today,
                        measurements = listOf(meas),
                        latestReport = weightOnlyReport,
                        dailyHealthContext = DailyHealthContext(today, 4500L, 420L, 1900),
                        hcGrantedCount = 16,
                    ),
                    decodeMetric = { _, _ -> null },
                    onSelectDate = {},
                    onSelectProfile = {},
                    onToggleMemberLock = {},
                    onReassignPending = { _, _ -> },
                    onOpenWeighIn = {},
                    onOpenMeasurementDetail = {},
                    onOpenProfiles = {},
                    capabilityMode = ScaleCapabilityMode.STANDARD,
                )
            }
        }

        composeRule.onAllNodesWithText("Weight Only")[0].performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Weight Only reading. Step barefoot onto all four metal pads for Body Fat, Muscle, Hydration, and Burn.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Pending").assertDoesNotExist()
    }

    @Test
    fun pending_review_weight_jump_renders_confirmation_banner_without_crashing() {
        val today = LocalDate.now()
        val profile = HouseholdProfileEntity(
            id = "p1",
            accountId = "acc",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1995-05-14",
            heightCm = 176.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val pendingJump = MeasurementEntity(
            id = "m-jump",
            accountId = "acc",
            profileId = profile.id,
            scaleDeviceId = null,
            measuredAtMs = 1_764_150_000_000L,
            localDate = today.toString(),
            source = ScaleTier.CULT_BF01_4E.sourceWireName,
            assignmentState = "pending_review",
            weightKg = 74.50,
            heartRateBpm = null,
            impedance50KhzOhm = null,
            metricsJson = "{}",
            provenanceJson = "{}",
            mutationId = "mut-jump",
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                HomeScreenContent(
                    state = HomeDashboardUiState(
                        profiles = listOf(profile),
                        activeProfile = profile,
                        selectedDate = today,
                        measurements = emptyList(),
                        pendingReviewMeasurements = listOf(pendingJump),
                        recentConfirmedWeightByProfileId = mapOf(profile.id to 70.0),
                        hcGrantedCount = 16,
                    ),
                    decodeMetric = { _, _ -> null },
                    onSelectDate = {},
                    onSelectProfile = {},
                    onToggleMemberLock = {},
                    onReassignPending = { _, _ -> },
                    onOpenWeighIn = {},
                    onOpenMeasurementDetail = {},
                    onOpenProfiles = {},
                    capabilityMode = ScaleCapabilityMode.STANDARD,
                )
            }
        }

        composeRule.onNodeWithText("Is this really Alex's weight?").assertIsDisplayed()
        composeRule.onNodeWithText("74.50 kilograms (+4.50 kg vs recent 70.00 kg). Tap to confirm.").assertIsDisplayed()
        composeRule.onNodeWithText("Confirm").assertIsDisplayed()
    }
}
