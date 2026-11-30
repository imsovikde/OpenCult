package org.opencult.scale.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.opencult.scale.core.database.entity.HealthConnectSyncLedgerEntity
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.RawBlePacketEntity
import org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.database.entity.SyncOutboxEntity

@Dao
interface HouseholdProfileDao {
    @Query("SELECT * FROM household_profiles WHERE deleted_at_ms IS NULL ORDER BY sort_order ASC, created_at_ms ASC")
    fun observeActiveProfiles(): Flow<List<HouseholdProfileEntity>>

    @Query("SELECT * FROM household_profiles WHERE deleted_at_ms IS NULL ORDER BY sort_order ASC, created_at_ms ASC")
    suspend fun getActiveProfiles(): List<HouseholdProfileEntity>

    @Query("SELECT COUNT(*) FROM household_profiles WHERE deleted_at_ms IS NULL")
    suspend fun countActiveProfiles(): Int

    @Query("SELECT * FROM household_profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): HouseholdProfileEntity?

    @Query("SELECT * FROM household_profiles WHERE account_id = :accountId AND deleted_at_ms IS NULL AND is_primary_hc_user = 1 AND id != :keepProfileId")
    suspend fun getOtherPrimaryProfiles(accountId: String, keepProfileId: String): List<HouseholdProfileEntity>

    @Query("SELECT * FROM household_profiles WHERE account_id = :accountId AND deleted_at_ms IS NULL AND is_primary_hc_user = 1")
    suspend fun getPrimaryProfiles(accountId: String): List<HouseholdProfileEntity>

    @Query("UPDATE household_profiles SET is_primary_hc_user = 0, updated_at_ms = :nowMs WHERE account_id = :accountId AND is_primary_hc_user = 1 AND id != :keepProfileId")
    suspend fun clearOtherPrimaryFlags(accountId: String, keepProfileId: String, nowMs: Long)

    @Query("UPDATE household_profiles SET is_primary_hc_user = CASE WHEN id = :profileId THEN 1 ELSE 0 END, updated_at_ms = :nowMs WHERE account_id = :accountId AND deleted_at_ms IS NULL")
    suspend fun setSinglePrimaryProfile(accountId: String, profileId: String, nowMs: Long)

    @Query("UPDATE household_profiles SET is_primary_hc_user = 0, updated_at_ms = :nowMs WHERE account_id = :accountId AND deleted_at_ms IS NULL")
    suspend fun clearAllPrimaryFlags(accountId: String, nowMs: Long)

    @Upsert
    suspend fun upsert(profile: HouseholdProfileEntity)

    @Query("UPDATE household_profiles SET deleted_at_ms = :deletedAtMs, updated_at_ms = :deletedAtMs WHERE id = :id")
    suspend fun softDelete(id: String, deletedAtMs: Long)

    @Query("SELECT * FROM household_profiles ORDER BY sort_order ASC, created_at_ms ASC")
    suspend fun getAllIncludingDeleted(): List<HouseholdProfileEntity>

    @Query("DELETE FROM household_profiles WHERE id = :id")
    suspend fun hardDeleteById(id: String)

    @Query("DELETE FROM household_profiles")
    suspend fun deleteAll()
}

@Dao
interface ScaleDeviceDao {
    @Query("SELECT * FROM scale_devices WHERE deleted_at_ms IS NULL ORDER BY last_seen_at_ms DESC, created_at_ms ASC")
    fun observeDevices(): Flow<List<ScaleDeviceEntity>>

    @Query("SELECT * FROM scale_devices WHERE deleted_at_ms IS NULL ORDER BY last_seen_at_ms DESC")
    suspend fun getDevices(): List<ScaleDeviceEntity>

    @Query("SELECT * FROM scale_devices WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ScaleDeviceEntity?

    @Query("SELECT * FROM scale_devices WHERE account_id = :accountId AND ble_mac_or_id = :mac LIMIT 1")
    suspend fun findByMac(accountId: String, mac: String): ScaleDeviceEntity?

    @Upsert
    suspend fun upsert(device: ScaleDeviceEntity)

    @Query("UPDATE scale_devices SET deleted_at_ms = :deletedAtMs, updated_at_ms = :deletedAtMs WHERE id = :id")
    suspend fun softDelete(id: String, deletedAtMs: Long)

    @Query("SELECT * FROM scale_devices ORDER BY created_at_ms ASC")
    suspend fun getAllIncludingDeleted(): List<ScaleDeviceEntity>

    @Query("DELETE FROM scale_devices")
    suspend fun deleteAll()
}

@Dao
interface MeasurementDao {
    @Query(
        "SELECT * FROM measurements " +
            "WHERE profile_id = :profileId AND deleted_at_ms IS NULL " +
            "ORDER BY measured_at_ms DESC",
    )
    fun observeByProfile(profileId: String): Flow<List<MeasurementEntity>>

    @Query(
        "SELECT * FROM measurements " +
            "WHERE profile_id = :profileId AND deleted_at_ms IS NULL " +
            "ORDER BY measured_at_ms DESC",
    )
    suspend fun getAllForProfile(profileId: String): List<MeasurementEntity>

    @Query(
        "SELECT * FROM measurements " +
            "WHERE deleted_at_ms IS NULL " +
            "ORDER BY measured_at_ms DESC",
    )
    suspend fun getAllActive(): List<MeasurementEntity>

    @Query(
        "SELECT * FROM measurements " +
            "WHERE profile_id = :profileId AND deleted_at_ms IS NULL " +
            "ORDER BY measured_at_ms DESC LIMIT :limit",
    )
    suspend fun getRecentForProfile(profileId: String, limit: Int = 30): List<MeasurementEntity>

    @Query(
        "SELECT * FROM measurements " +
            "WHERE profile_id = :profileId AND deleted_at_ms IS NULL AND assignment_state = 'confirmed' " +
            "ORDER BY measured_at_ms DESC LIMIT :limit",
    )
    suspend fun getRecentConfirmedForProfile(profileId: String, limit: Int = 5): List<MeasurementEntity>

    @Query("SELECT * FROM measurements WHERE deleted_at_ms IS NULL ORDER BY measured_at_ms DESC")
    fun observeAllActive(): Flow<List<MeasurementEntity>>

    @Query("SELECT * FROM measurements WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MeasurementEntity?

    @Query("SELECT DISTINCT local_date FROM measurements WHERE profile_id = :profileId AND deleted_at_ms IS NULL")
    fun observeActiveDatesForProfile(profileId: String): Flow<List<String>>

    @Query(
        "SELECT * FROM measurements WHERE deleted_at_ms IS NULL AND profile_id = :profileId " +
            "ORDER BY measured_at_ms DESC LIMIT 1",
    )
    suspend fun getLatestForProfile(profileId: String): MeasurementEntity?

    @Upsert
    suspend fun upsert(measurement: MeasurementEntity)

    @Query(
        "UPDATE measurements SET profile_id = :profileId, assignment_state = 'confirmed', " +
            "metrics_json = :metricsJson, provenance_json = :provenanceJson, " +
            "mutation_id = :mutationId, updated_at_ms = :updatedAtMs WHERE id = :id",
    )
    suspend fun updateReassignedProfileAndMetrics(
        id: String,
        profileId: String,
        metricsJson: String,
        provenanceJson: String,
        mutationId: String,
        updatedAtMs: Long,
    )

    @Query(
        "UPDATE measurements SET deleted_at_ms = :deletedAtMs, updated_at_ms = :deletedAtMs, mutation_id = :mutationId " +
            "WHERE id = :id",
    )
    suspend fun softDelete(id: String, mutationId: String, deletedAtMs: Long)

    @Query("UPDATE measurements SET account_id = :newAccountId WHERE account_id = 'local-guest'")
    suspend fun claimGuestMeasurements(newAccountId: String)

    @Query("UPDATE household_profiles SET account_id = :newAccountId WHERE account_id = 'local-guest'")
    suspend fun claimGuestProfiles(newAccountId: String)

    @Query("UPDATE scale_devices SET account_id = :newAccountId WHERE account_id = 'local-guest'")
    suspend fun claimGuestDevices(newAccountId: String)

    @Query("SELECT * FROM measurements ORDER BY measured_at_ms DESC")
    suspend fun getAllIncludingDeleted(): List<MeasurementEntity>

    @Query("DELETE FROM measurements")
    suspend fun deleteAll()
}

@Dao
interface RawBlePacketDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(packets: List<RawBlePacketEntity>)

    @Query("SELECT * FROM raw_ble_packets WHERE measurement_id = :measurementId ORDER BY seq_no ASC")
    suspend fun getForMeasurement(measurementId: String): List<RawBlePacketEntity>

    @Query("SELECT * FROM raw_ble_packets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RawBlePacketEntity?

    @Query("SELECT * FROM raw_ble_packets ORDER BY captured_at_ms DESC LIMIT :limit")
    fun observeLatest(limit: Int = 40): Flow<List<RawBlePacketEntity>>

    @Query(
        "SELECT COUNT(*) FROM raw_ble_packets p " +
            "INNER JOIN measurements m ON p.measurement_id = m.id " +
            "WHERE m.scale_device_id = :deviceId " +
            "AND UPPER(p.packet_type_hex) IN ('0XBE', '0XA3')",
    )
    suspend fun countPro8ePacketsForDevice(deviceId: String): Int

    @Query("SELECT * FROM raw_ble_packets ORDER BY captured_at_ms ASC, seq_no ASC")
    suspend fun getAll(): List<RawBlePacketEntity>

    @Query("DELETE FROM raw_ble_packets")
    suspend fun deleteAll()
}

@Dao
interface HealthConnectLedgerDao {
    @Query("SELECT * FROM health_connect_sync_ledger WHERE measurement_id = :measurementId")
    suspend fun getForMeasurement(measurementId: String): List<HealthConnectSyncLedgerEntity>

    @Query("SELECT * FROM health_connect_sync_ledger")
    suspend fun getAll(): List<HealthConnectSyncLedgerEntity>

    @Query("SELECT * FROM health_connect_sync_ledger ORDER BY updated_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<HealthConnectSyncLedgerEntity>>

    @Query("SELECT * FROM health_connect_sync_ledger WHERE sync_status IN ('pending', 'failed')")
    suspend fun getPendingOrFailed(): List<HealthConnectSyncLedgerEntity>

    @Query("SELECT * FROM health_connect_sync_ledger WHERE client_record_id = :clientRecordId LIMIT 1")
    suspend fun getByClientRecordId(clientRecordId: String): HealthConnectSyncLedgerEntity?

    @Upsert
    suspend fun upsertAll(entries: List<HealthConnectSyncLedgerEntity>)

    @Query("DELETE FROM health_connect_sync_ledger WHERE measurement_id = :measurementId")
    suspend fun deleteForMeasurement(measurementId: String)

    @Query("DELETE FROM health_connect_sync_ledger")
    suspend fun deleteAll()
}

@Dao
interface SamsungHealthLedgerDao {
    @Query("SELECT * FROM samsung_health_sync_ledger WHERE account_id = :accountId ORDER BY updated_at_ms DESC")
    suspend fun getForAccount(accountId: String): List<SamsungHealthSyncLedgerEntity>

    @Query("SELECT * FROM samsung_health_sync_ledger WHERE account_id = :accountId ORDER BY updated_at_ms DESC")
    fun observeForAccount(accountId: String): Flow<List<SamsungHealthSyncLedgerEntity>>

    @Query("SELECT * FROM samsung_health_sync_ledger ORDER BY updated_at_ms DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<SamsungHealthSyncLedgerEntity>>

    @Query("SELECT * FROM samsung_health_sync_ledger WHERE measurement_id = :measurementId")
    suspend fun getForMeasurement(measurementId: String): List<SamsungHealthSyncLedgerEntity>

    @Query("SELECT * FROM samsung_health_sync_ledger WHERE measurement_id = :measurementId ORDER BY updated_at_ms DESC")
    fun observeForMeasurement(measurementId: String): Flow<List<SamsungHealthSyncLedgerEntity>>

    @Query("SELECT * FROM samsung_health_sync_ledger WHERE client_data_id = :clientDataId LIMIT 1")
    suspend fun getByClientDataId(clientDataId: String): SamsungHealthSyncLedgerEntity?

    @Query("SELECT * FROM samsung_health_sync_ledger WHERE sync_status IN (:statuses) ORDER BY updated_at_ms ASC")
    suspend fun getByStatuses(statuses: List<String>): List<SamsungHealthSyncLedgerEntity>

    @Query("SELECT * FROM samsung_health_sync_ledger")
    suspend fun getAll(): List<SamsungHealthSyncLedgerEntity>

    @Upsert
    suspend fun upsert(entry: SamsungHealthSyncLedgerEntity)

    @Upsert
    suspend fun upsertAll(entries: List<SamsungHealthSyncLedgerEntity>)

    @Query("DELETE FROM samsung_health_sync_ledger WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM samsung_health_sync_ledger WHERE measurement_id = :measurementId")
    suspend fun deleteForMeasurement(measurementId: String)

    @Query("DELETE FROM samsung_health_sync_ledger")
    suspend fun deleteAll()
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT COUNT(*) FROM sync_outbox")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM sync_outbox ORDER BY created_at_ms ASC LIMIT :limit")
    suspend fun getReadyBatch(limit: Int = 50): List<SyncOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: SyncOutboxEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueAll(items: List<SyncOutboxEntity>)

    @Query("DELETE FROM sync_outbox WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query(
        "UPDATE sync_outbox SET attempt_count = attempt_count + 1, last_error = :error, " +
            "next_attempt_at_ms = :nextAttemptMs WHERE id = :id",
    )
    suspend fun markFailed(id: String, error: String, nextAttemptMs: Long)

    @Query("DELETE FROM sync_outbox")
    suspend fun deleteAll()
}
