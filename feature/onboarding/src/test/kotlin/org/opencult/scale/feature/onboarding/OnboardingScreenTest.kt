package org.opencult.scale.feature.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class OnboardingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onboarding_carousel_traverses_4_steps_validates_zero_default_profile_and_saves_selected_sku() {
        var savedName: String? = null
        var savedHeight = 0.0
        var savedTier: ScaleTier? = null

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = false,
                    hcGrantedCount = 3,
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onSaveProfile = { name, _, _, height, _, _, _, tier ->
                        savedName = name
                        savedHeight = height
                        savedTier = tier
                    },
                )
            }
        }

        // Step 1: Welcome
        composeRule.onNodeWithText("Own Every Metric.").assertIsDisplayed()
        composeRule.onNodeWithText("Get Started").performScrollTo().performClick()

        // Step 2: Account & Email Verification -> proceed offline
        composeRule.onNodeWithText("Account & Sync").assertIsDisplayed()
        composeRule.onNodeWithText("Continue Offline (Local Storage Only)").performScrollTo().performClick()

        // Step 3: Clean Guided 2-Card Permissions (No Technical Schema Clutter)
        composeRule.onNodeWithText("Bluetooth").assertIsDisplayed()
        composeRule.onNodeWithText("Health Connect").assertIsDisplayed()
        composeRule.onNodeWithText("8 Health Connect Schemas vs Full Scale Dataset").assertDoesNotExist()
        composeRule.onNodeWithText("Next: Scale & Profile").performScrollTo().performClick()

        // Step 4: Plain Cult Model Names & Validation
        composeRule.onNodeWithText("Cult Smart Scale Pro").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cult Smart Scale").performScrollTo().assertIsDisplayed()

        // Submitting empty form shows validation and does not fabricate defaults
        composeRule.onNodeWithText("Finish Setup").performScrollTo().performClick()
        assertThat(savedName).isNull()

        composeRule.onNodeWithText("Your name").performScrollTo().performTextInput("Alex")
        composeRule.onNodeWithText("170").performScrollTo().performTextInput("174")
        composeRule.onNodeWithText("Cult Smart Scale").performScrollTo().performClick()
        composeRule.onNodeWithText("Finish Setup").performScrollTo().performClick()

        assertThat(savedName).isEqualTo("Alex")
        assertThat(savedHeight).isWithin(0.01).of(174.0)
        assertThat(savedTier).isEqualTo(ScaleTier.CULT_BF01_4E)
    }

    @Test
    fun onboarding_account_step_blocks_disposable_email_domain_inline() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = false,
                    hcGrantedCount = 0,
                    authState = OnboardingAuthState(
                        backendConfigured = true,
                        turnstileRequired = false,
                    ),
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 1,
                )
            }
        }

        composeRule.onNodeWithText("name@gmail.com").performTextInput("bot@mailinator.com")
        composeRule.onNodeWithText("8+ chars, upper, lower, number").performTextInput("OpenCult2026")
        composeRule.onNodeWithText("Temporary or disposable email addresses are blocked. Please use a permanent email address.")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Create Verified Account").assertIsNotEnabled()
    }

    @Test
    fun onboarding_step_4_supports_optional_quick_scale_pairing() {
        var pairedMac: String? = null
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = true,
                    bluetoothEnabled = true,
                    hcGrantedCount = 8,
                    discoveredScales = listOf(
                        org.opencult.scale.core.ble.DiscoveredScaleDevice(
                            name = "CULT_PRO_8E",
                            address = "AA:BB:CC:DD:EE:01",
                            rssi = -52,
                            suggestedTier = ScaleTier.CULT_PRO_8E,
                        ),
                    ),
                    onPairDiscoveredScale = { pairedMac = it.address },
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 3,
                )
            }
        }

        composeRule.onNodeWithText("Connect Your Scale").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Scan Nearby Scales").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("I'll Pair Later").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AA:BB:CC:DD:EE:01").assertDoesNotExist()
        composeRule.onNodeWithText("Strong signal").performScrollTo().performClick()
        assertThat(pairedMac).isEqualTo("AA:BB:CC:DD:EE:01")
    }

    @Test
    fun onboarding_step_4_prompts_disambiguation_sheet_for_generic_scale_and_defaults_non_pro() {
        var pairedTier: ScaleTier? = null
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = true,
                    bluetoothEnabled = true,
                    hcGrantedCount = 8,
                    discoveredScales = listOf(
                        org.opencult.scale.core.ble.DiscoveredScaleDevice(
                            name = "FitDays",
                            rawAdvertisedName = "FitDays",
                            address = "AA:BB:CC:DD:EE:02",
                            rssi = -56,
                            suggestedTier = ScaleTier.CULT_BF01_4E,
                        ),
                    ),
                    onPairDiscoveredScale = { pairedTier = it.suggestedTier },
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 3,
                )
            }
        }

        composeRule.onNodeWithText("FitDays").assertDoesNotExist()
        composeRule.onNodeWithText("Strong signal").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm Your Scale Model").assertIsDisplayed()
        composeRule.onNodeWithText("4 foot sensors on the glass platform").performClick()
        assertThat(pairedTier).isEqualTo(ScaleTier.CULT_BF01_4E)
    }

    @Test
    fun onboarding_step_3_renders_samsung_health_consent_and_error_resolution_callbacks() {
        var consentRequested = false
        var resolvedCode: Int? = null
        val snapshot = org.opencult.scale.core.samsunghealth.SamsungHealthCapabilitySnapshot(
            scaleModelName = "Cult Smart Scale Pro",
            capabilityMode = org.opencult.scale.core.bia.ScaleCapabilityMode.PRO,
            sdkBundled = true,
            platformStatus = org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus.AVAILABLE,
            consentState = org.opencult.scale.core.samsunghealth.SamsungHealthConsentState.CONSENT_MISSING,
            lastErrorCode = null,
            lastErrorMessage = null,
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = true,
                    bluetoothEnabled = true,
                    hcGrantedCount = 0,
                    shSnapshot = snapshot,
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onRequestSamsungHealthPermissions = { consentRequested = true },
                    onResolveSamsungHealthError = { resolvedCode = it },
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 2,
                )
            }
        }

        composeRule.onNodeWithText("Samsung Health").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Connect Samsung Health").performScrollTo().performClick()
        assertThat(consentRequested).isTrue()
    }

    @Test
    fun onboarding_step_3_resolves_samsung_health_error_in_obsidian() {
        var resolvedCode: Int? = null
        val snapshot = org.opencult.scale.core.samsunghealth.SamsungHealthCapabilitySnapshot(
            scaleModelName = "Cult Smart Scale Pro",
            capabilityMode = org.opencult.scale.core.bia.ScaleCapabilityMode.PRO,
            sdkBundled = true,
            platformStatus = org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus.OLD_VERSION,
            consentState = org.opencult.scale.core.samsunghealth.SamsungHealthConsentState.UNAVAILABLE,
            lastErrorCode = 3001,
            lastErrorMessage = "Update Samsung Health from the app store to sync readings.",
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = true,
                    bluetoothEnabled = true,
                    hcGrantedCount = 0,
                    shSnapshot = snapshot,
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onRequestSamsungHealthPermissions = {},
                    onResolveSamsungHealthError = { resolvedCode = it },
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 2,
                )
            }
        }

        composeRule.onNodeWithText("Update or Open Samsung Health").performScrollTo().performClick()
        assertThat(resolvedCode).isEqualTo(3001)
    }

    @Test
    fun onboarding_step_4_autofills_height_from_samsung_health_when_primary_read_granted() {
        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = true,
                    bluetoothEnabled = true,
                    hcGrantedCount = 0,
                    shSnapshot = org.opencult.scale.core.samsunghealth.SamsungHealthCapabilitySnapshot(
                        scaleModelName = "Cult Smart Scale",
                        capabilityMode = org.opencult.scale.core.bia.ScaleCapabilityMode.STANDARD,
                        sdkBundled = true,
                        platformStatus = org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus.AVAILABLE,
                        consentState = org.opencult.scale.core.samsunghealth.SamsungHealthConsentState.CONNECTED,
                        grantedPermissions = org.opencult.scale.core.samsunghealth.SamsungHealthCapabilityCoordinator.coreConsentScopes,
                    ),
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = {},
                    onFillFromSamsungHealth = {
                        org.opencult.scale.core.samsunghealth.SamsungHealthUserProfileSeed(
                            heightCm = 181.0,
                            gender = "female",
                            birthDateIso = "1995-08-20",
                        )
                    },
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 3,
                )
            }
        }

        composeRule.onNodeWithText("Fill from Samsung Health").performScrollTo().performClick()
        composeRule.onNodeWithText("Imported profile details for your Primary Member.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("181").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun onboarding_step_3_shows_partial_hc_recovery_and_honest_stub_samsung_card() {
        var hcRequested = false
        var shRequested = false
        val stubSnapshot = org.opencult.scale.core.samsunghealth.SamsungHealthCapabilitySnapshot(
            scaleModelName = "Cult Smart Scale",
            capabilityMode = org.opencult.scale.core.bia.ScaleCapabilityMode.STANDARD,
            sdkBundled = false,
            platformStatus = org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus.STUB_UNBUNDLED,
            consentState = org.opencult.scale.core.samsunghealth.SamsungHealthConsentState.UNAVAILABLE,
        )

        composeRule.setContent {
            OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
                OnboardingContent(
                    bleGranted = true,
                    bluetoothEnabled = true,
                    hcGrantedCount = 14,
                    hcPermissionSummary = org.opencult.scale.core.healthconnect.HealthConnectPermissionSummary(
                        grantedCount = 14,
                        totalRequested = 16,
                        missingPermissions = setOf("perm_a", "perm_b"),
                    ),
                    shSnapshot = stubSnapshot,
                    onRequestBlePermissions = {},
                    onRequestHealthConnectPermissions = { hcRequested = true },
                    onRequestSamsungHealthPermissions = { shRequested = true },
                    onSaveProfile = { _, _, _, _, _, _, _, _ -> },
                    initialPage = 2,
                )
            }
        }

        composeRule.onNodeWithText("Partial Access (14 of 16 active)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Grant All Health Connect Access").performScrollTo().performClick()
        assertThat(hcRequested).isTrue()

        composeRule.onNodeWithText("Direct SDK Not Included (Health Connect Sync Active)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Sync via Health Connect").performScrollTo().performClick()
        assertThat(shRequested).isFalse()

        composeRule.onNodeWithText("Partner Setup Details").performScrollTo().performClick()
        composeRule.onNodeWithText("Direct Samsung Health integration requires an approved partner library bundled with the app. Health Connect handles automatic two-way sync in the meantime.")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
