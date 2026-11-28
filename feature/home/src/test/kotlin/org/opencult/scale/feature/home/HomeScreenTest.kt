package org.opencult.scale.feature.home

import androidx.compose.runtime.CompositionLocalProvider
import com.google.common.truth.Truth.assertThat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.RecoveryInput
import org.opencult.scale.core.bia.RecoveryScoreEngine
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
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
                    onOpenInspector = {},
                    onOpenProfiles = {},
                )
            }
        }

        composeRule.onNodeWithText("No Reading Today").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("--.- kg").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Start Weigh-In").performScrollTo().assertIsDisplayed()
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

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    HomeScreenContent(
                        state = HomeDashboardUiState(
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
                        onOpenInspector = {},
                        onOpenProfiles = {},
                        onRequestHealthConnectPermissions = { requestedMissing = true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Recovery Readiness").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sleep 7h 45m").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("HRV 66 ms").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Grant 2 missing Health Connect signals").performScrollTo().performClick()
        assertThat(requestedMissing).isTrue()

        composeRule.onNodeWithText("Recovery Readiness").performScrollTo().performClick()
        composeRule.onNodeWithText("Recovery & Strain Breakdown").assertIsDisplayed()
        composeRule.onNodeWithText("Sleep Architecture").assertIsDisplayed()
        composeRule.onNodeWithText("Run: Threshold Run").assertIsDisplayed()
    }
}
