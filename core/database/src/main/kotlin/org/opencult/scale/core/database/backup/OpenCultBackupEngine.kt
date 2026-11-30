package org.opencult.scale.core.database.backup

import androidx.room.withTransaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.opencult.scale.core.database.HouseholdMatcher
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.PrimaryOwnershipPolicy
import org.opencult.scale.core.database.entity.HealthConnectSyncLedgerEntity
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.RawBlePacketEntity
import org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupProfileRecord(
    val id: String,
    val accountId: String = "local-guest",
    val displayName: String,
    val avatarColor: String = "#2185F7",
    val biologicalSex: String,
    val birthDate: String,
    val heightCm: Double,
    val activityLevel: String,
    val athleteMode: Boolean = false,
    val autoMatchWindowKg: Double = 2.50,
    val targetWeightKg: Double? = null,
    val targetBodyFatPct: Double? = null,
    val isPrimaryHcUser: Boolean = false,
    val sortOrder: Int = 0,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val deletedAtMs: Long? = null,
)

@Serializable
data class BackupScaleDeviceRecord(
    val id: String,
    val accountId: String = "local-guest",
    val bleMacOrId: String,
    val advertisedName: String,
    val modelTier: String,
    val electrodeCount: Int,
    val firmwareNotes: String? = null,
    val lastBatteryPct: Int? = null,
    val lastSeenAtMs: Long? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val deletedAtMs: Long? = null,
)

@Serializable
data class BackupMeasurementRecord(
    val id: String,
    val accountId: String = "local-guest",
    val profileId: String,
    val scaleDeviceId: String? = null,
    val measuredAtMs: Long,
    val localDate: String,
    val source: String,
    val assignmentState: String,
    val weightKg: Double,
    val heartRateBpm: Int? = null,
    val impedance50KhzOhm: Double? = null,
    val impedanceHighOhm: Double? = null,
    val metricsJson: String,
    val provenanceJson: String,
    val notes: String? = null,
    val mutationId: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val deletedAtMs: Long? = null,
)

@Serializable
data class BackupRawBlePacketRecord(
    val id: String,
    val accountId: String = "local-guest",
    val measurementId: String,
    val seqNo: Int,
    val characteristicUuid: String,
    val packetTypeHex: String,
    val payloadHex: String,
    val checksumValid: Boolean? = null,
    val decodedImpedancesJson: String = "[]",
    val capturedAtMs: Long,
)

@Serializable
data class BackupHcLedgerRecord(
    val id: String,
    val accountId: String = "local-guest",
    val measurementId: String,
    val hcRecordType: String,
    val clientRecordId: String,
    val clientRecordVersion: Long,
    val hcRecordUid: String? = null,
    val syncStatus: String,
    val lastError: String? = null,
    val syncedAtMs: Long? = null,
    val updatedAtMs: Long,
)

@Serializable
data class BackupShLedgerRecord(
    val id: String,
    val accountId: String = "local-guest",
    val measurementId: String,
    val shdDataType: String,
    val clientDataId: String,
    val shdUid: String? = null,
    val scaleModelName: String,
    val provenanceMode: String,
    val syncedFieldsJson: String,
    val syncStatus: String,
    val errorCode: Int? = null,
    val lastError: String? = null,
    val attemptCount: Int = 0,
    val syncedAtMs: Long? = null,
    val updatedAtMs: Long,
)

@Serializable
data class BackupPreferencesRecord(
    val themeMode: String = "DAYLIGHT",
    val activeProfileId: String? = null,
    val memberLockEnabled: Boolean = false,
    val soundFeedbackEnabled: Boolean = true,
    val restingHrOptInEnabled: Boolean = false,
    val backgroundHcReadEnabled: Boolean = false,
    val preferredScaleModel: String? = null,
    val onboardingCompleted: Boolean = true,
)

@Serializable
data class OpenCultFullBackupV2(
    val formatVersion: Int = OpenCultBackupCrypto.FORMAT_VERSION,
    val exportedAtIso: String,
    val appVersion: String = "0.6.0",
    val profiles: List<BackupProfileRecord> = emptyList(),
    val scaleDevices: List<BackupScaleDeviceRecord> = emptyList(),
    val measurements: List<BackupMeasurementRecord> = emptyList(),
    val rawBlePackets: List<BackupRawBlePacketRecord> = emptyList(),
    val healthConnectLedger: List<BackupHcLedgerRecord> = emptyList(),
    val samsungHealthLedger: List<BackupShLedgerRecord> = emptyList(),
    val preferences: BackupPreferencesRecord? = null,
)

@Serializable
data class PlainBackupEnvelope(
    val magic: String = OpenCultBackupCrypto.MAGIC_PLAIN,
    val formatVersion: Int = OpenCultBackupCrypto.FORMAT_VERSION,
    val payloadSha256Hex: String,
    val bundle: OpenCultFullBackupV2,
)

/** Backward-compatible v1 JSON bundle definition (`SHAME-033` / legacy backups). */
@Serializable
data class LegacyExportBundleV1(
    val exportedAtIso: String,
    val profiles: List<LegacyProfileV1> = emptyList(),
    val measurements: List<LegacyMeasurementV1> = emptyList(),
)

@Serializable
data class LegacyProfileV1(
    val id: String,
    val displayName: String,
    val biologicalSex: String,
    val birthDate: String,
    val heightCm: Double,
    val activityLevel: String,
    val autoMatchWindowKg: Double = 2.50,
)

@Serializable
data class LegacyMeasurementV1(
    val id: String,
    val profileId: String,
    val measuredAtMs: Long,
    val source: String,
    val assignmentState: String,
    val weightKg: Double,
    val heartRateBpm: Int? = null,
    val metricsJson: String,
    val provenanceJson: String,
    val rawBlePacketsHex: List<String> = emptyList(),
)

enum class BackupImportMode {
    SMART_MERGE,
    REPLACE_ALL,
}

data class BackupSummary(
    val exportedAtIso: String,
    val appVersion: String,
    val activeProfileCount: Int,
    val activeDeviceCount: Int,
    val activeMeasurementCount: Int,
    val rawPacketCount: Int,
    val ledgerRowCount: Int,
    val hasPreferences: Boolean,
    val isEncrypted: Boolean,
    val isLegacyV1: Boolean,
)

sealed interface BackupInspectionResult {
    data class EncryptedRequiresPassphrase(val rawEnvelopeText: String) : BackupInspectionResult
    data class ReadyToImport(
        val summary: BackupSummary,
        val bundle: OpenCultFullBackupV2,
        val isEncrypted: Boolean,
        val isLegacyV1: Boolean,
    ) : BackupInspectionResult

    data class Invalid(val reason: String) : BackupInspectionResult
}

data class BackupImportResult(
    val profilesAdded: Int,
    val profilesPreservedExisting: Int,
    val profilesSkippedDueToCap: Int,
    val placeholderReplaced: Boolean,
    val devicesAdded: Int,
    val measurementsAdded: Int,
    val measurementsSkippedExisting: Int,
    val rawPacketsAdded: Int,
    val hcLedgerRowsAdded: Int,
    val shLedgerRowsAdded: Int,
    val appliedPreferences: BackupPreferencesRecord?,
    val resolvedActiveProfileId: String?,
)

@Singleton
class OpenCultBackupEngine @Inject constructor(
    private val db: OpenCultDatabase,
) {
    private val prettyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val canonicalJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun createFullBackup(
        appVersion: String,
        preferences: BackupPreferencesRecord?,
    ): OpenCultFullBackupV2 {
        val profiles = db.householdProfileDao().getAllIncludingDeleted().map {
            BackupProfileRecord(
                id = it.id,
                accountId = it.accountId,
                displayName = it.displayName,
                avatarColor = it.avatarColor,
                biologicalSex = it.biologicalSex,
                birthDate = it.birthDate,
                heightCm = it.heightCm,
                activityLevel = it.activityLevel,
                athleteMode = it.athleteMode,
                autoMatchWindowKg = it.autoMatchWindowKg,
                targetWeightKg = it.targetWeightKg,
                targetBodyFatPct = it.targetBodyFatPct,
                isPrimaryHcUser = it.isPrimaryHcUser,
                sortOrder = it.sortOrder,
                createdAtMs = it.createdAtMs,
                updatedAtMs = it.updatedAtMs,
                deletedAtMs = it.deletedAtMs,
            )
        }
        val devices = db.scaleDeviceDao().getAllIncludingDeleted().map {
            BackupScaleDeviceRecord(
                id = it.id,
                accountId = it.accountId,
                bleMacOrId = it.bleMacOrId,
                advertisedName = it.advertisedName,
                modelTier = it.modelTier,
                electrodeCount = it.electrodeCount,
                firmwareNotes = it.firmwareNotes,
                lastBatteryPct = it.lastBatteryPct,
                lastSeenAtMs = it.lastSeenAtMs,
                createdAtMs = it.createdAtMs,
                updatedAtMs = it.updatedAtMs,
                deletedAtMs = it.deletedAtMs,
            )
        }
        val measurements = db.measurementDao().getAllIncludingDeleted().map {
            BackupMeasurementRecord(
                id = it.id,
                accountId = it.accountId,
                profileId = it.profileId,
                scaleDeviceId = it.scaleDeviceId,
                measuredAtMs = it.measuredAtMs,
                localDate = it.localDate,
                source = it.source,
                assignmentState = it.assignmentState,
                weightKg = it.weightKg,
                heartRateBpm = it.heartRateBpm,
                impedance50KhzOhm = it.impedance50KhzOhm,
                impedanceHighOhm = it.impedanceHighOhm,
                metricsJson = it.metricsJson,
                provenanceJson = it.provenanceJson,
                notes = it.notes,
                mutationId = it.mutationId,
                createdAtMs = it.createdAtMs,
                updatedAtMs = it.updatedAtMs,
                deletedAtMs = it.deletedAtMs,
            )
        }
        val rawPackets = db.rawBlePacketDao().getAll().map {
            BackupRawBlePacketRecord(
                id = it.id,
                accountId = it.accountId,
                measurementId = it.measurementId,
                seqNo = it.seqNo,
                characteristicUuid = it.characteristicUuid,
                packetTypeHex = it.packetTypeHex,
                payloadHex = it.payloadHex,
                checksumValid = it.checksumValid,
                decodedImpedancesJson = it.decodedImpedancesJson,
                capturedAtMs = it.capturedAtMs,
            )
        }
        val hcLedger = db.healthConnectLedgerDao().getAll().map {
            BackupHcLedgerRecord(
                id = it.id,
                accountId = it.accountId,
                measurementId = it.measurementId,
                hcRecordType = it.hcRecordType,
                clientRecordId = it.clientRecordId,
                clientRecordVersion = it.clientRecordVersion,
                hcRecordUid = it.hcRecordUid,
                syncStatus = it.syncStatus,
                lastError = it.lastError,
                syncedAtMs = it.syncedAtMs,
                updatedAtMs = it.updatedAtMs,
            )
        }
        val shLedger = db.samsungHealthLedgerDao().getAll().map {
            BackupShLedgerRecord(
                id = it.id,
                accountId = it.accountId,
                measurementId = it.measurementId,
                shdDataType = it.shdDataType,
                clientDataId = it.clientDataId,
                shdUid = it.shdUid,
                scaleModelName = it.scaleModelName,
                provenanceMode = it.provenanceMode,
                syncedFieldsJson = it.syncedFieldsJson,
                syncStatus = it.syncStatus,
                errorCode = it.errorCode,
                lastError = it.lastError,
                attemptCount = it.attemptCount,
                syncedAtMs = it.syncedAtMs,
                updatedAtMs = it.updatedAtMs,
            )
        }
        return OpenCultFullBackupV2(
            exportedAtIso = Instant.now().toString(),
            appVersion = appVersion,
            profiles = profiles,
            scaleDevices = devices,
            measurements = measurements,
            rawBlePackets = rawPackets,
            healthConnectLedger = hcLedger,
            samsungHealthLedger = shLedger,
            preferences = preferences,
        )
    }

    suspend fun exportEncryptedBackupText(
        appVersion: String,
        preferences: BackupPreferencesRecord?,
        passphrase: String,
    ): String {
        val bundle = createFullBackup(appVersion = appVersion, preferences = preferences)
        val bundleJson = canonicalJson.encodeToString(OpenCultFullBackupV2.serializer(), bundle)
        return OpenCultBackupCrypto.encryptJsonPayload(bundleJson, passphrase)
    }

    suspend fun exportPlainBackupText(
        appVersion: String,
        preferences: BackupPreferencesRecord?,
    ): String {
        val bundle = createFullBackup(appVersion = appVersion, preferences = preferences)
        val digest = OpenCultBackupCrypto.sha256Hex(
            canonicalJson.encodeToString(OpenCultFullBackupV2.serializer(), bundle),
        )
        val envelope = PlainBackupEnvelope(
            payloadSha256Hex = digest,
            bundle = bundle,
        )
        return prettyJson.encodeToString(PlainBackupEnvelope.serializer(), envelope)
    }

    suspend fun exportMeasurementsCsv(): String {
        val profilesById = db.householdProfileDao().getAllIncludingDeleted().associateBy { it.id }
        val measurements = db.measurementDao().getAllActive()
        val sb = StringBuilder()
        sb.appendLine(
            "MeasuredAtIso,LocalDate,MemberName,ScaleSource,AssignmentState,WeightKg,HeartRateBpm," +
                "Impedance50kHzOhm,ImpedanceHighFreqOhm,BodyFatPct,SkeletalMuscleKg,TotalBodyWaterPct," +
                "VisceralFatLevel,BmrKcal,Notes",
        )
        measurements.forEach { m ->
            val profileName = profilesById[m.profileId]?.displayName ?: "Unknown"
            val metrics = runCatching {
                canonicalJson.decodeFromString<Map<String, Double?>>(m.metricsJson)
            }.getOrDefault(emptyMap())
            val iso = Instant.ofEpochMilli(m.measuredAtMs).toString()
            val row = listOf(
                iso,
                m.localDate,
                profileName,
                m.source,
                m.assignmentState,
                String.format(Locale.US, "%.2f", m.weightKg),
                m.heartRateBpm?.toString().orEmpty(),
                m.impedance50KhzOhm?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                m.impedanceHighOhm?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                metrics["body_fat_pct"]?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                metrics["skeletal_muscle_mass_kg"]?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                metrics["tbw_pct"]?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                metrics["visceral_fat_level"]?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                metrics["bmr_kcal"]?.let { String.format(Locale.US, "%.0f", it) }.orEmpty(),
                m.notes.orEmpty(),
            )
            sb.appendLine(row.joinToString(",") { sanitizeCsvCell(it) })
        }
        return sb.toString()
    }

    fun inspectBackupText(rawText: String): BackupInspectionResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return BackupInspectionResult.Invalid("The selected backup file is empty.")
        }

        // 1. Check encrypted v2 envelope first.
        if (trimmed.contains("\"${OpenCultBackupCrypto.MAGIC_ENCRYPTED}\"")) {
            val parsedEnv = runCatching {
                prettyJson.decodeFromString(EncryptedBackupEnvelope.serializer(), trimmed)
            }.getOrNull()
            if (parsedEnv != null && parsedEnv.magic == OpenCultBackupCrypto.MAGIC_ENCRYPTED) {
                return BackupInspectionResult.EncryptedRequiresPassphrase(trimmed)
            }
        }

        // 2. Check plain v2 envelope with SHA-256 integrity verification.
        if (trimmed.contains("\"${OpenCultBackupCrypto.MAGIC_PLAIN}\"")) {
            val env = runCatching {
                prettyJson.decodeFromString(PlainBackupEnvelope.serializer(), trimmed)
            }.getOrNull()
            if (env != null && env.magic == OpenCultBackupCrypto.MAGIC_PLAIN) {
                val actualDigest = OpenCultBackupCrypto.sha256Hex(
                    canonicalJson.encodeToString(OpenCultFullBackupV2.serializer(), env.bundle),
                ).toByteArray(Charsets.UTF_8)
                val expectedDigest = env.payloadSha256Hex.lowercase().toByteArray(Charsets.UTF_8)
                if (!MessageDigest.isEqual(actualDigest, expectedDigest)) {
                    return BackupInspectionResult.Invalid(
                        "Plain backup checksum mismatch. File may be modified or corrupted.",
                    )
                }
                return BackupInspectionResult.ReadyToImport(
                    summary = summarize(env.bundle, isEncrypted = false, isLegacyV1 = false),
                    bundle = env.bundle,
                    isEncrypted = false,
                    isLegacyV1 = false,
                )
            }
        }

        // 3. Direct OpenCultFullBackupV2 JSON without outer envelope.
        val directV2 = runCatching {
            prettyJson.decodeFromString(OpenCultFullBackupV2.serializer(), trimmed)
        }.getOrNull()
        if (directV2 != null && (directV2.profiles.isNotEmpty() || directV2.measurements.isNotEmpty() || directV2.scaleDevices.isNotEmpty())) {
            return BackupInspectionResult.ReadyToImport(
                summary = summarize(directV2, isEncrypted = false, isLegacyV1 = false),
                bundle = directV2,
                isEncrypted = false,
                isLegacyV1 = false,
            )
        }

        // 4. Backward-compatible Legacy v1 LosslessExportBundle JSON.
        val legacyV1 = runCatching {
            prettyJson.decodeFromString(LegacyExportBundleV1.serializer(), trimmed)
        }.getOrNull()
        if (legacyV1 != null) {
            val converted = convertLegacyV1ToV2(legacyV1)
            return BackupInspectionResult.ReadyToImport(
                summary = summarize(converted, isEncrypted = false, isLegacyV1 = true),
                bundle = converted,
                isEncrypted = false,
                isLegacyV1 = true,
            )
        }

        return BackupInspectionResult.Invalid("Unrecognized or unsupported OpenCult backup file.")
    }

    fun decryptAndInspectEncryptedBackup(
        encryptedEnvelopeText: String,
        passphrase: String,
    ): BackupInspectionResult {
        val decrypted = OpenCultBackupCrypto.decryptJsonPayload(encryptedEnvelopeText, passphrase)
        return decrypted.fold(
            onSuccess = { innerJson ->
                val bundle = runCatching {
                    canonicalJson.decodeFromString(OpenCultFullBackupV2.serializer(), innerJson)
                }.getOrNull()
                if (bundle == null) {
                    BackupInspectionResult.Invalid("Decrypted backup payload could not be parsed.")
                } else {
                    BackupInspectionResult.ReadyToImport(
                        summary = summarize(bundle, isEncrypted = true, isLegacyV1 = false),
                        bundle = bundle,
                        isEncrypted = true,
                        isLegacyV1 = false,
                    )
                }
            },
            onFailure = { err ->
                BackupInspectionResult.Invalid(err.message ?: "Unable to decrypt backup.")
            },
        )
    }

    suspend fun importBackup(
        bundle: OpenCultFullBackupV2,
        mode: BackupImportMode,
        targetAccountId: String = "local-guest",
    ): BackupImportResult = db.withTransaction {
        if (mode == BackupImportMode.REPLACE_ALL) {
            return@withTransaction executeReplaceAll(bundle, targetAccountId)
        }
        executeSmartMerge(bundle, targetAccountId)
    }

    private suspend fun executeReplaceAll(
        bundle: OpenCultFullBackupV2,
        targetAccountId: String,
    ): BackupImportResult {
        db.syncOutboxDao().deleteAll()
        db.samsungHealthLedgerDao().deleteAll()
        db.healthConnectLedgerDao().deleteAll()
        db.rawBlePacketDao().deleteAll()
        db.measurementDao().deleteAll()
        db.scaleDeviceDao().deleteAll()
        db.householdProfileDao().deleteAll()

        var activeProfiles = 0
        var profilesAdded = 0
        var profilesSkippedCap = 0
        val acceptedProfileIds = LinkedHashSet<String>()

        for (p in bundle.profiles.sortedWith(compareBy({ it.sortOrder }, { it.createdAtMs }))) {
            val isActive = p.deletedAtMs == null
            if (isActive && activeProfiles >= HouseholdMatcher.MAX_HOUSEHOLD_PROFILES) {
                profilesSkippedCap++
                continue
            }
            if (isActive) activeProfiles++
            acceptedProfileIds.add(p.id)
            db.householdProfileDao().upsert(p.toEntity(targetAccountId))
            profilesAdded++
        }

        val acceptedDeviceMap = LinkedHashMap<String, String>()
        val seenMacs = LinkedHashSet<String>()
        var devicesAdded = 0
        for (d in bundle.scaleDevices) {
            if (!seenMacs.add(d.bleMacOrId)) {
                continue
            }
            acceptedDeviceMap[d.id] = d.id
            db.scaleDeviceDao().upsert(d.toEntity(targetAccountId))
            devicesAdded++
        }

        val acceptedMeasurementIds = LinkedHashSet<String>()
        var measurementsAdded = 0
        for (m in bundle.measurements) {
            if (m.profileId !in acceptedProfileIds) continue
            val mappedDev = m.scaleDeviceId?.let { acceptedDeviceMap[it] }
            db.measurementDao().upsert(m.toEntity(targetAccountId, mappedDev))
            acceptedMeasurementIds.add(m.id)
            measurementsAdded++
        }

        val packets = bundle.rawBlePackets
            .filter { it.measurementId in acceptedMeasurementIds }
            .map { it.toEntity(targetAccountId) }
        if (packets.isNotEmpty()) {
            db.rawBlePacketDao().insertAll(packets)
        }

        val hcEntries = bundle.healthConnectLedger
            .filter { it.measurementId in acceptedMeasurementIds }
            .distinctBy { it.clientRecordId }
            .map { it.toEntity(targetAccountId) }
        if (hcEntries.isNotEmpty()) {
            db.healthConnectLedgerDao().upsertAll(hcEntries)
        }

        val shEntries = bundle.samsungHealthLedger
            .filter { it.measurementId in acceptedMeasurementIds }
            .distinctBy { it.clientDataId }
            .map { it.toEntity(targetAccountId) }
        if (shEntries.isNotEmpty()) {
            db.samsungHealthLedgerDao().upsertAll(shEntries)
        }

        val primary = PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(
            db = db,
            accountId = targetAccountId,
            enqueueOutbox = false,
        )
        val remainingActive = db.householdProfileDao().getActiveProfiles()
        val resolvedActive = bundle.preferences?.activeProfileId
            ?.takeIf { id -> remainingActive.any { it.id == id } }
            ?: primary?.id
            ?: remainingActive.firstOrNull()?.id

        return BackupImportResult(
            profilesAdded = profilesAdded,
            profilesPreservedExisting = 0,
            profilesSkippedDueToCap = profilesSkippedCap,
            placeholderReplaced = true,
            devicesAdded = devicesAdded,
            measurementsAdded = measurementsAdded,
            measurementsSkippedExisting = 0,
            rawPacketsAdded = packets.size,
            hcLedgerRowsAdded = hcEntries.size,
            shLedgerRowsAdded = shEntries.size,
            appliedPreferences = bundle.preferences,
            resolvedActiveProfileId = resolvedActive,
        )
    }

    private suspend fun executeSmartMerge(
        bundle: OpenCultFullBackupV2,
        targetAccountId: String,
    ): BackupImportResult {
        val existingAllProfiles = db.householdProfileDao().getAllIncludingDeleted()
        val existingActiveProfiles = existingAllProfiles.filter { it.deletedAtMs == null }
        val existingMeasurements = db.measurementDao().getAllIncludingDeleted()
        val existingDevices = db.scaleDeviceDao().getAllIncludingDeleted()

        val wasEmptyInstall = existingAllProfiles.isEmpty() &&
            existingMeasurements.isEmpty() &&
            existingDevices.isEmpty()

        val hasOnlyPlaceholder = bundle.profiles.isNotEmpty() &&
            existingActiveProfiles.size == 1 &&
            existingAllProfiles.size == 1 &&
            existingActiveProfiles.first().displayName == "Primary Member" &&
            !existingActiveProfiles.first().isPrimaryHcUser &&
            existingMeasurements.isEmpty() &&
            existingDevices.isEmpty()

        var placeholderReplaced = false
        if (hasOnlyPlaceholder) {
            db.householdProfileDao().hardDeleteById(existingActiveProfiles.first().id)
            placeholderReplaced = true
        }
        val restorePortablePrefs = wasEmptyInstall || placeholderReplaced

        val currentProfilesAfterCleanup = db.householdProfileDao().getAllIncludingDeleted()
        val existingProfileIds = currentProfilesAfterCleanup.map { it.id }.toMutableSet()
        var currentActiveProfileCount = currentProfilesAfterCleanup.count { it.deletedAtMs == null }
        var hasExistingPrimary = currentProfilesAfterCleanup.any { it.deletedAtMs == null && it.isPrimaryHcUser }

        var profilesAdded = 0
        var profilesPreservedExisting = if (placeholderReplaced) 0 else existingActiveProfiles.size
        var profilesSkippedCap = 0

        for (p in bundle.profiles.sortedWith(compareBy({ it.sortOrder }, { it.createdAtMs }))) {
            if (p.id in existingProfileIds) {
                continue
            }
            val isActive = p.deletedAtMs == null
            if (isActive && currentActiveProfileCount >= HouseholdMatcher.MAX_HOUSEHOLD_PROFILES) {
                profilesSkippedCap++
                continue
            }
            val keepPrimary = isActive && p.isPrimaryHcUser && !hasExistingPrimary
            if (keepPrimary) {
                hasExistingPrimary = true
            }
            if (isActive) {
                currentActiveProfileCount++
            }
            db.householdProfileDao().upsert(p.copy(isPrimaryHcUser = keepPrimary).toEntity(targetAccountId))
            existingProfileIds.add(p.id)
            profilesAdded++
        }

        val currentDevices = db.scaleDeviceDao().getAllIncludingDeleted()
        val deviceIdById = currentDevices.associate { it.id to it.id }.toMutableMap()
        val deviceIdByMac = currentDevices.associate { it.bleMacOrId to it.id }.toMutableMap()
        var devicesAdded = 0

        for (d in bundle.scaleDevices) {
            val existingById = deviceIdById[d.id]
            val existingByMac = deviceIdByMac[d.bleMacOrId]
            when {
                existingById != null -> Unit
                existingByMac != null -> deviceIdById[d.id] = existingByMac
                else -> {
                    db.scaleDeviceDao().upsert(d.toEntity(targetAccountId))
                    deviceIdById[d.id] = d.id
                    deviceIdByMac[d.bleMacOrId] = d.id
                    devicesAdded++
                }
            }
        }

        val existingMeasurementIds = db.measurementDao().getAllIncludingDeleted().map { it.id }.toMutableSet()
        val validMeasurementIds = LinkedHashSet(existingMeasurementIds)
        var measurementsAdded = 0
        var measurementsSkippedExisting = 0

        for (m in bundle.measurements) {
            if (m.id in existingMeasurementIds) {
                measurementsSkippedExisting++
                continue
            }
            if (m.profileId !in existingProfileIds) continue
            val mappedDevId = m.scaleDeviceId?.let { deviceIdById[it] }
            db.measurementDao().upsert(m.toEntity(targetAccountId, mappedDevId))
            existingMeasurementIds.add(m.id)
            validMeasurementIds.add(m.id)
            measurementsAdded++
        }

        val existingPacketIds = db.rawBlePacketDao().getAll().map { it.id }.toSet()
        val newPackets = bundle.rawBlePackets
            .filter { it.id !in existingPacketIds && it.measurementId in validMeasurementIds }
            .map { it.toEntity(targetAccountId) }
        if (newPackets.isNotEmpty()) {
            db.rawBlePacketDao().insertAll(newPackets)
        }

        val existingHcClientIds = db.healthConnectLedgerDao().getAll().map { it.clientRecordId }.toMutableSet()
        val newHcRows = mutableListOf<HealthConnectSyncLedgerEntity>()
        for (hc in bundle.healthConnectLedger) {
            if (hc.measurementId !in validMeasurementIds) continue
            if (existingHcClientIds.add(hc.clientRecordId)) {
                newHcRows += hc.toEntity(targetAccountId)
            }
        }
        if (newHcRows.isNotEmpty()) {
            db.healthConnectLedgerDao().upsertAll(newHcRows)
        }

        val existingShClientIds = db.samsungHealthLedgerDao().getAll().map { it.clientDataId }.toMutableSet()
        val newShRows = mutableListOf<SamsungHealthSyncLedgerEntity>()
        for (sh in bundle.samsungHealthLedger) {
            if (sh.measurementId !in validMeasurementIds) continue
            if (existingShClientIds.add(sh.clientDataId)) {
                newShRows += sh.toEntity(targetAccountId)
            }
        }
        if (newShRows.isNotEmpty()) {
            db.samsungHealthLedgerDao().upsertAll(newShRows)
        }

        val primary = PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(
            db = db,
            accountId = targetAccountId,
            enqueueOutbox = false,
        )
        val activeAfter = db.householdProfileDao().getActiveProfiles()
        val prefActive = bundle.preferences?.activeProfileId?.takeIf { id -> activeAfter.any { it.id == id } }
        val resolvedActive = if (restorePortablePrefs) {
            prefActive ?: primary?.id ?: activeAfter.firstOrNull()?.id
        } else {
            activeAfter.firstOrNull()?.id ?: prefActive
        }

        return BackupImportResult(
            profilesAdded = profilesAdded,
            profilesPreservedExisting = profilesPreservedExisting,
            profilesSkippedDueToCap = profilesSkippedCap,
            placeholderReplaced = placeholderReplaced,
            devicesAdded = devicesAdded,
            measurementsAdded = measurementsAdded,
            measurementsSkippedExisting = measurementsSkippedExisting,
            rawPacketsAdded = newPackets.size,
            hcLedgerRowsAdded = newHcRows.size,
            shLedgerRowsAdded = newShRows.size,
            appliedPreferences = if (restorePortablePrefs) bundle.preferences else null,
            resolvedActiveProfileId = resolvedActive,
        )
    }

    private fun summarize(
        bundle: OpenCultFullBackupV2,
        isEncrypted: Boolean,
        isLegacyV1: Boolean,
    ): BackupSummary = BackupSummary(
        exportedAtIso = bundle.exportedAtIso,
        appVersion = bundle.appVersion,
        activeProfileCount = bundle.profiles.count { it.deletedAtMs == null },
        activeDeviceCount = bundle.scaleDevices.count { it.deletedAtMs == null },
        activeMeasurementCount = bundle.measurements.count { it.deletedAtMs == null },
        rawPacketCount = bundle.rawBlePackets.size,
        ledgerRowCount = bundle.healthConnectLedger.size + bundle.samsungHealthLedger.size,
        hasPreferences = bundle.preferences != null,
        isEncrypted = isEncrypted,
        isLegacyV1 = isLegacyV1,
    )

    private fun convertLegacyV1ToV2(v1: LegacyExportBundleV1): OpenCultFullBackupV2 {
        val nowMs = runCatching { Instant.parse(v1.exportedAtIso).toEpochMilli() }
            .getOrElse { System.currentTimeMillis() }
        val profiles = v1.profiles.mapIndexed { idx, p ->
            BackupProfileRecord(
                id = p.id,
                displayName = p.displayName,
                avatarColor = if (p.biologicalSex.equals("female", ignoreCase = true)) "#E98258" else "#2185F7",
                biologicalSex = p.biologicalSex,
                birthDate = p.birthDate,
                heightCm = p.heightCm,
                activityLevel = p.activityLevel,
                autoMatchWindowKg = p.autoMatchWindowKg,
                sortOrder = idx,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
            )
        }
        val measurements = mutableListOf<BackupMeasurementRecord>()
        val packets = mutableListOf<BackupRawBlePacketRecord>()
        v1.measurements.forEach { m ->
            val localDate = Instant.ofEpochMilli(m.measuredAtMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
            measurements += BackupMeasurementRecord(
                id = m.id,
                profileId = m.profileId,
                measuredAtMs = m.measuredAtMs,
                localDate = localDate,
                source = m.source,
                assignmentState = m.assignmentState,
                weightKg = m.weightKg,
                heartRateBpm = m.heartRateBpm,
                metricsJson = m.metricsJson,
                provenanceJson = m.provenanceJson,
                mutationId = UUID.randomUUID().toString(),
                createdAtMs = m.measuredAtMs,
                updatedAtMs = m.measuredAtMs,
            )
            m.rawBlePacketsHex.forEachIndexed { seq, token ->
                val colonIdx = token.indexOf(':')
                val typeHex = if (colonIdx > 0) token.substring(0, colonIdx) else "0xCF"
                val hex = if (colonIdx > 0) token.substring(colonIdx + 1) else token
                packets += BackupRawBlePacketRecord(
                    id = UUID.nameUUIDFromBytes("v1:${m.id}:$seq:$hex".toByteArray()).toString(),
                    measurementId = m.id,
                    seqNo = seq,
                    characteristicUuid = "fff4",
                    packetTypeHex = typeHex,
                    payloadHex = hex,
                    checksumValid = null,
                    decodedImpedancesJson = "[]",
                    capturedAtMs = m.measuredAtMs,
                )
            }
        }
        return OpenCultFullBackupV2(
            formatVersion = 1,
            exportedAtIso = v1.exportedAtIso,
            appVersion = "legacy-v1",
            profiles = profiles,
            measurements = measurements,
            rawBlePackets = packets,
        )
    }

    private fun BackupProfileRecord.toEntity(accountId: String) = HouseholdProfileEntity(
        id = id,
        accountId = accountId,
        displayName = displayName,
        avatarColor = avatarColor,
        biologicalSex = biologicalSex,
        birthDate = birthDate,
        heightCm = heightCm,
        activityLevel = activityLevel,
        athleteMode = athleteMode,
        autoMatchWindowKg = autoMatchWindowKg,
        targetWeightKg = targetWeightKg,
        targetBodyFatPct = targetBodyFatPct,
        isPrimaryHcUser = isPrimaryHcUser,
        sortOrder = sortOrder,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        deletedAtMs = deletedAtMs,
    )

    private fun BackupScaleDeviceRecord.toEntity(accountId: String) = ScaleDeviceEntity(
        id = id,
        accountId = accountId,
        bleMacOrId = bleMacOrId,
        advertisedName = advertisedName,
        modelTier = modelTier,
        electrodeCount = electrodeCount,
        firmwareNotes = firmwareNotes,
        lastBatteryPct = lastBatteryPct,
        lastSeenAtMs = lastSeenAtMs,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        deletedAtMs = deletedAtMs,
    )

    private fun BackupMeasurementRecord.toEntity(
        accountId: String,
        mappedScaleDeviceId: String?,
    ) = MeasurementEntity(
        id = id,
        accountId = accountId,
        profileId = profileId,
        scaleDeviceId = mappedScaleDeviceId,
        measuredAtMs = measuredAtMs,
        localDate = localDate,
        source = source,
        assignmentState = assignmentState,
        weightKg = weightKg,
        heartRateBpm = heartRateBpm,
        impedance50KhzOhm = impedance50KhzOhm,
        impedanceHighOhm = impedanceHighOhm,
        metricsJson = metricsJson,
        provenanceJson = provenanceJson,
        notes = notes,
        mutationId = mutationId,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        deletedAtMs = deletedAtMs,
    )

    private fun BackupRawBlePacketRecord.toEntity(accountId: String) = RawBlePacketEntity(
        id = id,
        accountId = accountId,
        measurementId = measurementId,
        seqNo = seqNo,
        characteristicUuid = characteristicUuid,
        packetTypeHex = packetTypeHex,
        payloadHex = payloadHex,
        checksumValid = checksumValid,
        decodedImpedancesJson = decodedImpedancesJson,
        capturedAtMs = capturedAtMs,
    )

    private fun BackupHcLedgerRecord.toEntity(accountId: String) = HealthConnectSyncLedgerEntity(
        id = id,
        accountId = accountId,
        measurementId = measurementId,
        hcRecordType = hcRecordType,
        clientRecordId = clientRecordId,
        clientRecordVersion = clientRecordVersion,
        hcRecordUid = hcRecordUid,
        syncStatus = syncStatus,
        lastError = lastError,
        syncedAtMs = syncedAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun BackupShLedgerRecord.toEntity(accountId: String) = SamsungHealthSyncLedgerEntity(
        id = id,
        accountId = accountId,
        measurementId = measurementId,
        shdDataType = shdDataType,
        clientDataId = clientDataId,
        shdUid = shdUid,
        scaleModelName = scaleModelName,
        provenanceMode = provenanceMode,
        syncedFieldsJson = syncedFieldsJson,
        syncStatus = syncStatus,
        errorCode = errorCode,
        lastError = lastError,
        attemptCount = attemptCount,
        syncedAtMs = syncedAtMs,
        updatedAtMs = updatedAtMs,
    )

    companion object {
        /** RFC 4180 + formula-injection neutralization for spreadsheet-safe CSV cells. */
        fun sanitizeCsvCell(raw: String): String {
            val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
                "'$raw"
            } else {
                raw
            }
            val needsQuotes = neutralized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
            return if (needsQuotes) {
                "\"" + neutralized.replace("\"", "\"\"") + "\""
            } else {
                neutralized
            }
        }
    }
}
