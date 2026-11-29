package org.opencult.scale.core.samsunghealth

import android.content.Context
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
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SamsungHealthErrorSimulationTest {

    private lateinit var ctx: Context
    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository
    private lateinit var fakeBridge: FakeSamsungHealthPlatformBridge
    private lateinit var gateway: SamsungHealthGateway

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
        db = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java).allowMainThreadQueries().build()
        repo = OpenCultRepository(db)
        fakeBridge = FakeSamsungHealthPlatformBridge()
        gateway = SamsungHealthGateway(ctx, db, repo, fakeBridge)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun translates_all_21_sdk_error_codes_and_persists_exact_ledger_status_across_every_fault() = runTest {
        assertThat(SamsungHealthErrorTranslator.allKnownCodes).containsExactly(
            1000, 1001, 1002,
            2000, 2001, 2002, 2003, 2004, 2005,
            3000, 3001, 3002, 3003,
            9000, 9001, 9002, 9003,
            9004, 9005, 9006, 9007,
        )

        val primary = HouseholdProfileEntity(
            id = "p1", accountId = "acc-1", displayName = "Primary", avatarColor = "#2185F7",
            biologicalSex = "male", birthDate = "1994-01-01", heightCm = 178.0,
            activityLevel = "moderate", athleteMode = false, isPrimaryHcUser = true,
            createdAtMs = 1000L, updatedAtMs = 1000L,
        )
        repo.createOrUpdateProfile(primary)

        val report = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 32, 178.0),
            ScaleTier.CULT_PRO_8E, 74.8, 68,
            DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        )

        for (fault in SimulatedSamsungHealthFault.entries) {
            if (fault == SimulatedSamsungHealthFault.OK) continue
            val m = repo.commitMeasurementAtomic(
                accountId = "acc-1",
                targetProfileId = primary.id,
                assignmentState = "confirmed",
                scaleDeviceId = null,
                report = report,
                measuredAtMs = 1_760_000_000_000L + (fault.code ?: 0),
                imp50KhzOhm = 540.0,
                impHighOhm = 520.35,
                rawPackets = emptyList(),
            )
            fakeBridge.bodyCompFault = fault
            fakeBridge.heartRateFault = fault
            val outcome = gateway.syncMeasurement(m, primary, "Cult Smart Scale Pro", scheduleRetryOnTransient = false)
            val ledgerRows = db.samsungHealthLedgerDao().getForMeasurement(m.id)
            val expectedSpec = SamsungHealthErrorTranslator.translate(fault.code!!)

            assertThat(outcome.errorCode).isEqualTo(fault.code)
            assertThat(outcome.retryScheduled).isEqualTo(expectedSpec.autoRetry)
            assertThat(outcome.approvalRequired).isEqualTo(fault.code == 2003)
            assertThat(ledgerRows).hasSize(2)
            assertThat(ledgerRows.all { it.syncStatus == expectedSpec.ledgerStatus && it.errorCode == fault.code }).isTrue()
        }

        // Verify ERR_ACCESS_CONTROL (2003) leaves read capability alive when consent is granted
        val snap = gateway.inspectCapabilitySnapshot(org.opencult.scale.core.bia.ScaleCapabilityMode.PRO, primary.displayName)
        assertThat(snap.consentState).isEqualTo(SamsungHealthConsentState.CONNECTED)
        fakeBridge.bodyCompFault = SimulatedSamsungHealthFault.ERR_2003_ACCESS_CONTROL
        val m2003 = repo.commitMeasurementAtomic(
            "acc-1", primary.id, "confirmed", null, report, 1_760_000_999_000L, 540.0, 520.35, emptyList(),
        )
        fakeBridge.heartRateFault = SimulatedSamsungHealthFault.OK
        val partialOutcome = gateway.syncMeasurement(m2003, primary, "Cult Smart Scale Pro", scheduleRetryOnTransient = false)
        assertThat(partialOutcome.approvalRequired).isTrue()
        assertThat(gateway.consentState.value).isEqualTo(SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED)
        assertThat(partialOutcome.writtenRecords).isEqualTo(1) // HR still succeeded independently of BC rollback!
    }

    @Test
    fun transient_9004_to_9007_retry_worker_converges_idempotently_when_platform_recovers() = runTest {
        val primary = HouseholdProfileEntity(
            id = "p-ret", accountId = "acc-1", displayName = "Primary", avatarColor = "#2185F7",
            biologicalSex = "male", birthDate = "1994-01-01", heightCm = 178.0,
            activityLevel = "moderate", athleteMode = false, isPrimaryHcUser = true,
            createdAtMs = 1000L, updatedAtMs = 1000L,
        )
        repo.createOrUpdateProfile(primary)
        val report = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 32, 178.0),
            ScaleTier.CULT_BF01_4E, 71.0, 65, singleFreq50KhzOhm = 490.0,
        )
        val m = repo.commitMeasurementAtomic("acc-1", primary.id, "confirmed", null, report, 1_760_000_500_000L, 490.0, null, emptyList())

        fakeBridge.bodyCompFault = SimulatedSamsungHealthFault.ERR_9004_CONNECTION_FAIL
        fakeBridge.heartRateFault = SimulatedSamsungHealthFault.ERR_9007_PLATFORM_DISCONNECTED
        val failOutcome = gateway.syncMeasurement(m, primary, "Cult Smart Scale")
        assertThat(failOutcome.retryScheduled).isTrue()

        // Platform recovers before worker executes
        fakeBridge.bodyCompFault = SimulatedSamsungHealthFault.OK
        fakeBridge.heartRateFault = SimulatedSamsungHealthFault.OK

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
                    ): ListenableWorker =
                        SamsungHealthRetryWorker(appContext, workerParameters, db, gateway)
                },
            )
            .build()

        val result = worker.doWork()
        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        val rows = db.samsungHealthLedgerDao().getForMeasurement(m.id)
        assertThat(rows).hasSize(2)
        assertThat(rows.all { it.syncStatus == "synced" && it.errorCode == null && it.attemptCount >= 2 }).isTrue()
    }
}
