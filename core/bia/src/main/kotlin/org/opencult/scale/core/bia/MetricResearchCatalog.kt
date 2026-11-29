/*
 * OpenCult Plain-English Research & Reference Catalog (GPL-3.0-or-later)
 * Copyright (C) 2026 OpenCult Contributors (org.opencult.scale)
 */
package org.opencult.scale.core.bia

import java.util.Locale

data class ResearchCitation(
    val authorsOrBody: String,
    val title: String,
    val publication: String,
    val year: Int,
)

data class SuitableZoneBand(
    val label: String,
    val valueRangeText: String,
    val note: String,
)

data class MetricResearchEntry(
    val metricId: String,
    val plainTitle: String,
    val whatItTellsYou: String,
    val suitableRangeExplanation: String,
    val referenceRange: MetricReferenceRange,
    val suitableZones: List<SuitableZoneBand>,
    val habitsBelowRange: List<String>,
    val habitsInRange: List<String>,
    val habitsAboveRange: List<String>,
    val wellnessNote: String,
    val citations: List<ResearchCitation>,
)

object MetricResearchCatalog {

    private const val WELLNESS_NOTE =
        "Home scales estimate body composition using gentle electrical signals and daily formulas. These numbers help you follow long-term trends and do not replace guidance from a licensed physician."

    private val CITE_WHO_894 = ResearchCitation(
        authorsOrBody = "World Health Organization",
        title = "Obesity: Preventing and Managing the Global Epidemic (Technical Report Series 894)",
        publication = "World Health Organization",
        year = 2000,
    )
    private val CITE_GALLAGHER_2000 = ResearchCitation(
        authorsOrBody = "Gallagher D, Heymsfield SB, Heo M, Jebb SA, Murgatroyd PR, Sakamoto Y",
        title = "Healthy percentage body fat ranges: an approach for developing guidelines based on body mass index",
        publication = "American Journal of Clinical Nutrition",
        year = 2000,
    )
    private val CITE_JANSSEN_2000 = ResearchCitation(
        authorsOrBody = "Janssen I, Heymsfield SB, Baumgartner RN, Ross R",
        title = "Estimation of skeletal muscle mass by bioelectrical impedance analysis",
        publication = "Journal of Applied Physiology",
        year = 2000,
    )
    private val CITE_MIFFLIN_1990 = ResearchCitation(
        authorsOrBody = "Mifflin MD, St Jeor ST, Hill LA, Scott BJ, Daugherty SA, Koh YO",
        title = "A new predictive equation for resting energy expenditure in healthy individuals",
        publication = "American Journal of Clinical Nutrition",
        year = 1990,
    )
    private val CITE_CUNNINGHAM_1980 = ResearchCitation(
        authorsOrBody = "Cunningham JJ",
        title = "A reanalysis of the factors influencing basal metabolic rate in normal adults",
        publication = "American Journal of Clinical Nutrition",
        year = 1980,
    )
    private val CITE_KYLE_2004 = ResearchCitation(
        authorsOrBody = "Kyle UG, Bosaeus I, De Lorenzo AD, Deurenberg P, Elia M, Gomez JM, et al.",
        title = "Bioelectrical impedance analysis, part I: review of principles and methods",
        publication = "Clinical Nutrition",
        year = 2004,
    )
    private val CITE_DE_LORENZO_1997 = ResearchCitation(
        authorsOrBody = "De Lorenzo A, Andreoli A, Matthie J, Withers P",
        title = "Predicting body cell mass with bioimpedance by using theoretical methods: a technological review",
        publication = "Journal of Applied Physiology",
        year = 1997,
    )
    private val CITE_WATSON_1980 = ResearchCitation(
        authorsOrBody = "Watson PE, Watson ID, Batt RD",
        title = "Total body water volumes for adult males and females estimated from simple anthropometric measurements",
        publication = "American Journal of Clinical Nutrition",
        year = 1980,
    )
    private val CITE_AHA_HR = ResearchCitation(
        authorsOrBody = "American Heart Association",
        title = "Target Heart Rates and Resting Heart Rate Reference Guide",
        publication = "American Heart Association",
        year = 2024,
    )

    private val GENERAL_IN_RANGE_HABITS = listOf(
        "Keep a consistent weigh-in time each morning after using the bathroom and before eating breakfast.",
        "Aim for two or three strength sessions a week alongside steady daily walking.",
        "Maintain regular sleep hours and spread protein and water evenly through the day.",
    )

    fun habitsForValue(entry: MetricResearchEntry, value: Double?): List<String> {
        if (value == null) return entry.habitsInRange
        return when {
            value < entry.referenceRange.lowOptimal -> entry.habitsBelowRange
            value > entry.referenceRange.highOptimal -> entry.habitsAboveRange
            else -> entry.habitsInRange
        }
    }

    fun forMetric(
        metricId: String,
        anthropometry: UserAnthropometry,
        unit: String = "",
    ): MetricResearchEntry {
        val isMale = anthropometry.sex == BiologicalSex.MALE
        val heightM = (anthropometry.heightCm / 100.0).coerceAtLeast(1.0)
        val heightInches = anthropometry.heightCm / 2.54
        val devineBase = if (isMale) 50.0 else 45.5
        val idealWeightKg = (devineBase + 2.3 * (heightInches - 60.0)).coerceIn(35.0, 140.0)
        val whoLowKg = 18.5 * heightM * heightM
        val whoHighKg = 24.9 * heightM * heightM
        val targetRefKg = (anthropometry.targetWeightKg ?: idealWeightKg).coerceIn(35.0, 180.0)

        val sexText = if (isMale) "men" else "women"
        val age = anthropometry.ageYears

        // Age-stratified Gallagher (2000) healthy body fat range
        val (bfLow, bfHigh, bfOverHigh) = when {
            age < 40 -> if (isMale) Triple(8.0, 19.9, 25.0) else Triple(21.0, 32.9, 39.0)
            age < 60 -> if (isMale) Triple(11.0, 21.9, 28.0) else Triple(23.0, 33.9, 40.0)
            else -> if (isMale) Triple(13.0, 24.9, 30.0) else Triple(24.0, 35.9, 42.0)
        }

        val waterLow = if (isMale) 50.0 else 45.0
        val waterHigh = if (isMale) 65.0 else 60.0
        val smmLowPct = if (isMale) 38.0 else 32.0
        val smmHighPct = if (isMale) 48.0 else 42.0

        return when (metricId) {
            "weight_kg", "ideal_weight_kg", "standard_weight_kg", "weight_delta_to_target_kg", "weight_control_kg", "obesity_degree_pct" -> {
                val (lowB, highB, minB, maxB) = when (metricId) {
                    "weight_delta_to_target_kg", "weight_control_kg" -> listOf(-1.5, 1.5, -20.0, 20.0)
                    "obesity_degree_pct" -> listOf(-10.0, 10.0, -30.0, 50.0)
                    else -> listOf(whoLowKg, whoHighKg, (whoLowKg * 0.78).coerceAtLeast(30.0), whoHighKg * 1.45)
                }
                val title = when (metricId) {
                    "weight_kg" -> "Weight"
                    "ideal_weight_kg" -> "Healthy Target Weight"
                    "standard_weight_kg" -> "Standard Weight"
                    "weight_delta_to_target_kg" -> "Weight Difference to Goal"
                    "weight_control_kg" -> "Recommended Weight Change"
                    else -> "Weight Variation vs Ideal"
                }
                MetricResearchEntry(
                    metricId = metricId,
                    plainTitle = title,
                    whatItTellsYou = "Total body weight reflects fat, muscle, bone, food in digestion, and daily hydration together. Following a 7-day or monthly average shows true physical direction far better than reacting to a single morning fluctuation.",
                    suitableRangeExplanation = "At ${anthropometry.heightCm.toInt()} centimeters tall, healthy weight guidelines place your balanced range between ${fmt(whoLowKg)} and ${fmt(whoHighKg)} kilograms, with an estimated biological sex reference near ${fmt(idealWeightKg)} kilograms.",
                    referenceRange = MetricReferenceRange(minB, lowB, highB, maxB),
                    suitableZones = listOf(
                        SuitableZoneBand("Below Range", "Under ${fmt(whoLowKg)} kilograms", "May signal low energy stores or low lean tissue."),
                        SuitableZoneBand("Healthy Range", "${fmt(whoLowKg)} to ${fmt(whoHighKg)} kilograms", "Broad adult healthy weight zone for your height."),
                        SuitableZoneBand("Above Target", "${fmt(whoHighKg)} to ${fmt(29.9 * heightM * heightM)} kilograms", "Track alongside body fat and waist balance rather than weight alone."),
                        SuitableZoneBand("High Zone", "Above ${fmt(29.9 * heightM * heightM)} kilograms", "Gradual weight reduction lowers joint and metabolic strain."),
                    ),
                    habitsBelowRange = listOf(
                        "Add energy-dense nutritious meals alongside resistance training so weight gain comes largely from lean tissue.",
                        "Include steady protein intake at every meal and prioritize 7 to 8 hours of sleep.",
                        "Consult a clinician if unintentional weight loss continues across several weeks.",
                    ),
                    habitsInRange = GENERAL_IN_RANGE_HABITS,
                    habitsAboveRange = listOf(
                        "Aim for a mild, sustainable daily calorie deficit while keeping dietary protein generous to protect muscle.",
                        "Build 7,000 to 9,000 steady daily walking steps before adding high-intensity intervals.",
                        "Pair weekly averages with body fat readings so muscle gain is not mistaken for fat gain.",
                    ),
                    wellnessNote = WELLNESS_NOTE,
                    citations = listOf(CITE_WHO_894, CITE_GALLAGHER_2000),
                )
            }

            "bmi", "who_bmi_category" -> MetricResearchEntry(
                metricId = metricId,
                plainTitle = if (metricId == "bmi") "Body Mass Index" else "Body Mass Category",
                whatItTellsYou = "Body Mass Index compares total weight with height squared as a quick population screening number. Because weight includes muscle and water as well as fat, muscular adults can sit above 25 while carrying healthy body fat.",
                suitableRangeExplanation = "Adult World Health Organization guidelines define 18.5 to 24.9 as the standard healthy zone across adult heights and biological sexes.",
                referenceRange = MetricReferenceRange(14.0, 18.5, 24.9, 40.0),
                suitableZones = listOf(
                    SuitableZoneBand("Below Healthy", "Under 18.5", "Low weight for height; monitor nutrition and muscle strength."),
                    SuitableZoneBand("Healthy Band", "18.5 to 24.9", "Standard adult reference range."),
                    SuitableZoneBand("Above Band", "25.0 to 29.9", "Check body fat percentage to separate muscle from extra fat."),
                    SuitableZoneBand("High Band", "30.0 and above", "Gradual nutrition and movement changes help lower risk."),
                ),
                habitsBelowRange = listOf(
                    "Focus on strength exercise and balanced meals with steady protein and carbohydrates.",
                    "Track weekly trends over time rather than daily shifts after meals.",
                ),
                habitsInRange = GENERAL_IN_RANGE_HABITS,
                habitsAboveRange = listOf(
                    "Compare Body Mass Index with your Body Fat Percentage and Visceral Fat Level before setting fat-loss goals.",
                    "Build daily walking and regular resistance work alongside consistent meal portions.",
                ),
                wellnessNote = WELLNESS_NOTE,
                citations = listOf(CITE_WHO_894, CITE_GALLAGHER_2000),
            )

            "heart_rate_bpm", "cardiac_index_score" -> {
                val isScore = metricId == "cardiac_index_score"
                MetricResearchEntry(
                    metricId = metricId,
                    plainTitle = if (isScore) "Heart Health Score" else "Standing Heart Rate",
                    whatItTellsYou = "Standing heart rate measures how many beats per minute your heart takes while upright on the scale. Because standing asks slightly more work than lying down in bed, scale pulse often sits 5 to 12 beats higher than sleeping pulse.",
                    suitableRangeExplanation = "For most adults, normal upright resting pulse falls between 52 and 85 beats per minute, with lower values often seen in regular endurance exercisers.",
                    referenceRange = if (isScore) MetricReferenceRange(30.0, 75.0, 99.0, 100.0) else MetricReferenceRange(40.0, 52.0, 82.0, 130.0),
                    suitableZones = listOf(
                        SuitableZoneBand("Low Pulse", "40 to 52 beats per minute", "Common in trained athletes; consult a clinician if paired with dizziness."),
                        SuitableZoneBand("Steady Band", "52 to 82 beats per minute", "Comfortable standing morning pulse for healthy adults."),
                        SuitableZoneBand("Elevated", "83 to 100 beats per minute", "Can rise temporarily from dehydration, poor sleep, caffeine, or stress."),
                        SuitableZoneBand("High Resting Pulse", "Over 100 beats per minute", "Repeated elevated readings warrant rest and a medical checkup."),
                    ),
                    habitsBelowRange = listOf(
                        "If you feel lightheaded, drink water calmly and step off slowly; check in with a doctor if persistently below 45 beats per minute without athletic training.",
                        "Verify readings while standing relaxed after 2 minutes of stillness.",
                    ),
                    habitsInRange = listOf(
                        "Weigh before morning coffee or exercise for consistent pulse comparisons.",
                        "Keep steady weekly brisk walking or cycling to support long-term cardiovascular fitness.",
                    ),
                    habitsAboveRange = listOf(
                        "Notice whether high morning pulse follows late meals, dehydration, poor sleep, or heavy workouts.",
                        "Favor lower-intensity walking or mobility today and prioritize early sleep tonight.",
                    ),
                    wellnessNote = WELLNESS_NOTE,
                    citations = listOf(CITE_AHA_HR),
                )
            }

            "body_fat_pct", "fat_mass_kg", "fmi_kg_m2", "subcutaneous_fat_pct", "subcutaneous_fat_mass_kg", "visceral_fat_index", "fat_control_kg", "fat_grade" -> {
                val refRange = when (metricId) {
                    "visceral_fat_index" -> MetricReferenceRange(1.0, 1.0, 9.0, 24.0)
                    "fmi_kg_m2" -> MetricReferenceRange(1.5, if (isMale) 2.0 else 3.5, if (isMale) 6.0 else 9.0, 18.0)
                    "fat_mass_kg" -> MetricReferenceRange(3.0, targetRefKg * (bfLow / 100.0), targetRefKg * (bfHigh / 100.0), targetRefKg * 0.45)
                    "subcutaneous_fat_pct" -> MetricReferenceRange(4.0, bfLow * 0.85, bfHigh * 0.88, 38.0)
                    "subcutaneous_fat_mass_kg" -> MetricReferenceRange(2.5, targetRefKg * 0.08, targetRefKg * 0.22, targetRefKg * 0.42)
                    "fat_control_kg" -> MetricReferenceRange(-20.0, -1.5, 1.5, 15.0)
                    "fat_grade" -> MetricReferenceRange(1.0, 1.5, 2.5, 4.0)
                    else -> MetricReferenceRange(5.0, bfLow, bfHigh, 45.0)
                }
                val title = when (metricId) {
                    "body_fat_pct" -> "Body Fat Percentage"
                    "fat_mass_kg" -> "Body Fat Weight"
                    "fmi_kg_m2" -> "Body Fat Height Ratio"
                    "subcutaneous_fat_pct" -> "Under-Skin Fat Percentage"
                    "subcutaneous_fat_mass_kg" -> "Under-Skin Fat Weight"
                    "visceral_fat_index" -> "Visceral Fat Level"
                    "fat_control_kg" -> "Recommended Fat Change"
                    else -> "Body Fat Grade"
                }
                val expl = if (metricId == "visceral_fat_index") {
                    "Visceral fat surrounds internal abdominal organs. Keeping your level between 1 and 9 helps support steady metabolic health regardless of height."
                } else {
                    "For age $age $sexText, clinical body-fat references place the healthy body fat band between ${fmt(bfLow)} and ${fmt(bfHigh)} percent, rising modestly across adulthood."
                }
                val zones = if (metricId == "visceral_fat_index") {
                    listOf(
                        SuitableZoneBand("Healthy", "Levels 1 to 9", "Balanced internal abdominal fat level."),
                        SuitableZoneBand("Watch Zone", "Levels 10 to 14", "Regular walking, strength work, and less added sugar help bring this down."),
                        SuitableZoneBand("High Zone", "Level 15 and above", "Prioritize daily movement and speak with a healthcare professional if persistent."),
                    )
                } else {
                    listOf(
                        SuitableZoneBand("Essential & Low", "Under ${fmt(bfLow)} percent", "Lean athletic levels; too low can affect hormones and energy."),
                        SuitableZoneBand("Healthy Range", "${fmt(bfLow)} to ${fmt(bfHigh)} percent", "Age $age suitable band for $sexText."),
                        SuitableZoneBand("Elevated", "${fmt(bfHigh)} to ${fmt(bfOverHigh)} percent", "Modest fat reduction improves metabolic markers."),
                        SuitableZoneBand("High Range", "Above ${fmt(bfOverHigh)} percent", "Consistent gentle calorie balance and regular walking help safely lower body fat."),
                    )
                }
                MetricResearchEntry(
                    metricId = metricId,
                    plainTitle = title,
                    whatItTellsYou = if (metricId == "visceral_fat_index") {
                        "Visceral fat sits deep inside the abdomen around your organs rather than beneath your skin. Steady daily aerobic movement tends to reduce visceral fat earlier than visible under-skin fat."
                    } else {
                        "This measurement tracks how much body fat you carry compared with lean muscle, bone, and water. Following monthly trends avoids mistaking day-to-day water swings for body fat changes."
                    },
                    suitableRangeExplanation = expl,
                    referenceRange = refRange,
                    suitableZones = zones,
                    habitsBelowRange = listOf(
                        "Ensure daily calorie intake covers training demands so essential fat reserves stay supported.",
                        "Prioritize whole-food fats and steady sleep recovery.",
                    ),
                    habitsInRange = GENERAL_IN_RANGE_HABITS,
                    habitsAboveRange = listOf(
                        "Aim for 30 to 45 minutes of daily brisk walking paired with two weekly resistance sessions.",
                        "Emphasize high-fiber vegetables, lean protein, and fewer liquid calories across meals.",
                        "Stay well hydrated before weigh-ins so electrical body-fat estimates remain repeatable.",
                    ),
                    wellnessNote = WELLNESS_NOTE,
                    citations = listOf(CITE_GALLAGHER_2000, CITE_KYLE_2004, CITE_WHO_894),
                )
            }

            "tbw_pct", "tbw_kg", "tbw_liters", "ecw_liters", "ecw_pct", "icw_liters", "icw_pct", "ecw_tbw_ratio",
            "impedance_50khz_ohm", "impedance_high_ohm", "cole_r0_ohm", "cole_rinf_ohm" -> {
                val isFluidBalance = metricId == "ecw_tbw_ratio"
                val refRange = when (metricId) {
                    "ecw_tbw_ratio" -> MetricReferenceRange(0.32, 0.36, 0.40, 0.46)
                    "ecw_liters" -> MetricReferenceRange(8.0, 12.0, 22.0, 32.0)
                    "ecw_pct" -> MetricReferenceRange(12.0, 18.0, 25.0, 32.0)
                    "icw_liters" -> MetricReferenceRange(14.0, 22.0, 36.0, 48.0)
                    "icw_pct" -> MetricReferenceRange(22.0, 30.0, 42.0, 50.0)
                    "tbw_kg", "tbw_liters" -> MetricReferenceRange(targetRefKg * 0.35, targetRefKg * (waterLow / 100.0), targetRefKg * (waterHigh / 100.0), targetRefKg * 0.72)
                    "impedance_50khz_ohm", "impedance_high_ohm", "cole_r0_ohm", "cole_rinf_ohm" -> MetricReferenceRange(220.0, 380.0, 620.0, 900.0)
                    else -> MetricReferenceRange(35.0, waterLow, waterHigh, 75.0)
                }
                val title = when (metricId) {
                    "tbw_pct" -> "Total Body Water Percentage"
                    "tbw_kg" -> "Total Body Water Weight"
                    "tbw_liters" -> "Total Body Water Volume"
                    "ecw_liters" -> "Water Outside Cells"
                    "ecw_pct" -> "Water Outside Cells Percentage"
                    "icw_liters" -> "Water Inside Cells"
                    "icw_pct" -> "Water Inside Cells Percentage"
                    "ecw_tbw_ratio" -> "Cellular Water Balance"
                    else -> "Tissue Hydration Signal"
                }
                MetricResearchEntry(
                    metricId = metricId,
                    plainTitle = title,
                    whatItTellsYou = if (isFluidBalance) {
                        "Cellular water balance compares fluid sitting outside your cells with your total body water. When muscles recover from hard exercise or after salty meals, outer fluid rises slightly above usual."
                    } else {
                        "Lean muscle holds roughly three quarters water, whereas fat holds very little water. As you build muscle or rehydrate consistently, healthy body water levels naturally sit higher."
                    },
                    suitableRangeExplanation = if (isFluidBalance) {
                        "Adult dual-frequency hydration models place balanced cellular water between 0.360 and 0.400."
                    } else {
                        "For adult $sexText, whole-body water typically sits between ${fmt(waterLow)} and ${fmt(waterHigh)} percent of body weight."
                    },
                    referenceRange = refRange,
                    suitableZones = if (isFluidBalance) {
                        listOf(
                            SuitableZoneBand("Compact Outer Share", "Below 0.360", "Seen in very lean, well-muscled bodies with dense cellular water."),
                            SuitableZoneBand("Balanced Fluid", "0.360 to 0.400", "Healthy equilibrium between inner-cell and outer-cell water."),
                            SuitableZoneBand("Elevated Fluid Ratio", "Above 0.400", "Common after salty dinners, soreness, travel, or mild fluid retention."),
                        )
                    } else {
                        listOf(
                            SuitableZoneBand("Lower Hydration", "Under ${fmt(waterLow)} percent", "Can reflect mild dehydration or higher body fat percentage."),
                            SuitableZoneBand("Balanced Hydration", "${fmt(waterLow)} to ${fmt(waterHigh)} percent", "Healthy hydration zone for adult $sexText."),
                            SuitableZoneBand("High Water Share", "Above ${fmt(waterHigh)} percent", "Typical in lean endurance athletes holding generous muscle glycogen."),
                        )
                    },
                    habitsBelowRange = listOf(
                        "Drink water steadily across morning and afternoon rather than all at once before bed.",
                        "Stand barefoot with clean, slightly moist feet on the sensors for reliable electrical hydration tracking.",
                    ),
                    habitsInRange = listOf(
                        "Keep regular fluid intake alongside potassium-rich foods such as fruit and leafy vegetables.",
                        "Weigh under consistent morning conditions to avoid meal-water swings.",
                    ),
                    habitsAboveRange = listOf(
                        "If cellular fluid feels puffy or elevated, moderate late-evening sodium and give hard legs an easy recovery day.",
                        "Speak with a doctor if swelling in ankles or sudden fluid shifts persist across multiple days.",
                    ),
                    wellnessNote = WELLNESS_NOTE,
                    citations = listOf(CITE_WATSON_1980, CITE_DE_LORENZO_1997, CITE_KYLE_2004),
                )
            }

            "fat_free_mass_kg", "ffmi_kg_m2", "skeletal_muscle_mass_kg", "skeletal_muscle_pct", "smi_kg_m2",
            "muscle_mass_kg", "muscle_rate_pct", "muscle_to_fat_ratio", "bcm_kg", "muscle_control_kg",
            "bone_mass_kg", "bone_mineral_pct", "protein_mass_kg", "protein_pct", "mineral_mass_kg",
            "left_arm_muscle_kg", "right_arm_muscle_kg", "trunk_muscle_kg", "left_leg_muscle_kg", "right_leg_muscle_kg",
            "left_arm_fat_kg", "right_arm_fat_kg", "trunk_fat_kg", "left_leg_fat_kg", "right_leg_fat_kg",
            "left_arm_fat_pct", "left_arm_muscle_pct", "right_arm_fat_pct", "right_arm_muscle_pct",
            "left_leg_fat_pct", "left_leg_muscle_pct", "right_leg_fat_pct", "right_leg_muscle_pct",
            "trunk_fat_pct", "trunk_muscle_pct", "waist_hip_ratio",
            "bilateral_muscle_symmetry_idx", "body_type_code" -> {
                val (refRange, title) = when (metricId) {
                    "skeletal_muscle_mass_kg" -> MetricReferenceRange(targetRefKg * 0.24, targetRefKg * (smmLowPct / 100.0), targetRefKg * (smmHighPct / 100.0), targetRefKg * 0.60) to "Skeletal Muscle Weight"
                    "skeletal_muscle_pct" -> MetricReferenceRange(20.0, smmLowPct, smmHighPct, 60.0) to "Skeletal Muscle Percentage"
                    "smi_kg_m2" -> MetricReferenceRange(4.0, if (isMale) 7.0 else 5.7, if (isMale) 11.0 else 9.0, 14.0) to "Muscle Height Balance"
                    "ffmi_kg_m2" -> MetricReferenceRange(12.0, if (isMale) 17.5 else 14.5, if (isMale) 22.0 else 18.5, 27.0) to "Lean Mass Height Ratio"
                    "bone_mass_kg" -> MetricReferenceRange(1.2, if (isMale) 2.5 else 1.9, if (isMale) 4.0 else 3.2, 5.5) to "Bone Weight"
                    "bone_mineral_pct" -> MetricReferenceRange(2.0, 3.2, 5.0, 7.0) to "Bone Weight Percentage"
                    "protein_pct" -> MetricReferenceRange(8.0, 14.0, 22.0, 28.0) to "Body Protein Percentage"
                    "bilateral_muscle_symmetry_idx" -> MetricReferenceRange(0.0, 0.0, 4.0, 15.0) to "Left and Right Muscle Balance"
                    "muscle_to_fat_ratio" -> MetricReferenceRange(0.5, 1.4, 3.0, 5.0) to "Muscle to Fat Balance"
                    "body_type_code" -> MetricReferenceRange(1.0, 4.0, 6.0, 9.0) to "Overall Physique Type"
                    "muscle_control_kg" -> MetricReferenceRange(0.0, 0.0, 1.0, 12.0) to "Recommended Muscle Gain"
                    "waist_hip_ratio" -> MetricReferenceRange(0.65, if (isMale) 0.80 else 0.72, if (isMale) 0.90 else 0.85, 1.10) to "Waist-to-Hip Ratio"
                    "left_arm_fat_pct" -> MetricReferenceRange(5.0, bfLow * 0.85, bfHigh * 1.10, 45.0) to "Left Arm Fat Percentage"
                    "right_arm_fat_pct" -> MetricReferenceRange(5.0, bfLow * 0.85, bfHigh * 1.10, 45.0) to "Right Arm Fat Percentage"
                    "left_leg_fat_pct" -> MetricReferenceRange(5.0, bfLow * 0.85, bfHigh * 1.10, 45.0) to "Left Leg Fat Percentage"
                    "right_leg_fat_pct" -> MetricReferenceRange(5.0, bfLow * 0.85, bfHigh * 1.10, 45.0) to "Right Leg Fat Percentage"
                    "trunk_fat_pct" -> MetricReferenceRange(5.0, bfLow * 0.85, bfHigh * 1.10, 45.0) to "Trunk Fat Percentage"
                    "left_arm_muscle_pct" -> MetricReferenceRange(60.0, 85.0, 120.0, 150.0) to "Left Arm Muscle Percentage"
                    "right_arm_muscle_pct" -> MetricReferenceRange(60.0, 85.0, 120.0, 150.0) to "Right Arm Muscle Percentage"
                    "left_leg_muscle_pct" -> MetricReferenceRange(60.0, 85.0, 120.0, 150.0) to "Left Leg Muscle Percentage"
                    "right_leg_muscle_pct" -> MetricReferenceRange(60.0, 85.0, 120.0, 150.0) to "Right Leg Muscle Percentage"
                    "trunk_muscle_pct" -> MetricReferenceRange(60.0, 85.0, 120.0, 150.0) to "Trunk Muscle Percentage"
                    else -> MetricReferenceRange(1.0, targetRefKg * 0.35, targetRefKg * 0.72, targetRefKg * 1.1) to when {
                        metricId.contains("arm_muscle") -> if (metricId.startsWith("left")) "Left Arm Muscle" else "Right Arm Muscle"
                        metricId.contains("leg_muscle") -> if (metricId.startsWith("left")) "Left Leg Muscle" else "Right Leg Muscle"
                        metricId == "trunk_muscle_kg" -> "Trunk Muscle"
                        metricId.contains("arm_fat") -> if (metricId.startsWith("left")) "Left Arm Fat" else "Right Arm Fat"
                        metricId.contains("leg_fat") -> if (metricId.startsWith("left")) "Left Leg Fat" else "Right Leg Fat"
                        metricId == "trunk_fat_kg" -> "Trunk Fat"
                        metricId == "fat_free_mass_kg" -> "Lean Body Weight"
                        metricId == "muscle_mass_kg" -> "Total Muscle Weight"
                        metricId == "muscle_rate_pct" -> "Total Muscle Percentage"
                        metricId == "bcm_kg" -> "Active Cell Weight"
                        metricId == "protein_mass_kg" -> "Body Protein Weight"
                        else -> "Body Mineral Weight"
                    }
                }
                MetricResearchEntry(
                    metricId = metricId,
                    plainTitle = title,
                    whatItTellsYou = when {
                        metricId == "bilateral_muscle_symmetry_idx" -> "This balance number compares muscle between your left and right arms and legs. Differences under 4 percent are typical everyday asymmetry from handedness."
                        metricId == "waist_hip_ratio" -> "Waist-to-hip balance compares abdominal midsection girth with hip width. Lower central fat relative to hips aligns with steadier cardiovascular and metabolic risk."
                        metricId.endsWith("_fat_pct") -> "Regional fat percentage estimates how much of that specific body region is adipose tissue, helping spot midsection versus limb fat trends."
                        metricId.endsWith("_muscle_pct") -> "Regional muscle percentage compares muscle development in that limb or torso region with a typical balanced reference for your weight."
                        metricId.startsWith("bone_") || metricId == "mineral_mass_kg" -> "Bone and mineral estimates reflect skeletal frame mass supporting your posture and muscles. Weight-bearing exercise and adequate calcium and vitamin D support bone density over years."
                        metricId.startsWith("protein_") -> "Body protein supports muscle repair, enzymes, and tissue strength. Consistent protein meals and hydration keep protein percentage steady."
                        else -> "Lean muscle tissue drives everyday movement, joint stability, and resting calorie burn. Protecting or slowly building skeletal muscle supports healthy aging and weight stability."
                    },
                    suitableRangeExplanation = "Healthy lean tissue and skeletal muscle ranges scale naturally with your ${anthropometry.heightCm.toInt()} centimeters height and biological sex, with adult $sexText typically carrying ${fmt(smmLowPct)} to ${fmt(smmHighPct)} percent skeletal muscle.",
                    referenceRange = refRange,
                    suitableZones = if (metricId == "bilateral_muscle_symmetry_idx") {
                        listOf(
                            SuitableZoneBand("Symmetric", "0 to 4 percent difference", "Well-balanced left and right limb development."),
                            SuitableZoneBand("Noticeable Offset", "4 to 8 percent difference", "Normal for dominant-side sports; single-limb exercises can even things out."),
                            SuitableZoneBand("Large Gap", "Above 8 percent difference", "Consider bilateral strength work or recovery after past limb injury."),
                        )
                    } else {
                        listOf(
                            SuitableZoneBand("Building Reserve", "Below healthy band", "Focus on gradual strength work and steady daily protein."),
                            SuitableZoneBand("Healthy Range", "Inside suitable target band", "Supports daily energy, posture, and joint protection."),
                            SuitableZoneBand("Athletic Level", "Above upper target", "Indicates dense lean muscle mass from consistent strength training."),
                        )
                    },
                    habitsBelowRange = listOf(
                        "Perform full-body resistance training 2 to 3 days weekly focusing on major movements like squats, pushes, and rows.",
                        "Spread dietary protein evenly across breakfast, lunch, and dinner, paired with 7 to 8 hours of sleep.",
                    ),
                    habitsInRange = GENERAL_IN_RANGE_HABITS,
                    habitsAboveRange = if (metricId == "bilateral_muscle_symmetry_idx") {
                        listOf(
                            "Begin strength sets with your non-dominant arm or leg and match the heavier side's repetitions rather than exceeding them.",
                            "Stand evenly weighted on both feet and pull both handles with equal tension during handlebar scans.",
                        )
                    } else {
                        listOf(
                            "Maintain regular recovery days, sleep consistency, and hydration to preserve your high lean tissue reserve.",
                            "Fuel heavy training days adequately so muscle glycogen stays replenished.",
                        )
                    },
                    wellnessNote = WELLNESS_NOTE,
                    citations = listOf(CITE_JANSSEN_2000, CITE_KYLE_2004, CITE_CUNNINGHAM_1980),
                )
            }

            // Energy burn & Composite Score
            else -> {
                val (lowB, highB, minB, maxB, title) = when (metricId) {
                    "bmr_kcal" -> listOf(if (isMale) 1500.0 else 1200.0, if (isMale) 2100.0 else 1750.0, 900.0, 2800.0) to "Resting Daily Calorie Burn"
                    "tdee_sedentary_kcal" -> listOf(if (isMale) 1800.0 else 1450.0, if (isMale) 2500.0 else 2100.0, 1100.0, 3400.0) to "Sedentary Daily Calorie Need"
                    "tdee_kcal" -> listOf(if (isMale) 2100.0 else 1700.0, if (isMale) 3000.0 else 2500.0, 1400.0, 4200.0) to "Active Daily Calorie Need"
                    "dci_kcal" -> listOf(if (isMale) 1700.0 else 1450.0, if (isMale) 2700.0 else 2250.0, 1200.0, 3800.0) to "Recommended Daily Calories"
                    "metabolic_age_years" -> listOf(18.0, age.toDouble().coerceAtLeast(22.0), 18.0, 85.0) to "Metabolic Body Age"
                    "health_evaluation_grade" -> listOf(3.0, 5.0, 1.0, 5.0) to "Health Evaluation"
                    else -> listOf(75.0, 100.0, 25.0, 100.0) to "Overall Body Score"
                }.let { (nums, lbl) ->
                    Triple(nums[0], nums[1], nums[2]) to Pair(nums[3], lbl)
                }.let { (trio, p) ->
                    Quint(trio.first, trio.second, trio.third, p.first, p.second)
                }
                MetricResearchEntry(
                    metricId = metricId,
                    plainTitle = title,
                    whatItTellsYou = if (metricId == "metabolic_age_years" || metricId == "composite_score" || metricId == "health_evaluation_grade") {
                        "This summary metric compares your lean mass, body fat, and visceral balance against typical benchmarks for your biological sex and age."
                    } else {
                        "Your daily energy numbers estimate how many calories your body burns at rest and across an ordinary day of movement. Building lean muscle raises resting calorie burn slightly over time."
                    },
                    suitableRangeExplanation = "Energy estimates depend closely on lean body mass, biological sex, age ($age years), and daily step count.",
                    referenceRange = MetricReferenceRange(minB, lowB, highB, maxB),
                    suitableZones = listOf(
                        SuitableZoneBand("Lower Estimate", "Below ${fmt(lowB)} ${unit.ifBlank { "" }}".trim(), "Typical for smaller frames or lighter lean mass."),
                        SuitableZoneBand("Typical Adult Band", "${fmt(lowB)} to ${fmt(highB)} ${unit.ifBlank { "" }}".trim(), "Matches average lean tissue energy needs for $sexText."),
                        SuitableZoneBand("High Output Band", "Above ${fmt(highB)} ${unit.ifBlank { "" }}".trim(), "Reflects higher lean mass or active daily movement."),
                    ),
                    habitsBelowRange = listOf(
                        "Add progressive resistance exercise and consistent daily steps rather than relying on overly strict calorie restriction.",
                        "Avoid extreme low-calorie diets that lower resting energy burn and lean tissue.",
                    ),
                    habitsInRange = GENERAL_IN_RANGE_HABITS,
                    habitsAboveRange = if (metricId == "metabolic_age_years") {
                        listOf(
                            "Focus on brisk daily walking, two weekly strength sessions, and steady sleep to gradually move metabolic age closer to calendar age.",
                            "Follow 4-week moving averages instead of day-to-day shifts.",
                        )
                    } else {
                        GENERAL_IN_RANGE_HABITS
                    },
                    wellnessNote = WELLNESS_NOTE,
                    citations = listOf(CITE_MIFFLIN_1990, CITE_CUNNINGHAM_1980),
                )
            }
        }
    }

    fun forRecoverySignal(
        signal: RecoverySignalKey,
        anthropometry: UserAnthropometry,
    ): MetricResearchEntry {
        if (signal == RecoverySignalKey.HYDRATION_ECW_TBW) {
            return forMetric("tbw_pct", anthropometry, "percent").copy(
                metricId = signal.name,
                plainTitle = signal.displayName,
            )
        }
        val (what, expl, range, zones, habitsLow, habitsHigh, cites) = when (signal) {
            RecoverySignalKey.SLEEP_DURATION -> Tuple7(
                "Sleep duration tracks how many hours of sleep were recorded before today's readiness score. Getting steady full nights restores nervous-system balance, muscle repair, and morning energy.",
                "Most healthy adults perform best with 7.0 to 9.0 hours of nightly sleep.",
                MetricReferenceRange(4.0, 7.0, 9.0, 11.0),
                listOf(
                    SuitableZoneBand("Short Sleep", "Under 7.0 hours", "Higher daytime fatigue and elevated morning heart rate."),
                    SuitableZoneBand("Healthy Target", "7.0 to 9.0 hours", "Supports immune recovery, mood, and training adaptation."),
                    SuitableZoneBand("Extended Catch-Up", "Over 9.0 hours", "Often follows heavy training or sleep debt recovery."),
                ),
                listOf("Keep a fixed wake time within 30 minutes daily and dim screens 45 minutes before bed.", "Keep bedrooms cool and limit late afternoon caffeine."),
                listOf("Keep consistent sleep timing across weekdays and weekends."),
                listOf(CITE_AHA_HR),
            )
            RecoverySignalKey.SLEEP_ARCHITECTURE -> Tuple7(
                "Sleep stages measure how much of your night went into Deep sleep for physical repair and Rapid Eye Movement sleep for memory and mental recovery.",
                "Together, Deep and Rapid Eye Movement sleep typically make up 30 to 45 percent of healthy adult sleep.",
                MetricReferenceRange(10.0, 30.0, 48.0, 65.0),
                listOf(
                    SuitableZoneBand("Fragmented", "Under 30 percent restorative stages", "Late meals, alcohol, or irregular sleep schedules can reduce deep sleep."),
                    SuitableZoneBand("Restorative", "30 to 48 percent", "Balanced physical and mental overnight recovery."),
                    SuitableZoneBand("Deep Rebound", "Above 48 percent", "Often occurs naturally after demanding exercise."),
                ),
                listOf("Avoid heavy meals within 3 hours of bedtime and keep evening lighting calm.", "Prioritize consistent wind-down habits."),
                listOf("Maintain steady evening routines and comfortable room temperature."),
                listOf(CITE_AHA_HR),
            )
            RecoverySignalKey.AUTONOMIC_HRV -> Tuple7(
                "Heart Rate Variability tracks tiny millisecond timing differences between heartbeats while you rest. Higher or steady values compared with your own 30-day average generally signal good recovery readiness.",
                "Unlike single cutoffs, your personal 30-day rolling baseline matters most, with typical adult morning values between 35 and 90 milliseconds.",
                MetricReferenceRange(15.0, 35.0, 90.0, 140.0),
                listOf(
                    SuitableZoneBand("Below Personal Baseline", "Under 35 milliseconds or noticeable drop", "Signals accumulated fatigue, poor sleep, dehydration, or early illness."),
                    SuitableZoneBand("Balanced Range", "35 to 90 milliseconds", "Steady autonomic nervous system balance for normal training."),
                    SuitableZoneBand("High Readiness", "Above 90 milliseconds", "Strong nervous-system recovery; supports challenging effort."),
                ),
                listOf("Ease training intensity slightly today, drink plenty of water, and aim for earlier sleep.", "Compare weekly trends rather than stressing over a single low morning."),
                listOf("Use high-readiness days for key strength or aerobic work while keeping recovery habits consistent."),
                listOf(CITE_AHA_HR),
            )
            RecoverySignalKey.RESTING_HR -> Tuple7(
                "Resting heart rate reflects how hard your heart works at complete rest. When rested and hydrated, morning resting heart rate stays at or slightly below your 30-day average.",
                "Adult resting pulse normally sits between 50 and 85 beats per minute, with steady fitness lowering it gradually over months.",
                MetricReferenceRange(38.0, 50.0, 82.0, 120.0),
                listOf(
                    SuitableZoneBand("Well Rested", "45 to 62 beats per minute", "Strong aerobic conditioning or thorough overnight recovery."),
                    SuitableZoneBand("Healthy Adult", "63 to 82 beats per minute", "Comfortable everyday resting range."),
                    SuitableZoneBand("Elevated Stress", "Above 85 beats per minute", "Can reflect dehydration, fatigue, poor sleep, or recent intense effort."),
                ),
                listOf("Verify you feel energized and well hydrated; mention unusually slow heart rate with dizziness to a doctor."),
                listOf("Schedule a light mobility or walking day and prioritize hydration and sleep if pulse is elevated above baseline."),
                listOf(CITE_AHA_HR),
            )
            RecoverySignalKey.TRAINING_STRAIN, RecoverySignalKey.HYDRATION_ECW_TBW -> Tuple7(
                "Recent training load summarizes workouts synced from Health Connect over the past 48 hours, weighting newer and longer sessions more heavily so rest days show recovery clearly.",
                "Balancing intense training days with lighter walking or rest days supports gradual fitness gains without overreaching.",
                MetricReferenceRange(0.0, 20.0, 180.0, 360.0),
                listOf(
                    SuitableZoneBand("Fresh", "0 to 45 minutes in 48 hours", "Muscles are rested and ready for structured training."),
                    SuitableZoneBand("Balanced Load", "45 to 180 minutes in 48 hours", "Productive weekly training stimulus with room for adaptation."),
                    SuitableZoneBand("Heavy Block", "Over 180 minutes in 48 hours", "Schedule a light day and prioritize protein and sleep."),
                ),
                listOf("Include 20 to 40 minutes of brisk walking or resistance work several days each week."),
                listOf("Pair heavy workout blocks with lighter recovery movement and extra sleep."),
                listOf(CITE_AHA_HR, CITE_MIFFLIN_1990),
            )
        }
        return MetricResearchEntry(
            metricId = signal.name,
            plainTitle = signal.displayName,
            whatItTellsYou = what,
            suitableRangeExplanation = expl,
            referenceRange = range,
            suitableZones = zones,
            habitsBelowRange = habitsLow,
            habitsInRange = GENERAL_IN_RANGE_HABITS,
            habitsAboveRange = habitsHigh,
            wellnessNote = WELLNESS_NOTE,
            citations = cites,
        )
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.1f", v)

    private data class Quint(val a: Double, val b: Double, val c: Double, val d: Double, val title: String)
    private data class Tuple7(
        val what: String,
        val expl: String,
        val range: MetricReferenceRange,
        val zones: List<SuitableZoneBand>,
        val below: List<String>,
        val above: List<String>,
        val cites: List<ResearchCitation>,
    )
}
