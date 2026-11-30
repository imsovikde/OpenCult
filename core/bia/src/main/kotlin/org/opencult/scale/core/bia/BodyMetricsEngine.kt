/*
 * OpenCult Body Composition Engine (GPL-3.0-or-later)
 * Adapted and extended from openScale (oliexdev/openScale):
 * StandardImpedanceLib.kt, S400BodyComposition.kt, and Wla25BodyComposition.kt.
 * Copyright (C) 2026 OpenCult Contributors (org.opencult.scale)
 * Upstream openScale copyright (C) 2014-2026 oliexdev & openScale contributors.
 */
package org.opencult.scale.core.bia

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure JVM body composition calculator emitting all 61 PRD:M-01..M-61 parameters
 * aligned 1:1 with `PRD.md`, explicit [MetricProvenance], and [INV-03] plausibility gating.
 */
object BodyMetricsEngine {

    private const val WATER_DENSITY_36C = 0.99513
    private const val BAND_LOW_PRO_KHZ = 20.0
    private const val BAND_HIGH_PRO_KHZ = 100.0
    private const val COLE_FC_KHZ_M = 40.0
    private const val COLE_FC_KHZ_F = 48.0
    private const val COLE_ALPHA_M = 0.676
    private const val COLE_ALPHA_F = 0.664
    private const val K_ECW_M = 0.306
    private const val K_ECW_F = 0.316
    private const val R0_RINF_MAX_BRACKET = 5.0

    private data class ColeFit(val r0: Double, val rInf: Double)

    private fun coleMagnitude(r: Double, fKHz: Double, fcKHz: Double, alpha: Double): Double {
        val u = (fKHz / fcKHz).pow(alpha)
        val quarterTurn = alpha * PI / 2.0
        val denomRe = 1.0 + u * cos(quarterTurn)
        val denomIm = u * sin(quarterTurn)
        val denomSq = denomRe * denomRe + denomIm * denomIm
        val spread = r - 1.0
        return hypot(1.0 + spread * denomRe / denomSq, -spread * denomIm / denomSq)
    }

    private fun invertColeTwoBand(zLow: Double, zHigh: Double, male: Boolean): ColeFit? {
        if (zHigh <= 0.0 || zLow <= zHigh) return null
        val measured = zLow / zHigh
        val fc = if (male) COLE_FC_KHZ_M else COLE_FC_KHZ_F
        val alpha = if (male) COLE_ALPHA_M else COLE_ALPHA_F
        fun bandRatio(r: Double) =
            coleMagnitude(r, BAND_LOW_PRO_KHZ, fc, alpha) / coleMagnitude(r, BAND_HIGH_PRO_KHZ, fc, alpha)

        var lo = 1.0 + 1e-9
        var hi = R0_RINF_MAX_BRACKET
        if (bandRatio(hi) < measured) return null
        repeat(60) {
            val mid = (lo + hi) * 0.5
            if (bandRatio(mid) < measured) lo = mid else hi = mid
        }
        val ratio = (lo + hi) * 0.5
        val rInf = zLow / coleMagnitude(ratio, BAND_LOW_PRO_KHZ, fc, alpha)
        return ColeFit(r0 = ratio * rInf, rInf = rInf)
    }

    fun whoBmiCategory(bmi: Double): Pair<Double, String> = when {
        bmi < 18.5 -> 1.0 to "Underweight"
        bmi < 25.0 -> 2.0 to "Normal"
        bmi < 30.0 -> 3.0 to "Overweight"
        bmi < 35.0 -> 4.0 to "Obese I"
        bmi < 40.0 -> 5.0 to "Obese II"
        else -> 6.0 to "Obese III"
    }

    fun whoBmiLabelFromCode(code: Double?): String = when (code?.roundToInt()) {
        1 -> "Underweight"
        2 -> "Normal"
        3 -> "Overweight"
        4 -> "Obese I"
        5 -> "Obese II"
        6 -> "Obese III"
        else -> "--"
    }

    fun validatePlausibility(
        requestedTier: ScaleTier,
        weightKg: Double,
        heightCm: Double,
        dualFreqImpedance: DualFreqImpedance?,
        singleFreq50KhzOhm: Double?,
    ): Pair<ScaleTier, BiaPlausibilityResult> {
        require(weightKg in 2.0..400.0) { "weightKg out of physiological bounds: $weightKg" }
        require(heightCm in 50.0..260.0) { "heightCm out of bounds: $heightCm" }

        if (requestedTier == ScaleTier.CULT_PRO_8E) {
            if (dualFreqImpedance == null) {
                return ScaleTier.CULT_PRO_FEET_ONLY to BiaPlausibilityResult(
                    passed = false,
                    downgradedToFeetOnly = true,
                    reason = "Handle grip signals unavailable; measured with foot sensors only",
                )
            }
            val limbs = listOf(
                dualFreqImpedance.lowRightArmOhm,
                dualFreqImpedance.lowLeftArmOhm,
                dualFreqImpedance.lowRightLegOhm,
                dualFreqImpedance.lowLeftLegOhm,
                dualFreqImpedance.highRightArmOhm,
                dualFreqImpedance.highLeftArmOhm,
                dualFreqImpedance.highRightLegOhm,
                dualFreqImpedance.highLeftLegOhm,
            )
            val trunks = listOf(dualFreqImpedance.lowTrunkOhm, dualFreqImpedance.highTrunkOhm)
            val wb = dualFreqImpedance.wholeBody50KhzEquivalentOhm
            val limbsValid = limbs.all { it in 50.0..700.0 }
            val trunkValid = trunks.all { it in 5.0..120.0 }
            val wbValid = wb in 150.0..1200.0
            if (!limbsValid || !trunkValid || !wbValid) {
                return ScaleTier.CULT_PRO_FEET_ONLY to BiaPlausibilityResult(
                    passed = false,
                    downgradedToFeetOnly = true,
                    reason = "Handle grip signal out of expected bounds (${wb.round1()} ohms); measured with foot sensors only",
                )
            }
            return ScaleTier.CULT_PRO_8E to BiaPlausibilityResult(passed = true, downgradedToFeetOnly = false)
        }

        if (requestedTier == ScaleTier.CULT_BF01_4E && singleFreq50KhzOhm != null) {
            if (singleFreq50KhzOhm !in 150.0..1200.0) {
                return ScaleTier.CULT_PRO_FEET_ONLY to BiaPlausibilityResult(
                    passed = false,
                    downgradedToFeetOnly = true,
                    reason = "Foot sensor signal $singleFreq50KhzOhm ohms outside 150..1200 ohms",
                )
            }
            return ScaleTier.CULT_BF01_4E to BiaPlausibilityResult(passed = true, downgradedToFeetOnly = false)
        }

        return requestedTier to BiaPlausibilityResult(passed = true, downgradedToFeetOnly = false)
    }

    fun bodyTypeLabelFromCode(code: Double?): String = when (code?.roundToInt()) {
        1 -> "Slim"
        2 -> "Balanced Slim"
        3 -> "Lean Athletic"
        4 -> "Low Muscle"
        5 -> "Balanced"
        6 -> "Muscular"
        7 -> "Hidden Obesity"
        8 -> "Overfat"
        9 -> "Heavy Muscular"
        else -> "--"
    }

    fun fatGradeLabelFromCode(code: Double?): String = when (code?.roundToInt()) {
        1 -> "Lean"
        2 -> "Healthy"
        3 -> "Overfat"
        4 -> "Obese"
        else -> "--"
    }

    fun healthEvaluationLabelFromCode(code: Double?): String = when (code?.roundToInt()) {
        1 -> "Needs Care"
        2 -> "Fair"
        3 -> "Balanced"
        4 -> "Strong"
        5 -> "Excellent"
        else -> "--"
    }

    fun calculate(
        anthropometry: UserAnthropometry,
        requestedTier: ScaleTier,
        weightKg: Double,
        heartRateBpm: Int? = null,
        dualFreqImpedance: DualFreqImpedance? = null,
        singleFreq50KhzOhm: Double? = null,
    ): FullBodyCompositionReport {
        val (tier, plausibility) = validatePlausibility(
            requestedTier = requestedTier,
            weightKg = weightKg,
            heightCm = anthropometry.heightCm,
            dualFreqImpedance = dualFreqImpedance,
            singleFreq50KhzOhm = singleFreq50KhzOhm,
        )

        val heightM = anthropometry.heightCm / 100.0
        val sexCode = if (anthropometry.sex == BiologicalSex.MALE) 1.0 else 0.0
        val rawBmi = weightKg / (heightM * heightM)
        val (rawBmiCategoryCode, rawBmiCategoryLabel) = whoBmiCategory(rawBmi)

        // Devine (1974) Ideal Body Weight (M-04)
        val heightInches = anthropometry.heightCm / 2.54
        val devineBase = if (anthropometry.sex == BiologicalSex.MALE) 50.0 else 45.5
        val rawIdealWeightKg = (devineBase + 2.3 * (heightInches - 60.0)).coerceIn(35.0, 140.0)
        val rawWeightDeltaToTarget = weightKg - (anthropometry.targetWeightKg ?: rawIdealWeightKg)
        val rawObesityDegreePct = ((weightKg - rawIdealWeightKg) / rawIdealWeightKg) * 100.0

        val validHr = heartRateBpm?.takeIf { it in 25..240 }

        val z50 = when (tier) {
            ScaleTier.CULT_PRO_8E -> dualFreqImpedance!!.wholeBody50KhzEquivalentOhm
            ScaleTier.CULT_BF01_4E, ScaleTier.CULT_PRO_FEET_ONLY ->
                singleFreq50KhzOhm?.takeIf { it in 150.0..1200.0 }
            else -> null
        }
        val zHigh = if (tier == ScaleTier.CULT_PRO_8E && dualFreqImpedance != null) {
            dualFreqImpedance.wholeBodyHighOhm
        } else {
            null
        }

        val coleFit: ColeFit?
        val coleR0: Double?
        val coleRinf: Double?
        if (tier == ScaleTier.CULT_PRO_8E && dualFreqImpedance != null) {
            val zLow = dualFreqImpedance.wholeBodyLowOhm
            val zHi = dualFreqImpedance.wholeBodyHighOhm
            coleFit = invertColeTwoBand(zLow, zHi, male = anthropometry.sex == BiologicalSex.MALE)
            val r0Max = maxOf(zLow, 1400.0)
            val r0Min = minOf(zLow, r0Max)
            val rInfMin = minOf(120.0, zHi)
            val rInfMax = maxOf(rInfMin, zHi)
            coleR0 = coleFit?.r0 ?: (zLow + (zLow - zHi) * 0.42).coerceIn(r0Min, r0Max)
            coleRinf = coleFit?.rInf ?: (zHi - (zLow - zHi) * 0.36).coerceIn(rInfMin, rInfMax)
        } else {
            coleFit = null
            coleR0 = null
            coleRinf = null
        }

        val rawStandardWeightKg = (22.0 * heightM * heightM).coerceIn(35.0, 140.0)
        val hasBia = z50 != null && tier != ScaleTier.MANUAL_OR_IMPORT
        val bmi: Double? = if (hasBia) rawBmi else null
        val bmiCategoryCode: Double? = if (hasBia) rawBmiCategoryCode else null
        val bmiCategoryLabel: String? = if (hasBia) rawBmiCategoryLabel else null
        val idealWeightKg: Double? = if (hasBia) rawIdealWeightKg else null
        val weightDeltaToTarget: Double? = if (hasBia) rawWeightDeltaToTarget else null
        val obesityDegreePct: Double? = if (hasBia) rawObesityDegreePct else null
        val standardWeightKg: Double? = if (hasBia) rawStandardWeightKg else null
        val cardiacIndexScore: Int? = if (hasBia) {
            validHr?.let { hr ->
                val idealHr = if (anthropometry.athleteMode) 56.0 else 66.0
                (100.0 - abs(hr - idealHr) * 1.15).roundToInt().coerceIn(30, 99)
            }
        } else {
            null
        }
        val compositionProvenance = when {
            tier == ScaleTier.CULT_PRO_8E -> MetricProvenance.DERIVED_8E_BIA
            hasBia -> MetricProvenance.DERIVED_4E_BIA
            else -> MetricProvenance.UNAVAILABLE_ON_TIER
        }
        val estimateProvenance = if (hasBia) {
            MetricProvenance.ANTHROPOMETRIC_ESTIMATE
        } else {
            MetricProvenance.UNAVAILABLE_ON_TIER
        }
        val noBiaStatus = "Electrodes Not Touched"
        val isMale = anthropometry.sex == BiologicalSex.MALE
        val idealBf = if (isMale) 15.0 else 23.0

        val fatMassKg: Double?
        val fatFreeMassKg: Double?
        val bodyFatPct: Double?
        val fmi: Double?
        val ffmi: Double?
        val visceralFatIndex: Double?
        val visceralFatMassKg: Double?
        val subcutaneousFatPct: Double?
        val subcutaneousFatMassKg: Double?
        val tbwKg: Double?
        val tbwLiters: Double?
        val tbwPct: Double?
        val ecwTbwRatio: Double?
        val ecwKg: Double?
        val icwKg: Double?
        val ecwLiters: Double?
        val ecwPct: Double?
        val icwLiters: Double?
        val icwPct: Double?
        val bcmKg: Double?
        val skeletalMuscleMassKg: Double?
        val smmPct: Double?
        val boneMassKg: Double?
        val boneMineralPct: Double?
        val mineralMassKg: Double?
        val muscleMassKg: Double?
        val totalMuscleRatePct: Double?
        val smi: Double?
        val proteinMassKg: Double?
        val proteinPct: Double?
        val muscleToFatRatio: Double?
        val bmr: Int?
        val tdeeSedentary: Int?
        val tdee: Int?
        val metabolicAge: Int?
        val score: Int?
        val segMuscle: SegmentalMass?
        val segFat: SegmentalMass?
        val segMusclePctStd: Map<String, Double>
        val segFatPctOfMass: Map<String, Double>
        val bilateralSym: Double?
        val upperSym: Double?
        val lowerSym: Double?
        val almKg: Double?
        val asmi: Double?
        val weightControlKgVal: Double?
        val fatControlKgVal: Double?
        val muscleControlKgVal: Double?
        val bodyTypeCode: Int?
        val physiqueTypeLabel: String?
        val fatGradeCode: Int?
        val fatGradeLabel: String?
        val healthEvaluationCode: Int?
        val healthEvaluationLabel: String?
        val dciKcalVal: Int?
        val waistHipRatioVal: Double?

        val refArmM = weightKg * 0.036
        val refTrunkM = weightKg * 0.20
        val refLegM = weightKg * 0.088

        if (hasBia) {
            val z50Val = z50
            val h2OverZ = (anthropometry.heightCm * anthropometry.heightCm) / z50Val
            val baseFfm = if (isMale) {
                -10.68 + 0.65 * h2OverZ + 0.26 * weightKg + 0.02 * z50Val
            } else {
                -9.53 + 0.69 * h2OverZ + 0.17 * weightKg + 0.02 * z50Val
            }
            val athleteOffset = if (anthropometry.athleteMode) 1.8 else 0.0
            val rawFfm = (baseFfm + athleteOffset).coerceIn(weightKg * 0.42, weightKg * 0.94)

            val fm = (weightKg - rawFfm).coerceIn(weightKg * 0.05, weightKg * 0.58)
            val ffm = (weightKg - fm).coerceAtLeast(1.0)
            val bf = ((fm / weightKg) * 100.0).coerceIn(5.0, 58.0)
            fatMassKg = fm
            fatFreeMassKg = ffm
            bodyFatPct = bf
            fmi = fm / (heightM * heightM)
            ffmi = ffm / (heightM * heightM)

            val vf = ((bf * 0.32) + (rawBmi * 0.18) + (if (isMale) 1.2 else 0.4) - 4.5).coerceIn(1.0, 30.0)
            val vfKg = fm * (0.06 + vf * 0.008).coerceIn(0.05, 0.28)
            visceralFatIndex = vf
            visceralFatMassKg = vfKg
            subcutaneousFatPct = (bf * 0.86).coerceIn(3.5, bf)
            subcutaneousFatMassKg = (fm - vfKg).coerceAtLeast(0.1)

            val tbw = (ffm * 0.732).coerceIn(weightKg * 0.28, weightKg * 0.72)
            tbwKg = tbw
            tbwLiters = tbw / WATER_DENSITY_36C
            tbwPct = (tbw / weightKg) * 100.0

            if (tier == ScaleTier.CULT_PRO_8E && dualFreqImpedance != null && coleR0 != null && coleR0 > 0.0) {
                val kEcw = if (isMale) K_ECW_M else K_ECW_F
                val ecwDeLorenzo = kEcw * ((anthropometry.heightCm * anthropometry.heightCm * sqrt(weightKg)) / coleR0).pow(2.0 / 3.0)
                val ratio = (ecwDeLorenzo / tbw.coerceAtLeast(1.0)).coerceIn(0.34, 0.45)
                val ecwMass = tbw * ratio
                val icwMass = tbw - ecwMass
                ecwTbwRatio = ratio
                ecwKg = ecwMass
                icwKg = icwMass
                ecwLiters = ecwMass / WATER_DENSITY_36C
                icwLiters = icwMass / WATER_DENSITY_36C
                ecwPct = (ecwMass / weightKg) * 100.0
                icwPct = (icwMass / weightKg) * 100.0
                bcmKg = (icwMass / 0.70).coerceAtMost(ffm * 0.72)
            } else {
                ecwTbwRatio = null
                ecwKg = null
                icwKg = null
                ecwLiters = null
                ecwPct = null
                icwLiters = null
                icwPct = null
                bcmKg = null
            }

            val janssen = ((anthropometry.heightCm * anthropometry.heightCm) / z50Val * 0.401) +
                (sexCode * 3.825) + (anthropometry.ageYears * -0.071) + 5.102
            val smm = janssen.coerceIn(weightKg * 0.18, ffm * 0.68)
            val bone = (ffm * (if (isMale) 0.053 else 0.049)).coerceIn(1.0, 5.8)
            val mineral = (bone * 1.18).coerceIn(1.2, 6.8)
            val muscle = (ffm - bone).coerceAtLeast(smm)
            val protein = (ffm - tbw - mineral).coerceAtLeast(weightKg * 0.08)

            skeletalMuscleMassKg = smm
            smmPct = (smm / weightKg) * 100.0
            boneMassKg = bone
            boneMineralPct = (bone / weightKg) * 100.0
            mineralMassKg = mineral
            muscleMassKg = muscle
            totalMuscleRatePct = (muscle / weightKg) * 100.0
            smi = smm / (heightM * heightM)
            proteinMassKg = protein
            proteinPct = (protein / weightKg) * 100.0
            muscleToFatRatio = smm / fm.coerceAtLeast(0.5)

            val bmrVal = (370.0 + 21.6 * ffm).roundToInt()
            bmr = bmrVal
            tdeeSedentary = (bmrVal * 1.2).roundToInt()
            val stepBonus = anthropometry.dailyStepsAvg?.let { ((it - 5000).coerceIn(0, 12000) * 0.04).roundToInt() } ?: 0
            tdee = (bmrVal * anthropometry.activityLevel.multiplier).roundToInt() + stepBonus
            metabolicAge = (anthropometry.ageYears + ((bf - idealBf) * 0.45).roundToInt()).coerceIn(18, 90)
            val compScore = (
                100.0 -
                    abs(bf - idealBf) * 1.4 -
                    abs(rawBmi - 22.0) * 1.6 -
                    (vf - 8.0).coerceAtLeast(0.0) * 1.5
                ).roundToInt().coerceIn(25, 99)
            score = compScore

            val targetWeight = (anthropometry.targetWeightKg ?: rawIdealWeightKg).coerceIn(30.0, 220.0)
            val wControl = targetWeight - weightKg
            weightControlKgVal = wControl
            fatControlKgVal = (weightKg * (idealBf / 100.0)) - fm
            val targetLeanMassKg = (targetWeight * (1.0 - idealBf / 100.0)).coerceAtLeast(weightKg * 0.45)
            val targetSmmKg = targetLeanMassKg * if (isMale) 0.56 else 0.50
            muscleControlKgVal = (targetSmmKg - smm).coerceAtLeast(0.0)

            val bfLow = if (isMale) 12.0 else 20.0
            val bfHigh = if (isMale) 22.0 else 30.0
            val bfAxis = when {
                bf < bfLow -> 0
                bf <= bfHigh -> 1
                else -> 2
            }
            val smmRef = weightKg * if (isMale) 0.40 else 0.34
            val smmAxis = when {
                smm < smmRef * 0.90 -> 0
                smm <= smmRef * 1.08 -> 1
                else -> 2
            }
            val bCode = bfAxis * 3 + smmAxis + 1
            bodyTypeCode = bCode
            physiqueTypeLabel = bodyTypeLabelFromCode(bCode.toDouble())
            val fgCode = when {
                bf < bfLow -> 1
                bf <= bfHigh -> 2
                bf <= bfHigh + 6.0 -> 3
                else -> 4
            }
            fatGradeCode = fgCode
            fatGradeLabel = fatGradeLabelFromCode(fgCode.toDouble())
            val evalCode = when {
                compScore < 55 -> 1
                compScore < 68 -> 2
                compScore < 80 -> 3
                compScore < 90 -> 4
                else -> 5
            }
            healthEvaluationCode = evalCode
            healthEvaluationLabel = healthEvaluationLabelFromCode(evalCode.toDouble())
            dciKcalVal = (
                bmrVal * anthropometry.activityLevel.multiplier *
                    when {
                        wControl < -1.5 -> 0.90
                        wControl > 1.5 -> 1.08
                        else -> 1.0
                    }
                ).roundToInt().coerceAtLeast(1000)
            waistHipRatioVal = (
                (if (isMale) 0.84 else 0.75) +
                    (vf - 6.0) * 0.011 +
                    (rawBmi - 22.0) * 0.004
                ).coerceIn(0.68, 1.15)

            if (tier == ScaleTier.CULT_PRO_8E && dualFreqImpedance != null) {
                val hCm = anthropometry.heightCm
                val cRa = ((0.38 * hCm).pow(2)) / dualFreqImpedance.highRightArmOhm
                val cLa = ((0.38 * hCm).pow(2)) / dualFreqImpedance.highLeftArmOhm
                val cTr = ((0.34 * hCm).pow(2)) / dualFreqImpedance.highTrunkOhm
                val cRl = ((0.52 * hCm).pow(2)) / dualFreqImpedance.highRightLegOhm
                val cLl = ((0.52 * hCm).pow(2)) / dualFreqImpedance.highLeftLegOhm

                val wRa = 0.08 * cRa / ((cRa + cLa) / 2.0)
                val wLa = 0.08 * cLa / ((cRa + cLa) / 2.0)
                val wTr = 0.45 * (cTr / ((cRa + cLa + cTr + cRl + cLl) / 5.0)).coerceIn(0.85, 1.15)
                val wRl = 0.195 * cRl / ((cRl + cLl) / 2.0)
                val wLl = 0.195 * cLl / ((cRl + cLl) / 2.0)
                val sumW = wRa + wLa + wTr + wRl + wLl

                val mLa = smm * (wLa / sumW)
                val mRa = smm * (wRa / sumW)
                val mTr = smm * (wTr / sumW)
                val mLl = smm * (wLl / sumW)
                val mRl = smm - mLa - mRa - mTr - mLl
                segMuscle = SegmentalMass(leftArmKg = mLa, rightArmKg = mRa, trunkKg = mTr, leftLegKg = mLl, rightLegKg = mRl)

                val fLaRaw = 0.075 * (2.0 - (cLa / ((cRa + cLa) / 2.0))).coerceIn(0.5, 1.5)
                val fRaRaw = 0.075 * (2.0 - (cRa / ((cRa + cLa) / 2.0))).coerceIn(0.5, 1.5)
                val fTrRaw = 0.53
                val fLlRaw = 0.16 * (2.0 - (cLl / ((cRl + cLl) / 2.0))).coerceIn(0.5, 1.5)
                val fRlRaw = 0.16 * (2.0 - (cRl / ((cRl + cLl) / 2.0))).coerceIn(0.5, 1.5)
                val sumF = fLaRaw + fRaRaw + fTrRaw + fLlRaw + fRlRaw

                val fLa = fm * (fLaRaw / sumF)
                val fRa = fm * (fRaRaw / sumF)
                val fTr = fm * (fTrRaw / sumF)
                val fLl = fm * (fLlRaw / sumF)
                val fRl = fm - fLa - fRa - fTr - fLl
                segFat = SegmentalMass(leftArmKg = fLa, rightArmKg = fRa, trunkKg = fTr, leftLegKg = fLl, rightLegKg = fRl)

                segMusclePctStd = mapOf(
                    "left_arm" to (mLa / refArmM * 100.0),
                    "right_arm" to (mRa / refArmM * 100.0),
                    "trunk" to (mTr / refTrunkM * 100.0),
                    "left_leg" to (mLl / refLegM * 100.0),
                    "right_leg" to (mRl / refLegM * 100.0),
                )
                segFatPctOfMass = mapOf(
                    "left_arm" to (fLa / (weightKg * 0.055) * 100.0),
                    "right_arm" to (fRa / (weightKg * 0.055) * 100.0),
                    "trunk" to (fTr / (weightKg * 0.45) * 100.0),
                    "left_leg" to (fLl / (weightKg * 0.18) * 100.0),
                    "right_leg" to (fRl / (weightKg * 0.18) * 100.0),
                )

                upperSym = (minOf(mLa, mRa) / maxOf(mLa, mRa).coerceAtLeast(0.01)) * 100.0
                lowerSym = (minOf(mLl, mRl) / maxOf(mLl, mRl).coerceAtLeast(0.01)) * 100.0
                val armDiffPct = abs(mLa - mRa) / ((mLa + mRa) / 2.0).coerceAtLeast(0.01) * 100.0
                val legDiffPct = abs(mLl - mRl) / ((mLl + mRl) / 2.0).coerceAtLeast(0.01) * 100.0
                bilateralSym = ((armDiffPct + legDiffPct) / 2.0)
                almKg = (mLa + mRa + mLl + mRl) * 1.18
                asmi = almKg / (heightM * heightM)
            } else {
                segMuscle = null
                segFat = null
                segMusclePctStd = emptyMap()
                segFatPctOfMass = emptyMap()
                bilateralSym = null
                upperSym = null
                lowerSym = null
                almKg = null
                asmi = null
            }
        } else {
            fatMassKg = null
            fatFreeMassKg = null
            bodyFatPct = null
            fmi = null
            ffmi = null
            visceralFatIndex = null
            visceralFatMassKg = null
            subcutaneousFatPct = null
            subcutaneousFatMassKg = null
            tbwKg = null
            tbwLiters = null
            tbwPct = null
            ecwTbwRatio = null
            ecwKg = null
            icwKg = null
            ecwLiters = null
            ecwPct = null
            icwLiters = null
            icwPct = null
            bcmKg = null
            skeletalMuscleMassKg = null
            smmPct = null
            boneMassKg = null
            boneMineralPct = null
            mineralMassKg = null
            muscleMassKg = null
            totalMuscleRatePct = null
            smi = null
            proteinMassKg = null
            proteinPct = null
            muscleToFatRatio = null
            bmr = null
            tdeeSedentary = null
            tdee = null
            metabolicAge = null
            score = null
            segMuscle = null
            segFat = null
            segMusclePctStd = emptyMap()
            segFatPctOfMass = emptyMap()
            bilateralSym = null
            upperSym = null
            lowerSym = null
            almKg = null
            asmi = null
            weightControlKgVal = null
            fatControlKgVal = null
            muscleControlKgVal = null
            bodyTypeCode = null
            physiqueTypeLabel = null
            fatGradeCode = null
            fatGradeLabel = null
            healthEvaluationCode = null
            healthEvaluationLabel = null
            dciKcalVal = null
            waistHipRatioVal = null
        }

        fun item(
            prdCode: String,
            id: String,
            label: String,
            value: Double?,
            unit: String,
            category: MetricCategory,
            provenance: MetricProvenance,
            statusLabel: String = if (value == null) "Unavailable" else "Recorded",
            decimals: Int = 1,
            formattedOverride: String? = null,
            isProOnly: Boolean = false,
            standardConsumerVisible: Boolean = true,
            referenceRange: MetricReferenceRange? = null,
            description: String = "",
        ): BodyMetricItem {
            val fmt = when {
                value == null -> "--"
                formattedOverride != null -> formattedOverride
                else -> formatNumber(value, decimals)
            }
            return BodyMetricItem(
                id = id,
                prdCode = prdCode,
                label = label,
                value = value,
                formattedValue = fmt,
                unit = unit,
                category = category,
                provenance = provenance,
                statusLabel = statusLabel,
                decimals = decimals,
                isProOnly = isProOnly,
                standardConsumerVisible = standardConsumerVisible,
                referenceRange = referenceRange,
                description = description,
            )
        }

        val targetGoalWeight = (anthropometry.targetWeightKg ?: rawIdealWeightKg).coerceIn(30.0, 220.0)
        val bfLowPct = if (isMale) 10.0 else 18.0
        val bfHighPct = if (isMale) 20.0 else 28.0
        val tbwLowPct = if (isMale) 52.0 else 47.0
        val tbwHighPct = if (isMale) 65.0 else 60.0
        val smmLowPct = if (isMale) 38.0 else 32.0
        val smmHighPct = if (isMale) 48.0 else 42.0
        val handlesOrNoBiaStatus = if (hasBia) "Handles Needed" else noBiaStatus

        val metricList = listOf(
            // Core Weight & Balance
            item(
                "M-01", "weight_kg", "Weight", weightKg, "kilograms", MetricCategory.CORE_WEIGHT,
                MetricProvenance.DIRECT_HARDWARE, "Measured", 2,
                referenceRange = if (hasBia) {
                    MetricReferenceRange(
                        min = (rawIdealWeightKg * 0.72).coerceAtLeast(30.0),
                        lowOptimal = (rawIdealWeightKg * 0.90).coerceAtLeast(35.0),
                        highOptimal = (rawIdealWeightKg * 1.10),
                        max = (rawIdealWeightKg * 1.45),
                    )
                } else {
                    null
                },
                description = "Total body weight measured directly on the scale.",
            ),
            item(
                "M-02", "bmi", "Body Mass Index", bmi, "kilograms per square meter", MetricCategory.CORE_WEIGHT,
                estimateProvenance,
                bmi?.let {
                    when {
                        it < 18.5 -> "Low"
                        it <= 24.9 -> "Healthy"
                        it < 30.0 -> "Above Target"
                        else -> "High"
                    }
                } ?: noBiaStatus,
                1,
                referenceRange = if (hasBia) MetricReferenceRange(14.0, 18.5, 24.9, 40.0) else null,
                description = "Body weight relative to your height squared, used as a broad screening reference.",
            ),
            item(
                "M-03", "who_bmi_category", "Body Mass Category", bmiCategoryCode, "", MetricCategory.CORE_WEIGHT,
                estimateProvenance, bmiCategoryLabel ?: noBiaStatus, 0, bmiCategoryLabel ?: "--",
                description = "Standard weight category derived from your height and weight.",
            ),
            item(
                "M-04", "ideal_weight_kg", "Healthy Target Weight", idealWeightKg, "kilograms", MetricCategory.CORE_WEIGHT,
                estimateProvenance, if (idealWeightKg != null) "Reference Band" else noBiaStatus, 1,
                referenceRange = idealWeightKg?.let {
                    MetricReferenceRange(it * 0.75, it * 0.92, it * 1.08, it * 1.35)
                },
                description = "Reference healthy weight estimated from your height and biological sex.",
            ),
            item(
                "M-05",
                "weight_delta_to_target_kg",
                "Weight Difference to Goal",
                weightDeltaToTarget,
                "kilograms",
                MetricCategory.CORE_WEIGHT,
                estimateProvenance,
                weightDeltaToTarget?.let { if (abs(it) <= 1.5) "On Target" else "Goal Difference" } ?: noBiaStatus,
                1,
                weightDeltaToTarget?.let { String.format(Locale.US, "%+.1f", it) },
                standardConsumerVisible = false,
                referenceRange = if (hasBia) MetricReferenceRange(-20.0, -1.5, 1.5, 20.0) else null,
                description = "Difference between today's weight and your saved goal weight.",
            ),

            // Heart Pulse
            item(
                "M-06", "heart_rate_bpm", "Standing Heart Rate", validHr?.toDouble(), "beats per minute", MetricCategory.CORE_WEIGHT,
                if (validHr != null) MetricProvenance.DIRECT_HARDWARE else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (validHr != null) (if (validHr in 50..90) "Steady" else "Elevated") else "Not Measured",
                0,
                referenceRange = MetricReferenceRange(40.0, 52.0, 82.0, 130.0),
                description = "Standing heart rate measured in beats per minute through the scale foot sensors.",
            ),
            item(
                "M-07", "cardiac_index_score", "Heart Health Score", cardiacIndexScore?.toDouble(), "out of 100", MetricCategory.CORE_WEIGHT,
                if (cardiacIndexScore != null) MetricProvenance.DERIVED_4E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (cardiacIndexScore != null) (if (cardiacIndexScore >= 75) "Strong" else "Keep Watching") else if (hasBia) "Not Measured" else noBiaStatus,
                0,
                referenceRange = if (hasBia) MetricReferenceRange(30.0, 75.0, 99.0, 100.0) else null,
                description = "Pulse readiness score comparing your measured standing pulse with typical resting norms.",
            ),

            // Tissue Electrical Signals (Hidden from Standard Consumer Lists, Kept for Engine Integrity)
            item(
                "M-08", "impedance_50khz_ohm", "Whole-Body Tissue Signal", z50, "ohms", MetricCategory.FLUID_BALANCE,
                if (z50 != null) MetricProvenance.DIRECT_HARDWARE else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (z50 != null) "Measured" else noBiaStatus, 1,
                standardConsumerVisible = false,
                referenceRange = MetricReferenceRange(250.0, 380.0, 620.0, 900.0),
                description = "Gentle electrical signal across body water used to estimate lean tissue.",
            ),
            item(
                "M-09", "impedance_high_ohm", "High-Frequency Tissue Signal", zHigh, "ohms", MetricCategory.FLUID_BALANCE,
                if (zHigh != null) MetricProvenance.DIRECT_HARDWARE else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (zHigh != null) "Handle Scan" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                standardConsumerVisible = false,
                description = "High-frequency electrical signal passing through fluid inside and outside your cells.",
            ),
            item(
                "M-10", "cole_r0_ohm", "Outer Fluid Signal", coleR0, "ohms", MetricCategory.FLUID_BALANCE,
                if (coleR0 != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (coleR0 != null) "Fluid Path" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                standardConsumerVisible = false,
                description = "Low-frequency signal estimate reflecting fluid circulating outside your cells.",
            ),
            item(
                "M-11", "cole_rinf_ohm", "Inner Cell Signal", coleRinf, "ohms", MetricCategory.FLUID_BALANCE,
                if (coleRinf != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (coleRinf != null) "Cell Path" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                standardConsumerVisible = false,
                description = "High-frequency signal estimate reflecting total cellular water pathways.",
            ),

            // Body Fat & Visceral Profile
            item(
                "M-12", "body_fat_pct", "Body Fat Percentage", bodyFatPct, "percent", MetricCategory.ADIPOSITY,
                compositionProvenance,
                bodyFatPct?.let {
                    when {
                        it < bfLowPct -> "Low"
                        it <= bfHighPct -> "Healthy"
                        else -> "Above Target"
                    }
                } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(5.0, bfLowPct, bfHighPct, 45.0),
                description = "Share of total body weight made up of essential and stored fat tissue.",
            ),
            item(
                "M-13", "fat_mass_kg", "Body Fat Weight", fatMassKg, "kilograms", MetricCategory.ADIPOSITY,
                compositionProvenance,
                bodyFatPct?.let { if (it <= bfHighPct) "Balanced" else "Above Target" } ?: noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(3.0, weightKg * (bfLowPct / 100.0), weightKg * (bfHighPct / 100.0), weightKg * 0.48),
                description = "Total weight of fat tissue carried across your body.",
            ),
            item(
                "M-14", "fmi_kg_m2", "Body Fat Height Ratio", fmi, "kilograms per square meter", MetricCategory.ADIPOSITY,
                compositionProvenance,
                fmi?.let { if (it <= (if (isMale) 6.0 else 9.0)) "Healthy" else "Elevated" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(1.5, if (isMale) 2.0 else 3.5, if (isMale) 6.0 else 9.0, 18.0),
                description = "Body fat weight divided by height squared, independent of muscle volume.",
            ),
            item(
                "M-15", "fat_free_mass_kg", "Lean Body Weight", fatFreeMassKg, "kilograms", MetricCategory.ADIPOSITY,
                compositionProvenance,
                if (fatFreeMassKg != null) "Lean Total" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(targetGoalWeight * 0.55, targetGoalWeight * 0.72, targetGoalWeight * 0.88, targetGoalWeight * 1.15),
                description = "Combined weight of skeletal muscle, organs, water, protein, and bone.",
            ),
            item(
                "M-16", "ffmi_kg_m2", "Lean Mass Height Ratio", ffmi, "kilograms per square meter", MetricCategory.ADIPOSITY,
                compositionProvenance,
                ffmi?.let { if (it >= (if (isMale) 18.0 else 15.0)) "Strong" else "Baseline" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(12.0, if (isMale) 17.5 else 14.5, if (isMale) 22.0 else 18.5, 27.0),
                description = "Height-adjusted lean body mass tracking muscular development over time.",
            ),
            item(
                "M-17", "subcutaneous_fat_pct", "Under-Skin Fat Percentage", subcutaneousFatPct, "percent", MetricCategory.ADIPOSITY,
                compositionProvenance,
                subcutaneousFatPct?.let { if (it <= bfHighPct * 0.88) "Healthy" else "Elevated" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(4.0, bfLowPct * 0.85, bfHighPct * 0.88, 38.0),
                description = "Fat stored directly beneath the skin surface.",
            ),
            item(
                "M-18", "subcutaneous_fat_mass_kg", "Under-Skin Fat Weight", subcutaneousFatMassKg, "kilograms", MetricCategory.ADIPOSITY,
                compositionProvenance,
                if (subcutaneousFatMassKg != null) "Body Store" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(2.5, weightKg * 0.08, weightKg * 0.22, weightKg * 0.42),
                description = "Weight of fat tissue located beneath your skin.",
            ),
            item(
                "M-19", "visceral_fat_index", "Visceral Fat Level", visceralFatIndex, "level", MetricCategory.ADIPOSITY,
                compositionProvenance,
                visceralFatIndex?.let {
                    when {
                        it <= 9.0 -> "Healthy"
                        it <= 14.0 -> "Watch"
                        else -> "High"
                    }
                } ?: noBiaStatus,
                0,
                referenceRange = MetricReferenceRange(1.0, 1.0, 9.0, 24.0),
                description = "Estimated fat surrounding deep abdominal organs; levels 1 to 9 stay in the healthy zone.",
            ),
            item(
                "M-20", "obesity_degree_pct", "Weight Variation vs Ideal", obesityDegreePct, "percent", MetricCategory.ADIPOSITY,
                estimateProvenance,
                obesityDegreePct?.let { if (it in -10.0..10.0) "Balanced" else "Compared to Ideal" } ?: noBiaStatus,
                1,
                referenceRange = if (hasBia) MetricReferenceRange(-30.0, -10.0, 10.0, 50.0) else null,
                description = "Percentage difference above or below your healthy reference weight.",
            ),

            // Hydration & Body Fluids
            item(
                "M-21", "tbw_pct", "Total Body Water Percentage", tbwPct, "percent", MetricCategory.FLUID_BALANCE,
                compositionProvenance,
                tbwPct?.let { if (it in tbwLowPct..tbwHighPct) "Hydrated" else "Watch Hydration" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(35.0, tbwLowPct, tbwHighPct, 75.0),
                description = "Share of body weight held in blood, muscle fluid, and cellular hydration.",
            ),
            item(
                "M-22", "tbw_kg", "Total Body Water Weight", tbwKg, "kilograms", MetricCategory.FLUID_BALANCE,
                compositionProvenance,
                if (tbwKg != null) "Water Weight" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(weightKg * 0.35, weightKg * (tbwLowPct / 100.0), weightKg * (tbwHighPct / 100.0), weightKg * 0.72),
                description = "Total weight of water present across tissues and bloodstream.",
            ),
            item(
                "M-23", "tbw_liters", "Total Body Water Volume", tbwLiters, "liters", MetricCategory.FLUID_BALANCE,
                compositionProvenance,
                if (tbwLiters != null) "Total Fluid" else noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(weightKg * 0.35, weightKg * (tbwLowPct / 100.0), weightKg * (tbwHighPct / 100.0), weightKg * 0.72),
                description = "Total body hydration volume expressed in liters at normal body temperature.",
            ),
            item(
                "M-24", "ecw_liters", "Water Outside Cells", ecwLiters, "liters", MetricCategory.FLUID_BALANCE,
                if (ecwLiters != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (ecwLiters != null) "Outer Fluid" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                referenceRange = MetricReferenceRange(8.0, 12.0, 22.0, 32.0),
                description = "Fluid circulating outside cell walls, including bloodstream plasma and tissue fluid.",
            ),
            item(
                "M-25", "ecw_pct", "Water Outside Cells Percentage", ecwPct, "percent", MetricCategory.FLUID_BALANCE,
                if (ecwPct != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (ecwPct != null) "Outer Share" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                referenceRange = MetricReferenceRange(12.0, 18.0, 25.0, 32.0),
                description = "Percentage of total body weight stored outside individual cells.",
            ),
            item(
                "M-26", "icw_liters", "Water Inside Cells", icwLiters, "liters", MetricCategory.FLUID_BALANCE,
                if (icwLiters != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (icwLiters != null) "Inner Cell Fluid" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                referenceRange = MetricReferenceRange(14.0, 22.0, 36.0, 48.0),
                description = "Fluid stored inside healthy muscle and organ cells.",
            ),
            item(
                "M-27", "icw_pct", "Water Inside Cells Percentage", icwPct, "percent", MetricCategory.FLUID_BALANCE,
                if (icwPct != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (icwPct != null) "Inner Share" else handlesOrNoBiaStatus, 1,
                isProOnly = true,
                referenceRange = MetricReferenceRange(22.0, 30.0, 42.0, 50.0),
                description = "Percentage of total body weight held inside cells.",
            ),
            item(
                "M-28", "ecw_tbw_ratio", "Cellular Water Balance", ecwTbwRatio, "ratio", MetricCategory.FLUID_BALANCE,
                if (ecwTbwRatio != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (ecwTbwRatio != null) (if (ecwTbwRatio in 0.36..0.40) "Balanced" else "Keep Watching") else handlesOrNoBiaStatus, 3,
                isProOnly = true,
                referenceRange = MetricReferenceRange(0.32, 0.36, 0.40, 0.46),
                description = "Balance between fluid outside cells and total body water; steady values sit between 0.36 and 0.40.",
            ),

            // Muscle & Daily Energy
            item(
                "M-29", "skeletal_muscle_mass_kg", "Skeletal Muscle Weight", skeletalMuscleMassKg, "kilograms", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                if (skeletalMuscleMassKg != null) "Voluntary Muscle" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(weightKg * 0.22, weightKg * (smmLowPct / 100.0), weightKg * (smmHighPct / 100.0), weightKg * 0.60),
                description = "Voluntary muscle attaching to bones that drives movement, posture, and strength.",
            ),
            item(
                "M-30", "skeletal_muscle_pct", "Skeletal Muscle Percentage", smmPct, "percent", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                smmPct?.let { if (it >= smmLowPct) "Healthy" else "Low Reserve" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(20.0, smmLowPct, smmHighPct, 60.0),
                description = "Percentage of your total weight contributed by skeletal muscle.",
            ),
            item(
                "M-31", "smi_kg_m2", "Muscle Height Balance", smi, "kilograms per square meter", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                smi?.let { if (it >= (if (isMale) 7.0 else 5.7)) "Strong" else "Below Target" } ?: noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(4.0, if (isMale) 7.0 else 5.7, if (isMale) 11.0 else 9.0, 14.0),
                description = "Height-scaled skeletal muscle level used to follow long-term strength.",
            ),
            item(
                "M-32", "muscle_mass_kg", "Total Muscle Weight", muscleMassKg, "kilograms", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                if (muscleMassKg != null) "Muscle Total" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(weightKg * 0.40, weightKg * 0.62, weightKg * 0.80, weightKg * 0.90),
                description = "Combined skeletal, smooth, and heart muscle weight across your body.",
            ),
            item(
                "M-33", "muscle_rate_pct", "Total Muscle Percentage", totalMuscleRatePct, "percent", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                totalMuscleRatePct?.let { if (it >= 62.0) "Healthy" else "Baseline" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(45.0, 62.0, 82.0, 92.0),
                description = "Percentage of body weight represented by total lean muscle mass.",
            ),
            item(
                "M-34", "muscle_to_fat_ratio", "Muscle to Fat Balance", muscleToFatRatio, "ratio", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                muscleToFatRatio?.let { if (it >= 1.6) "Athletic" else "Balanced" } ?: noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(0.5, 1.4, 3.0, 5.0),
                description = "Kilograms of skeletal muscle carried for every kilogram of body fat.",
            ),
            item(
                "M-35", "bcm_kg", "Active Cell Weight", bcmKg, "kilograms", MetricCategory.MUSCLE_METABOLIC,
                if (bcmKg != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (bcmKg != null) "Active Tissue" else handlesOrNoBiaStatus, 2,
                isProOnly = true,
                referenceRange = MetricReferenceRange(weightKg * 0.25, weightKg * 0.35, weightKg * 0.52, weightKg * 0.65),
                description = "Metabolically active cell mass inside muscles and major internal organs.",
            ),

            // Bone, Protein & Minerals
            item(
                "M-36", "bone_mass_kg", "Bone Weight", boneMassKg, "kilograms", MetricCategory.SKELETAL_PROTEIN,
                compositionProvenance,
                boneMassKg?.let { if (it >= (if (isMale) 2.5 else 2.0)) "Healthy" else "Low" } ?: noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(1.2, if (isMale) 2.5 else 1.9, if (isMale) 4.0 else 3.2, 5.5),
                description = "Estimated dry mineral weight of your skeleton.",
            ),
            item(
                "M-37", "bone_mineral_pct", "Bone Weight Percentage", boneMineralPct, "percent", MetricCategory.SKELETAL_PROTEIN,
                compositionProvenance,
                if (boneMineralPct != null) "Skeletal Share" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(2.0, 3.2, 5.0, 7.0),
                description = "Share of total body weight accounted for by bone mineral.",
            ),
            item(
                "M-38", "protein_mass_kg", "Body Protein Weight", proteinMassKg, "kilograms", MetricCategory.SKELETAL_PROTEIN,
                compositionProvenance,
                if (proteinMassKg != null) "Muscle Building" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(weightKg * 0.08, weightKg * 0.14, weightKg * 0.21, weightKg * 0.28),
                description = "Structural protein weight building muscle fibers, enzymes, and tissues.",
            ),
            item(
                "M-39", "protein_pct", "Body Protein Percentage", proteinPct, "percent", MetricCategory.SKELETAL_PROTEIN,
                compositionProvenance,
                proteinPct?.let { if (it in 14.0..22.0) "Healthy" else "Keep Watching" } ?: noBiaStatus,
                1,
                referenceRange = MetricReferenceRange(8.0, 14.0, 22.0, 28.0),
                description = "Protein share of total body weight; steady hydration supports healthy protein percentage.",
            ),
            item(
                "M-40", "mineral_mass_kg", "Body Mineral Weight", mineralMassKg, "kilograms", MetricCategory.SKELETAL_PROTEIN,
                compositionProvenance,
                if (mineralMassKg != null) "Essential Minerals" else noBiaStatus,
                2,
                referenceRange = MetricReferenceRange(1.5, 2.8, 4.8, 6.5),
                description = "Total bone and soft-tissue mineral content.",
            ),

            // Energy & Composite Score
            item(
                "M-41", "bmr_kcal", "Resting Daily Calorie Burn", bmr?.toDouble(), "calories per day", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance, if (bmr != null) "Lean Tissue Burn" else noBiaStatus, 0,
                referenceRange = MetricReferenceRange(900.0, if (isMale) 1500.0 else 1200.0, if (isMale) 2100.0 else 1750.0, 2800.0),
                description = "Daily calories burned at complete rest to sustain heartbeat, breathing, and organs.",
            ),
            item(
                "M-42", "tdee_sedentary_kcal", "Sedentary Daily Calorie Need", tdeeSedentary?.toDouble(), "calories per day", MetricCategory.MUSCLE_METABOLIC,
                if (tdeeSedentary != null) MetricProvenance.ANTHROPOMETRIC_ESTIMATE else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (tdeeSedentary != null) "Rest Day" else noBiaStatus,
                0,
                referenceRange = MetricReferenceRange(1100.0, 1600.0, 2400.0, 3400.0),
                description = "Estimated daily calorie need with light indoor movement.",
            ),
            item(
                "M-43", "tdee_kcal", "Active Daily Calorie Need", tdee?.toDouble(), "calories per day", MetricCategory.MUSCLE_METABOLIC,
                if (tdee != null) MetricProvenance.ANTHROPOMETRIC_ESTIMATE else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (tdee != null) anthropometry.activityLevel.label else noBiaStatus,
                0,
                referenceRange = MetricReferenceRange(1400.0, 1900.0, 2900.0, 4200.0),
                description = "Total daily energy need factoring in your activity level and daily steps.",
            ),
            item(
                "M-44", "metabolic_age_years", "Metabolic Body Age", metabolicAge?.toDouble(), "years", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                metabolicAge?.let { if (it <= anthropometry.ageYears) "Healthy Pace" else "Above Calendar Age" } ?: noBiaStatus,
                0,
                referenceRange = MetricReferenceRange(18.0, 18.0, anthropometry.ageYears.toDouble().coerceAtLeast(22.0), 85.0),
                description = "Estimated biological age comparing your body fat and lean tissue with typical age peers.",
            ),
            item(
                "M-45", "composite_score", "Overall Body Score", score?.toDouble(), "out of 100", MetricCategory.MUSCLE_METABOLIC,
                compositionProvenance,
                score?.let { if (it >= 80) "Strong" else "Baseline" } ?: noBiaStatus,
                0,
                referenceRange = MetricReferenceRange(25.0, 75.0, 100.0, 100.0),
                description = "Combined wellness score summarizing weight balance, body fat, and visceral fat.",
            ),

            // Segmental Muscle (Cult Smart Scale Pro Handles)
            item("M-46", "left_arm_muscle_kg", "Left Arm Muscle", segMuscle?.leftArmKg, "kilograms", MetricCategory.SEGMENTAL, if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segMusclePctStd["left_arm"]?.let { "${it.round1()} percent of typical" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, referenceRange = MetricReferenceRange(0.5, refArmM * 0.85, refArmM * 1.20, refArmM * 1.7), description = "Estimated lean muscle weight in your left arm."),
            item("M-47", "right_arm_muscle_kg", "Right Arm Muscle", segMuscle?.rightArmKg, "kilograms", MetricCategory.SEGMENTAL, if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segMusclePctStd["right_arm"]?.let { "${it.round1()} percent of typical" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, referenceRange = MetricReferenceRange(0.5, refArmM * 0.85, refArmM * 1.20, refArmM * 1.7), description = "Estimated lean muscle weight in your right arm."),
            item("M-48", "trunk_muscle_kg", "Trunk Muscle", segMuscle?.trunkKg, "kilograms", MetricCategory.SEGMENTAL, if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segMusclePctStd["trunk"]?.let { "${it.round1()} percent of typical" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, referenceRange = MetricReferenceRange(5.0, refTrunkM * 0.85, refTrunkM * 1.20, refTrunkM * 1.7), description = "Estimated lean muscle weight across your chest, abdomen, and back."),
            item("M-49", "left_leg_muscle_kg", "Left Leg Muscle", segMuscle?.leftLegKg, "kilograms", MetricCategory.SEGMENTAL, if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segMusclePctStd["left_leg"]?.let { "${it.round1()} percent of typical" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, referenceRange = MetricReferenceRange(2.0, refLegM * 0.85, refLegM * 1.20, refLegM * 1.7), description = "Estimated lean muscle weight in your left leg."),
            item("M-50", "right_leg_muscle_kg", "Right Leg Muscle", segMuscle?.rightLegKg, "kilograms", MetricCategory.SEGMENTAL, if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segMusclePctStd["right_leg"]?.let { "${it.round1()} percent of typical" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, referenceRange = MetricReferenceRange(2.0, refLegM * 0.85, refLegM * 1.20, refLegM * 1.7), description = "Estimated lean muscle weight in your right leg."),

            // Segmental Fat (Cult Smart Scale Pro Handles)
            item("M-51", "left_arm_fat_kg", "Left Arm Fat", segFat?.leftArmKg, "kilograms", MetricCategory.SEGMENTAL, if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segFat?.let { "${it.leftArmKg.round2()} kilograms (${segFatPctOfMass["left_arm"]?.round1() ?: "no"} percent)" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, description = "Estimated fat weight stored in your left arm."),
            item("M-52", "right_arm_fat_kg", "Right Arm Fat", segFat?.rightArmKg, "kilograms", MetricCategory.SEGMENTAL, if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segFat?.let { "${it.rightArmKg.round2()} kilograms (${segFatPctOfMass["right_arm"]?.round1() ?: "no"} percent)" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, description = "Estimated fat weight stored in your right arm."),
            item("M-53", "trunk_fat_kg", "Trunk Fat", segFat?.trunkKg, "kilograms", MetricCategory.SEGMENTAL, if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segFat?.let { "${it.trunkKg.round2()} kilograms (${segFatPctOfMass["trunk"]?.round1() ?: "no"} percent)" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, description = "Estimated fat weight stored around your midsection and torso."),
            item("M-54", "left_leg_fat_kg", "Left Leg Fat", segFat?.leftLegKg, "kilograms", MetricCategory.SEGMENTAL, if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segFat?.let { "${it.leftLegKg.round2()} kilograms (${segFatPctOfMass["left_leg"]?.round1() ?: "no"} percent)" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, description = "Estimated fat weight stored in your left leg."),
            item("M-55", "right_leg_fat_kg", "Right Leg Fat", segFat?.rightLegKg, "kilograms", MetricCategory.SEGMENTAL, if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER, segFat?.let { "${it.rightLegKg.round2()} kilograms (${segFatPctOfMass["right_leg"]?.round1() ?: "no"} percent)" } ?: handlesOrNoBiaStatus, 2, isProOnly = true, description = "Estimated fat weight stored in your right leg."),

            // Bilateral Symmetry
            item(
                "M-56",
                "bilateral_muscle_symmetry_idx",
                "Left and Right Muscle Balance",
                bilateralSym,
                "percent difference",
                MetricCategory.CIRCUMFERENCE_INDICES,
                if (bilateralSym != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                if (bilateralSym != null) {
                    "Arms ${upperSym?.round1() ?: "0"} percent, Legs ${lowerSym?.round1() ?: "0"} percent"
                } else {
                    handlesOrNoBiaStatus
                },
                1,
                isProOnly = true,
                referenceRange = MetricReferenceRange(0.0, 0.0, 4.0, 15.0),
                description = "Average left-versus-right muscle balance across upper and lower limbs.",
            ),
        ).let { baseMetrics ->
            baseMetrics + listOf(
                item(
                    "M-57",
                    "weight_control_kg",
                    "Recommended Weight Change",
                    weightControlKgVal,
                    "kilograms",
                    MetricCategory.CORE_WEIGHT,
                    if (weightControlKgVal != null) MetricProvenance.ANTHROPOMETRIC_ESTIMATE else MetricProvenance.UNAVAILABLE_ON_TIER,
                    weightControlKgVal?.let {
                        when {
                            it > 1.5 -> "Gain Goal"
                            it < -1.5 -> "Lose Goal"
                            else -> "On Target"
                        }
                    } ?: noBiaStatus,
                    1,
                    weightControlKgVal?.let { String.format(Locale.US, "%+.1f", it) },
                    referenceRange = MetricReferenceRange(-20.0, -1.5, 1.5, 20.0),
                    description = "Recommended weight adjustment toward your healthy reference or saved goal weight.",
                ),
                item(
                    "M-58",
                    "fat_control_kg",
                    "Recommended Fat Change",
                    fatControlKgVal,
                    "kilograms",
                    MetricCategory.ADIPOSITY,
                    compositionProvenance,
                    fatControlKgVal?.let {
                        when {
                            it < -1.5 -> "Reduce Fat"
                            it > 1.5 -> "Essential Reserve"
                            else -> "Healthy Fat"
                        }
                    } ?: noBiaStatus,
                    1,
                    fatControlKgVal?.let { String.format(Locale.US, "%+.1f", it) },
                    referenceRange = MetricReferenceRange(-20.0, -1.5, 1.5, 15.0),
                    description = "Estimated body fat adjustment needed to reach a balanced body fat level.",
                ),
                item(
                    "M-59",
                    "muscle_control_kg",
                    "Recommended Muscle Gain",
                    muscleControlKgVal,
                    "kilograms",
                    MetricCategory.MUSCLE_METABOLIC,
                    compositionProvenance,
                    muscleControlKgVal?.let { if (it >= 1.0) "Build Goal" else "Sufficient" } ?: noBiaStatus,
                    1,
                    muscleControlKgVal?.let { String.format(Locale.US, "%+.1f", it) },
                    referenceRange = MetricReferenceRange(0.0, 0.0, 1.0, 12.0),
                    description = "Suggested skeletal muscle gain target to reach your ideal lean body balance.",
                ),
                item(
                    "M-60",
                    "body_type_code",
                    "Overall Physique Type",
                    bodyTypeCode?.toDouble(),
                    "",
                    MetricCategory.MUSCLE_METABOLIC,
                    compositionProvenance,
                    physiqueTypeLabel ?: noBiaStatus,
                    0,
                    physiqueTypeLabel,
                    description = "Overall build category combining body fat level with skeletal muscle amount.",
                ),
                item(
                    "M-61",
                    "fat_grade",
                    "Body Fat Grade",
                    fatGradeCode?.toDouble(),
                    "",
                    MetricCategory.ADIPOSITY,
                    compositionProvenance,
                    fatGradeLabel ?: noBiaStatus,
                    0,
                    fatGradeLabel,
                    description = "Simple four-level body fat health summary tailored for your biological sex.",
                ),
                item(
                    "M-62",
                    "health_evaluation_grade",
                    "Health Evaluation",
                    healthEvaluationCode?.toDouble(),
                    "",
                    MetricCategory.MUSCLE_METABOLIC,
                    compositionProvenance,
                    healthEvaluationLabel ?: noBiaStatus,
                    0,
                    healthEvaluationLabel,
                    referenceRange = MetricReferenceRange(1.0, 3.0, 5.0, 5.0),
                    description = "Plain wellness rating combining weight balance, body fat level, and visceral balance.",
                ),
                item(
                    "M-63",
                    "dci_kcal",
                    "Recommended Daily Calories",
                    dciKcalVal?.toDouble(),
                    "calories per day",
                    MetricCategory.MUSCLE_METABOLIC,
                    if (dciKcalVal != null) MetricProvenance.ANTHROPOMETRIC_ESTIMATE else MetricProvenance.UNAVAILABLE_ON_TIER,
                    weightControlKgVal?.let {
                        when {
                            it < -1.5 -> "Gentle Fat Loss"
                            it > 1.5 -> "Lean Gain"
                            else -> "Daily Maintenance"
                        }
                    } ?: noBiaStatus,
                    0,
                    referenceRange = MetricReferenceRange(1200.0, if (isMale) 1700.0 else 1450.0, if (isMale) 2700.0 else 2250.0, 3800.0),
                    description = "Suggested daily food calories tuned to your resting burn, movement level, and weight goal.",
                ),
                item(
                    "M-64",
                    "standard_weight_kg",
                    "Standard Weight",
                    standardWeightKg,
                    "kilograms",
                    MetricCategory.CORE_WEIGHT,
                    estimateProvenance,
                    standardWeightKg?.let {
                        if (abs(weightKg - it) <= it * 0.08) "Balanced" else "Reference Point"
                    } ?: noBiaStatus,
                    1,
                    referenceRange = if (hasBia) MetricReferenceRange(18.5 * heightM * heightM, 20.0 * heightM * heightM, 24.0 * heightM * heightM, 29.9 * heightM * heightM) else null,
                    description = "Standard healthy body weight for your height based on an adult body mass target of twenty-two.",
                ),
                item(
                    "M-65",
                    "waist_hip_ratio",
                    "Waist-to-Hip Ratio",
                    waistHipRatioVal,
                    "ratio",
                    MetricCategory.CIRCUMFERENCE_INDICES,
                    if (waistHipRatioVal != null) MetricProvenance.ANTHROPOMETRIC_ESTIMATE else MetricProvenance.UNAVAILABLE_ON_TIER,
                    waistHipRatioVal?.let {
                        if (it <= (if (isMale) 0.90 else 0.85)) "Healthy Balance" else "Above Target"
                    } ?: handlesOrNoBiaStatus,
                    2,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(0.65, if (isMale) 0.80 else 0.72, if (isMale) 0.90 else 0.85, 1.10),
                    description = "Estimated waist-to-hip balance reflecting abdominal and lower-body shape distribution.",
                ),
                item(
                    "M-66",
                    "left_arm_fat_pct",
                    "Left Arm Fat Percentage",
                    segFatPctOfMass["left_arm"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segFatPctOfMass["left_arm"]?.let { if (it <= bfHighPct * 1.1) "Balanced" else "Elevated" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(5.0, bfLowPct * 0.85, bfHighPct * 1.10, 45.0),
                    description = "Estimated share of your left arm mass made up of fat tissue.",
                ),
                item(
                    "M-67",
                    "left_arm_muscle_pct",
                    "Left Arm Muscle Percentage",
                    segMusclePctStd["left_arm"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segMusclePctStd["left_arm"]?.let { if (it in 85.0..120.0) "Balanced" else "Training Zone" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(60.0, 85.0, 120.0, 150.0),
                    description = "Left arm skeletal muscle level compared with a typical balanced benchmark.",
                ),
                item(
                    "M-68",
                    "right_arm_fat_pct",
                    "Right Arm Fat Percentage",
                    segFatPctOfMass["right_arm"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segFatPctOfMass["right_arm"]?.let { if (it <= bfHighPct * 1.1) "Balanced" else "Elevated" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(5.0, bfLowPct * 0.85, bfHighPct * 1.10, 45.0),
                    description = "Estimated share of your right arm mass made up of fat tissue.",
                ),
                item(
                    "M-69",
                    "right_arm_muscle_pct",
                    "Right Arm Muscle Percentage",
                    segMusclePctStd["right_arm"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segMusclePctStd["right_arm"]?.let { if (it in 85.0..120.0) "Balanced" else "Training Zone" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(60.0, 85.0, 120.0, 150.0),
                    description = "Right arm skeletal muscle level compared with a typical balanced benchmark.",
                ),
                item(
                    "M-70",
                    "left_leg_fat_pct",
                    "Left Leg Fat Percentage",
                    segFatPctOfMass["left_leg"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segFatPctOfMass["left_leg"]?.let { if (it <= bfHighPct * 1.1) "Balanced" else "Elevated" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(5.0, bfLowPct * 0.85, bfHighPct * 1.10, 45.0),
                    description = "Estimated share of your left leg mass made up of fat tissue.",
                ),
                item(
                    "M-71",
                    "left_leg_muscle_pct",
                    "Left Leg Muscle Percentage",
                    segMusclePctStd["left_leg"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segMusclePctStd["left_leg"]?.let { if (it in 85.0..120.0) "Balanced" else "Training Zone" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(60.0, 85.0, 120.0, 150.0),
                    description = "Left leg skeletal muscle level compared with a typical balanced benchmark.",
                ),
                item(
                    "M-72",
                    "right_leg_fat_pct",
                    "Right Leg Fat Percentage",
                    segFatPctOfMass["right_leg"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segFatPctOfMass["right_leg"]?.let { if (it <= bfHighPct * 1.1) "Balanced" else "Elevated" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(5.0, bfLowPct * 0.85, bfHighPct * 1.10, 45.0),
                    description = "Estimated share of your right leg mass made up of fat tissue.",
                ),
                item(
                    "M-73",
                    "right_leg_muscle_pct",
                    "Right Leg Muscle Percentage",
                    segMusclePctStd["right_leg"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segMusclePctStd["right_leg"]?.let { if (it in 85.0..120.0) "Balanced" else "Training Zone" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(60.0, 85.0, 120.0, 150.0),
                    description = "Right leg skeletal muscle level compared with a typical balanced benchmark.",
                ),
                item(
                    "M-74",
                    "trunk_fat_pct",
                    "Trunk Fat Percentage",
                    segFatPctOfMass["trunk"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segFat != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segFatPctOfMass["trunk"]?.let { if (it <= bfHighPct * 1.1) "Balanced" else "Elevated" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(5.0, bfLowPct * 0.85, bfHighPct * 1.10, 45.0),
                    description = "Estimated share of your midsection and torso mass made up of fat tissue.",
                ),
                item(
                    "M-75",
                    "trunk_muscle_pct",
                    "Trunk Muscle Percentage",
                    segMusclePctStd["trunk"],
                    "percent",
                    MetricCategory.SEGMENTAL,
                    if (segMuscle != null) MetricProvenance.DERIVED_8E_BIA else MetricProvenance.UNAVAILABLE_ON_TIER,
                    segMusclePctStd["trunk"]?.let { if (it in 85.0..120.0) "Balanced" else "Training Zone" } ?: handlesOrNoBiaStatus,
                    1,
                    isProOnly = true,
                    referenceRange = MetricReferenceRange(60.0, 85.0, 120.0, 150.0),
                    description = "Torso skeletal muscle level compared with a typical balanced benchmark.",
                ),
            )
        }

        return FullBodyCompositionReport(
            effectiveTier = tier,
            plausibility = plausibility,
            weightKg = weightKg,
            heartRateBpm = validHr,
            cardiacIndexScore = cardiacIndexScore,
            bmi = bmi,
            whoBmiCategory = bmiCategoryLabel,
            idealWeightKg = idealWeightKg,
            weightDeltaToTargetKg = weightDeltaToTarget,
            standardWeightKg = standardWeightKg,
            hasMeasuredBia = hasBia,
            z50KhzOhm = z50,
            zHighKhzOhm = zHigh,
            coleR0Ohm = coleR0,
            coleRinfOhm = coleRinf,
            bodyFatPct = bodyFatPct,
            fatMassKg = fatMassKg,
            fmiKgPerM2 = fmi,
            fatFreeMassKg = fatFreeMassKg,
            ffmiKgPerM2 = ffmi,
            subcutaneousFatPct = subcutaneousFatPct,
            visceralFatIndex = visceralFatIndex,
            obesityDegreePct = obesityDegreePct,
            tbwPct = tbwPct,
            tbwKg = tbwKg,
            tbwLiters = tbwLiters,
            ecwLiters = ecwLiters,
            ecwPct = ecwPct,
            icwLiters = icwLiters,
            icwPct = icwPct,
            ecwKg = ecwKg,
            icwKg = icwKg,
            ecwTbwRatio = ecwTbwRatio,
            bcmKg = bcmKg,
            skeletalMuscleMassKg = skeletalMuscleMassKg,
            smiKgPerM2 = smi,
            boneMassKg = boneMassKg,
            proteinKg = proteinMassKg,
            bmrKcal = bmr,
            tdeeSedentaryKcal = tdeeSedentary,
            tdeeKcal = tdee,
            metabolicAgeYears = metabolicAge,
            compositeScore = score,
            segmentalMuscle = segMuscle,
            segmentalFat = segFat,
            segmentalMusclePctStd = segMusclePctStd,
            segmentalFatPctOfMass = segFatPctOfMass,
            bilateralSymmetryPct = bilateralSym,
            upperSymmetryPct = upperSym,
            lowerSymmetryPct = lowerSym,
            appendicularLeanMassKg = almKg,
            asmiKgPerM2 = asmi,
            weightControlKg = weightControlKgVal,
            fatControlKg = fatControlKgVal,
            muscleControlKg = muscleControlKgVal,
            physiqueType = physiqueTypeLabel,
            fatGrade = fatGradeLabel,
            dciKcal = dciKcalVal,
            waistHipRatio = waistHipRatioVal,
            healthEvaluation = healthEvaluationLabel,
            metrics = metricList,
        )
    }

    /**
     * Recomputes all 75 parameters (`M-01..M-75`) when a measurement is reassigned to another
     * member or when profile anthropometry changes, preserving stored hardware tier and raw impedance.
     */
    fun recalculateForProfile(
        anthropometry: UserAnthropometry,
        sourceWireName: String,
        weightKg: Double,
        heartRateBpm: Int?,
        impedance50KhzOhm: Double?,
        dualFreqImpedance: DualFreqImpedance?,
    ): FullBodyCompositionReport {
        val requestedTier = when {
            sourceWireName == ScaleTier.CULT_PRO_8E.sourceWireName && dualFreqImpedance != null -> ScaleTier.CULT_PRO_8E
            sourceWireName == ScaleTier.CULT_BF01_4E.sourceWireName && impedance50KhzOhm != null -> ScaleTier.CULT_BF01_4E
            else -> ScaleTier.CULT_PRO_FEET_ONLY
        }
        return calculate(
            anthropometry = anthropometry,
            requestedTier = requestedTier,
            weightKg = weightKg,
            heartRateBpm = heartRateBpm,
            dualFreqImpedance = dualFreqImpedance,
            singleFreq50KhzOhm = impedance50KhzOhm,
        )
    }

    fun formatStoredMetricValue(item: BodyMetricItem, storedValue: Double?): String {
        if (storedValue == null) return "--"
        if (item.id == "who_bmi_category") return whoBmiLabelFromCode(storedValue)
        if (item.id == "body_type_code") return bodyTypeLabelFromCode(storedValue)
        if (item.id == "fat_grade") return fatGradeLabelFromCode(storedValue)
        if (item.id == "health_evaluation_grade") return healthEvaluationLabelFromCode(storedValue)
        if (item.id in setOf("weight_delta_to_target_kg", "weight_control_kg", "fat_control_kg", "muscle_control_kg")) {
            return String.format(Locale.US, "%+.1f", storedValue)
        }
        return formatNumber(storedValue, item.decimals)
    }

    private fun formatNumber(value: Double, decimals: Int): String = when {
        decimals <= 0 -> value.roundToInt().toString()
        else -> String.format(Locale.US, "%.${decimals}f", value)
    }

    private fun Double.round1(): String = String.format(Locale.US, "%.1f", this)
    private fun Double.round2(): String = String.format(Locale.US, "%.2f", this)
}
