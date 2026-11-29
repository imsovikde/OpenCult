package org.opencult.scale.core.samsunghealth

import android.app.Activity
import android.content.Context
import java.time.LocalDate

enum class SimulatedSamsungHealthFault(val code: Int? = null) {
    OK(null),
    ERR_1000_INVALID_UID(1000),
    ERR_1001_INVALID_INPUT(1001),
    ERR_1002_INVALID_CALLER(1002),
    ERR_2000_NO_USER_PERMISSION(2000),
    ERR_2001_UNSUPPORTED_OPERATION(2001),
    ERR_2002_NO_OWNERSHIP_TO_WRITE(2002),
    ERR_2003_ACCESS_CONTROL(2003),
    ERR_2004_INVALID_PLATFORM_SIGNATURE(2004),
    ERR_2005_CHILD_ACCOUNT_ACCESS(2005),
    ERR_3000_PLATFORM_NOT_INSTALLED(3000),
    ERR_3001_OLD_VERSION_PLATFORM(3001),
    ERR_3002_PLATFORM_DISABLED(3002),
    ERR_3003_PLATFORM_NOT_INITIALIZED(3003),
    ERR_9000_DB_ERROR(9000),
    ERR_9001_INVALID_ENCRYPTION_KEY(9001),
    ERR_9002_OUT_OF_SPACE(9002),
    ERR_9003_INTERNAL_ERROR(9003),
    ERR_9004_CONNECTION_FAIL(9004),
    ERR_9005_INTERRUPTED(9005),
    ERR_9006_CONNECTION_TIMEOUT(9006),
    ERR_9007_PLATFORM_DISCONNECTED(9007),
}

class FakeSamsungHealthPlatformBridge(
    override val isSdkBundled: Boolean = true,
    var platformStatus: SamsungHealthPlatformStatus = SamsungHealthPlatformStatus.AVAILABLE,
    var grantedPermissions: Set<String> = SamsungHealthCapabilityCoordinator.coreConsentScopes,
    var bodyCompFault: SimulatedSamsungHealthFault = SimulatedSamsungHealthFault.OK,
    var heartRateFault: SimulatedSamsungHealthFault = SimulatedSamsungHealthFault.OK,
    var readFault: SimulatedSamsungHealthFault = SimulatedSamsungHealthFault.OK,
) : SamsungHealthPlatformBridge {

    val registeredDevices = mutableMapOf<String, String>()
    val insertedBodyCompPayloads = mutableListOf<SamsungHealthOutboundPayload>()
    val insertedHeartRatePayloads = mutableListOf<SamsungHealthOutboundPayload>()
    val deletedClientDataIds = mutableListOf<String>()
    val deletedUids = mutableListOf<String>()

    var checkConsentCalls = 0
    var requestPermissionCalls = 0
    var resolveCalls = 0
    var registerDeviceCalls = 0
    var insertBodyCompCalls = 0
    var insertHeartRateCalls = 0
    var deleteCalls = 0
    var readDailyCalls = 0
    var readUserProfileCalls = 0
    var pullChangesCalls = 0

    var nextDailyData: SamsungHealthDailyRecoveryData? = null
    var nextUserProfile: SamsungHealthUserProfileSeed? = null
    var nextChangesBatch = SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>(emptyList(), "sh-tok-1")

    override suspend fun checkPlatformAndConsent(context: Context): SamsungHealthBridgeState {
        checkConsentCalls++
        val consent = when {
            !isSdkBundled || platformStatus != SamsungHealthPlatformStatus.AVAILABLE -> SamsungHealthConsentState.UNAVAILABLE
            grantedPermissions.containsAll(SamsungHealthCapabilityCoordinator.coreConsentScopes) -> SamsungHealthConsentState.CONNECTED
            grantedPermissions.isNotEmpty() -> SamsungHealthConsentState.PARTIAL_GRANT
            else -> SamsungHealthConsentState.CONSENT_MISSING
        }
        return SamsungHealthBridgeState(
            sdkBundled = isSdkBundled,
            platformStatus = platformStatus,
            consentState = consent,
            grantedPermissions = grantedPermissions,
        )
    }

    override suspend fun requestPermissions(activity: Activity, permissions: Set<String>): Result<Set<String>> {
        requestPermissionCalls++
        val code = bodyCompFault.code
        if (code != null) return Result.failure(SamsungHealthSdkException(code, "Simulated permission fault $code"))
        grantedPermissions = grantedPermissions + permissions
        return Result.success(grantedPermissions)
    }

    override suspend fun resolvePlatformError(activity: Activity, errorCode: Int): Result<Unit> {
        resolveCalls++
        if (bodyCompFault.code == errorCode) {
            bodyCompFault = SimulatedSamsungHealthFault.OK
            platformStatus = SamsungHealthPlatformStatus.AVAILABLE
        }
        return Result.success(Unit)
    }

    override suspend fun registerScaleDevice(
        context: Context,
        scaleModelName: String,
        deviceSeed: String,
    ): Result<String> {
        registerDeviceCalls++
        val id = registeredDevices.getOrPut(deviceSeed) { "dev-${scaleModelName.hashCode()}" }
        return Result.success(id)
    }

    override suspend fun insertBodyComposition(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String> {
        insertBodyCompCalls++
        val faultCode = bodyCompFault.code
        if (faultCode != null) {
            return Result.failure(SamsungHealthSdkException(faultCode, "Simulated SH BC fault $faultCode"))
        }
        insertedBodyCompPayloads += payload
        return Result.success("shd-bc-${insertedBodyCompPayloads.size}")
    }

    override suspend fun insertHeartRate(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String> {
        insertHeartRateCalls++
        val faultCode = heartRateFault.code
        if (faultCode != null) {
            return Result.failure(SamsungHealthSdkException(faultCode, "Simulated SH HR fault $faultCode"))
        }
        insertedHeartRatePayloads += payload
        return Result.success("shd-hr-${insertedHeartRatePayloads.size}")
    }

    override suspend fun deleteSyncedRecords(
        context: Context,
        clientDataIds: List<String>,
        shdUids: List<String>,
    ): Result<Unit> {
        deleteCalls++
        deletedClientDataIds += clientDataIds
        deletedUids += shdUids
        return Result.success(Unit)
    }

    override suspend fun readDailyAndRecovery(
        context: Context,
        date: LocalDate,
    ): Result<SamsungHealthDailyRecoveryData> {
        readDailyCalls++
        val faultCode = readFault.code
        if (faultCode != null) {
            return Result.failure(SamsungHealthSdkException(faultCode, "Simulated read fault $faultCode"))
        }
        return Result.success(
            nextDailyData ?: SamsungHealthDailyRecoveryData(
                date = date,
                steps = 9_120L,
                sleepDurationMinutes = 455,
                spo2Pct = 97.5,
                energyScore = 84,
                hasWorkoutHistoryAccess = true,
            ),
        )
    }

    override suspend fun readUserProfile(context: Context): Result<SamsungHealthUserProfileSeed?> {
        readUserProfileCalls++
        return Result.success(nextUserProfile)
    }

    override suspend fun pullBodyCompositionChanges(
        context: Context,
        sinceToken: String?,
        selfPackageName: String,
    ): Result<SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>> {
        pullChangesCalls++
        val faultCode = readFault.code
        if (faultCode != null) {
            return Result.failure(SamsungHealthSdkException(faultCode, "Simulated change fault $faultCode"))
        }
        return Result.success(nextChangesBatch)
    }
}
