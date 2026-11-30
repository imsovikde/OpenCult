package org.opencult.scale.core.sync

import android.app.Activity
import android.content.Context
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.records.Record
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.DualFreqImpedance
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.healthconnect.DailyHealthContext
import org.opencult.scale.core.healthconnect.ExternalChangesBatch
import org.opencult.scale.core.healthconnect.HealthConnectAvailability
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.HealthConnectPlatformClient
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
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
import java.time.LocalDate
import kotlin.reflect.KClass

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrimaryIsolationCoordinatorTest {

    private lateinit var ctx: Context
    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository
    private lateinit var vault: SecureVault
    private lateinit var syncEngine: SupabaseSyncEngine
    private lateinit var activeSession: ActiveMemberSession
    private lateinit var hcFake: TrackingHcClient
    private lateinit var shFake: TrackingShBridge
    private lateinit var hcGateway: HealthConnectGateway
    private lateinit var shGateway: SamsungHealthGateway
    private lateinit var coordinator: WeighInCommitCoordinator

    private class TrackingHcClient : HealthConnectPlatformClient {
        val insertedRecords = mutableListOf<Record>()
        val deletedClientIds = mutableListOf<String>()

        override fun getAvailability() = HealthConnectAvailability.AVAILABLE
        override fun isFeatureAvailable(feature: Int) = feature != HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY
        override suspend fun getGrantedPermissions() = HealthConnectGateway.ALL_PERMISSIONS
        override suspend fun insertRecords(records: List<Record>): List<String> {
            insertedRecords += records
            return records.indices.map { "hc-uid-${insertedRecords.size}-$it" }
        }
        override suspend fun deleteRecordsByClientId(recordType: KClass<out Record>, clientIds: List<String>) {
            deletedClientIds += clientIds
        }
        override suspend fun readDailyContext(date: LocalDate, includeRestingHr: Boolean) =
            DailyHealthContext(date, 7000L, 420L, 1950)
        override suspend fun readRecoveryContext(date: LocalDate, lookbackDays: Int, includeRestingHr: Boolean) =
            RecoveryHealthContext(date, sleepStages = RecoverySleepStageSummary(80, 80, 240, 20))
        override suspend fun getWeightChangesToken() = "hc-tok-1"
        override suspend fun fetchExternalWeightChanges(token: String, selfPackageName: String) =
            ExternalChangesBatch("hc-tok-2", emptyList(), emptyList())
    }

    private class TrackingShBridge : SamsungHealthPlatformBridge {
        override val isSdkBundled: Boolean = true
        val insertedBodyCompPayloads = mutableListOf<SamsungHealthOutboundPayload>()
        val insertedHeartRatePayloads = mutableListOf<SamsungHealthOutboundPayload>()
        val deletedClientDataIds = mutableListOf<String>()
        val deletedUids = mutableListOf<String>()

        override suspend fun checkPlatformAndConsent(context: Context) = SamsungHealthBridgeState(
            sdkBundled = true,
            platformStatus = SamsungHealthPlatformStatus.AVAILABLE,
            consentState = SamsungHealthConsentState.CONNECTED,
            grantedPermissions = SamsungHealthCapabilityCoordinator.coreConsentScopes,
        )

        override suspend fun requestPermissions(activity: Activity, permissions: Set<String>) =
            Result.success(SamsungHealthCapabilityCoordinator.coreConsentScopes)

        override suspend fun resolvePlatformError(activity: Activity, errorCode: Int) = Result.success(Unit)

        override suspend fun registerScaleDevice(context: Context, scaleModelName: String, deviceSeed: String) =
            Result.success("sh-dev-1")

        override suspend fun insertBodyComposition(
            context: Context,
            payload: SamsungHealthOutboundPayload,
            registeredDeviceId: String?,
        ): Result<String> {
            insertedBodyCompPayloads += payload
            return Result.success("shd-bc-${insertedBodyCompPayloads.size}")
        }

        override suspend fun insertHeartRate(
            context: Context,
            payload: SamsungHealthOutboundPayload,
            registeredDeviceId: String?,
        ): Result<String> {
            insertedHeartRatePayloads += payload
            return Result.success("shd-hr-${insertedHeartRatePayloads.size}")
        }

        override suspend fun deleteSyncedRecords(
            context: Context,
            clientDataIds: List<String>,
            shdUids: List<String>,
        ): Result<Unit> {
            deletedClientDataIds += clientDataIds
            deletedUids += shdUids
            return Result.success(Unit)
        }

        override suspend fun readDailyAndRecovery(context: Context, date: LocalDate) =
            Result.success(SamsungHealthDailyRecoveryData(date = date, steps = 8200L))

        override suspend fun readUserProfile(context: Context): Result<SamsungHealthUserProfileSeed?> =
            Result.success(null)

        override suspend fun pullBodyCompositionChanges(
            context: Context,
            sinceToken: String?,
            selfPackageName: String,
        ) = Result.success(SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>(emptyList(), "sh-tok-1"))
    }

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
        db = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java).allowMainThreadQueries().build()
        repo = OpenCultRepository(db)
        vault = SecureVault(ctx)
        syncEngine = SupabaseSyncEngine(
            context = ctx,
            config = SupabaseConfig(url = "", anonKey = ""),
            vault = vault,
            db = db,
            repository = repo,
        )
        activeSession = ActiveMemberSession(vault).apply {
            setMemberLockEnabled(false)
        }
        hcFake = TrackingHcClient()
        shFake = TrackingShBridge()
        hcGateway = HealthConnectGateway(ctx, hcFake, db, repo)
        shGateway = SamsungHealthGateway(ctx, db, repo, shFake)
        coordinator = WeighInCommitCoordinator(repo, db, hcGateway, shGateway, syncEngine, activeSession)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun profile(id: String, name: String, primary: Boolean, sortOrder: Int) = HouseholdProfileEntity(
        id = id,
        accountId = SupabaseSyncEngine.GUEST_ACCOUNT_ID,
        displayName = name,
        avatarColor = "#2185F7",
        biologicalSex = "male",
        birthDate = "1994-05-01",
        heightCm = 177.0,
        activityLevel = "moderate",
        athleteMode = false,
        isPrimaryHcUser = primary,
        sortOrder = sortOrder,
        createdAtMs = 1000L,
        updatedAtMs = 1000L,
    )

    private fun sampleProReport(weightKg: Double = 74.8) = BodyMetricsEngine.calculate(
        anthropometry = UserAnthropometry(BiologicalSex.MALE, 32, 177.0, targetWeightKg = 72.0),
        requestedTier = ScaleTier.CULT_PRO_8E,
        weightKg = weightKg,
        heartRateBpm = 64,
        dualFreqImpedance = DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
    )

    @Test
    fun unbaselined_ambiguous_weigh_in_marks_pending_review_with_zero_external_writes() = runTest {
        val primary = profile("p-primary", "Alex", primary = true, sortOrder = 0)
        val secondary = profile("p-secondary", "Sam", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)

        val result = coordinator.commitWeighIn(
            WeighInCommitInput(
                deviceName = "Cult Smart Scale Pro",
                deviceMac = "AA:BB:CC:DD:EE:01",
                detectedTier = ScaleTier.CULT_PRO_8E,
                batteryPct = 90,
                report = sampleProReport(74.8),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-ambig-1",
            ),
        )

        assertThat(result.isAmbiguous).isTrue()
        assertThat(result.hcWrittenRecords).isEqualTo(0)
        assertThat(result.shWrittenRecords).isEqualTo(0)
        assertThat(hcFake.insertedRecords).isEmpty()
        assertThat(shFake.insertedBodyCompPayloads).isEmpty()
        assertThat(shFake.insertedHeartRatePayloads).isEmpty()
        assertThat(repo.getMeasurement(result.measurementId)?.assignmentState).isEqualTo("pending_review")
    }

    @Test
    fun secondary_confirmed_weigh_in_saves_to_room_and_supabase_outbox_with_zero_hc_or_sh_writes() = runTest {
        val primary = profile("p-primary", "Alex", primary = true, sortOrder = 0)
        val secondary = profile("p-secondary", "Sam", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)
        activeSession.selectActiveProfile(secondary.id)

        val result = coordinator.commitWeighIn(
            input = WeighInCommitInput(
                deviceName = "Cult Smart Scale Pro",
                deviceMac = "AA:BB:CC:DD:EE:02",
                detectedTier = ScaleTier.CULT_PRO_8E,
                batteryPct = 88,
                report = sampleProReport(68.4),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-sec-1",
            ),
            overrideProfileId = secondary.id,
        )

        assertThat(result.isAmbiguous).isFalse()
        assertThat(result.assignedProfileName).isEqualTo("Sam")
        assertThat(result.hcWrittenRecords).isEqualTo(0)
        assertThat(result.shWrittenRecords).isEqualTo(0)
        assertThat(hcFake.insertedRecords).isEmpty()
        assertThat(shFake.insertedBodyCompPayloads).isEmpty()
        assertThat(shFake.insertedHeartRatePayloads).isEmpty()
        assertThat(repo.getMeasurement(result.measurementId)?.profileId).isEqualTo(secondary.id)
        assertThat(db.samsungHealthLedgerDao().getForMeasurement(result.measurementId)).isEmpty()
        assertThat(db.healthConnectLedgerDao().getForMeasurement(result.measurementId)).isEmpty()
        // Dormant local-first default leaves sync_outbox empty until a BYOD endpoint is attached.
        assertThat(db.syncOutboxDao().getReadyBatch()).isEmpty()

        val byodRepo = OpenCultRepository(db, cloudOutboxEnabled = true)
        val byodCoordinator = WeighInCommitCoordinator(byodRepo, db, hcGateway, shGateway, syncEngine, activeSession)
        byodCoordinator.commitWeighIn(
            input = WeighInCommitInput(
                deviceName = "Cult Smart Scale Pro",
                deviceMac = "AA:BB:CC:DD:EE:02",
                detectedTier = ScaleTier.CULT_PRO_8E,
                batteryPct = 88,
                report = sampleProReport(68.2),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-sec-byod-1",
            ),
            overrideProfileId = secondary.id,
        )
        assertThat(db.syncOutboxDao().getReadyBatch()).isNotEmpty()
    }

    @Test
    fun primary_confirmed_weigh_in_writes_automatically_to_room_hc_and_samsung_health_and_reassign_cleans_up() = runTest {
        val primary = profile("p-primary", "Alex", primary = true, sortOrder = 0)
        val secondary = profile("p-secondary", "Sam", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)

        val result = coordinator.commitWeighIn(
            input = WeighInCommitInput(
                deviceName = "Cult Smart Scale Pro",
                deviceMac = "AA:BB:CC:DD:EE:03",
                detectedTier = ScaleTier.CULT_PRO_8E,
                batteryPct = 95,
                report = sampleProReport(75.2),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-pri-1",
            ),
            overrideProfileId = primary.id,
        )

        assertThat(result.isAmbiguous).isFalse()
        assertThat(result.hcWrittenRecords).isGreaterThan(0)
        assertThat(result.shWrittenRecords).isEqualTo(2)
        assertThat(shFake.insertedBodyCompPayloads).hasSize(1)
        assertThat(shFake.insertedHeartRatePayloads).hasSize(1)
        assertThat(db.samsungHealthLedgerDao().getForMeasurement(result.measurementId)).hasSize(2)

        // Reassigning from Primary -> Secondary deletes both Health Connect and Samsung Health records cleanly.
        coordinator.resolveAmbiguousMember(result.measurementId, secondary.id)
        assertThat(hcFake.deletedClientIds).isNotEmpty()
        assertThat(shFake.deletedClientDataIds).hasSize(2)
        assertThat(db.samsungHealthLedgerDao().getForMeasurement(result.measurementId).all { it.syncStatus == "deleted" }).isTrue()
        assertThat(db.healthConnectLedgerDao().getForMeasurement(result.measurementId).all { it.syncStatus == "deleted" }).isTrue()
        val hcWritesAfterSecondary = hcFake.insertedRecords.size
        val shWritesAfterSecondary = shFake.insertedBodyCompPayloads.size

        // Reassigning back Secondary -> Primary writes cleanly to both external stores again.
        coordinator.resolveAmbiguousMember(result.measurementId, primary.id)
        assertThat(hcFake.insertedRecords.size).isGreaterThan(hcWritesAfterSecondary)
        assertThat(shFake.insertedBodyCompPayloads.size).isGreaterThan(shWritesAfterSecondary)
        assertThat(db.samsungHealthLedgerDao().getForMeasurement(result.measurementId).filter { it.syncStatus == "synced" }).hasSize(2)
    }

    @Test
    fun cloud_pull_with_multiple_remote_primaries_normalizes_to_single_primary_profile() = runTest {
        val accountId = "22222222-2222-2222-2222-222222222222"
        val dualProfilesJson = """
            [
              {
                "id": "p-remote-1",
                "account_id": "$accountId",
                "display_name": "Older Primary",
                "avatar_color": "#2185F7",
                "biological_sex": "male",
                "birth_date": "1992-01-01",
                "height_cm": 176.0,
                "activity_level": "moderate",
                "athlete_mode": false,
                "auto_match_window_kg": 2.5,
                "target_weight_kg": 72.0,
                "target_body_fat_pct": 16.0,
                "is_primary_hc_user": true,
                "sort_order": 0,
                "created_at": "2026-01-01T00:00:00Z",
                "updated_at": "2026-01-01T00:00:00Z",
                "deleted_at": null
              },
              {
                "id": "p-remote-2",
                "account_id": "$accountId",
                "display_name": "Latest Primary",
                "avatar_color": "#10B981",
                "biological_sex": "female",
                "birth_date": "1995-03-10",
                "height_cm": 165.0,
                "activity_level": "moderate",
                "athlete_mode": false,
                "auto_match_window_kg": 2.5,
                "target_weight_kg": 58.0,
                "target_body_fat_pct": 21.0,
                "is_primary_hc_user": true,
                "sort_order": 1,
                "created_at": "2026-01-01T00:00:00Z",
                "updated_at": "2026-11-28T12:00:00Z",
                "deleted_at": null
              }
            ]
        """.trimIndent()

        val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/verify") -> respond(
                    content = """
                        {
                          "access_token": "jwt-access-2",
                          "token_type": "bearer",
                          "expires_in": 3600,
                          "refresh_token": "jwt-refresh-2",
                          "user": {"id":"$accountId","aud":"authenticated","email":"primary@proton.me"}
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = jsonHeaders,
                )
                path.endsWith("/household_profiles") -> {
                    val range = request.headers["Range"] ?: ""
                    val body = if (range.startsWith("items=0-") || range.isBlank()) dualProfilesJson else "[]"
                    respond(content = body, status = HttpStatusCode.OK, headers = jsonHeaders)
                }
                else -> respond(content = "[]", status = HttpStatusCode.OK, headers = jsonHeaders)
            }
        }

        val remoteEngine = SupabaseSyncEngine(
            context = ctx,
            config = SupabaseConfig("https://mock.supabase.co", "public-anon-key", ""),
            vault = vault,
            db = db,
            repository = repo,
        ).apply {
            testHttpEngine = mockEngine
            autoSyncOnAuth = false
        }

        assertThat(remoteEngine.verifyEmailSignupOtp("primary@proton.me", "123456").isSuccess).isTrue()
        remoteEngine.pullRemoteChanges().getOrThrow()

        val primaries = db.householdProfileDao().getActiveProfiles().filter { it.isPrimaryHcUser }
        assertThat(primaries.map { it.id }).containsExactly("p-remote-2")
    }

    @Test
    fun concurrent_commits_with_same_session_id_write_once_and_preserve_bf01_tier() = runTest {
        val primary = profile("p-primary", "Alex", primary = true, sortOrder = 0)
        repo.createOrUpdateProfile(primary)
        activeSession.selectActiveProfile(primary.id)
        repo.upsertScaleDevice(
            org.opencult.scale.core.database.entity.ScaleDeviceEntity(
                id = "00:11:22:33:44:01",
                accountId = SupabaseSyncEngine.GUEST_ACCOUNT_ID,
                bleMacOrId = "00:11:22:33:44:01",
                advertisedName = "Cult Smart Scale",
                modelTier = "cult_bf01_4e",
                electrodeCount = 4,
                lastSeenAtMs = 1_000L,
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L,
            ),
        )

        val feetOnlyReport = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.MALE, 32, 177.0),
            requestedTier = ScaleTier.CULT_PRO_FEET_ONLY,
            weightKg = 74.6,
            heartRateBpm = 68,
            singleFreq50KhzOhm = 538.0,
        )
        val sessionId = "session-uuid-cf-001"
        val input = WeighInCommitInput(
            deviceName = "Cult Smart Scale",
            deviceMac = "00:11:22:33:44:01",
            detectedTier = ScaleTier.CULT_PRO_FEET_ONLY,
            batteryPct = 92,
            report = feetOnlyReport,
            rawPackets = emptyList(),
            sessionFingerprint = sessionId,
        )

        val (first, second) = coroutineScope {
            val d1 = async { coordinator.commitWeighIn(input) }
            val d2 = async { coordinator.commitWeighIn(input) }
            d1.await() to d2.await()
        }
        coordinator.clearSessionDedup()
        val thirdAfterClear = coordinator.commitWeighIn(input)

        assertThat(first.measurementId).isEqualTo(second.measurementId)
        assertThat(thirdAfterClear.measurementId).isEqualTo(first.measurementId)
        assertThat(repo.getAllMeasurementsForProfile(primary.id)).hasSize(1)

        val device = db.scaleDeviceDao().getById("00:11:22:33:44:01")!!
        assertThat(device.modelTier).isEqualTo("cult_bf01_4e")
        assertThat(device.electrodeCount).isEqualTo(4)
    }

    @Test
    fun recent_weight_jump_over_1kg_pauses_in_pending_review_until_confirmed_and_allows_small_delta() = runTest {
        val primary = profile("p-primary", "Alex", primary = true, sortOrder = 0)
        val secondary = profile("p-secondary", "Sam", primary = false, sortOrder = 1)
        repo.createOrUpdateProfile(primary)
        repo.createOrUpdateProfile(secondary)
        activeSession.selectActiveProfile(primary.id)
        activeSession.setMemberLockEnabled(true)

        // 1. Seed initial confirmed reading at 74.8 kg
        val seedResult = coordinator.commitWeighIn(
            input = WeighInCommitInput(
                deviceName = "Cult Smart Scale",
                deviceMac = "AA:BB:CC:DD:EE:10",
                detectedTier = ScaleTier.CULT_BF01_4E,
                batteryPct = 95,
                report = BodyMetricsEngine.calculate(
                    anthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 178.0),
                    requestedTier = ScaleTier.CULT_BF01_4E,
                    weightKg = 74.8,
                    singleFreq50KhzOhm = 505.0,
                ),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-jump-seed",
            ),
            overrideProfileId = primary.id,
        )
        assertThat(seedResult.isAmbiguous).isFalse()
        val hcBaselineWrites = hcFake.insertedRecords.size
        val shBaselineWrites = shFake.insertedBodyCompPayloads.size

        // 2. Weight change within <= 1.0 kg (75.5 kg -> +0.7 kg) confirms immediately
        val normalDeltaResult = coordinator.commitWeighIn(
            input = WeighInCommitInput(
                deviceName = "Cult Smart Scale",
                deviceMac = "AA:BB:CC:DD:EE:10",
                detectedTier = ScaleTier.CULT_BF01_4E,
                batteryPct = 95,
                report = BodyMetricsEngine.calculate(
                    anthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 178.0),
                    requestedTier = ScaleTier.CULT_BF01_4E,
                    weightKg = 75.5,
                    singleFreq50KhzOhm = 502.0,
                ),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-jump-small",
            ),
        )
        assertThat(normalDeltaResult.isAmbiguous).isFalse()
        assertThat(normalDeltaResult.weightJumpConfirmationRequired).isFalse()
        assertThat(hcFake.insertedRecords.size).isGreaterThan(hcBaselineWrites)
        assertThat(shFake.insertedBodyCompPayloads.size).isGreaterThan(shBaselineWrites)

        val hcBeforeJump = hcFake.insertedRecords.size
        val shBeforeJump = shFake.insertedBodyCompPayloads.size

        // 3. Sudden > 1.0 kg jump (77.1 kg -> +1.6 kg over 75.5 kg) pauses EVEN with Member Lock active
        val jumpResult = coordinator.commitWeighIn(
            input = WeighInCommitInput(
                deviceName = "Cult Smart Scale",
                deviceMac = "AA:BB:CC:DD:EE:10",
                detectedTier = ScaleTier.CULT_BF01_4E,
                batteryPct = 95,
                report = BodyMetricsEngine.calculate(
                    anthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 178.0),
                    requestedTier = ScaleTier.CULT_BF01_4E,
                    weightKg = 77.1,
                    singleFreq50KhzOhm = 495.0,
                ),
                rawPackets = emptyList(),
                sessionFingerprint = "fp-jump-big",
            ),
        )
        assertThat(jumpResult.isAmbiguous).isTrue()
        assertThat(jumpResult.weightJumpConfirmationRequired).isTrue()
        assertThat(jumpResult.proposedProfileName).isEqualTo("Alex")
        assertThat(jumpResult.previousConfirmedWeightKg).isWithin(0.01).of(75.5)
        assertThat(jumpResult.weightDeltaKg).isWithin(0.01).of(1.6)
        assertThat(jumpResult.hcWrittenRecords).isEqualTo(0)
        assertThat(jumpResult.shWrittenRecords).isEqualTo(0)
        assertThat(hcFake.insertedRecords.size).isEqualTo(hcBeforeJump)
        assertThat(shFake.insertedBodyCompPayloads.size).isEqualTo(shBeforeJump)
        assertThat(repo.getMeasurement(jumpResult.measurementId)?.assignmentState).isEqualTo("pending_review")

        // 4. Confirming explicitly ("Yes, this is Alex") releases to Health Connect & Samsung Health
        coordinator.resolveAmbiguousMember(jumpResult.measurementId, primary.id)
        assertThat(repo.getMeasurement(jumpResult.measurementId)?.assignmentState).isEqualTo("confirmed")
        assertThat(hcFake.insertedRecords.size).isGreaterThan(hcBeforeJump)
        assertThat(shFake.insertedBodyCompPayloads.size).isGreaterThan(shBeforeJump)
    }
}
