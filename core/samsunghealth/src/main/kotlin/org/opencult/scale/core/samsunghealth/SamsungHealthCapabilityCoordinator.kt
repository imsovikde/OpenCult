package org.opencult.scale.core.samsunghealth

import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier

/**
 * Coordinates visible consumer parameters, permission scopes, and scale-capability auto-hiding
 * (`Cult Smart Scale` vs `Cult Smart Scale Pro`) across Samsung Health and Health Connect.
 */
object SamsungHealthCapabilityCoordinator {

    const val PERM_BODY_COMPOSITION_READ = "BODY_COMPOSITION:READ"
    const val PERM_BODY_COMPOSITION_WRITE = "BODY_COMPOSITION:WRITE"
    const val PERM_HEART_RATE_READ = "HEART_RATE:READ"
    const val PERM_HEART_RATE_WRITE = "HEART_RATE:WRITE"
    const val PERM_STEPS_READ = "STEPS:READ"
    const val PERM_ACTIVITY_SUMMARY_READ = "ACTIVITY_SUMMARY:READ"
    const val PERM_SLEEP_READ = "SLEEP:READ"
    const val PERM_EXERCISE_READ = "EXERCISE:READ"
    const val PERM_USER_PROFILE_READ = "USER_PROFILE:READ"
    const val PERM_ENERGY_SCORE_READ = "ENERGY_SCORE:READ"
    const val PERM_BLOOD_OXYGEN_READ = "BLOOD_OXYGEN:READ"
    const val PERM_SKIN_TEMPERATURE_READ = "SKIN_TEMPERATURE:READ"
    const val PERM_WATER_INTAKE_READ = "WATER_INTAKE:READ"
    const val PERM_BLOOD_PRESSURE_READ = "BLOOD_PRESSURE:READ"
    const val PERM_FLOORS_CLIMBED_READ = "FLOORS_CLIMBED:READ"

    val coreConsentScopes: Set<String> = linkedSetOf(
        PERM_BODY_COMPOSITION_READ,
        PERM_BODY_COMPOSITION_WRITE,
        PERM_HEART_RATE_READ,
        PERM_HEART_RATE_WRITE,
        PERM_STEPS_READ,
        PERM_ACTIVITY_SUMMARY_READ,
        PERM_SLEEP_READ,
        PERM_EXERCISE_READ,
        PERM_USER_PROFILE_READ,
        PERM_ENERGY_SCORE_READ,
        PERM_BLOOD_OXYGEN_READ,
        PERM_SKIN_TEMPERATURE_READ,
    )

    val optionalConsentScopes: Set<String> = linkedSetOf(
        PERM_WATER_INTAKE_READ,
        PERM_BLOOD_PRESSURE_READ,
        PERM_FLOORS_CLIMBED_READ,
    )

    val readOnlyConsentScopes: Set<String> = coreConsentScopes
        .filter { it.endsWith(":READ") }
        .toCollection(linkedSetOf())

    fun scaleModelName(capabilityMode: ScaleCapabilityMode): String =
        if (capabilityMode == ScaleCapabilityMode.PRO) "Cult Smart Scale Pro" else "Cult Smart Scale"

    fun scaleModelNameForTier(tier: ScaleTier): String =
        if (tier == ScaleTier.CULT_PRO_8E) "Cult Smart Scale Pro" else "Cult Smart Scale"

    fun buildConsumerParameterScope(capabilityMode: ScaleCapabilityMode): List<SamsungHealthVisibleMetric> {
        val base = listOf(
            SamsungHealthVisibleMetric(
                key = "weight_kg",
                label = "Weight and Height",
                destinationSummary = "Saved in OpenCult, Samsung Health, and Health Connect",
                isProOnly = false,
            ),
            SamsungHealthVisibleMetric(
                key = "body_composition_core",
                label = "Body Fat, Water, Muscle, and Resting Burn",
                destinationSummary = "Saved in OpenCult, Samsung Health, and Health Connect",
                isProOnly = false,
            ),
            SamsungHealthVisibleMetric(
                key = "heart_rate_bpm",
                label = "Standing Heart Rate",
                destinationSummary = "Saved in OpenCult, Samsung Health, and Health Connect",
                isProOnly = false,
            ),
            SamsungHealthVisibleMetric(
                key = "bone_and_full_25",
                label = "Visceral Fat, Bone Weight, Protein, Health Evaluation, and Full Twenty-Five Readings",
                destinationSummary = "Saved losslessly in OpenCult and your cloud backup",
                isProOnly = false,
            ),
        )
        val proOnly = listOf(
            SamsungHealthVisibleMetric(
                key = "segmental_arm_leg_trunk",
                label = "Arm, Leg, and Trunk Muscle and Fat Split",
                destinationSummary = "Eight-sensor Pro analysis in OpenCult Body Map",
                isProOnly = true,
            ),
            SamsungHealthVisibleMetric(
                key = "cellular_hydration_whr",
                label = "Cellular Water Balance, Waist-to-Hip Ratio, and Symmetry",
                destinationSummary = "Eight-sensor Pro analysis stored privately in OpenCult",
                isProOnly = true,
            ),
        )
        return if (capabilityMode == ScaleCapabilityMode.PRO) base + proOnly else base
    }
}
