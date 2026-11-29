package org.opencult.scale.feature.bodymap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.FullBodyCompositionReport
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.designsystem.components.AnatomicalBodyMapCanvas
import org.opencult.scale.core.designsystem.components.AnatomicalSegment
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorRow
import org.opencult.scale.core.designsystem.components.OpenCultSectionHeader
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.SegmentTier
import org.opencult.scale.core.designsystem.components.dockScrollClearance
import kotlinx.collections.immutable.persistentListOf
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.sync.ActiveMemberSession
import java.util.Locale
import javax.inject.Inject

data class BodyMapUiState(
    val memberName: String = "Member",
    val biologicalSex: BiologicalSex = BiologicalSex.MALE,
    val latestMeasurement: MeasurementEntity? = null,
    val metrics: Map<String, Double?> = emptyMap(),
    val report: FullBodyCompositionReport? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BodyMapViewModel @Inject constructor(
    private val repository: OpenCultRepository,
    activeMemberSession: ActiveMemberSession,
) : ViewModel() {

    val uiState: StateFlow<BodyMapUiState> = combine(
        repository.observeActiveProfiles(),
        repository.observeAllMeasurements(),
        activeMemberSession.activeProfileId,
    ) { profiles, all, activeId ->
        val p = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        val latest = p?.let { prof -> all.firstOrNull { it.profileId == prof.id } }
        Triple(p, latest, latest?.let { repository.decodeMetricsJson(it.metricsJson) } ?: emptyMap())
    }.mapLatest { (profile, latest, metricsMap) ->
        val report = if (latest != null && profile != null) {
            repository.recalculateReportFromStored(latest, profile)
        } else {
            null
        }
        val sex = if (profile?.biologicalSex.equals("female", ignoreCase = true)) BiologicalSex.FEMALE else BiologicalSex.MALE
        BodyMapUiState(
            memberName = profile?.displayName ?: "Member",
            biologicalSex = sex,
            latestMeasurement = latest,
            metrics = metricsMap,
            report = report,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BodyMapUiState())
}

@Composable
fun BodyMapScreen(
    modifier: Modifier = Modifier,
    onOpenMetricDetail: (String) -> Unit = {},
    viewModel: BodyMapViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BodyMapContent(
        state = state,
        onOpenMetricDetail = onOpenMetricDetail,
        modifier = modifier,
    )
}

enum class BodyMapLayerMode(val label: String) {
    MUSCLE("Muscle"),
    FAT("Fat"),
}

@Composable
fun BodyMapContent(
    state: BodyMapUiState,
    modifier: Modifier = Modifier,
    onOpenMetricDetail: (String) -> Unit = {},
) {
    val colors = OpenCultTheme.colors
    val scroll = rememberScrollState()
    var selectedSegment by remember { mutableStateOf(AnatomicalSegment.TRUNK) }
    var layerMode by remember { mutableStateOf(BodyMapLayerMode.MUSCLE) }

    val latest = state.latestMeasurement
    val is8E = latest?.source == ScaleTier.CULT_PRO_8E.sourceWireName && state.report?.segmentalMuscle != null
    val report = state.report
    val pctStd = report?.segmentalMusclePctStd.orEmpty()
    val fatPctMap = report?.segmentalFatPctOfMass.orEmpty()

    fun tierForMuscle(pct: Double?): SegmentTier = when {
        pct == null -> SegmentTier.LOCKED
        pct >= 102.0 -> SegmentTier.OPTIMAL
        pct >= 94.0 -> SegmentTier.BALANCED
        else -> SegmentTier.ELEVATED
    }

    fun tierForFat(pct: Double?): SegmentTier = when {
        pct == null -> SegmentTier.LOCKED
        state.biologicalSex == BiologicalSex.FEMALE -> when {
            pct <= 25.0 -> SegmentTier.OPTIMAL
            pct <= 32.0 -> SegmentTier.BALANCED
            else -> SegmentTier.ELEVATED
        }
        else -> when {
            pct <= 18.0 -> SegmentTier.OPTIMAL
            pct <= 25.0 -> SegmentTier.BALANCED
            else -> SegmentTier.ELEVATED
        }
    }

    val segmentTiers = remember(pctStd, fatPctMap, is8E, layerMode, state.biologicalSex) {
        if (!is8E) {
            AnatomicalSegment.entries.associateWith { SegmentTier.LOCKED }
        } else if (layerMode == BodyMapLayerMode.MUSCLE) {
            mapOf(
                AnatomicalSegment.LEFT_ARM to tierForMuscle(pctStd["left_arm"]),
                AnatomicalSegment.RIGHT_ARM to tierForMuscle(pctStd["right_arm"]),
                AnatomicalSegment.TRUNK to tierForMuscle(pctStd["trunk"]),
                AnatomicalSegment.LEFT_LEG to tierForMuscle(pctStd["left_leg"]),
                AnatomicalSegment.RIGHT_LEG to tierForMuscle(pctStd["right_leg"]),
            )
        } else {
            mapOf(
                AnatomicalSegment.LEFT_ARM to tierForFat(fatPctMap["left_arm"]),
                AnatomicalSegment.RIGHT_ARM to tierForFat(fatPctMap["right_arm"]),
                AnatomicalSegment.TRUNK to tierForFat(fatPctMap["trunk"]),
                AnatomicalSegment.LEFT_LEG to tierForFat(fatPctMap["left_leg"]),
                AnatomicalSegment.RIGHT_LEG to tierForFat(fatPctMap["right_leg"]),
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = OpenCultTheme.spacing.screenHorizontal, vertical = 14.dp)
            .dockScrollClearance(),
        verticalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Body Segment Map",
                style = OpenCultTheme.typography.pageTitle,
                color = colors.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            OpenCultStatusChip(
                label = if (is8E) "Full Scan" else "Handles Needed",
                containerColor = if (is8E) colors.bentoSageSurface else colors.bentoPeachSurface,
                contentColor = if (is8E) colors.bentoSageMuted else colors.bentoPeachFlame,
            )
        }

        if (!is8E) {
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = colors.bentoPeachSurface,
                borderColor = colors.bentoPeachFlame.copy(alpha = 0.4f),
            ) {
                Text(
                    text = "Handlebar Scan Required",
                    style = OpenCultTheme.typography.sectionTitle,
                    color = colors.bentoPeachFlame,
                )
                Text(
                    text = "${state.memberName}'s latest reading used foot sensors only. Hold the handlebar grips during a weigh-in to measure arm, leg, and trunk composition.",
                    style = OpenCultTheme.typography.body,
                    color = colors.textPrimary,
                )
            }
        }

        OpenCultPillSelectorRow(
            options = persistentListOf(
                PillOption(BodyMapLayerMode.MUSCLE, "Muscle"),
                PillOption(BodyMapLayerMode.FAT, "Fat"),
            ),
            selected = layerMode,
            onSelect = { layerMode = it },
        )

        OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.elevatedSurface) {
            AnatomicalBodyMapCanvas(
                selectedSegment = selectedSegment,
                segmentTiers = segmentTiers,
                supports8Electrode = is8E,
                onSelectSegment = { selectedSegment = it },
            )
        }

        val segMuscle = report?.segmentalMuscle
        val segFat = report?.segmentalFat
        val (segKey, mKg, fKg) = when (selectedSegment) {
            AnatomicalSegment.LEFT_ARM -> Triple("left_arm", segMuscle?.leftArmKg, segFat?.leftArmKg)
            AnatomicalSegment.RIGHT_ARM -> Triple("right_arm", segMuscle?.rightArmKg, segFat?.rightArmKg)
            AnatomicalSegment.TRUNK -> Triple("trunk", segMuscle?.trunkKg, segFat?.trunkKg)
            AnatomicalSegment.LEFT_LEG -> Triple("left_leg", segMuscle?.leftLegKg, segFat?.leftLegKg)
            AnatomicalSegment.RIGHT_LEG -> Triple("right_leg", segMuscle?.rightLegKg, segFat?.rightLegKg)
        }
        val mPct = pctStd[segKey]
        val fPct = fatPctMap[segKey]

        val selectedMetricId = when (selectedSegment) {
            AnatomicalSegment.LEFT_ARM -> if (layerMode == BodyMapLayerMode.MUSCLE) "left_arm_muscle_kg" else "left_arm_fat_kg"
            AnatomicalSegment.RIGHT_ARM -> if (layerMode == BodyMapLayerMode.MUSCLE) "right_arm_muscle_kg" else "right_arm_fat_kg"
            AnatomicalSegment.TRUNK -> if (layerMode == BodyMapLayerMode.MUSCLE) "trunk_muscle_kg" else "trunk_fat_kg"
            AnatomicalSegment.LEFT_LEG -> if (layerMode == BodyMapLayerMode.MUSCLE) "left_leg_muscle_kg" else "left_leg_fat_kg"
            AnatomicalSegment.RIGHT_LEG -> if (layerMode == BodyMapLayerMode.MUSCLE) "right_leg_muscle_kg" else "right_leg_fat_kg"
        }
        val selectedPctMetricId = when (selectedSegment) {
            AnatomicalSegment.LEFT_ARM -> if (layerMode == BodyMapLayerMode.MUSCLE) "left_arm_muscle_pct" else "left_arm_fat_pct"
            AnatomicalSegment.RIGHT_ARM -> if (layerMode == BodyMapLayerMode.MUSCLE) "right_arm_muscle_pct" else "right_arm_fat_pct"
            AnatomicalSegment.TRUNK -> if (layerMode == BodyMapLayerMode.MUSCLE) "trunk_muscle_pct" else "trunk_fat_pct"
            AnatomicalSegment.LEFT_LEG -> if (layerMode == BodyMapLayerMode.MUSCLE) "left_leg_muscle_pct" else "left_leg_fat_pct"
            AnatomicalSegment.RIGHT_LEG -> if (layerMode == BodyMapLayerMode.MUSCLE) "right_leg_muscle_pct" else "right_leg_fat_pct"
        }

        OpenCultBentoCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = if (layerMode == BodyMapLayerMode.MUSCLE) colors.bentoLavenderSurface else colors.bentoPeachSurface,
            onClick = { onOpenMetricDetail(selectedMetricId) },
        ) {
            Text(
                text = "${selectedSegment.displayName} (${state.memberName}) - ${layerMode.label}",
                style = OpenCultTheme.typography.sectionTitle,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))

            if (layerMode == BodyMapLayerMode.MUSCLE) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Segment Muscle", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                        Text(
                            text = mKg?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--",
                            style = OpenCultTheme.typography.bentoStat,
                            color = colors.textPrimary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Percentage of Typical", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                        Text(
                            text = mPct?.let { String.format(Locale.US, "%.1f percent", it) } ?: "--",
                            style = OpenCultTheme.typography.bentoStat,
                            color = colors.textPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Regional Fat: " + (fKg?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--") +
                        (fPct?.let { String.format(Locale.US, " (%.1f percent)", it) } ?: ""),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textSecondary,
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Regional Fat Mass", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                        Text(
                            text = fKg?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--",
                            style = OpenCultTheme.typography.bentoStat,
                            color = colors.textPrimary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Segment Fat Percentage", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                        Text(
                            text = fPct?.let { String.format(Locale.US, "%.1f percent", it) } ?: "--",
                            style = OpenCultTheme.typography.bentoStat,
                            color = colors.textPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Segment Muscle: " + (mKg?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--") +
                        (mPct?.let { String.format(Locale.US, " (%.1f percent typical)", it) } ?: ""),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textSecondary,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenCultStatusChip(
                    label = "Open Mass Trend",
                    containerColor = colors.cobaltSubtle,
                    contentColor = colors.brandCobalt,
                    modifier = Modifier.openCultMicroPress(role = androidx.compose.ui.semantics.Role.Button) {
                        onOpenMetricDetail(selectedMetricId)
                    },
                )
                OpenCultStatusChip(
                    label = "Open Share Trend",
                    containerColor = colors.cardSurface,
                    contentColor = colors.textPrimary,
                    modifier = Modifier.openCultMicroPress(role = androidx.compose.ui.semantics.Role.Button) {
                        onOpenMetricDetail(selectedPctMetricId)
                    },
                )
            }
        }

        OpenCultSectionHeader(title = "Bilateral Symmetry & Fluid Balance")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
        ) {
            OpenCultBentoCard(
                modifier = Modifier.weight(1f),
                containerColor = colors.bentoSageSurface,
                onClick = { onOpenMetricDetail("bilateral_muscle_symmetry_idx") },
            ) {
                Text("Upper Symmetry", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                Text(
                    text = report?.upperSymmetryPct?.let { String.format(Locale.US, "%.1f percent", it) } ?: "--",
                    style = OpenCultTheme.typography.bentoStat,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Lower: " + (report?.lowerSymmetryPct?.let { String.format(Locale.US, "%.1f percent", it) } ?: "--"),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textSecondary,
                )
            }

            OpenCultBentoCard(
                modifier = Modifier.weight(1f),
                containerColor = colors.cardSurface,
                onClick = { onOpenMetricDetail("ecw_tbw_ratio") },
            ) {
                Text("Water Balance Ratio", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                Text(
                    text = report?.ecwTbwRatio?.let { String.format(Locale.US, "%.3f", it) } ?: "--",
                    style = OpenCultTheme.typography.bentoStat,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Limb Lean: " + (report?.appendicularLeanMassKg?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--"),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@Preview(name = "BodyMap Daylight Locked", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun BodyMapLockedPreview() {
    OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
        BodyMapContent(BodyMapUiState(memberName = "Souvik"))
    }
}
