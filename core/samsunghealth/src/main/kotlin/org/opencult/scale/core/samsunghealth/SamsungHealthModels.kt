package org.opencult.scale.core.samsunghealth

import java.time.Instant
import java.time.LocalDate
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
import org.opencult.scale.core.bia.ScaleCapabilityMode

enum class SamsungHealthPlatformStatus(val label: String) {
    AVAILABLE("Installed and Ready"),
    NOT_INSTALLED("Not Installed"),
    OLD_VERSION("Update Required"),
    DISABLED("App Disabled"),
    NOT_INITIALIZED("Setup Needed"),
    UNSUPPORTED_DEVICE("Device Unsupported"),
    STUB_UNBUNDLED("Partner Integration Inactive"),
}

enum class SamsungHealthConsentState(val label: String) {
    CONNECTED("Connected"),
    PARTIAL_GRANT("Limited Permissions"),
    CONSENT_MISSING("Needs Permission"),
    WRITE_APPROVAL_REQUIRED("Read Active (Partner Write Pending)"),
    CHILD_OR_RESTRICTED("Account Restricted"),
    UNAVAILABLE("Unavailable"),
}

enum class SamsungHealthErrorCategory {
    INVALID_REQUEST,
    AUTHORIZATION,
    RESOLVABLE_PLATFORM,
    PLATFORM_INTERNAL,
}

data class SamsungHealthErrorSpec(
    val code: Int,
    val constantName: String,
    val category: SamsungHealthErrorCategory,
    val autoRetry: Boolean,
    val ledgerStatus: String,
    val consentStateOverride: SamsungHealthConsentState?,
    val recoveryAction: String,
    val consumerSummary: String,
)

data class SamsungHealthVisibleMetric(
    val key: String,
    val label: String,
    val destinationSummary: String,
    val isProOnly: Boolean,
)

data class SamsungHealthCapabilitySnapshot(
    val scaleModelName: String,
    val capabilityMode: ScaleCapabilityMode,
    val sdkBundled: Boolean,
    val platformStatus: SamsungHealthPlatformStatus,
    val consentState: SamsungHealthConsentState,
    val grantedPermissions: Set<String> = emptySet(),
    val primaryMemberName: String? = null,
    val lastErrorCode: Int? = null,
    val lastErrorMessage: String? = null,
    val consumerParameters: List<SamsungHealthVisibleMetric> = emptyList(),
) {
    val canReadFromSamsungHealth: Boolean
        get() = sdkBundled &&
            platformStatus == SamsungHealthPlatformStatus.AVAILABLE &&
            (consentState == SamsungHealthConsentState.CONNECTED ||
                consentState == SamsungHealthConsentState.PARTIAL_GRANT ||
                consentState == SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED)

    val canWriteToSamsungHealth: Boolean
        get() = sdkBundled &&
            platformStatus == SamsungHealthPlatformStatus.AVAILABLE &&
            (consentState == SamsungHealthConsentState.CONNECTED ||
                consentState == SamsungHealthConsentState.PARTIAL_GRANT)
}

data class SamsungHealthOutboundPayload(
    val measurementId: String,
    val measuredAtInstant: Instant,
    val scaleModelName: String,
    val hasMeasuredBia: Boolean,
    val bodyCompClientId: String,
    val heartRateClientId: String,
    val weightKg: Float,
    val heightCm: Float?,
    val bodyFatPct: Float?,
    val bodyFatMassKg: Float?,
    val fatFreePct: Float?,
    val fatFreeMassKg: Float?,
    val muscleMassPct: Float?,
    val skeletalMusclePct: Float?,
    val skeletalMuscleMassKg: Float?,
    val totalBodyWaterLiters: Float?,
    val basalMetabolicRateKcal: Int?,
    val heartRateBpm: Float?,
)

data class SamsungHealthWriteOutcome(
    val writtenRecords: Int,
    val skippedRecords: Int,
    val statusText: String,
    val errorCode: Int? = null,
    val retryScheduled: Boolean = false,
    val approvalRequired: Boolean = false,
)

data class SamsungHealthDailyRecoveryData(
    val date: LocalDate,
    val steps: Long? = null,
    val sleepSessionStartMs: Long? = null,
    val sleepSessionEndMs: Long? = null,
    val sleepDurationMinutes: Int? = null,
    val sleepStages: RecoverySleepStageSummary? = null,
    val spo2Pct: Double? = null,
    val skinTempDeltaC: Double? = null,
    val energyScore: Int? = null,
    val workoutsLast48h: List<RecoveryWorkoutSummary> = emptyList(),
    val heartRateBpm: Int? = null,
    val waterIntakeMl: Int? = null,
    val bloodPressureSystolicMmHg: Int? = null,
    val bloodPressureDiastolicMmHg: Int? = null,
    val floorsClimbed: Int? = null,
    val hasWorkoutHistoryAccess: Boolean = false,
)

data class SamsungHealthExternalBodyCompSample(
    val uid: String,
    val clientDataId: String? = null,
    val sourceAppId: String? = null,
    val measuredAtMs: Long,
    val weightKg: Double,
    val bodyFatPct: Double? = null,
    val skeletalMuscleMassKg: Double? = null,
    val totalBodyWaterLiters: Double? = null,
    val bmrKcal: Int? = null,
    val heartRateBpm: Int? = null,
)

data class SamsungHealthUserProfileSeed(
    val heightCm: Double? = null,
    val gender: String? = null,
    val birthDateIso: String? = null,
)

sealed interface SamsungHealthChangedEvent<out T> {
    data class Upsert<T>(val item: T) : SamsungHealthChangedEvent<T>
    data class Delete(val uid: String, val clientDataId: String? = null) : SamsungHealthChangedEvent<Nothing>
}

data class SamsungHealthChangesBatch<T>(
    val events: List<SamsungHealthChangedEvent<T>>,
    val nextPageToken: String?,
)

class SamsungHealthSdkException(
    val errorCode: Int,
    override val message: String,
    val resolvableHint: String? = null,
) : RuntimeException(message)
