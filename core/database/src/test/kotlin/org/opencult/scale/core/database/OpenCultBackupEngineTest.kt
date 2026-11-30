package org.opencult.scale.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.database.backup.BackupImportMode
import org.opencult.scale.core.database.backup.BackupInspectionResult
import org.opencult.scale.core.database.backup.BackupPreferencesRecord
import org.opencult.scale.core.database.backup.EncryptedBackupEnvelope
import org.opencult.scale.core.database.backup.LegacyExportBundleV1
import org.opencult.scale.core.database.backup.LegacyMeasurementV1
import org.opencult.scale.core.database.backup.LegacyProfileV1
import org.opencult.scale.core.database.backup.OpenCultBackupCrypto
import org.opencult.scale.core.database.backup.OpenCultBackupEngine
import org.opencult.scale.core.database.backup.PlainBackupEnvelope
import org.opencult.scale.core.database.entity.HealthConnectSyncLedgerEntity
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.RawBlePacketEntity
import org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenCultBackupEngineTest {

    private lateinit var sourceDb: OpenCultDatabase
    private lateinit var targetDb: OpenCultDatabase
    private lateinit var sourceEngine: OpenCultBackupEngine
    private lateinit var targetEngine: OpenCultBackupEngine
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        sourceDb = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        targetDb = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sourceEngine = OpenCultBackupEngine(sourceDb)
        targetEngine = OpenCultBackupEngine(targetDb)
    }

    @After
    fun tearDown() {
        sourceDb.close()
        targetDb.close()
    }

    @Test
    fun encrypted_backup_round_trips_all_tables_and_preferences_without_loss() = runTest {
        val now = 1_764_150_000_000L
        val activeProfile = HouseholdProfileEntity(
            id = "prof-alex",
            accountId = "local-guest",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-05-14",
            heightCm = 176.5,
            activityLevel = "moderate",
            athleteMode = true,
            autoMatchWindowKg = 2.5,
            targetWeightKg = 72.0,
            targetBodyFatPct = 16.0,
            isPrimaryHcUser = true,
            sortOrder = 0,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val deletedProfile = activeProfile.copy(
            id = "prof-archived",
            displayName = "Archived Guest",
            isPrimaryHcUser = false,
            sortOrder = 1,
            deletedAtMs = now + 5_000L,
        )
        val device = ScaleDeviceEntity(
            id = "dev-pro",
            accountId = "local-guest",
            bleMacOrId = "00:11:22:33:44:01",
            advertisedName = "CULT_PRO_8E",
            modelTier = "cult_pro_8e",
            electrodeCount = 8,
            firmwareNotes = "fw-rev-2",
            lastBatteryPct = 87,
            lastSeenAtMs = now,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val measurement = MeasurementEntity(
            id = "meas-1",
            accountId = "local-guest",
            profileId = activeProfile.id,
            scaleDeviceId = device.id,
            measuredAtMs = now,
            localDate = "2026-11-26",
            source = "ble_8e_handles",
            assignmentState = "confirmed",
            weightKg = 74.6,
            heartRateBpm = 64,
            impedance50KhzOhm = 512.4,
            impedanceHighOhm = 489.1,
            metricsJson = """{"weight_kg":74.6,"body_fat_pct":17.8,"skeletal_muscle_mass_kg":34.2}""",
            provenanceJson = """{"weight_kg":"DIRECT_HARDWARE"}""",
            notes = "Morning fasted weigh-in",
            mutationId = "mut-1",
            createdAtMs = now,
            updatedAtMs = now,
        )
        val rawPacket = RawBlePacketEntity(
            id = "pkt-1",
            accountId = "local-guest",
            measurementId = measurement.id,
            seqNo = 0,
            characteristicUuid = "0000fff4-0000-1000-8000-00805f9b34fb",
            packetTypeHex = "0xDF",
            payloadHex = "df00010400112233445566778899aabbcc",
            checksumValid = true,
            decodedImpedancesJson = "[512.4,489.1]",
            capturedAtMs = now,
        )
        val hcLedger = HealthConnectSyncLedgerEntity(
            id = "hc-1",
            accountId = "local-guest",
            measurementId = measurement.id,
            hcRecordType = "WeightRecord",
            clientRecordId = "opencult-weight-meas-1",
            clientRecordVersion = 1L,
            hcRecordUid = "hc-uid-1",
            syncStatus = "synced",
            syncedAtMs = now + 100L,
            updatedAtMs = now + 100L,
        )
        val shLedger = SamsungHealthSyncLedgerEntity(
            id = "sh-1",
            accountId = "local-guest",
            measurementId = measurement.id,
            shdDataType = "BODY_COMPOSITION",
            clientDataId = "opencult-sh-meas-1",
            shdUid = "sh-uid-1",
            scaleModelName = "Cult Smart Scale Pro",
            provenanceMode = "health_connect_bridge",
            syncedFieldsJson = """["weight_kg","body_fat_pct"]""",
            syncStatus = "synced",
            attemptCount = 1,
            syncedAtMs = now + 200L,
            updatedAtMs = now + 200L,
        )
        sourceDb.householdProfileDao().upsert(activeProfile)
        sourceDb.householdProfileDao().upsert(deletedProfile)
        sourceDb.scaleDeviceDao().upsert(device)
        sourceDb.measurementDao().upsert(measurement)
        sourceDb.rawBlePacketDao().insertAll(listOf(rawPacket))
        sourceDb.healthConnectLedgerDao().upsertAll(listOf(hcLedger))
        sourceDb.samsungHealthLedgerDao().upsert(shLedger)

        val prefs = BackupPreferencesRecord(
            themeMode = "OBSIDIAN",
            activeProfileId = activeProfile.id,
            memberLockEnabled = true,
            soundFeedbackEnabled = false,
            restingHrOptInEnabled = true,
            backgroundHcReadEnabled = true,
            preferredScaleModel = "CULT_PRO_8E",
            onboardingCompleted = true,
        )

        val encryptedText = sourceEngine.exportEncryptedBackupText(
            appVersion = "0.6.0",
            preferences = prefs,
            passphrase = "correct-horse-battery",
        )
        assertThat(encryptedText).contains(OpenCultBackupCrypto.MAGIC_ENCRYPTED)
        assertThat(encryptedText).doesNotContain("Morning fasted weigh-in")

        val inspectPrompt = targetEngine.inspectBackupText(encryptedText)
        assertThat(inspectPrompt).isInstanceOf(BackupInspectionResult.EncryptedRequiresPassphrase::class.java)

        val ready = targetEngine.decryptAndInspectEncryptedBackup(encryptedText, "correct-horse-battery")
            as BackupInspectionResult.ReadyToImport
        assertThat(ready.isEncrypted).isTrue()
        assertThat(ready.summary.activeProfileCount).isEqualTo(1)
        assertThat(ready.summary.activeDeviceCount).isEqualTo(1)
        assertThat(ready.summary.activeMeasurementCount).isEqualTo(1)
        assertThat(ready.summary.rawPacketCount).isEqualTo(1)
        assertThat(ready.summary.ledgerRowCount).isEqualTo(2)
        assertThat(ready.summary.hasPreferences).isTrue()

        val result = targetEngine.importBackup(ready.bundle, BackupImportMode.SMART_MERGE, targetAccountId = "local-guest")
        assertThat(result.profilesAdded).isEqualTo(2)
        assertThat(result.devicesAdded).isEqualTo(1)
        assertThat(result.measurementsAdded).isEqualTo(1)
        assertThat(result.rawPacketsAdded).isEqualTo(1)
        assertThat(result.hcLedgerRowsAdded).isEqualTo(1)
        assertThat(result.shLedgerRowsAdded).isEqualTo(1)
        assertThat(result.appliedPreferences).isEqualTo(prefs)
        assertThat(targetDb.householdProfileDao().getAllIncludingDeleted()).hasSize(2)
        assertThat(targetDb.scaleDeviceDao().findByMac("local-guest", "00:11:22:33:44:01")).isNotNull()
        assertThat(targetDb.measurementDao().getById(measurement.id)?.notes).isEqualTo("Morning fasted weigh-in")
        assertThat(targetDb.rawBlePacketDao().getForMeasurement(measurement.id)).hasSize(1)
        assertThat(targetDb.healthConnectLedgerDao().getAll()).hasSize(1)
        assertThat(targetDb.samsungHealthLedgerDao().getAll()).hasSize(1)
    }

    @Test
    fun wrong_passphrase_and_tampered_ciphertext_are_rejected() = runTest {
        val encrypted = sourceEngine.exportEncryptedBackupText(
            appVersion = "0.6.0",
            preferences = null,
            passphrase = "strong-passphrase",
        )

        val wrongPass = targetEngine.decryptAndInspectEncryptedBackup(encrypted, "wrong-passphrase")
        assertThat(wrongPass).isInstanceOf(BackupInspectionResult.Invalid::class.java)

        val envelope = json.decodeFromString(EncryptedBackupEnvelope.serializer(), encrypted)
        val rawCipher = Base64.getDecoder().decode(envelope.ciphertextBase64)
        rawCipher[0] = (rawCipher[0].toInt() xor 0xFF).toByte()
        val tampered = json.encodeToString(
            EncryptedBackupEnvelope.serializer(),
            envelope.copy(ciphertextBase64 = Base64.getEncoder().encodeToString(rawCipher)),
        )
        val tamperedResult = targetEngine.decryptAndInspectEncryptedBackup(tampered, "strong-passphrase")
        assertThat(tamperedResult).isInstanceOf(BackupInspectionResult.Invalid::class.java)
    }

    @Test
    fun plain_json_sha256_tamper_rejected_and_legacy_v1_imports_cleanly() = runTest {
        sourceDb.householdProfileDao().upsert(
            HouseholdProfileEntity(
                id = "p-1",
                accountId = "local-guest",
                displayName = "Sam",
                avatarColor = "#E98258",
                biologicalSex = "female",
                birthDate = "1996-08-20",
                heightCm = 165.0,
                activityLevel = "mild",
                athleteMode = false,
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L,
            ),
        )
        val plainText = sourceEngine.exportPlainBackupText("0.6.0", preferences = null)
        val ok = targetEngine.inspectBackupText(plainText)
        assertThat(ok).isInstanceOf(BackupInspectionResult.ReadyToImport::class.java)

        val env = json.decodeFromString(PlainBackupEnvelope.serializer(), plainText)
        val modifiedBundle = env.bundle.copy(
            profiles = env.bundle.profiles.map { it.copy(displayName = "Tampered Name") },
        )
        val tamperedPlain = json.encodeToString(PlainBackupEnvelope.serializer(), env.copy(bundle = modifiedBundle))
        val rejected = targetEngine.inspectBackupText(tamperedPlain)
        assertThat(rejected).isInstanceOf(BackupInspectionResult.Invalid::class.java)
        assertThat((rejected as BackupInspectionResult.Invalid).reason).contains("checksum mismatch")

        val legacyV1 = LegacyExportBundleV1(
            exportedAtIso = "2026-11-26T10:00:00Z",
            profiles = listOf(
                LegacyProfileV1(
                    id = "legacy-p1",
                    displayName = "Legacy Member",
                    biologicalSex = "male",
                    birthDate = "1995-05-14",
                    heightCm = 175.0,
                    activityLevel = "moderate",
                    autoMatchWindowKg = 2.5,
                ),
            ),
            measurements = listOf(
                LegacyMeasurementV1(
                    id = "legacy-m1",
                    profileId = "legacy-p1",
                    measuredAtMs = 1_764_150_000_000L,
                    source = "ble_8e_handles",
                    assignmentState = "confirmed",
                    weightKg = 74.8,
                    heartRateBpm = 68,
                    metricsJson = """{"weight_kg":74.8}""",
                    provenanceJson = """{"weight_kg":"DIRECT_HARDWARE"}""",
                    rawBlePacketsHex = listOf("0xBE:BE00", "0xDF:DF00"),
                ),
            ),
        )
        val v1Json = json.encodeToString(LegacyExportBundleV1.serializer(), legacyV1)
        val v1Inspect = targetEngine.inspectBackupText(v1Json) as BackupInspectionResult.ReadyToImport
        assertThat(v1Inspect.isLegacyV1).isTrue()
        assertThat(v1Inspect.summary.rawPacketCount).isEqualTo(2)
        val v1Import = targetEngine.importBackup(v1Inspect.bundle, BackupImportMode.SMART_MERGE)
        assertThat(v1Import.profilesAdded).isEqualTo(1)
        assertThat(v1Import.measurementsAdded).isEqualTo(1)
        assertThat(v1Import.rawPacketsAdded).isEqualTo(2)
    }

    @Test
    fun csv_export_neutralizes_spreadsheet_formulas_and_escapes_rfc4180_cells() = runTest {
        val now = 1_764_150_000_000L
        sourceDb.householdProfileDao().upsert(
            HouseholdProfileEntity(
                id = "p-formula",
                accountId = "local-guest",
                displayName = "=cmd|'/C calc'!A0",
                avatarColor = "#2185F7",
                biologicalSex = "male",
                birthDate = "1994-01-01",
                heightCm = 175.0,
                activityLevel = "moderate",
                athleteMode = false,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        sourceDb.measurementDao().upsert(
            MeasurementEntity(
                id = "m-formula",
                accountId = "local-guest",
                profileId = "p-formula",
                scaleDeviceId = null,
                measuredAtMs = now,
                localDate = "2026-11-26",
                source = "ble_4e_foot",
                assignmentState = "confirmed",
                weightKg = 72.5,
                metricsJson = """{"weight_kg":72.5,"body_fat_pct":18.4}""",
                provenanceJson = """{"weight_kg":"DIRECT_HARDWARE"}""",
                notes = "@SUM(1+1), \"quoted\" note",
                mutationId = "mut-csv-1",
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )

        val csv = sourceEngine.exportMeasurementsCsv()
        assertThat(csv).contains("'=cmd|'/C calc'!A0")
        assertThat(csv).contains("\"'@SUM(1+1), \"\"quoted\"\" note\"")
    }

    @Test
    fun smart_merge_replaces_untouched_fresh_install_placeholder_and_remaps_device_mac_conflict() = runTest {
        val now = 1_764_150_000_000L
        val restoredPrimary = HouseholdProfileEntity(
            id = "p-restored-1",
            accountId = "local-guest",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-05-14",
            heightCm = 176.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val sourceDevice = ScaleDeviceEntity(
            id = "dev-source-uuid",
            accountId = "local-guest",
            bleMacOrId = "00:11:22:33:44:01",
            advertisedName = "Cult Smart Scale",
            modelTier = "cult_bf01_4e",
            electrodeCount = 4,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val measurement = MeasurementEntity(
            id = "m-restored-1",
            accountId = "local-guest",
            profileId = restoredPrimary.id,
            scaleDeviceId = sourceDevice.id,
            measuredAtMs = now,
            localDate = "2026-11-26",
            source = "ble_4e_foot",
            assignmentState = "confirmed",
            weightKg = 74.6,
            metricsJson = """{"weight_kg":74.6}""",
            provenanceJson = """{"weight_kg":"DIRECT_HARDWARE"}""",
            mutationId = "mut-rest-1",
            createdAtMs = now,
            updatedAtMs = now,
        )
        sourceDb.householdProfileDao().upsert(restoredPrimary)
        sourceDb.scaleDeviceDao().upsert(sourceDevice)
        sourceDb.measurementDao().upsert(measurement)
        val backup = sourceEngine.createFullBackup("0.6.0", preferences = null)

        // Scenario A: untouched fresh install auto-created "Primary Member" placeholder is removed.
        targetDb.householdProfileDao().upsert(
            HouseholdProfileEntity(
                id = "placeholder-uuid",
                accountId = "local-guest",
                displayName = "Primary Member",
                avatarColor = "#2185F7",
                biologicalSex = "male",
                birthDate = "1995-01-01",
                heightCm = 170.0,
                activityLevel = "moderate",
                athleteMode = false,
                isPrimaryHcUser = false,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        val resA = targetEngine.importBackup(backup, BackupImportMode.SMART_MERGE)
        assertThat(resA.placeholderReplaced).isTrue()
        assertThat(targetDb.householdProfileDao().getActiveProfiles().map { it.displayName }).containsExactly("Alex")
        assertThat(targetDb.householdProfileDao().getById("placeholder-uuid")).isNull()

        // Scenario B: target already has a different scale row for the same BLE MAC -> remap FK safely.
        targetDb.measurementDao().deleteAll()
        targetDb.scaleDeviceDao().deleteAll()
        targetDb.householdProfileDao().deleteAll()
        targetDb.scaleDeviceDao().upsert(
            sourceDevice.copy(id = "dev-local-uuid"),
        )
        val resB = targetEngine.importBackup(backup, BackupImportMode.SMART_MERGE)
        assertThat(resB.devicesAdded).isEqualTo(0)
        assertThat(resB.measurementsAdded).isEqualTo(1)
        assertThat(targetDb.measurementDao().getById("m-restored-1")?.scaleDeviceId).isEqualTo("dev-local-uuid")
    }

    @Test
    fun smart_merge_respects_10_profile_cap_and_single_primary_whereas_replace_all_overwrites() = runTest {
        val now = 1_764_150_000_000L
        val existingPrimary = HouseholdProfileEntity(
            id = "existing-primary",
            accountId = "local-guest",
            displayName = "Existing Primary",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-01-01",
            heightCm = 175.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            sortOrder = 0,
            createdAtMs = now,
            updatedAtMs = now,
        )
        targetDb.householdProfileDao().upsert(existingPrimary)
        (2..9).forEach { idx ->
            targetDb.householdProfileDao().upsert(
                existingPrimary.copy(
                    id = "existing-$idx",
                    displayName = "Member $idx",
                    isPrimaryHcUser = false,
                    sortOrder = idx,
                ),
            )
        }

        // Source backup has 3 profiles including its own Primary user.
        (1..3).forEach { idx ->
            sourceDb.householdProfileDao().upsert(
                existingPrimary.copy(
                    id = "backup-$idx",
                    displayName = "Backup $idx",
                    isPrimaryHcUser = idx == 1,
                    sortOrder = idx,
                ),
            )
        }
        val backup = sourceEngine.createFullBackup("0.6.0", preferences = null)

        val mergeRes = targetEngine.importBackup(backup, BackupImportMode.SMART_MERGE)
        assertThat(mergeRes.profilesAdded).isEqualTo(1)
        assertThat(mergeRes.profilesSkippedDueToCap).isEqualTo(2)
        val activeAfterMerge = targetDb.householdProfileDao().getActiveProfiles()
        assertThat(activeAfterMerge).hasSize(10)
        assertThat(activeAfterMerge.filter { it.isPrimaryHcUser }.map { it.id }).containsExactly("existing-primary")

        val replaceRes = targetEngine.importBackup(backup, BackupImportMode.REPLACE_ALL)
        assertThat(replaceRes.profilesAdded).isEqualTo(3)
        val activeAfterReplace = targetDb.householdProfileDao().getActiveProfiles()
        assertThat(activeAfterReplace.map { it.id }).containsExactly("backup-1", "backup-2", "backup-3")
        assertThat(activeAfterReplace.filter { it.isPrimaryHcUser }.map { it.id }).containsExactly("backup-1")
    }
}
