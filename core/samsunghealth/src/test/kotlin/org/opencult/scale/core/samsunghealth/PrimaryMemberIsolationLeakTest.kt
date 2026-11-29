package org.opencult.scale.core.samsunghealth

import android.content.Context
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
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
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.HouseholdMatchOutcome
import org.opencult.scale.core.database.HouseholdMatcher
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.PrimaryOwnershipPolicy
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.healthconnect.DailyHealthContext
import org.opencult.scale.core.healthconnect.ExternalChangesBatch
import org.opencult.scale.core.healthconnect.ExternalWeightImport
import org.opencult.scale.core.healthconnect.HealthConnectAvailability
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.HealthConnectPlatformClient
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.reflect.KClass

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrimaryMemberIsolationLeakTest {

    private lateinit var ctx: Context
    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository
    private lateinit var hcFake: TrackingHcClient
    private lateinit var shFake: FakeSamsungHealthPlatformBridge
    private lateinit var hcGateway: HealthConnectGateway
    private lateinit var shGateway: SamsungHealthGateway
    private lateinit var auditor: ExternalHealthIsolationAuditor

    private class TrackingHcClient : HealthConnectPlatformClient {
        var dailyReadCalls = 0
        var recoveryReadCalls = 0
        var changesTokenCalls = 0
        var fetchChangesCalls = 0
        val insertedRecords = mutableListOf<Record>()
        val deletedClientIds = mutableListOf<String>()
        var nextChanges = ExternalChangesBatch("hc-tok-2", listOf(ExternalWeightImport("ext-1", 72.1, 1_760_000_000_000L)), emptyList())

        override fun getAvailability() = HealthConnectAvailability.AVAILABLE
        override fun isFeatureAvailable(feature: Int) = feature != HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY
        override suspend fun getGrantedPermissions() = HealthConnectGateway.ALL_PERMISSIONS
        override suspend fun insertRecords(records: List<Record>): List<String> {
            insertedRecords += records
            return records.indices.map { "hc-uid-$it" }
        }
        override suspend fun deleteRecordsByClientId(recordType: KClass<out Record>, clientIds: List<String>) {
            deletedClientIds += clientIds
        }
        override suspend fun readDailyContext(date: LocalDate, includeRestingHr: Boolean): DailyHealthContext {
            dailyReadCalls++
            return DailyHealthContext(date, 8450L, 450L, 2100, 600, if (includeRestingHr) 58 else null)
        }
        override suspend fun readRecoveryContext(date: LocalDate, lookbackDays: Int, includeRestingHr: Boolean): RecoveryHealthContext {
            recoveryReadCalls++
            return RecoveryHealthContext(
                date = date,
                sleepDurationMinutes = 450,
                sleepStages = RecoverySleepStageSummary(90, 90, 250, 20),
                hrvRmssdMs = 62.0,
                hrvBaseline30dMs = 56.0,
                hasSleepPermission = true,
                hasExercisePermission = true,
                hasHrvPermission = true,
            )
        }
        override suspend fun getWeightChangesToken(): String {
            changesTokenCalls++
            return "hc-tok-1"
        }
        override suspend fun fetchExternalWeightChanges(token: String, selfPackageName: String): ExternalChangesBatch {
            fetchChangesCalls++
            return nextChanges
        }
    }

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            ctx,
            Configuration.Builder().build(),
        )
        db = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OpenCultRepository(db)
        hcFake = TrackingHcClient()
        shFake = FakeSamsungHealthPlatformBridge()
        hcGateway = HealthConnectGateway(ctx, hcFake, db, repo)
        shGateway = SamsungHealthGateway(ctx, db, repo, shFake)
        auditor = ExternalHealthIsolationAuditor(db, hcGateway, shGateway)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun member(id: String, primary: Boolean, updatedAtMs: Long = 1000L, sortOrder: Int = 0) =
        HouseholdProfileEntity(
            id = id,
            accountId = "acc-1",
            displayName = "Member $id",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-01-01",
            heightCm = 178.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = primary,
            sortOrder = sortOrder,
            createdAtMs = 1000L,
            updatedAtMs = updatedAtMs,
        )

    private suspend fun commitProMeasurement(profileId: String, nowMs: Long = 1_760_000_000_000L) =
        repo.commitMeasurementAtomic(
            accountId = "acc-1",
            targetProfileId = profileId,
            assignmentState = "confirmed",
            scaleDeviceId = null,
            report = BodyMetricsEngine.calculate(
                UserAnthropometry(BiologicalSex.MALE, 32, 178.0),
                ScaleTier.CULT_PRO_8E,
                74.8,
                68,
                DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
            ),
            measuredAtMs = nowMs,
            imp50KhzOhm = 540.0,
            impHighOhm = 520.35,
            rawPackets = emptyList(),
        )

    @Test
    fun adding_or_toggling_primary_clears_siblings_atomically_and_normalizes_dual_primaries() = runTest {
        val m1 = member("m1", primary = true, updatedAtMs = 1000L)
        val m2 = member("m2", primary = true, updatedAtMs = 2000L, sortOrder = 1)
        repo.createOrUpdateProfile(m1)
        repo.createOrUpdateProfile(m2)

        val activeAfterCreate = db.householdProfileDao().getActiveProfiles()
        assertThat(activeAfterCreate.filter { it.isPrimaryHcUser }.map { it.id }).containsExactly("m2")

        // Simulate dirty concurrent dual-primary state written directly (e.g., race/cloud pull)
        db.householdProfileDao().upsert(m1.copy(isPrimaryHcUser = true, updatedAtMs = 5000L))
        assertThat(db.householdProfileDao().getActiveProfiles().count { it.isPrimaryHcUser }).isEqualTo(2)

        val kept = PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(db, "acc-1")
        assertThat(kept?.id).isEqualTo("m1")
        assertThat(db.householdProfileDao().getActiveProfiles().filter { it.isPrimaryHcUser }.map { it.id }).containsExactly("m1")

        repo.setPrimaryHealthProfile("acc-1", "m2")
        assertThat(db.householdProfileDao().getActiveProfiles().filter { it.isPrimaryHcUser }.map { it.id }).containsExactly("m2")
    }

    @Test
    fun secondary_member_measurements_never_write_to_health_connect_or_samsung_health() = runTest {
        val primary = member("p1", primary = true)
        val secondary = member("p2", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)

        val secMeasurement = commitProMeasurement(secondary.id)
        val hcRes = hcGateway.syncMeasurement(secMeasurement, secondary, "Cult Smart Scale Pro")
        val shRes = shGateway.syncMeasurement(secMeasurement, secondary, "Cult Smart Scale Pro")

        assertThat(hcRes.writtenRecords).isEqualTo(0)
        assertThat(shRes.writtenRecords).isEqualTo(0)
        assertThat(hcFake.insertedRecords).isEmpty()
        assertThat(shFake.insertedBodyCompPayloads).isEmpty()
        assertThat(shFake.insertedHeartRatePayloads).isEmpty()
        assertThat(db.samsungHealthLedgerDao().getAll()).isEmpty()
    }

    @Test
    fun zero_primary_household_performs_zero_platform_reads_and_zero_imports_on_poll() = runTest {
        repo.createOrUpdateProfile(member("p1", primary = false))
        shFake.nextChangesBatch = SamsungHealthChangesBatch(
            events = listOf(
                SamsungHealthChangedEvent.Upsert(
                    SamsungHealthExternalBodyCompSample("uid-99", measuredAtMs = 1_760_000_000_000L, weightKg = 74.0),
                ),
            ),
            nextPageToken = "sh-tok-2",
        )

        assertThat(hcGateway.pollAndImportExternalWeights(null, "acc-1")).isNull()
        assertThat(shGateway.pullExternalBodyCompositionChanges("acc-1", null)).isNull()

        assertThat(hcFake.changesTokenCalls).isEqualTo(0)
        assertThat(hcFake.fetchChangesCalls).isEqualTo(0)
        assertThat(shFake.pullChangesCalls).isEqualTo(0)
        assertThat(db.measurementDao().getAllActive()).isEmpty()
    }

    @Test
    fun secondary_member_dashboards_and_profile_reads_trigger_zero_external_ipc_calls() = runTest {
        val primary = member("p1", primary = true)
        val secondary = member("p2", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)

        val today = LocalDate.of(2026, 11, 29)
        val hcDaily = hcGateway.readTodayContext(secondary, today)
        val hcRec = hcGateway.readTodayRecoveryContext(secondary, today)
        val hcEval = hcGateway.evaluateRecoveryReadiness(secondary, today)
        val shRec = shGateway.readDailyAndRecoveryContext(secondary, today)
        val shUser = shGateway.readUserProfileForPrimary(isPrimaryMemberContext = false)

        assertThat(hcDaily.steps).isNull()
        assertThat(hcRec.sleepDurationMinutes).isNull()
        assertThat(hcEval.report.overallScore).isNull()
        assertThat(shRec.steps).isNull()
        assertThat(shRec.spo2Pct).isNull()
        assertThat(shUser).isNull()

        assertThat(hcFake.dailyReadCalls).isEqualTo(0)
        assertThat(hcFake.recoveryReadCalls).isEqualTo(0)
        assertThat(shFake.readDailyCalls).isEqualTo(0)
        assertThat(shFake.readUserProfileCalls).isEqualTo(0)
    }

    @Test
    fun cold_start_unbaselined_household_sibling_forces_ambiguous_pending_review() {
        val p1 = member("p1", primary = true)
        val p2 = member("p2", primary = false, sortOrder = 1)

        val outcome = HouseholdMatcher.matchProfile(
            measuredWeightKg = 74.5,
            activeProfiles = listOf(p1, p2),
            rollingWeightByProfileId = mapOf("p1" to 74.0), // p2 unbaselined (null)
        )
        assertThat(outcome).isInstanceOf(HouseholdMatchOutcome.Ambiguous::class.java)
        assertThat(outcome.assignmentState).isEqualTo("pending_review")
    }

    @Test
    fun reassign_primary_to_secondary_and_startup_auditor_purge_external_orphans_on_both_platforms() = runTest {
        val primary = member("p1", primary = true)
        val secondary = member("p2", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)

        val m = commitProMeasurement(primary.id)
        val hcWrite = hcGateway.syncMeasurement(m, primary, "Cult Smart Scale Pro")
        val shWrite = shGateway.syncMeasurement(m, primary, "Cult Smart Scale Pro")
        assertThat(hcWrite.writtenRecords).isAtLeast(1)
        assertThat(shWrite.writtenRecords).isEqualTo(2)

        // Move measurement to secondary (simulates user switching assignee in UI)
        shGateway.deleteSyncedRecordsForMeasurement(m.id)
        hcGateway.reassignMeasurementAndSyncHealthConnect(m.id, secondary.id)

        assertThat(hcFake.deletedClientIds).contains(HealthConnectGateway.clientRecordId(m.id, "weight"))
        assertThat(shFake.deletedClientDataIds).containsExactly(
            SamsungHealthBodyCompositionMapper.compactClientId(m.id, "bc"),
            SamsungHealthBodyCompositionMapper.compactClientId(m.id, "hr"),
        )
        assertThat(shFake.insertedBodyCompPayloads).hasSize(1) // no new writes after reassignment

        // Now test startup auditor catching an orphan when Primary ownership later switches off m2 -> null
        val m2 = commitProMeasurement(primary.id, nowMs = 1_760_000_050_000L)
        hcGateway.syncMeasurement(m2, primary, "Cult Smart Scale Pro")
        shGateway.syncMeasurement(m2, primary, "Cult Smart Scale Pro")
        repo.clearAllPrimaryHealthProfiles("acc-1")

        val report = auditor.purgeNonPrimarySyncedRecords("acc-1")
        assertThat(report.purgedMeasurementIds).contains(m2.id)
        assertThat(shFake.deletedClientDataIds).contains(SamsungHealthBodyCompositionMapper.compactClientId(m2.id, "bc"))
    }

    @Test
    fun retry_worker_aborts_and_purges_if_primary_ownership_revoked_before_execution() = runTest {
        val primary = member("p1", primary = true)
        val secondary = member("p2", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)

        val m = commitProMeasurement(primary.id)
        shFake.bodyCompFault = SimulatedSamsungHealthFault.ERR_9006_CONNECTION_TIMEOUT
        val initial = shGateway.syncMeasurement(m, primary, "Cult Smart Scale", scheduleRetryOnTransient = false)
        assertThat(initial.retryScheduled).isTrue()

        // Ownership moves away before retry fires
        repo.setPrimaryHealthProfile("acc-1", secondary.id)
        shFake.bodyCompFault = SimulatedSamsungHealthFault.OK

        val worker = TestListenableWorkerBuilder<SamsungHealthRetryWorker>(ctx)
            .setInputData(
                androidx.work.workDataOf(
                    SamsungHealthRetryWorker.KEY_MEASUREMENT_ID to m.id,
                    SamsungHealthRetryWorker.KEY_PROFILE_ID to primary.id,
                    SamsungHealthRetryWorker.KEY_SCALE_MODEL_NAME to "Cult Smart Scale",
                ),
            )
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = SamsungHealthRetryWorker(appContext, workerParameters, db, shGateway)
                },
            )
            .build()

        val result = worker.doWork()
        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(shFake.insertedBodyCompPayloads).isEmpty()
        assertThat(db.samsungHealthLedgerDao().getForMeasurement(m.id).all { it.syncStatus == "deleted" }).isTrue()
    }
}
