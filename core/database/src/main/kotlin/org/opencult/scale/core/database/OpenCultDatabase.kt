package org.opencult.scale.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import org.opencult.scale.core.database.dao.HealthConnectLedgerDao
import org.opencult.scale.core.database.dao.HouseholdProfileDao
import org.opencult.scale.core.database.dao.MeasurementDao
import org.opencult.scale.core.database.dao.RawBlePacketDao
import org.opencult.scale.core.database.dao.SamsungHealthLedgerDao
import org.opencult.scale.core.database.dao.ScaleDeviceDao
import org.opencult.scale.core.database.dao.SyncOutboxDao
import org.opencult.scale.core.database.entity.HealthConnectSyncLedgerEntity
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.RawBlePacketEntity
import org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.database.entity.SyncOutboxEntity

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class CloudOutboxEnabled

@Database(
    entities = [
        HouseholdProfileEntity::class,
        ScaleDeviceEntity::class,
        MeasurementEntity::class,
        RawBlePacketEntity::class,
        HealthConnectSyncLedgerEntity::class,
        SamsungHealthSyncLedgerEntity::class,
        SyncOutboxEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class OpenCultDatabase : RoomDatabase() {
    abstract fun householdProfileDao(): HouseholdProfileDao
    abstract fun scaleDeviceDao(): ScaleDeviceDao
    abstract fun measurementDao(): MeasurementDao
    abstract fun rawBlePacketDao(): RawBlePacketDao
    abstract fun healthConnectLedgerDao(): HealthConnectLedgerDao
    abstract fun samsungHealthLedgerDao(): SamsungHealthLedgerDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `samsung_health_sync_ledger` (
                        `id` TEXT NOT NULL,
                        `account_id` TEXT NOT NULL,
                        `measurement_id` TEXT NOT NULL,
                        `shd_data_type` TEXT NOT NULL,
                        `client_data_id` TEXT NOT NULL,
                        `shd_uid` TEXT,
                        `scale_model_name` TEXT NOT NULL,
                        `provenance_mode` TEXT NOT NULL,
                        `synced_fields_json` TEXT NOT NULL,
                        `sync_status` TEXT NOT NULL,
                        `error_code` INTEGER,
                        `last_error` TEXT,
                        `attempt_count` INTEGER NOT NULL DEFAULT 0,
                        `synced_at_ms` INTEGER,
                        `updated_at_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_samsung_health_sync_ledger_account_id_client_data_id` " +
                        "ON `samsung_health_sync_ledger` (`account_id`, `client_data_id`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_samsung_health_sync_ledger_measurement_id` " +
                        "ON `samsung_health_sync_ledger` (`measurement_id`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_samsung_health_sync_ledger_sync_status_updated_at_ms` " +
                        "ON `samsung_health_sync_ledger` (`sync_status`, `updated_at_ms`)",
                )

                // Normalize any pre-existing multi-primary rows while preserving intentional zero-primary upgrades.
                val winnersByAccount = linkedMapOf<String, String>()
                db.query(
                    """
                    SELECT `account_id`, `id`
                    FROM `household_profiles`
                    WHERE `deleted_at_ms` IS NULL AND `is_primary_hc_user` = 1
                    ORDER BY `account_id` ASC, `updated_at_ms` DESC, `sort_order` ASC, `id` ASC
                    """.trimIndent(),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val accountId = cursor.getString(0)
                        val profileId = cursor.getString(1)
                        winnersByAccount.putIfAbsent(accountId, profileId)
                    }
                }
                for ((accountId, keepId) in winnersByAccount) {
                    db.execSQL(
                        """
                        UPDATE `household_profiles`
                        SET `is_primary_hc_user` = 0
                        WHERE `account_id` = ? AND `is_primary_hc_user` = 1 AND `id` != ?
                        """.trimIndent(),
                        arrayOf<Any>(accountId, keepId),
                    )
                }
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideOpenCultDatabase(@ApplicationContext context: Context): OpenCultDatabase =
        Room.databaseBuilder(context, OpenCultDatabase::class.java, "opencult.db")
            .addMigrations(OpenCultDatabase.MIGRATION_1_2)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()

    @Provides fun provideHouseholdProfileDao(db: OpenCultDatabase): HouseholdProfileDao = db.householdProfileDao()
    @Provides fun provideScaleDeviceDao(db: OpenCultDatabase): ScaleDeviceDao = db.scaleDeviceDao()
    @Provides fun provideMeasurementDao(db: OpenCultDatabase): MeasurementDao = db.measurementDao()
    @Provides fun provideRawBlePacketDao(db: OpenCultDatabase): RawBlePacketDao = db.rawBlePacketDao()
    @Provides fun provideHealthConnectLedgerDao(db: OpenCultDatabase): HealthConnectLedgerDao = db.healthConnectLedgerDao()
    @Provides fun provideSamsungHealthLedgerDao(db: OpenCultDatabase): SamsungHealthLedgerDao = db.samsungHealthLedgerDao()
    @Provides fun provideSyncOutboxDao(db: OpenCultDatabase): SyncOutboxDao = db.syncOutboxDao()

    @Provides
    @CloudOutboxEnabled
    fun provideCloudOutboxEnabled(): Boolean = false
}
