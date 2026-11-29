package org.opencult.scale.core.samsunghealth

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SamsungHealthCapabilityAndDedupTest {

    private lateinit var ctx: Context
    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository
    private lateinit var fakeBridge: FakeSamsungHealthPlatformBridge
    private lateinit var gateway: SamsungHealthGateway

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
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
    fun switching_standard_to_pro_updates_capability_scope_and_hides_pro_items_under_standard() = runTest {
        val stdSnap = gateway.inspectCapabilitySnapshot(ScaleCapabilityMode.STANDARD, "Souvik")
        assertThat(stdSnap.scaleModelName).isEqualTo("Cult Smart Scale")
        assertThat(stdSnap.consumerParameters.any { it.isProOnly }).isFalse()

        val proSnap = gateway.inspectCapabilitySnapshot(ScaleCapabilityMode.PRO, "Souvik")
        assertThat(proSnap.scaleModelName).isEqualTo("Cult Smart Scale Pro")
        assertThat(proSnap.consumerParameters.count { it.isProOnly }).isEqualTo(2)
    }

    @Test
    fun pull_changes_filters_self_app_echoes_dedups_against_hc_and_applies_tombstone_deletes() = runTest {
        val primary = HouseholdProfileEntity(
            id = "p1", accountId = "acc-1", displayName = "Primary", avatarColor = "#2185F7",
            biologicalSex = "male", birthDate = "1994-01-01", heightCm = 178.0,
            activityLevel = "moderate", athleteMode = false, isPrimaryHcUser = true,
            createdAtMs = 1000L, updatedAtMs = 1000L,
        )
        repo.createOrUpdateProfile(primary)

        val baseTime = 1_760_000_000_000L
        fakeBridge.nextChangesBatch = SamsungHealthChangesBatch(
            events = listOf(
                // 1. Self app echo -> MUST ignore
                SamsungHealthChangedEvent.Upsert(
                    SamsungHealthExternalBodyCompSample("uid-echo", sourceAppId = ctx.packageName, measuredAtMs = baseTime, weightKg = 74.0),
                ),
                // 2. External Watch/Scale within +-60s and +-0.05 kg of HC sample -> MUST deduplicate
                SamsungHealthChangedEvent.Upsert(
                    SamsungHealthExternalBodyCompSample("uid-dup", sourceAppId = "com.thirdparty.scale", measuredAtMs = baseTime + 20_000L, weightKg = 73.02),
                ),
                // 3. Unique external Samsung Health reading -> MUST import
                SamsungHealthChangedEvent.Upsert(
                    SamsungHealthExternalBodyCompSample("uid-keep", sourceAppId = "com.sec.android.app.shealth", measuredAtMs = baseTime + 600_000L, weightKg = 73.9),
                ),
            ),
            nextPageToken = "tok-2",
        )

        val (tok1, imported1) = gateway.pullExternalBodyCompositionChanges(
            accountId = "acc-1",
            sinceToken = null,
            hcSamplesForDedup = listOf(baseTime to 73.0),
        )!!
        assertThat(tok1).isEqualTo("tok-2")
        assertThat(imported1).isEqualTo(1)
        val importedId = OpenCultRepository.externalImportUuid("sh:uid-keep")
        val keptEntity = db.measurementDao().getById(importedId)!!
        assertThat(keptEntity.source).isEqualTo("samsung_health_import")
        assertThat(keptEntity.weightKg).isWithin(0.01).of(73.9)

        // Delete event from Samsung Health must soft-delete tombstone (INV-16)
        fakeBridge.nextChangesBatch = SamsungHealthChangesBatch(
            events = listOf(SamsungHealthChangedEvent.Delete("uid-keep")),
            nextPageToken = "tok-3",
        )
        gateway.pullExternalBodyCompositionChanges("acc-1", "tok-2")
        assertThat(db.measurementDao().getById(importedId)!!.deletedAtMs).isNotNull()
    }

    @Test
    fun recovery_signal_merger_picks_max_steps_richer_sleep_stages_and_deduplicates_workouts_by_iou() {
        val date = LocalDate.of(2026, 11, 29)
        val t0 = 1_760_000_000_000L
        val hc = RecoveryHealthContext(
            date = date,
            sleepDurationMinutes = 420,
            sleepStages = null,
            hrvRmssdMs = 64.0,
            restingHrBpm = 56,
            workoutsLast48h = listOf(
                RecoveryWorkoutSummary(t0, t0 + 40 * 60_000L, "Run", "", 40),
            ),
            hasExercisePermission = true,
        )
        val sh = SamsungHealthDailyRecoveryData(
            date = date,
            steps = 11_240L,
            sleepDurationMinutes = 435,
            sleepStages = RecoverySleepStageSummary(deepMinutes = 95, remMinutes = 85, lightMinutes = 235, awakeMinutes = 20),
            spo2Pct = 97.2,
            skinTempDeltaC = 35.8,
            energyScore = 88,
            workoutsLast48h = listOf(
                // Overlaps >= 0.65 IoU with HC workout -> merges into richer Samsung entry
                RecoveryWorkoutSummary(t0 + 60_000L, t0 + 42 * 60_000L, "Outdoor Run", "Running", 41),
                // Separate evening workout -> kept alongside
                RecoveryWorkoutSummary(t0 + 18_000_000L, t0 + 18_000_000L + 30 * 60_000L, "Mobility", "Stretching", 30),
            ),
            hasWorkoutHistoryAccess = true,
        )

        val merged = RecoverySignalMerger.merge(date, hcSteps = 9_400L, hcRecovery = hc, shData = sh)
        assertThat(merged.steps).isEqualTo(11_240L)
        assertThat(merged.sleepDurationMinutes).isEqualTo(435)
        assertThat(merged.sleepStages?.deepMinutes).isEqualTo(95)
        assertThat(merged.spo2Pct).isWithin(0.01).of(97.2)
        assertThat(merged.samsungEnergyScore).isEqualTo(88)
        assertThat(merged.workoutsLast48h).hasSize(2)
        assertThat(merged.workoutsLast48h.any { it.category == "Running" }).isTrue()
        assertThat(merged.workoutsLast48h.any { it.category == "Stretching" }).isTrue()
    }

    @Test
    fun err_access_control_2003_on_write_falls_back_to_read_only_consent_scopes() = runTest {
        val readOnlyBridge = object : SamsungHealthPlatformBridge by fakeBridge {
            override val isSdkBundled: Boolean = true
            override suspend fun requestPermissions(
                activity: android.app.Activity,
                permissions: Set<String>,
            ): Result<Set<String>> {
                if (permissions.any { it.endsWith(":WRITE") }) {
                    return Result.failure(SamsungHealthSdkException(2003, "ERR_ACCESS_CONTROL"))
                }
                return Result.success(permissions)
            }
        }
        val restrictedGateway = SamsungHealthGateway(ctx, db, repo, readOnlyBridge)
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).create().get()

        val result = restrictedGateway.requestPermissions(activity)
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrNull()).containsExactlyElementsIn(SamsungHealthCapabilityCoordinator.readOnlyConsentScopes)
        assertThat(restrictedGateway.consentState.value).isEqualTo(SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED)
        assertThat(restrictedGateway.lastErrorSpec.value?.code).isEqualTo(2003)
    }
}
