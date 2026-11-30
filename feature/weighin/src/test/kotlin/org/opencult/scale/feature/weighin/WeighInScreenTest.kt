package org.opencult.scale.feature.weighin

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.ble.BleHardwareUiState
import org.opencult.scale.core.ble.DiscoveredScaleDevice
import org.opencult.scale.core.ble.ParsedScaleFrame
import org.opencult.scale.core.ble.ScaleFrameParser
import org.opencult.scale.core.ble.ScaleSessionSnapshot
import org.opencult.scale.core.ble.WeighInPhase
import org.opencult.scale.core.ble.hexToByteArray
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.sync.ActiveMemberSession
import org.opencult.scale.core.sync.SecureVault
import org.opencult.scale.core.sync.WeighInCommitResult
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class WeighInScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun member_lock_and_active_profile_persist_across_shared_active_member_session() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = SecureVault(context)
        val session = ActiveMemberSession(vault)

        session.selectActiveProfile("member-alex")
        session.setMemberLockEnabled(true)

        val reloaded = ActiveMemberSession(SecureVault(context))
        val uiContext = WeighInMemberContext(activeProfile = null, memberLockEnabled = reloaded.memberLockEnabled.value)
        assertThat(reloaded.activeProfileId.value).isEqualTo("member-alex")
        assertThat(uiContext.memberLockEnabled).isTrue()
        assertThat(ScaleTier.CULT_PRO_8E.sourceWireName).isEqualTo("ble_8e_handles")
        assertThat(ScaleTier.CULT_BF01_4E.sourceWireName).isEqualTo("ble_4e_feet")
    }

    @Test
    fun simulated_cs_bf01_and_pro_8e_vectors_compute_honest_active_metric_counts() {
        val csFrame = "CF 3C C0 4C 1D F4 01 00 00 00 97".hexToByteArray()
        val parsed = ScaleFrameParser.parse(csFrame, ScaleTier.CULT_BF01_4E, deviceName = "CS-BF01")
            as ParsedScaleFrame.WeightFrame
        val report4e = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 30, 178.0),
            ScaleTier.CULT_BF01_4E,
            parsed.weightKg,
            parsed.heartRateBpm,
            singleFreq50KhzOhm = parsed.singleFreq50KhzOhm,
        )
        assertThat(report4e.metrics.count { it.value != null }).isAtLeast(35)
        assertThat(report4e.segmentalMuscle).isNull()
    }

    @Test
    fun ready_stage_radar_and_text_have_zero_overlap_and_no_simulator_buttons_present() {
        var permRequested = false
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                WeighInContent(
                    bleState = BleHardwareUiState(
                        hasPermissions = false,
                        isBluetoothEnabled = true,
                        discoveredDevices = listOf(
                            DiscoveredScaleDevice(
                                name = "Cult Smart Scale Pro Very Long Edition",
                                address = "AA:BB:CC:DD:EE:01",
                                rssi = -54,
                                suggestedTier = ScaleTier.CULT_PRO_8E,
                            ),
                        ),
                        session = ScaleSessionSnapshot(phase = WeighInPhase.IDLE),
                    ),
                    memberContext = WeighInMemberContext(memberLockEnabled = false),
                    selectedTier = ScaleTier.CULT_PRO_8E,
                    bleGranted = false,
                    bluetoothEnabled = true,
                    isCommitting = false,
                    onSelectTier = {},
                    onToggleMemberLock = {},
                    onScanOrGateClick = { permRequested = true },
                    onRequestBlePermissions = { permRequested = true },
                    onOpenAppSettings = {},
                    onConnectDiscovered = {},
                    onConfirmFeetOnly = {},
                    onCommitMeasurement = {},
                    onClose = {},
                )
            }
        }

        val radarBounds = composeRule.onNodeWithTag("weighin_radar_container").getUnclippedBoundsInRoot()
        val statusBounds = composeRule.onNodeWithTag("weighin_status_container").getUnclippedBoundsInRoot()
        assertThat(radarBounds.bottom.value).isLessThan(statusBounds.top.value)

        // Discovered Connect chip stays visible alongside long scale name, with zero MAC/dBm/Sim buttons
        composeRule.onNodeWithText("Connect").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Strong signal").performScrollTo().assertIsDisplayed()
        assertThat(composeRule.onAllNodesWithText("AA:BB:CC:DD:EE:01").fetchSemanticsNodes()).isEmpty()
        assertThat(composeRule.onAllNodesWithText("Sim Pro 8E").fetchSemanticsNodes()).isEmpty()
        assertThat(composeRule.onAllNodesWithText("Scan Cult Scale").fetchSemanticsNodes()).isEmpty()
        assertThat(composeRule.onAllNodesWithText("Simulated Hardware Fixture Replay").fetchSemanticsNodes()).isEmpty()

        // Missing BLE permission redirects primary button directly to permission request
        composeRule.onNodeWithText("Allow Bluetooth Access").performScrollTo().performClick()
        assertThat(permRequested).isTrue()
    }

    @Test
    fun stage_2_and_stage_3_render_live_weight_and_contact_sweep() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                WeighInContent(
                    bleState = BleHardwareUiState(
                        hasPermissions = true,
                        isBluetoothEnabled = true,
                        session = ScaleSessionSnapshot(
                            phase = WeighInPhase.HOLD_HANDLES_BIA,
                            liveWeightKg = 74.80,
                            heartRateBpm = 68,
                            dfPacketCount = 3,
                        ),
                    ),
                    memberContext = WeighInMemberContext(memberLockEnabled = true),
                    selectedTier = ScaleTier.CULT_PRO_8E,
                    bleGranted = true,
                    bluetoothEnabled = true,
                    isCommitting = false,
                    onSelectTier = {},
                    onToggleMemberLock = {},
                    onScanOrGateClick = {},
                    onRequestBlePermissions = {},
                    onOpenAppSettings = {},
                    onConnectDiscovered = {},
                    onConfirmFeetOnly = {},
                    onCommitMeasurement = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("74.80 kilograms").assertIsDisplayed()
        composeRule.onNodeWithText("68 beats per minute").assertIsDisplayed()
        composeRule.onNodeWithText("75").assertIsDisplayed()
        composeRule.onNodeWithText("percent").assertIsDisplayed()
        composeRule.onNodeWithText("Hold Handlebar Grips").assertIsDisplayed()
    }

    @Test
    fun auto_save_banner_member_switcher_and_view_metrics_render_at_15x_font_scale() {
        var switchedTo: String? = null
        var viewedId: String? = null
        val p1 = HouseholdProfileEntity(
            id = "p1", accountId = "acc", displayName = "Alex", avatarColor = "#2185F7",
            biologicalSex = "male", birthDate = "1994-01-01", heightCm = 178.0,
            activityLevel = "moderate", athleteMode = false, isPrimaryHcUser = true,
            createdAtMs = 1L, updatedAtMs = 1L,
        )
        val p2 = p1.copy(id = "p2", displayName = "Anita", biologicalSex = "female", isPrimaryHcUser = false)
        val report = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 30, 178.0),
            ScaleTier.CULT_PRO_8E,
            74.8,
        )

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                    WeighInContent(
                        bleState = BleHardwareUiState(
                            hasPermissions = true,
                            isBluetoothEnabled = true,
                            session = ScaleSessionSnapshot(
                                phase = WeighInPhase.LOCKED_COMPLETE,
                                liveWeightKg = 74.80,
                                completedReport = report,
                            ),
                        ),
                        memberContext = WeighInMemberContext(
                            profiles = listOf(p1, p2),
                            activeProfile = p1,
                            memberLockEnabled = false,
                        ),
                        selectedTier = ScaleTier.CULT_PRO_8E,
                        bleGranted = true,
                        bluetoothEnabled = true,
                        isCommitting = false,
                        commitResult = WeighInCommitResult(
                            measurementId = "m-99",
                            assignedProfileName = "Alex",
                            isAmbiguous = false,
                            ambiguousCandidates = emptyList(),
                            hcWrittenRecords = 8,
                            hcStatusNote = null,
                        ),
                        onSelectTier = {},
                        onSelectProfile = { switchedTo = it },
                        onToggleMemberLock = {},
                        onScanOrGateClick = {},
                        onRequestBlePermissions = {},
                        onOpenAppSettings = {},
                        onConnectDiscovered = {},
                        onConfirmFeetOnly = {},
                        onCommitMeasurement = {},
                        onViewCommittedReport = { viewedId = it },
                        onClose = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Saved & Synced to Health Connect").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("View Full Report").performScrollTo().performClick()
        assertThat(viewedId).isEqualTo("m-99")

        composeRule.onNodeWithText("Alex  (Switch)").performScrollTo().performClick()
        composeRule.onNodeWithText("Anita").performClick()
        assertThat(switchedTo).isEqualTo("p2")
    }

    @Test
    fun standard_tier_hides_handlebar_prompt_and_shows_honest_sensor_state_plus_early_tick() {
        var confirmedEarlySave = false
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                WeighInContent(
                    bleState = BleHardwareUiState(
                        hasPermissions = true,
                        isBluetoothEnabled = true,
                        session = ScaleSessionSnapshot(
                            phase = WeighInPhase.MEASURING_HEART_RATE,
                            detectedTier = ScaleTier.CULT_BF01_4E,
                            liveWeightKg = 78.15,
                            heartRateBpm = null,
                            hasElectrodeContact = true,
                        ),
                    ),
                    memberContext = WeighInMemberContext(memberLockEnabled = false),
                    selectedTier = ScaleTier.CULT_BF01_4E,
                    bleGranted = true,
                    bluetoothEnabled = true,
                    isCommitting = false,
                    onSelectTier = {},
                    onToggleMemberLock = {},
                    onScanOrGateClick = {},
                    onRequestBlePermissions = {},
                    onOpenAppSettings = {},
                    onConnectDiscovered = {},
                    onConfirmFeetOnly = { confirmedEarlySave = true },
                    onCommitMeasurement = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("Measuring Heart Rate").assertIsDisplayed()
        composeRule.onNodeWithText("Foot Sensors Active").assertIsDisplayed()
        composeRule.onNodeWithText("Hold Handlebar Grips").assertDoesNotExist()
        composeRule.onNodeWithText("Handlebars Active").assertDoesNotExist()
        composeRule.onNodeWithTag("weighin_early_save_tick").performScrollTo().performClick()
        assertThat(confirmedEarlySave).isTrue()
    }

    @Test
    fun off_electrode_weight_only_never_shows_foot_sensors_active() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                WeighInContent(
                    bleState = BleHardwareUiState(
                        hasPermissions = true,
                        isBluetoothEnabled = true,
                        session = ScaleSessionSnapshot(
                            phase = WeighInPhase.WEIGHT_ONLY_LOCKED,
                            detectedTier = ScaleTier.CULT_BF01_4E,
                            liveWeightKg = 18.70,
                            heartRateBpm = null,
                            hasElectrodeContact = false,
                        ),
                    ),
                    memberContext = WeighInMemberContext(memberLockEnabled = false),
                    selectedTier = ScaleTier.CULT_BF01_4E,
                    bleGranted = true,
                    bluetoothEnabled = true,
                    isCommitting = false,
                    onSelectTier = {},
                    onToggleMemberLock = {},
                    onScanOrGateClick = {},
                    onRequestBlePermissions = {},
                    onOpenAppSettings = {},
                    onConnectDiscovered = {},
                    onConfirmFeetOnly = {},
                    onCommitMeasurement = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("Electrodes Not Touched").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Foot Sensors Active").assertDoesNotExist()
        composeRule.onNodeWithTag("weighin_3d_visualizer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Open bare-foot circuit. Ensure bare soles and heels touch all four silver pads; holding live connection until sensors close or the scale powers off.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun partial_contact_shows_honest_warning_chip_banner_and_3d_open_circuit_semantics() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                WeighInContent(
                    bleState = BleHardwareUiState(
                        hasPermissions = true,
                        isBluetoothEnabled = true,
                        session = ScaleSessionSnapshot(
                            phase = WeighInPhase.MEASURING_BODY_COMPOSITION,
                            detectedTier = ScaleTier.CULT_BF01_4E,
                            liveWeightKg = 78.15,
                            hasElectrodeContact = false,
                            electrodeDiagnostics = org.opencult.scale.core.ble.ScaleElectrodeDiagnostics(
                                status = org.opencult.scale.core.ble.ElectrodeContactStatus.PARTIAL_CONTACT,
                                footCircuitClosed = false,
                                faultSegments = setOf(
                                    org.opencult.scale.core.ble.ElectrodeSegment.LEFT_FOOT_PAD,
                                    org.opencult.scale.core.ble.ElectrodeSegment.RIGHT_FOOT_PAD,
                                ),
                            ),
                        ),
                    ),
                    memberContext = WeighInMemberContext(memberLockEnabled = false),
                    selectedTier = ScaleTier.CULT_BF01_4E,
                    bleGranted = true,
                    bluetoothEnabled = true,
                    isCommitting = false,
                    onSelectTier = {},
                    onToggleMemberLock = {},
                    onScanOrGateClick = {},
                    onRequestBlePermissions = {},
                    onOpenAppSettings = {},
                    onConnectDiscovered = {},
                    onConfirmFeetOnly = {},
                    onCommitMeasurement = {},
                    onClose = {},
                )
            }
        }

        composeRule.onNodeWithText("Partial Pad Contact").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Foot Sensors Active").assertDoesNotExist()
        composeRule.onNodeWithText(
            "Partial corner pad contact detected. Place both bare heels and forefeet evenly across all four corner metal pads.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun weight_jump_confirmation_sheet_asks_explicitly_is_this_really_members_weight() {
        val alex = HouseholdProfileEntity(
            id = "p-alex",
            accountId = "acc-1",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-01-01",
            heightCm = 176.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            sortOrder = 0,
            createdAtMs = 1L,
            updatedAtMs = 1L,
        )
        val sam = alex.copy(id = "p-sam", displayName = "Sam", isPrimaryHcUser = false, sortOrder = 1)
        var confirmedId: String? = null
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                WeighInMemberConfirmationSheet(
                    result = WeighInCommitResult(
                        measurementId = "m-jump-1",
                        assignedProfileName = "Alex",
                        isAmbiguous = true,
                        ambiguousCandidates = listOf(alex, sam),
                        hcWrittenRecords = 0,
                        hcStatusNote = null,
                        weightJumpConfirmationRequired = true,
                        proposedProfileName = "Alex",
                        previousConfirmedWeightKg = 74.80,
                        weightDeltaKg = 1.65,
                        measuredWeightKg = 76.45,
                    ),
                    onConfirmProfile = { confirmedId = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("Is this really Alex's weight?").assertIsDisplayed()
        composeRule.onNodeWithText("Yes, this is Alex").assertIsDisplayed()
        composeRule.onNodeWithText("76.45 kg vs recent 74.80 kg (+1.65 kg)").assertIsDisplayed()
        composeRule.onNodeWithText("No, assign to Sam").assertIsDisplayed()
        composeRule.onNodeWithText("Yes, this is Alex").performClick()
        assertThat(confirmedId).isEqualTo("p-alex")
    }
}
