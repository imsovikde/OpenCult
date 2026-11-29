package org.opencult.scale.core.samsunghealth

import android.app.Activity
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.opencult.scale.core.bia.MetricProvenance
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.PrimaryOwnershipPolicy
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity

@Singleton
class SamsungHealthGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: OpenCultDatabase,
    private val repository: OpenCultRepository,
    private val bridge: SamsungHealthPlatformBridge,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _consentState = MutableStateFlow(SamsungHealthConsentState.UNAVAILABLE)
    val consentState: StateFlow<SamsungHealthConsentState> = _consentState.asStateFlow()

    private val _lastErrorSpec = MutableStateFlow<SamsungHealthErrorSpec?>(null)
    val lastErrorSpec: StateFlow<SamsungHealthErrorSpec?> = _lastErrorSpec.asStateFlow()

    suspend fun inspectCapabilitySnapshot(
        capabilityMode: ScaleCapabilityMode,
        primaryMemberName: String?,
    ): SamsungHealthCapabilitySnapshot = withContext(Dispatchers.IO) {
        val bridgeState = runCatching { bridge.checkPlatformAndConsent(context) }
            .getOrElse {
                SamsungHealthBridgeState(
                    sdkBundled = bridge.isSdkBundled,
                    platformStatus = SamsungHealthPlatformStatus.UNSUPPORTED_DEVICE,
                    consentState = SamsungHealthConsentState.UNAVAILABLE,
                    lastErrorMessage = it.message,
                )
            }
        _consentState.value = bridgeState.consentState
        SamsungHealthCapabilitySnapshot(
            scaleModelName = SamsungHealthCapabilityCoordinator.scaleModelName(capabilityMode),
            capabilityMode = capabilityMode,
            sdkBundled = bridgeState.sdkBundled,
            platformStatus = bridgeState.platformStatus,
            consentState = bridgeState.consentState,
            grantedPermissions = bridgeState.grantedPermissions,
            primaryMemberName = primaryMemberName,
            lastErrorCode = bridgeState.lastErrorCode,
            lastErrorMessage = bridgeState.lastErrorMessage,
            consumerParameters = SamsungHealthCapabilityCoordinator.buildConsumerParameterScope(capabilityMode),
        )
    }

    suspend fun requestPermissions(
        activity: Activity,
        includeOptionalReads: Boolean = false,
    ): Result<Set<String>> {
        val optional = if (includeOptionalReads) {
            SamsungHealthCapabilityCoordinator.optionalConsentScopes
        } else {
            emptySet()
        }
        val perms = SamsungHealthCapabilityCoordinator.coreConsentScopes + optional
        val res = bridge.requestPermissions(activity, perms)
        res.onSuccess { granted ->
            _consentState.value = when {
                granted.containsAll(SamsungHealthCapabilityCoordinator.coreConsentScopes) ->
                    SamsungHealthConsentState.CONNECTED
                granted.containsAll(SamsungHealthCapabilityCoordinator.readOnlyConsentScopes) ->
                    SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED
                granted.isNotEmpty() -> SamsungHealthConsentState.PARTIAL_GRANT
                else -> SamsungHealthConsentState.CONSENT_MISSING
            }
            return res
        }
        val err = res.exceptionOrNull()
        val code = (err as? SamsungHealthSdkException)?.errorCode
        if (code == 2003 && bridge.isSdkBundled) {
            val readOnlyPerms = SamsungHealthCapabilityCoordinator.readOnlyConsentScopes + optional
            val readFallback = bridge.requestPermissions(activity, readOnlyPerms)
            readFallback.onSuccess { readGranted ->
                val spec = SamsungHealthErrorTranslator.translate(2003, err.message)
                _lastErrorSpec.value = spec
                _consentState.value = if (readGranted.isNotEmpty()) {
                    SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED
                } else {
                    SamsungHealthConsentState.CONSENT_MISSING
                }
            }.onFailure { fallbackErr ->
                val fallbackCode = (fallbackErr as? SamsungHealthSdkException)?.errorCode ?: 2003
                val spec = SamsungHealthErrorTranslator.translate(fallbackCode, fallbackErr.message)
                _lastErrorSpec.value = spec
                spec.consentStateOverride?.let { _consentState.value = it }
            }
            return readFallback
        }
        if (code != null) {
            val spec = SamsungHealthErrorTranslator.translate(code, err.message)
            _lastErrorSpec.value = spec
            spec.consentStateOverride?.let { _consentState.value = it }
        }
        return res
    }

    suspend fun resolvePlatformError(activity: Activity, errorCode: Int): Result<Unit> =
        bridge.resolvePlatformError(activity, errorCode)

    suspend fun syncMeasurement(
        measurement: MeasurementEntity,
        profile: HouseholdProfileEntity,
        scaleModelName: String = "Cult Smart Scale",
        retryAttempt: Int = 0,
        scheduleRetryOnTransient: Boolean = true,
    ): SamsungHealthWriteOutcome = withContext(Dispatchers.IO) {
        PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(db, measurement.accountId)
        val activePrimaries = db.householdProfileDao().getActiveProfiles().filter { it.isPrimaryHcUser }
        if (activePrimaries.size != 1 || !profile.isPrimaryHcUser || activePrimaries.first().id != profile.id) {
            return@withContext SamsungHealthWriteOutcome(
                writtenRecords = 0,
                skippedRecords = 0,
                statusText = "Blocked: only the single primary member links to external health platforms",
            )
        }
        if (measurement.profileId != profile.id || measurement.assignmentState != "confirmed" || measurement.deletedAtMs != null) {
            return@withContext SamsungHealthWriteOutcome(
                writtenRecords = 0,
                skippedRecords = 0,
                statusText = "Skipped: measurement belongs to another state or unconfirmed review",
            )
        }

        val payload = SamsungHealthBodyCompositionMapper.mapOutbound(
            measurement = measurement,
            profile = profile,
            singlePrimaryProfileId = activePrimaries.first().id,
            scaleModelName = scaleModelName,
        ) ?: return@withContext SamsungHealthWriteOutcome(
            writtenRecords = 0,
            skippedRecords = 0,
            statusText = "Skipped: measurement source or physiological bounds ineligible",
        )

        val deviceSeed = sha256Hex("opencult:${measurement.accountId}:${payload.scaleModelName}")
        val registeredDeviceId = bridge.registerScaleDevice(
            context = context,
            scaleModelName = payload.scaleModelName,
            deviceSeed = deviceSeed,
        ).getOrNull()

        val provenanceMode = if (payload.hasMeasuredBia) {
            if (measurement.source == MetricProvenance.DERIVED_8E_BIA.name || measurement.source == ScaleTier.CULT_PRO_8E.sourceWireName) {
                MetricProvenance.DERIVED_8E_BIA.name
            } else {
                MetricProvenance.DERIVED_4E_BIA.name
            }
        } else {
            MetricProvenance.ANTHROPOMETRIC_ESTIMATE.name
        }

        val ledgerDao = db.samsungHealthLedgerDao()
        val nowMs = System.currentTimeMillis()
        var writtenCount = 0
        var lastErrorCode: Int? = null
        var lastMessage: String? = null
        var scheduledRetry = false
        var approvalRequired = false

        // Atomic insert 1: BODY_COMPOSITION (independent so HEART_RATE errors never roll back body comp)
        val bcFieldsJson = json.encodeToString(SamsungHealthBodyCompositionMapper.writtenFieldNames(payload))
        val existingBc = ledgerDao.getByClientDataId(payload.bodyCompClientId)
        val bcAttempt = maxOf(existingBc?.attemptCount ?: 0, retryAttempt) + 1
        val bcRes = runCatching {
            bridge.insertBodyComposition(context, payload, registeredDeviceId).getOrThrow()
        }
        val bcUid = bcRes.getOrNull()
        if (bcUid != null) {
            writtenCount += 1
            ledgerDao.upsert(
                SamsungHealthSyncLedgerEntity(
                    id = existingBc?.id ?: UUID.randomUUID().toString(),
                    accountId = measurement.accountId,
                    measurementId = measurement.id,
                    shdDataType = "BODY_COMPOSITION",
                    clientDataId = payload.bodyCompClientId,
                    shdUid = bcUid,
                    scaleModelName = payload.scaleModelName,
                    provenanceMode = provenanceMode,
                    syncedFieldsJson = bcFieldsJson,
                    syncStatus = "synced",
                    errorCode = null,
                    lastError = null,
                    attemptCount = bcAttempt,
                    syncedAtMs = nowMs,
                    updatedAtMs = nowMs,
                ),
            )
            _consentState.value = SamsungHealthConsentState.CONNECTED
        } else {
            val err = bcRes.exceptionOrNull()
            val code = (err as? SamsungHealthSdkException)?.errorCode ?: 9003
            val spec = SamsungHealthErrorTranslator.translate(code, err?.message)
            _lastErrorSpec.value = spec
            spec.consentStateOverride?.let { _consentState.value = it }
            lastErrorCode = code
            lastMessage = spec.consumerSummary
            if (spec.code == 2003) approvalRequired = true
            if (spec.autoRetry) scheduledRetry = true

            val clearedUid = if (code == 1000 || code == 2002) null else existingBc?.shdUid
            ledgerDao.upsert(
                SamsungHealthSyncLedgerEntity(
                    id = existingBc?.id ?: UUID.randomUUID().toString(),
                    accountId = measurement.accountId,
                    measurementId = measurement.id,
                    shdDataType = "BODY_COMPOSITION",
                    clientDataId = payload.bodyCompClientId,
                    shdUid = clearedUid,
                    scaleModelName = payload.scaleModelName,
                    provenanceMode = provenanceMode,
                    syncedFieldsJson = bcFieldsJson,
                    syncStatus = spec.ledgerStatus,
                    errorCode = code,
                    lastError = spec.consumerSummary,
                    attemptCount = bcAttempt,
                    syncedAtMs = existingBc?.syncedAtMs,
                    updatedAtMs = nowMs,
                ),
            )
        }

        // Atomic insert 2: HEART_RATE (completely independent request)
        if (payload.heartRateBpm != null) {
            val hrFieldsJson = json.encodeToString(listOf("HEART_RATE"))
            val existingHr = ledgerDao.getByClientDataId(payload.heartRateClientId)
            val hrAttempt = maxOf(existingHr?.attemptCount ?: 0, retryAttempt) + 1
            val hrRes = runCatching {
                bridge.insertHeartRate(context, payload, registeredDeviceId).getOrThrow()
            }
            val hrUid = hrRes.getOrNull()
            if (hrUid != null) {
                writtenCount += 1
                ledgerDao.upsert(
                    SamsungHealthSyncLedgerEntity(
                        id = existingHr?.id ?: UUID.randomUUID().toString(),
                        accountId = measurement.accountId,
                        measurementId = measurement.id,
                        shdDataType = "HEART_RATE",
                        clientDataId = payload.heartRateClientId,
                        shdUid = hrUid,
                        scaleModelName = payload.scaleModelName,
                        provenanceMode = MetricProvenance.DIRECT_HARDWARE.name,
                        syncedFieldsJson = hrFieldsJson,
                        syncStatus = "synced",
                        errorCode = null,
                        lastError = null,
                        attemptCount = hrAttempt,
                        syncedAtMs = nowMs,
                        updatedAtMs = nowMs,
                    ),
                )
            } else {
                val err = hrRes.exceptionOrNull()
                val code = (err as? SamsungHealthSdkException)?.errorCode ?: 9003
                val spec = SamsungHealthErrorTranslator.translate(code, err?.message)
                _lastErrorSpec.value = spec
                if (spec.code == 2003) approvalRequired = true
                if (spec.autoRetry) scheduledRetry = true
                if (lastErrorCode == null) {
                    lastErrorCode = code
                    lastMessage = spec.consumerSummary
                }
                val clearedUid = if (code == 1000 || code == 2002) null else existingHr?.shdUid
                ledgerDao.upsert(
                    SamsungHealthSyncLedgerEntity(
                        id = existingHr?.id ?: UUID.randomUUID().toString(),
                        accountId = measurement.accountId,
                        measurementId = measurement.id,
                        shdDataType = "HEART_RATE",
                        clientDataId = payload.heartRateClientId,
                        shdUid = clearedUid,
                        scaleModelName = payload.scaleModelName,
                        provenanceMode = MetricProvenance.DIRECT_HARDWARE.name,
                        syncedFieldsJson = hrFieldsJson,
                        syncStatus = spec.ledgerStatus,
                        errorCode = code,
                        lastError = spec.consumerSummary,
                        attemptCount = hrAttempt,
                        syncedAtMs = existingHr?.syncedAtMs,
                        updatedAtMs = nowMs,
                    ),
                )
            }
        }

        if (scheduledRetry && scheduleRetryOnTransient) {
            SamsungHealthRetryWorker.enqueue(
                context = context,
                measurementId = measurement.id,
                profileId = profile.id,
                scaleModelName = payload.scaleModelName,
            )
        }

        SamsungHealthWriteOutcome(
            writtenRecords = writtenCount,
            skippedRecords = if (writtenCount == 0) 1 else 0,
            statusText = when {
                writtenCount > 0 && lastErrorCode == null -> "Synced with Samsung Health"
                writtenCount > 0 -> lastMessage ?: "Partially synced with Samsung Health"
                else -> lastMessage ?: "Samsung Health sync unavailable"
            },
            errorCode = lastErrorCode,
            retryScheduled = scheduledRetry,
            approvalRequired = approvalRequired,
        )
    }

    suspend fun deleteSyncedRecordsForMeasurement(measurementId: String) = withContext(Dispatchers.IO) {
        val ledgerDao = db.samsungHealthLedgerDao()
        val existing = ledgerDao.getForMeasurement(measurementId)
            .filter { it.syncStatus == "synced" || it.syncStatus == "retry_scheduled" || it.syncStatus == "pending" }
        if (existing.isEmpty()) return@withContext

        val clientIds = existing.map { it.clientDataId }
        val uids = existing.mapNotNull { it.shdUid }
        runCatching {
            bridge.deleteSyncedRecords(context, clientIds, uids)
        }
        val now = System.currentTimeMillis()
        ledgerDao.upsertAll(
            existing.map { row ->
                row.copy(
                    syncStatus = "deleted",
                    updatedAtMs = now,
                )
            },
        )
    }

    suspend fun readDailyAndRecoveryContext(
        profile: HouseholdProfileEntity?,
        date: LocalDate = LocalDate.now(),
    ): SamsungHealthDailyRecoveryData = withContext(Dispatchers.IO) {
        if (profile == null || !profile.isPrimaryHcUser) {
            return@withContext SamsungHealthDailyRecoveryData(date = date, hasWorkoutHistoryAccess = false)
        }
        PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(db, profile.accountId)
        val verifiedPrimary = db.householdProfileDao().getActiveProfiles()
            .filter { it.accountId == profile.accountId && it.isPrimaryHcUser }
            .singleOrNull()
        if (verifiedPrimary?.id != profile.id) {
            return@withContext SamsungHealthDailyRecoveryData(date = date, hasWorkoutHistoryAccess = false)
        }
        bridge.readDailyAndRecovery(context, date).getOrElse { err ->
            val code = (err as? SamsungHealthSdkException)?.errorCode
            if (code != null) {
                val spec = SamsungHealthErrorTranslator.translate(code, err.message)
                _lastErrorSpec.value = spec
                spec.consentStateOverride?.let { _consentState.value = it }
            }
            SamsungHealthDailyRecoveryData(date = date, hasWorkoutHistoryAccess = false)
        }
    }

    suspend fun readUserProfileForPrimary(isPrimaryMemberContext: Boolean): SamsungHealthUserProfileSeed? =
        withContext(Dispatchers.IO) {
            if (!isPrimaryMemberContext) return@withContext null
            bridge.readUserProfile(context).getOrNull()
        }

    suspend fun pullExternalBodyCompositionChanges(
        accountId: String,
        sinceToken: String?,
        hcSamplesForDedup: List<Pair<Long, Double>> = emptyList(),
    ): Pair<String?, Int>? = withContext(Dispatchers.IO) {
        PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(db, accountId)
        val profiles = db.householdProfileDao().getActiveProfiles().filter { it.accountId == accountId }
        val target = profiles.singleOrNull { it.isPrimaryHcUser } ?: return@withContext null

        val batch = bridge.pullBodyCompositionChanges(
            context = context,
            sinceToken = sinceToken,
            selfPackageName = context.packageName,
        ).getOrElse { return@withContext null }

        val rawSamples = batch.events.filterIsInstance<SamsungHealthChangedEvent.Upsert<SamsungHealthExternalBodyCompSample>>()
            .map { it.item }
        val filtered = RecoverySignalMerger.filterAndDeduplicateExternalBodyComposition(
            samsungSamples = rawSamples,
            hcSamples = hcSamplesForDedup,
            selfPackageName = context.packageName,
        )

        var imported = 0
        filtered.forEach { ext ->
            repository.upsertExternalSamsungHealthWeight(
                accountId = accountId,
                targetProfile = target,
                externalRecordId = "sh:${ext.uid}",
                weightKg = ext.weightKg,
                measuredAtMs = ext.measuredAtMs,
            )
            imported++
        }

        batch.events.filterIsInstance<SamsungHealthChangedEvent.Delete>().forEach { del ->
            val detId = OpenCultRepository.externalImportUuid("sh:${del.uid}")
            val existing = db.measurementDao().getById(detId)
            if (existing != null && existing.deletedAtMs == null) {
                repository.softDeleteMeasurement(detId)
            }
        }

        batch.nextPageToken to imported
    }

    suspend fun backfillRecentMeasurements(profileId: String, daysBack: Int? = null): Int = withContext(Dispatchers.IO) {
        val profile = repository.getProfile(profileId) ?: return@withContext 0
        PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(db, profile.accountId)
        val refreshedProfile = repository.getProfile(profileId) ?: return@withContext 0
        val singlePrimary = db.householdProfileDao().getActiveProfiles()
            .filter { it.accountId == refreshedProfile.accountId && it.isPrimaryHcUser }
            .singleOrNull()
        if (!refreshedProfile.isPrimaryHcUser || singlePrimary?.id != refreshedProfile.id) {
            return@withContext 0
        }

        val cutoffMs = daysBack?.let { System.currentTimeMillis() - TimeUnit.DAYS.toMillis(it.toLong()) }
        val measurements = db.measurementDao().getAllForProfile(profileId)
            .filter {
                (cutoffMs == null || it.measuredAtMs >= cutoffMs) &&
                    it.assignmentState == "confirmed" &&
                    it.deletedAtMs == null &&
                    it.source != "health_connect_import" &&
                    it.source != "samsung_health_import"
            }

        var syncedCount = 0
        for (m in measurements) {
            val device = m.scaleDeviceId?.let { db.scaleDeviceDao().getById(it) }
            val modelName = when {
                m.source == ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
                device?.modelTier == "cult_pro_8e" -> "Cult Smart Scale Pro (Foot Sensors)"
                else -> "Cult Smart Scale"
            }
            val outcome = syncMeasurement(m, refreshedProfile, modelName)
            if (outcome.writtenRecords > 0) syncedCount++
        }
        syncedCount
    }

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
