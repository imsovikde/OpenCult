package org.opencult.scale.core.samsunghealth

import android.app.Activity
import android.content.Context
import java.time.LocalDate

data class SamsungHealthBridgeState(
    val sdkBundled: Boolean,
    val platformStatus: SamsungHealthPlatformStatus,
    val consentState: SamsungHealthConsentState,
    val grantedPermissions: Set<String> = emptySet(),
    val lastErrorCode: Int? = null,
    val lastErrorMessage: String? = null,
)

/**
 * Contract bridging OpenCult's Samsung Health gateway to either the official proprietary AAR
 * implementation (`src/sdkEnabled/kotlin`) or the open-source stub (`src/sdkStub/kotlin`).
 */
interface SamsungHealthPlatformBridge {
    val isSdkBundled: Boolean

    suspend fun checkPlatformAndConsent(context: Context): SamsungHealthBridgeState

    suspend fun requestPermissions(activity: Activity, permissions: Set<String>): Result<Set<String>>

    suspend fun resolvePlatformError(activity: Activity, errorCode: Int): Result<Unit>

    suspend fun registerScaleDevice(
        context: Context,
        scaleModelName: String,
        deviceSeed: String,
    ): Result<String>

    suspend fun insertBodyComposition(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String>

    suspend fun insertHeartRate(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String>

    suspend fun deleteSyncedRecords(
        context: Context,
        clientDataIds: List<String>,
        shdUids: List<String>,
    ): Result<Unit>

    suspend fun readDailyAndRecovery(
        context: Context,
        date: LocalDate,
    ): Result<SamsungHealthDailyRecoveryData>

    suspend fun readUserProfile(context: Context): Result<SamsungHealthUserProfileSeed?>

    suspend fun pullBodyCompositionChanges(
        context: Context,
        sinceToken: String?,
        selfPackageName: String,
    ): Result<SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>>
}
