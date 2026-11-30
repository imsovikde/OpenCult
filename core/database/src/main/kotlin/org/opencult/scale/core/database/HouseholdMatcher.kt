package org.opencult.scale.core.database

import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import kotlin.math.abs

sealed interface HouseholdMatchOutcome {
    val assignmentState: String

    data class Unique(
        val profile: HouseholdProfileEntity,
    ) : HouseholdMatchOutcome {
        override val assignmentState: String = "confirmed"
    }

    data class Ambiguous(
        val candidateProfiles: List<HouseholdProfileEntity>,
        val fallbackProfile: HouseholdProfileEntity,
    ) : HouseholdMatchOutcome {
        override val assignmentState: String = "pending_review"
    }
}

data class WeightJumpCheck(
    val profile: HouseholdProfileEntity,
    val recentConfirmedWeightKg: Double,
    val deltaKg: Double,
)

/**
 * Household weigh-in auto-matcher (INV-09).
 * Confirms automatically ONLY when exactly 1 active profile's rolling baseline weight
 * falls within its `autoMatchWindowKg` (default `2.50 kg`) AND any recent confirmed
 * reading differs by at most `RECENT_WEIGHT_JUMP_CONFIRM_KG` (`1.0 kg`).
 */
object HouseholdMatcher {
    const val MAX_HOUSEHOLD_PROFILES = 10
    const val RECENT_WEIGHT_JUMP_CONFIRM_KG = 1.0
    const val RECENT_WEIGHT_JUMP_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L

    fun detectRecentWeightJump(
        measuredWeightKg: Double,
        candidateProfile: HouseholdProfileEntity,
        recentConfirmedWeightKg: Double?,
        maxDeltaKg: Double = RECENT_WEIGHT_JUMP_CONFIRM_KG,
    ): WeightJumpCheck? {
        recentConfirmedWeightKg ?: return null
        val delta = measuredWeightKg - recentConfirmedWeightKg
        return if (abs(delta) > maxDeltaKg) {
            WeightJumpCheck(
                profile = candidateProfile,
                recentConfirmedWeightKg = recentConfirmedWeightKg,
                deltaKg = delta,
            )
        } else {
            null
        }
    }

    fun matchProfile(
        measuredWeightKg: Double,
        activeProfiles: List<HouseholdProfileEntity>,
        rollingWeightByProfileId: Map<String, Double>,
    ): HouseholdMatchOutcome {
        require(activeProfiles.isNotEmpty()) { "At least one household profile is required before matching." }
        if (activeProfiles.size == 1) {
            val only = activeProfiles.first()
            val baseline = rollingWeightByProfileId[only.id]
            return if (baseline == null || abs(baseline - measuredWeightKg) <= only.autoMatchWindowKg) {
                HouseholdMatchOutcome.Unique(only)
            } else {
                HouseholdMatchOutcome.Ambiguous(
                    candidateProfiles = activeProfiles,
                    fallbackProfile = only,
                )
            }
        }

        val matching = activeProfiles.filter { profile ->
            val baseline = rollingWeightByProfileId[profile.id] ?: return@filter false
            abs(baseline - measuredWeightKg) <= profile.autoMatchWindowKg
        }
        val unbaselinedOthersExist = activeProfiles.any { p ->
            rollingWeightByProfileId[p.id] == null && p !in matching
        }

        return when {
            matching.size == 1 && !unbaselinedOthersExist -> HouseholdMatchOutcome.Unique(matching.first())
            else -> {
                val candidates = matching.ifEmpty { activeProfiles }
                val fallback = activeProfiles.firstOrNull { it.isPrimaryHcUser } ?: activeProfiles.first()
                HouseholdMatchOutcome.Ambiguous(
                    candidateProfiles = candidates,
                    fallbackProfile = fallback,
                )
            }
        }
    }
}
