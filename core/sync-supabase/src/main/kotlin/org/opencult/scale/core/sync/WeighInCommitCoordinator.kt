package org.opencult.scale.core.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.opencult.scale.core.bia.FullBodyCompositionReport
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.database.HouseholdMatchOutcome
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.RawPacketDraft
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class WeighInCommitInput(
    val deviceName: String,
    val deviceMac: String,
    val detectedTier: ScaleTier,
    val batteryPct: Int?,
    val report: FullBodyCompositionReport,
    val rawPackets: List<RawPacketDraft>,
    val sessionFingerprint: String = "",
)

data class WeighInCommitResult(
    val measurementId: String,
    val assignedProfileName: String,
    val isAmbiguous: Boolean,
    val ambiguousCandidates: List<HouseholdProfileEntity>,
    val hcWrittenRecords: Int,
    val hcStatusNote: String?,
    val shWrittenRecords: Int = 0,
    val shStatusNote: String? = null,
)

/**
 * Shared single-commit coordinator used by both foreground auto-save in `MainViewModel` and
 * interactive weigh-in in `WeighInViewModel`, preventing duplicate Room/Health Connect/Samsung Health
 * writes for the same hardware capture while strictly isolating external writes to the Primary Member.
 */
@Singleton
class WeighInCommitCoordinator @Inject constructor(
    private val repository: OpenCultRepository,
    private val db: OpenCultDatabase,
    private val healthConnectGateway: HealthConnectGateway,
    private val samsungHealthGateway: SamsungHealthGateway,
    private val syncEngine: SupabaseSyncEngine,
    private val activeMemberSession: ActiveMemberSession,
) {
    private val commitMutex = Mutex()
    private var lastCommittedFingerprint: String? = null
    private var lastCommittedResult: WeighInCommitResult? = null

    fun clearSessionDedup() {
        lastCommittedFingerprint = null
        lastCommittedResult = null
    }

    suspend fun commitWeighIn(
        input: WeighInCommitInput,
        overrideProfileId: String? = null,
    ): WeighInCommitResult = commitMutex.withLock {
        val fingerprint = input.sessionFingerprint.ifBlank {
            String.format(
                Locale.US,
                "%s|%.2f|%d|%d",
                input.deviceMac,
                input.report.weightKg,
                input.report.effectiveTier.ordinal,
                input.rawPackets.size,
            )
        }
        val prevResult = lastCommittedResult
        if (overrideProfileId == null && prevResult != null && lastCommittedFingerprint == fingerprint) {
            return@withLock prevResult
        }

        val accountId = syncEngine.currentAccountIdOrGuest()
        val now = System.currentTimeMillis()
        val deviceEntityId = input.deviceMac
            .takeIf { it.isNotBlank() && !it.startsWith("SIM-") }
            ?.let { mac ->
                val existing = db.scaleDeviceDao().findByMac(accountId, mac)
                val id = existing?.id ?: UUID.randomUUID().toString()
                repository.upsertScaleDevice(
                    ScaleDeviceEntity(
                        id = id,
                        accountId = accountId,
                        bleMacOrId = mac,
                        advertisedName = input.deviceName.ifBlank { "Cult Smart Scale" },
                        modelTier = if (input.detectedTier == ScaleTier.CULT_BF01_4E) "cult_bf01_4e" else "cult_pro_8e",
                        electrodeCount = if (input.detectedTier == ScaleTier.CULT_BF01_4E) 4 else 8,
                        lastBatteryPct = input.batteryPct,
                        lastSeenAtMs = now,
                        createdAtMs = existing?.createdAtMs ?: now,
                        updatedAtMs = now,
                        deletedAtMs = null,
                    ),
                )
                id
            }

        val profiles = db.householdProfileDao().getActiveProfiles()
        val activeId = activeMemberSession.activeProfileId.value
        val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        val lockedProfile = if (activeMemberSession.memberLockEnabled.value && overrideProfileId == null) {
            activeProfile
        } else {
            null
        }

        val outcome = when {
            overrideProfileId != null -> {
                val chosen = db.householdProfileDao().getById(overrideProfileId)
                if (chosen != null) HouseholdMatchOutcome.Unique(chosen) else repository.evaluateMatchForWeight(input.report.weightKg)
            }
            lockedProfile != null -> HouseholdMatchOutcome.Unique(lockedProfile)
            else -> repository.evaluateMatchForWeight(input.report.weightKg)
        }

        val targetProfile = when (outcome) {
            is HouseholdMatchOutcome.Unique -> outcome.profile
            is HouseholdMatchOutcome.Ambiguous -> outcome.fallbackProfile
        }

        val measurement = repository.commitMeasurementAtomic(
            accountId = accountId,
            targetProfileId = targetProfile.id,
            assignmentState = outcome.assignmentState,
            scaleDeviceId = deviceEntityId,
            report = input.report,
            measuredAtMs = now,
            imp50KhzOhm = input.report.z50KhzOhm,
            impHighOhm = input.report.zHighKhzOhm,
            rawPackets = input.rawPackets,
            notes = null,
        )

        var hcWritten = 0
        var hcNote: String? = null
        var shWritten = 0
        var shNote: String? = null
        if (outcome is HouseholdMatchOutcome.Unique) {
            val resolvedModel = when {
                input.report.effectiveTier == ScaleTier.CULT_PRO_8E -> "Cult Smart Scale Pro"
                input.report.effectiveTier == ScaleTier.CULT_PRO_FEET_ONLY ||
                    input.detectedTier == ScaleTier.CULT_PRO_8E -> "Cult Smart Scale Pro (Foot Sensors)"
                else -> "Cult Smart Scale"
            }
            val summary = healthConnectGateway.syncMeasurement(measurement, targetProfile, resolvedModel)
            hcWritten = summary.writtenRecords
            hcNote = summary.skippedReason
            if (targetProfile.isPrimaryHcUser) {
                val shOutcome = samsungHealthGateway.syncMeasurement(measurement, targetProfile, resolvedModel)
                shWritten = shOutcome.writtenRecords
                shNote = shOutcome.statusText
            }
        }
        syncEngine.enqueueOutboxDrain()

        val result = WeighInCommitResult(
            measurementId = measurement.id,
            assignedProfileName = targetProfile.displayName,
            isAmbiguous = outcome is HouseholdMatchOutcome.Ambiguous,
            ambiguousCandidates = (outcome as? HouseholdMatchOutcome.Ambiguous)?.candidateProfiles.orEmpty(),
            hcWrittenRecords = hcWritten,
            hcStatusNote = hcNote,
            shWrittenRecords = shWritten,
            shStatusNote = shNote,
        )
        lastCommittedFingerprint = fingerprint
        lastCommittedResult = result
        return@withLock result
    }

    suspend fun resolveAmbiguousMember(measurementId: String, profileId: String) {
        samsungHealthGateway.deleteSyncedRecordsForMeasurement(measurementId)
        val reassigned = healthConnectGateway.reassignMeasurementAndSyncHealthConnect(measurementId, profileId)
        if (reassigned != null) {
            val target = repository.getProfile(profileId)
            if (target?.isPrimaryHcUser == true) {
                val device = reassigned.scaleDeviceId?.let { db.scaleDeviceDao().getById(it) }
                val resolvedModel = when {
                    reassigned.source == ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
                    device?.modelTier == "cult_pro_8e" -> "Cult Smart Scale Pro (Foot Sensors)"
                    else -> "Cult Smart Scale"
                }
                samsungHealthGateway.syncMeasurement(reassigned, target, resolvedModel)
            }
        }
        syncEngine.enqueueOutboxDrain()
    }
}
