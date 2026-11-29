package org.opencult.scale.core.samsunghealth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StubSamsungHealthPlatformBridge @Inject constructor() : SamsungHealthPlatformBridge {
    override val isSdkBundled: Boolean = false

    override suspend fun checkPlatformAndConsent(context: Context): SamsungHealthBridgeState {
        val status = detectInstalledPlatform(context)
        return SamsungHealthBridgeState(
            sdkBundled = false,
            platformStatus = status,
            consentState = SamsungHealthConsentState.UNAVAILABLE,
            grantedPermissions = emptySet(),
            lastErrorCode = null,
            lastErrorMessage = if (status == SamsungHealthPlatformStatus.AVAILABLE) {
                "Samsung Health Data partner library is not bundled in this open-source build. Google Health Connect sync remains active."
            } else {
                "Samsung Health app is not active on this device. OpenCult saves every reading privately."
            },
        )
    }

    override suspend fun requestPermissions(
        activity: Activity,
        permissions: Set<String>,
    ): Result<Set<String>> = Result.failure(
        SamsungHealthSdkException(
            errorCode = 2003,
            message = "Samsung Health SDK AAR is not bundled in this build.",
        ),
    )

    override suspend fun resolvePlatformError(activity: Activity, errorCode: Int): Result<Unit> =
        Result.failure(
            SamsungHealthSdkException(
                errorCode = errorCode,
                message = "Samsung Health SDK AAR is not bundled in this build.",
            ),
        )

    override suspend fun registerScaleDevice(
        context: Context,
        scaleModelName: String,
        deviceSeed: String,
    ): Result<String> = Result.failure(
        SamsungHealthSdkException(
            errorCode = 2001,
            message = "Samsung Health SDK AAR is not bundled in this build.",
        ),
    )

    override suspend fun insertBodyComposition(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String> = Result.failure(
        SamsungHealthSdkException(
            errorCode = 2003,
            message = "Samsung Health SDK AAR is not bundled in this build.",
        ),
    )

    override suspend fun insertHeartRate(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String> = Result.failure(
        SamsungHealthSdkException(
            errorCode = 2003,
            message = "Samsung Health SDK AAR is not bundled in this build.",
        ),
    )

    override suspend fun deleteSyncedRecords(
        context: Context,
        clientDataIds: List<String>,
        shdUids: List<String>,
    ): Result<Unit> = Result.success(Unit)

    override suspend fun readDailyAndRecovery(
        context: Context,
        date: LocalDate,
    ): Result<SamsungHealthDailyRecoveryData> = Result.success(
        SamsungHealthDailyRecoveryData(date = date, hasWorkoutHistoryAccess = false),
    )

    override suspend fun readUserProfile(context: Context): Result<SamsungHealthUserProfileSeed?> =
        Result.success(null)

    override suspend fun pullBodyCompositionChanges(
        context: Context,
        sinceToken: String?,
        selfPackageName: String,
    ): Result<SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>> = Result.success(
        SamsungHealthChangesBatch(emptyList(), sinceToken),
    )

    private fun detectInstalledPlatform(context: Context): SamsungHealthPlatformStatus {
        val pm = context.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo("com.sec.android.app.shealth", PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo("com.sec.android.app.shealth", 0)
            }
        }.getOrNull() ?: return SamsungHealthPlatformStatus.NOT_INSTALLED

        val appEnabled = info.applicationInfo?.enabled ?: true
        if (!appEnabled) return SamsungHealthPlatformStatus.DISABLED
        val versionCode = info.longVersionCode
        return if (versionCode >= 6_270_000L) {
            SamsungHealthPlatformStatus.AVAILABLE
        } else {
            SamsungHealthPlatformStatus.OLD_VERSION
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SamsungHealthBridgeModule {
    @Binds
    @Singleton
    abstract fun bindSamsungHealthPlatformBridge(
        impl: StubSamsungHealthPlatformBridge,
    ): SamsungHealthPlatformBridge
}
