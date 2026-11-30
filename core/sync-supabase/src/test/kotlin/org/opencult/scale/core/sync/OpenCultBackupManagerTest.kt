package org.opencult.scale.core.sync

import android.app.Activity
import android.content.Context
import android.net.Uri
import androidx.health.connect.client.records.Record
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.DualFreqImpedance
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.backup.BackupImportMode
import org.opencult.scale.core.database.backup.OpenCultBackupEngine
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.healthconnect.DailyHealthContext
import org.opencult.scale.core.healthconnect.ExternalChangesBatch
import org.opencult.scale.core.healthconnect.HealthConnectAvailability
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.HealthConnectPlatformClient
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
import org.opencult.scale.core.samsunghealth.ExternalHealthIsolationAuditor
import org.opencult.scale.core.samsunghealth.SamsungHealthBridgeState
import org.opencult.scale.core.samsunghealth.SamsungHealthCapabilityCoordinator
import org.opencult.scale.core.samsunghealth.SamsungHealthChangesBatch
import org.opencult.scale.core.samsunghealth.SamsungHealthConsentState
import org.opencult.scale.core.samsunghealth.SamsungHealthDailyRecoveryData
import org.opencult.scale.core.samsunghealth.SamsungHealthExternalBodyCompSample
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
import org.opencult.scale.core.samsunghealth.SamsungHealthOutboundPayload
import org.opencult.scale.core.samsunghealth.SamsungHealthPlatformBridge
import org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus
import org.opencult.scale.core.samsunghealth.SamsungHealthUserProfileSeed
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import kotlin.reflect.KClass

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenCultBackupManagerTest {

    private lateinit var ctx: Context
    private lateinit var sourceDb: OpenCultDatabase
    private lateinit var targetDb: OpenCultDatabase
    private lateinit var vault: SecureVault
    private lateinit var session: ActiveMemberSession
    private lateinit var sourceManager: OpenCultBackupManager
    private lateinit var targetManager: OpenCultBackupManager
    private lateinit var tempDir: File

    private class StubHcClient : HealthConnectPlatformClient {
        override fun getAvailability() = HealthConnectAvailability.AVAILABLE
        override fun isFeatureAvailable(feature: Int) = false
        override suspend fun getGrantedPermissions() = emptySet<String>()
        override suspend fun insertRecords(records: List<Record>) = emptyList<String>()
        override suspend fun deleteRecordsByClientId(recordType: KClass<out Record>, clientIds: List<String>) = Unit
        override suspend fun readDailyContext(date: LocalDate, includeRestingHr: Boolean) = DailyHealthContext(date, steps = 0L, sleepMinutes = 0L, totalCaloriesKcal = 0)
        override suspend fun readRecoveryContext(date: LocalDate, lookbackDays: Int, includeRestingHr: Boolean) = RecoveryHealthContext(date)
        override suspend fun getWeightChangesToken(): String = "hc-tok-1"
        override suspend fun fetchExternalWeightChanges(token: String, selfPackageName: String) =
            ExternalChangesBatch("", emptyList(), emptyList())
    }

    private class StubShBridge : SamsungHealthPlatformBridge {
        override val isSdkBundled = false
        override suspend fun checkPlatformAndConsent(context: Context) = SamsungHealthBridgeState(
            sdkBundled = false,
            platformStatus = SamsungHealthPlatformStatus.STUB_UNBUNDLED,
            consentState = SamsungHealthConsentState.UNAVAILABLE,
        )
        override suspend fun requestPermissions(activity: Activity, permissions: Set<String>) =
            Result.success(emptySet<String>())
        override suspend fun resolvePlatformError(activity: Activity, errorCode: Int) = Result.success(Unit)
        override suspend fun registerScaleDevice(context: Context, scaleModelName: String, deviceSeed: String) =
            Result.failure<String>(IllegalStateException("stub"))
        override suspend fun insertBodyComposition(context: Context, payload: SamsungHealthOutboundPayload, registeredDeviceId: String?) =
            Result.failure<String>(IllegalStateException("stub"))
        override suspend fun insertHeartRate(context: Context, payload: SamsungHealthOutboundPayload, registeredDeviceId: String?) =
            Result.failure<String>(IllegalStateException("stub"))
        override suspend fun deleteSyncedRecords(context: Context, clientDataIds: List<String>, shdUids: List<String>) =
            Result.success(Unit)
        override suspend fun readDailyAndRecovery(context: Context, date: LocalDate) =
            Result.success(SamsungHealthDailyRecoveryData(date))
        override suspend fun readUserProfile(context: Context) = Result.success<SamsungHealthUserProfileSeed?>(null)
        override suspend fun pullBodyCompositionChanges(context: Context, sinceToken: String?, selfPackageName: String) =
            Result.success(SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>(emptyList(), null))
    }

    private fun buildManager(db: OpenCultDatabase): OpenCultBackupManager {
        val repo = OpenCultRepository(db, cloudOutboxEnabled = false)
        val sync = SupabaseSyncEngine(ctx, SupabaseConfig.Dormant, vault, db, repo)
        val hc = HealthConnectGateway(ctx, StubHcClient(), db, repo)
        val sh = SamsungHealthGateway(ctx, db, repo, StubShBridge())
        val auditor = ExternalHealthIsolationAuditor(db, hc, sh, cloudOutboxEnabled = false)
        return OpenCultBackupManager(
            context = ctx,
            backupEngine = OpenCultBackupEngine(db),
            vault = vault,
            activeMemberSession = session,
            cloudSyncProvider = sync,
            externalHealthIsolationAuditor = auditor,
        )
    }

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
        tempDir = File(ctx.cacheDir, "backup_mgr_test").apply {
            deleteRecursively()
            mkdirs()
        }
        sourceDb = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java).allowMainThreadQueries().build()
        targetDb = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java).allowMainThreadQueries().build()
        vault = SecureVault(ctx)
        session = ActiveMemberSession(vault)
        sourceManager = buildManager(sourceDb)
        targetManager = buildManager(targetDb)
    }

    @After
    fun tearDown() {
        sourceDb.close()
        targetDb.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun saf_export_share_file_and_restore_sync_all_tables_vault_and_reactive_session_with_zero_outbox() = runTest {
        val sourceRepo = OpenCultRepository(sourceDb, cloudOutboxEnabled = false)
        val now = 1_764_150_000_000L
        val profile = HouseholdProfileEntity(
            id = "prof-1",
            accountId = SupabaseSyncEngine.GUEST_ACCOUNT_ID,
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
        sourceRepo.createOrUpdateProfile(profile)
        sourceRepo.upsertScaleDevice(
            ScaleDeviceEntity(
                id = "dev-1",
                accountId = SupabaseSyncEngine.GUEST_ACCOUNT_ID,
                bleMacOrId = "00:11:22:33:44:01",
                advertisedName = "CULT_PRO_8E",
                modelTier = "cult_pro_8e",
                electrodeCount = 8,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        val report = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 31, 176.0),
            ScaleTier.CULT_PRO_8E,
            74.6,
            64,
            DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        )
        sourceRepo.commitMeasurementAtomic(
            accountId = SupabaseSyncEngine.GUEST_ACCOUNT_ID,
            targetProfileId = profile.id,
            assignmentState = "confirmed",
            scaleDeviceId = "dev-1",
            report = report,
            measuredAtMs = now,
            imp50KhzOhm = 512.0,
            impHighOhm = 489.0,
            rawPackets = emptyList(),
        )

        // Set portable SecureVault preferences on source device.
        session.setThemeModePreference("OBSIDIAN")
        session.selectActiveProfile(profile.id)
        session.setMemberLockEnabled(true)
        session.setSoundFeedbackEnabled(false)
        session.setRestingHrOptInEnabled(true)
        session.setBackgroundHcReadEnabled(true)
        session.setPreferredScaleModel(ScaleTier.CULT_PRO_8E.name)
        vault.setOnboardingCompleted(true)

        val encFile = File(tempDir, "family.opencult")
        val plainFile = File(tempDir, "family.json")
        val csvFile = File(tempDir, "family.csv")

        assertThat(sourceManager.exportEncryptedToUri(Uri.fromFile(encFile), "0.6.0", "passphrase123").isSuccess).isTrue()
        assertThat(sourceManager.exportPlainJsonToUri(Uri.fromFile(plainFile), "0.6.0").isSuccess).isTrue()
        assertThat(sourceManager.exportCsvToUri(Uri.fromFile(csvFile)).isSuccess).isTrue()
        assertThat(csvFile.readText()).contains("74.60")

        val sharedFile = sourceManager.createShareableEncryptedFile("0.6.0", "passphrase123").getOrThrow()
        assertThat(sharedFile.parentFile?.name).isEqualTo("exports")
        assertThat(sharedFile.exists()).isTrue()
        assertThat(sharedFile.name).endsWith(".opencult")

        // Wipe local vault preferences to simulate fresh phone before restoring.
        session.setThemeModePreference("DAYLIGHT")
        session.selectActiveProfile(null)
        session.setMemberLockEnabled(false)
        session.setSoundFeedbackEnabled(true)
        session.setRestingHrOptInEnabled(false)
        session.setBackgroundHcReadEnabled(false)
        session.setPreferredScaleModel(null)
        vault.setOnboardingCompleted(false)

        val needsPass = targetManager.inspectBackupUri(Uri.fromFile(encFile))
            as BackupRestoreUiState.NeedsPassphrase
        val wrongPass = targetManager.unlockEncryptedBackup(needsPass.rawEnvelopeText, "bad-pass", encFile.name)
        assertThat(wrongPass).isInstanceOf(BackupRestoreUiState.NeedsPassphrase::class.java)

        val preview = targetManager.unlockEncryptedBackup(needsPass.rawEnvelopeText, "passphrase123", encFile.name)
            as BackupRestoreUiState.ReadyPreview
        assertThat(preview.summary.activeProfileCount).isEqualTo(1)
        assertThat(preview.summary.activeDeviceCount).isEqualTo(1)
        assertThat(preview.summary.activeMeasurementCount).isEqualTo(1)

        val imported = targetManager.commitImport(preview.bundle, BackupImportMode.SMART_MERGE).getOrThrow()
        assertThat(imported.profilesAdded).isEqualTo(1)
        assertThat(imported.devicesAdded).isEqualTo(1)
        assertThat(imported.measurementsAdded).isEqualTo(1)

        assertThat(targetDb.householdProfileDao().getActiveProfiles().map { it.displayName }).containsExactly("Alex")
        assertThat(targetDb.measurementDao().getAllActive()).hasSize(1)
        assertThat(targetDb.syncOutboxDao().getReadyBatch()).isEmpty()
        assertThat(sourceDb.syncOutboxDao().getReadyBatch()).isEmpty()

        // Verify ActiveMemberSession reactive StateFlows synced restored SecureVault preferences.
        assertThat(session.themeModeName.value).isEqualTo("OBSIDIAN")
        assertThat(session.activeProfileId.value).isEqualTo("prof-1")
        assertThat(session.memberLockEnabled.value).isTrue()
        assertThat(session.soundFeedbackEnabled.value).isFalse()
        assertThat(session.restingHrOptInEnabled.value).isTrue()
        assertThat(session.backgroundHcReadEnabled.value).isTrue()
        assertThat(session.preferredScaleModel.value).isEqualTo(ScaleTier.CULT_PRO_8E.name)
        assertThat(vault.isOnboardingCompleted()).isTrue()

        val plainPreview = targetManager.inspectBackupUri(Uri.fromFile(plainFile))
        assertThat(plainPreview).isInstanceOf(BackupRestoreUiState.ReadyPreview::class.java)
    }
}
