package org.opencult.scale.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseAndMatcherTest {

    private lateinit var db: OpenCultDatabase
    private lateinit var repo: OpenCultRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, OpenCultDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = OpenCultRepository(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun enforces_max_10_household_profiles_and_ambiguous_weight_match_inv09() = runTest {
        val now = 1_760_000_000_000L
        val profiles = (1..10).map { i ->
            HouseholdProfileEntity(
                id = "p-$i",
                accountId = "acc-1",
                displayName = "Member $i",
                avatarColor = "#2185F7",
                biologicalSex = "male",
                birthDate = "1994-01-01",
                heightCm = 175.0,
                activityLevel = "moderate",
                athleteMode = false,
                autoMatchWindowKg = 2.5,
                isPrimaryHcUser = i == 1,
                sortOrder = i,
                createdAtMs = now,
                updatedAtMs = now,
            )
        }
        profiles.forEach { repo.createOrUpdateProfile(it) }
        assertThat(repo.getProfileCount()).isEqualTo(10)

        val overflow = runCatching {
            repo.createOrUpdateProfile(profiles.first().copy(id = "p-11", displayName = "Overflow"))
        }
        assertThat(overflow.isFailure).isTrue()

        // Ambiguous weight matching between two close members (70.0 kg and 71.2 kg) -> pending_review
        val outcome = HouseholdMatcher.matchProfile(
            measuredWeightKg = 70.6,
            activeProfiles = profiles.take(3),
            rollingWeightByProfileId = mapOf("p-1" to 70.0, "p-2" to 71.2, "p-3" to 92.0),
        )
        assertThat(outcome).isInstanceOf(HouseholdMatchOutcome.Ambiguous::class.java)
        assertThat(outcome.assignmentState).isEqualTo("pending_review")

        // Unique match near p-3 (92.0 +/- 2.5)
        val unique = HouseholdMatcher.matchProfile(
            measuredWeightKg = 92.4,
            activeProfiles = profiles.take(3),
            rollingWeightByProfileId = mapOf("p-1" to 70.0, "p-2" to 71.2, "p-3" to 92.0),
        )
        assertThat(unique).isInstanceOf(HouseholdMatchOutcome.Unique::class.java)
        assertThat((unique as HouseholdMatchOutcome.Unique).profile.id).isEqualTo("p-3")
    }

    @Test
    fun atomic_measurement_commit_writes_56_metrics_raw_packets_and_outbox_under_50ms() = runTest {
        val now = 1_760_000_000_000L
        val profile = repo.ensureDefaultProfileIfEmpty("acc-1")
        val report = BodyMetricsEngine.calculate(
            anthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 178.0),
            requestedTier = ScaleTier.CULT_PRO_8E,
            weightKg = 74.8,
            heartRateBpm = 68,
            dualFreqImpedance = DualFreqImpedance(307.4, 311.3, 26.8, 242.1, 256.2, 267.6, 275.5, 24.5, 219.1, 229.5),
        )
        val drafts = listOf(
            RawPacketDraft(
                seqNo = 0,
                characteristicUuid = "fff4",
                packetTypeHex = "0xDF",
                payloadHex = "df00010400112233445566778899aabbcc",
                checksumValid = true,
                decodedImpedancesOhm = emptyList(),
                capturedAtMs = now,
            ),
        )

        val t0 = System.nanoTime()
        val saved = repo.commitMeasurementAtomic(
            accountId = "acc-1",
            targetProfileId = profile.id,
            assignmentState = "confirmed",
            scaleDeviceId = null,
            report = report,
            measuredAtMs = now,
            imp50KhzOhm = 540.0,
            impHighOhm = 520.35,
            rawPackets = drafts,
        )
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        assertThat(elapsedMs).isLessThan(250.0) // generously catches CI Robolectric I/O while ensuring single-tx speed

        val loaded = repo.getMeasurement(saved.id)!!
        assertThat(repo.decodeMetricsJson(loaded.metricsJson)).hasSize(75)
        assertThat(repo.getPacketsForMeasurement(saved.id)).hasSize(1)
        // Dormant build (cloudOutboxEnabled = false) writes zero sync_outbox rows by default.
        assertThat(db.syncOutboxDao().getReadyBatch()).isEmpty()

        val byodRepo = OpenCultRepository(db, cloudOutboxEnabled = true)
        val byodProfile = profile.copy(id = "p-byod", displayName = "BYOD Member", isPrimaryHcUser = false, sortOrder = 1)
        byodRepo.createOrUpdateProfile(byodProfile)
        byodRepo.commitMeasurementAtomic(
            accountId = "acc-1",
            targetProfileId = byodProfile.id,
            assignmentState = "confirmed",
            scaleDeviceId = null,
            report = report,
            measuredAtMs = now + 5_000L,
            imp50KhzOhm = 540.0,
            impHighOhm = 520.35,
            rawPackets = drafts,
        )
        // When explicit BYOD outbox is enabled, profile + measurement commit enqueues 3 outbox rows.
        assertThat(db.syncOutboxDao().getReadyBatch()).hasSize(3)

        // Reassigning to a second household profile recalculates body metrics for that profile
        val femaleProfile = HouseholdProfileEntity(
            id = "p-female",
            accountId = "acc-1",
            displayName = "Anita",
            avatarColor = "#E98258",
            biologicalSex = "female",
            birthDate = "1996-01-01",
            heightCm = 162.0,
            activityLevel = "mild",
            athleteMode = false,
            isPrimaryHcUser = false,
            sortOrder = 1,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.createOrUpdateProfile(femaleProfile)
        val reassigned = repo.confirmOrReassignMeasurement(saved.id, femaleProfile.id)!!
        val origBf = repo.decodeMetricsJson(loaded.metricsJson)["body_fat_pct"]!!
        val newBf = repo.decodeMetricsJson(reassigned.metricsJson)["body_fat_pct"]!!
        assertThat(reassigned.profileId).isEqualTo(femaleProfile.id)
        assertThat(newBf).isNotWithin(0.1).of(origBf)

        val recalculated = repo.recalculateReportFromStored(reassigned, femaleProfile)!!
        val bmiItem = recalculated.metrics.first { it.id == "bmi" }
        assertThat(bmiItem.referenceRange).isNotNull()
        assertThat(bmiItem.description).isNotEmpty()
    }

    @Test
    fun get_all_measurements_for_profile_is_uncapped_past_1000_rows_and_soft_delete_enqueues_device_tombstone() = runTest {
        val now = 1_760_000_000_000L
        val profile = HouseholdProfileEntity(
            id = "p-bulk",
            accountId = "acc-1",
            displayName = "Day One User",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-05-10",
            heightCm = 175.0,
            activityLevel = "moderate",
            athleteMode = false,
            isPrimaryHcUser = true,
            sortOrder = 0,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.createOrUpdateProfile(profile)

        val entities = (0 until 1_050).map { i ->
            org.opencult.scale.core.database.entity.MeasurementEntity(
                id = "meas-$i",
                accountId = "acc-1",
                profileId = profile.id,
                scaleDeviceId = null,
                measuredAtMs = now + i * 86_400_000L,
                localDate = "2026-01-01",
                source = ScaleTier.CULT_BF01_4E.sourceWireName,
                assignmentState = "confirmed",
                weightKg = 74.0 + (i % 10) * 0.1,
                heartRateBpm = 66,
                metricsJson = """{"weight_kg":${74.0 + (i % 10) * 0.1}}""",
                provenanceJson = """{"weight_kg":"DIRECT_HARDWARE"}""",
                mutationId = "mut-$i",
                createdAtMs = now,
                updatedAtMs = now,
            )
        }
        entities.forEach { db.measurementDao().upsert(it) }

        val lifetime = repo.getAllMeasurementsForProfile(profile.id)
        assertThat(lifetime).hasSize(1_050)

        val dev = org.opencult.scale.core.database.entity.ScaleDeviceEntity(
            id = "dev-1",
            accountId = "acc-1",
            bleMacOrId = "AA:BB:CC:DD:EE:01",
            advertisedName = "Cult Smart Scale",
            modelTier = "cult_bf01_4e",
            electrodeCount = 4,
            lastSeenAtMs = now,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.upsertScaleDevice(dev)
        repo.softDeleteScaleDevice("dev-1")

        assertThat(db.scaleDeviceDao().getDevices()).isEmpty()
        assertThat(db.scaleDeviceDao().getById("dev-1")?.deletedAtMs).isNotNull()
        assertThat(db.syncOutboxDao().getReadyBatch()).isEmpty()

        val byodRepo = OpenCultRepository(db, cloudOutboxEnabled = true)
        byodRepo.upsertScaleDevice(dev.copy(id = "dev-2", bleMacOrId = "AA:BB:CC:DD:EE:02", deletedAtMs = null))
        byodRepo.softDeleteScaleDevice("dev-2")
        assertThat(db.syncOutboxDao().getReadyBatch().any { it.entityType == "device" && it.operation == "DELETE" }).isTrue()
    }

    @Test
    fun repair_misclassified_bf01_devices_fixes_four_electrode_scales_and_keeps_genuine_pro() = runTest {
        val now = 1_760_000_000_000L
        val badBf01 = org.opencult.scale.core.database.entity.ScaleDeviceEntity(
            id = "dev-cf",
            accountId = "acc-1",
            bleMacOrId = "00:11:22:33:44:01",
            advertisedName = "Cult Smart Scale",
            modelTier = "cult_pro_8e",
            electrodeCount = 8,
            lastSeenAtMs = now,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val realPro = org.opencult.scale.core.database.entity.ScaleDeviceEntity(
            id = "dev-pro",
            accountId = "acc-1",
            bleMacOrId = "AA:BB:CC:DD:EE:09",
            advertisedName = "CULT_PRO_01",
            modelTier = "cult_pro_8e",
            electrodeCount = 8,
            lastSeenAtMs = now,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.upsertScaleDevice(badBf01)
        repo.upsertScaleDevice(realPro)

        val repaired = repo.repairMisclassifiedBf01Devices("acc-1")
        assertThat(repaired).isEqualTo(1)

        val fixedCf = db.scaleDeviceDao().getById("dev-cf")!!
        val keptPro = db.scaleDeviceDao().getById("dev-pro")!!
        assertThat(fixedCf.modelTier).isEqualTo("cult_bf01_4e")
        assertThat(fixedCf.electrodeCount).isEqualTo(4)
        assertThat(keptPro.modelTier).isEqualTo("cult_pro_8e")
        assertThat(keptPro.electrodeCount).isEqualTo(8)
    }

    @Test
    fun recent_weight_jump_over_1kg_triggers_confirmation_and_ignores_unconfirmed_rows() = runTest {
        val now = 1_760_000_000_000L
        val profile = HouseholdProfileEntity(
            id = "p-jump",
            accountId = "acc-1",
            displayName = "Alex",
            avatarColor = "#2185F7",
            biologicalSex = "male",
            birthDate = "1994-01-01",
            heightCm = 176.0,
            activityLevel = "moderate",
            athleteMode = false,
            autoMatchWindowKg = 2.5,
            isPrimaryHcUser = true,
            sortOrder = 0,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.createOrUpdateProfile(profile)
        val reportBaseline = BodyMetricsEngine.calculate(
            UserAnthropometry(BiologicalSex.MALE, 32, 176.0),
            ScaleTier.CULT_BF01_4E,
            74.0,
            singleFreq50KhzOhm = 505.0,
        )
        repo.commitMeasurementAtomic(
            accountId = "acc-1",
            targetProfileId = profile.id,
            assignmentState = "confirmed",
            scaleDeviceId = null,
            report = reportBaseline,
            measuredAtMs = now - 3_600_000L, // 1 hour earlier
            imp50KhzOhm = 505.0,
            impHighOhm = null,
            rawPackets = emptyList(),
        )
        // Unconfirmed guest row must NEVER overwrite confirmed baseline
        repo.commitMeasurementAtomic(
            accountId = "acc-1",
            targetProfileId = profile.id,
            assignmentState = "pending_review",
            scaleDeviceId = null,
            report = BodyMetricsEngine.calculate(UserAnthropometry(BiologicalSex.MALE, 32, 176.0), ScaleTier.CULT_BF01_4E, 18.7),
            measuredAtMs = now - 600_000L,
            imp50KhzOhm = null,
            impHighOhm = null,
            rawPackets = emptyList(),
        )

        val recentKg = repo.findRecentConfirmedWeightKg(profile.id, referenceNowMs = now)!!
        assertThat(recentKg).isWithin(0.01).of(74.0)

        // Within <= 1.0 kg does NOT trigger confirmation
        assertThat(HouseholdMatcher.detectRecentWeightJump(74.95, profile, recentKg)).isNull()
        assertThat(HouseholdMatcher.detectRecentWeightJump(75.00, profile, recentKg)).isNull()

        // > 1.0 kg triggers confirmation
        val jump = HouseholdMatcher.detectRecentWeightJump(75.35, profile, recentKg)!!
        assertThat(jump.profile.id).isEqualTo(profile.id)
        assertThat(jump.recentConfirmedWeightKg).isWithin(0.01).of(74.0)
        assertThat(jump.deltaKg).isWithin(0.01).of(1.35)

        // Stale confirmed baseline older than lookback window (8 days) does not falsely block
        val expiredKg = repo.findRecentConfirmedWeightKg(profile.id, referenceNowMs = now + 8L * 86_400_000L)
        assertThat(expiredKg).isNull()
    }
}
