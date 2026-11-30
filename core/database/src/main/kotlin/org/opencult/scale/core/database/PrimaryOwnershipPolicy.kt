package org.opencult.scale.core.database

import androidx.room.withTransaction
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.SyncOutboxEntity
import java.util.UUID

/**
 * Shared atomic single-primary normalization policy across local repositories, remote pull sync,
 * and external health platform gateways (`INV-46`).
 */
object PrimaryOwnershipPolicy {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun selectDeterministicPrimary(primaries: List<HouseholdProfileEntity>): HouseholdProfileEntity? =
        primaries
            .filter { it.deletedAtMs == null && it.isPrimaryHcUser }
            .sortedWith(
                compareByDescending<HouseholdProfileEntity> { it.updatedAtMs }
                    .thenBy { it.sortOrder }
                    .thenBy { it.id },
            )
            .firstOrNull()

    fun profileOutboxItem(
        profile: HouseholdProfileEntity,
        nowMs: Long = profile.updatedAtMs,
    ): SyncOutboxEntity = SyncOutboxEntity(
        id = UUID.randomUUID().toString(),
        entityType = "profile",
        entityId = profile.id,
        operation = "UPSERT",
        payloadJson = json.encodeToString(
            mapOf(
                "id" to profile.id,
                "account_id" to profile.accountId,
                "display_name" to profile.displayName,
                "avatar_color" to profile.avatarColor,
                "biological_sex" to profile.biologicalSex,
                "birth_date" to profile.birthDate,
                "height_cm" to profile.heightCm.toString(),
                "activity_level" to profile.activityLevel,
                "athlete_mode" to profile.athleteMode.toString(),
                "auto_match_window_kg" to profile.autoMatchWindowKg.toString(),
                "target_weight_kg" to (profile.targetWeightKg?.toString() ?: ""),
                "target_body_fat_pct" to (profile.targetBodyFatPct?.toString() ?: ""),
                "is_primary_hc_user" to profile.isPrimaryHcUser.toString(),
                "sort_order" to profile.sortOrder.toString(),
            ),
        ),
        mutationId = UUID.randomUUID().toString(),
        createdAtMs = nowMs,
        nextAttemptAtMs = nowMs,
    )

    suspend fun normalizeIfMultiplePrimaries(
        db: OpenCultDatabase,
        accountId: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        enqueueOutbox: Boolean = false,
    ): HouseholdProfileEntity? = db.withTransaction {
        val active = db.householdProfileDao().getActiveProfiles()
            .filter { accountId == null || it.accountId == accountId }
        val byAccount = active.groupBy { it.accountId }
        var kept: HouseholdProfileEntity? = null
        for ((accId, members) in byAccount) {
            val primaries = members.filter { it.isPrimaryHcUser }
            if (primaries.size == 1) {
                if (kept == null) kept = primaries.first()
            } else if (primaries.size > 1) {
                val winner = selectDeterministicPrimary(primaries) ?: continue
                if (kept == null) kept = winner
                db.householdProfileDao().clearOtherPrimaryFlags(accId, winner.id, nowMs)
                if (enqueueOutbox) {
                    val cleared = primaries
                        .filter { it.id != winner.id }
                        .map { profileOutboxItem(it.copy(isPrimaryHcUser = false, updatedAtMs = nowMs), nowMs) }
                    if (cleared.isNotEmpty()) {
                        db.syncOutboxDao().enqueueAll(cleared)
                    }
                }
            }
        }
        kept
    }
}
