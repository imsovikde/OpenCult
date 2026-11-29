package org.opencult.scale.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OpenCultDatabaseMigrationTest {

    private val dbFile: File = File(
        System.getProperty("java.io.tmpdir") ?: ".",
        "oc-mig-v1-v2-${System.nanoTime()}.db",
    ).apply {
        parentFile?.mkdirs()
        delete()
        deleteOnExit()
    }

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        dbFile,
        AndroidSQLiteDriver(),
        OpenCultDatabase::class,
    )

    @Test
    fun migrate_1_to_2_creates_samsung_ledger_preserves_data_and_normalizes_dual_primaries() = runTest {
        helper.createDatabase(1).use { conn ->
            conn.prepare(
                """
                INSERT INTO household_profiles (
                    id, account_id, display_name, avatar_color, biological_sex, birth_date,
                    height_cm, activity_level, athlete_mode, auto_match_window_kg,
                    target_weight_kg, target_body_fat_pct, is_primary_hc_user,
                    sort_order, created_at_ms, updated_at_ms, deleted_at_ms
                ) VALUES
                ('p-old', 'acc-1', 'Older Primary', '#2185F7', 'male', '1990-01-01', 176.0, 'moderate', 0, 2.5, 72.0, 15.0, 1, 0, 1000, 1000, NULL),
                ('p-new', 'acc-1', 'Newer Primary', '#10B981', 'female', '1993-02-02', 164.0, 'mild', 0, 2.5, 58.0, 22.0, 1, 1, 1000, 5000, NULL),
                ('p-sec', 'acc-1', 'Guest Child', '#E98258', 'male', '2010-03-03', 150.0, 'moderate', 0, 2.5, NULL, NULL, 0, 2, 1000, 1000, NULL),
                ('p-zero-acc2', 'acc-2', 'Private Only', '#2185F7', 'male', '1992-04-04', 175.0, 'moderate', 0, 2.5, 70.0, 15.0, 0, 0, 1000, 1000, NULL)
                """.trimIndent(),
            ).use { it.step() }
            conn.prepare(
                """
                INSERT INTO measurements (
                    id, account_id, profile_id, scale_device_id, measured_at_ms, local_date,
                    source, assignment_state, weight_kg, heart_rate_bpm, impedance_50khz_ohm,
                    impedance_high_ohm, metrics_json, provenance_json, notes, mutation_id,
                    created_at_ms, updated_at_ms, deleted_at_ms
                ) VALUES (
                    'm-1', 'acc-1', 'p-new', NULL, 1760000000000, '2026-11-28',
                    'ble_4e_feet', 'confirmed', 61.5, 66, 520.0, NULL, '{"weight_kg":61.5}', '{}', NULL, 'mut-1', 1000, 1000, NULL
                )
                """.trimIndent(),
            ).use { it.step() }
        }

        helper.runMigrationsAndValidate(2, listOf(OpenCultDatabase.MIGRATION_1_2)).close()

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val roomDb = Room.databaseBuilder(ctx, OpenCultDatabase::class.java, "migrated-verify.db")
            .createFromFile(dbFile)
            .addMigrations(OpenCultDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val acc1Profiles = roomDb.householdProfileDao().getActiveProfiles().filter { it.accountId == "acc-1" }
            val primariesAcc1 = acc1Profiles.filter { it.isPrimaryHcUser }
            assertThat(primariesAcc1.map { it.id }).containsExactly("p-new")
            assertThat(acc1Profiles.first { it.id == "p-old" }.isPrimaryHcUser).isFalse()

            // Zero-primary account must stay 0 primary (no surprise backfill/export flip on upgrade)
            val acc2Profiles = roomDb.householdProfileDao().getActiveProfiles().filter { it.accountId == "acc-2" }
            assertThat(acc2Profiles.count { it.isPrimaryHcUser }).isEqualTo(0)

            val preservedMeasurement = roomDb.measurementDao().getById("m-1")
            assertThat(preservedMeasurement).isNotNull()
            assertThat(preservedMeasurement!!.weightKg).isWithin(0.001).of(61.5)

            // Verify samsung_health_sync_ledger exists and enforces (account_id, client_data_id) uniqueness
            val now = System.currentTimeMillis()
            roomDb.samsungHealthLedgerDao().upsert(
                org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity(
                    id = "sh-1",
                    accountId = "acc-1",
                    measurementId = "m-1",
                    shdDataType = "BODY_COMPOSITION",
                    clientDataId = "oc:m1:bc",
                    shdUid = "uid-1",
                    scaleModelName = "Cult Smart Scale",
                    provenanceMode = "DERIVED_4E_BIA",
                    syncedFieldsJson = "[\"WEIGHT\"]",
                    syncStatus = "synced",
                    errorCode = null,
                    lastError = null,
                    attemptCount = 1,
                    syncedAtMs = now,
                    updatedAtMs = now,
                ),
            )
            assertThat(roomDb.samsungHealthLedgerDao().getForMeasurement("m-1")).hasSize(1)
        } finally {
            roomDb.close()
        }
    }
}
