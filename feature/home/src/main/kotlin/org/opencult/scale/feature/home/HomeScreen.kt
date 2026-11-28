package org.opencult.scale.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricItem
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.FullBodyCompositionReport
import org.opencult.scale.core.bia.MetricCategory
import org.opencult.scale.core.bia.RecoveryInput
import org.opencult.scale.core.bia.RecoveryReadinessTier
import org.opencult.scale.core.bia.RecoveryScoreEngine
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.bia.filterForCapability
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.designsystem.components.CompositionBarSegment
import org.opencult.scale.core.designsystem.components.CompositionBreakdownBarCanvas
import org.opencult.scale.core.designsystem.components.HeroWeightSparkChart
import org.opencult.scale.core.designsystem.components.MetricSpectrumGaugeBarCanvas
import org.opencult.scale.core.designsystem.components.MetricTrendLineChart
import org.opencult.scale.core.designsystem.components.MetricTrendPoint
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultCalendarSheet
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorSheet
import org.opencult.scale.core.designsystem.components.OpenCultPrimaryButton
import org.opencult.scale.core.designsystem.components.OpenCultSectionHeader
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.OverviewWaveSparkline
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.RecoveryReadinessGaugeCanvas
import org.opencult.scale.core.designsystem.components.SleepStageSegment
import org.opencult.scale.core.designsystem.components.SleepStagesBreakdownBar
import org.opencult.scale.core.designsystem.components.SparkBarEntry
import org.opencult.scale.core.designsystem.components.dockScrollClearance
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.theme.OpenCultMotion
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.healthconnect.DailyHealthContext
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
import org.opencult.scale.core.healthconnect.RecoveryWithContext
import org.opencult.scale.core.sync.ActiveMemberSession
import org.opencult.scale.core.sync.SupabaseSyncEngine
import org.opencult.scale.core.sync.SyncStatusSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs

data class HomeDashboardUiState(
    val profiles: List<HouseholdProfileEntity> = emptyList(),
    val activeProfile: HouseholdProfileEntity? = null,
    val memberLockEnabled: Boolean = false,
    val selectedDate: LocalDate = LocalDate.now(),
    val measurements: List<MeasurementEntity> = emptyList(),
    val latestReport: FullBodyCompositionReport? = null,
    val pendingReviewMeasurements: List<MeasurementEntity> = emptyList(),
    val datesWithMeasurements: Set<LocalDate> = emptySet(),
    val savedDevices: List<ScaleDeviceEntity> = emptyList(),
    val dailyHealthContext: DailyHealthContext = DailyHealthContext(LocalDate.now(), null, null, null),
    val recoveryWithContext: RecoveryWithContext? = null,
    val hcGrantedCount: Int = 0,
    val missingHcPermissionsCount: Int = 0,
    val syncStatus: SyncStatusSnapshot = SyncStatusSnapshot(),
    val pendingOutboxCount: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: OpenCultRepository,
    private val activeMemberSession: ActiveMemberSession,
    private val healthConnectGateway: HealthConnectGateway,
    private val syncEngine: SupabaseSyncEngine,
) : ViewModel() {

    private val selectedDateFlow = MutableStateFlow(LocalDate.now())
    private val healthContextFlow = MutableStateFlow(DailyHealthContext(LocalDate.now(), null, null, null))
    private val recoveryContextFlow = MutableStateFlow(RecoveryHealthContext(LocalDate.now()))
    private val hcGrantedCountFlow = MutableStateFlow(0)
    private val missingHcCountFlow = MutableStateFlow(0)

    private val baseFlow = combine(
        repository.observeActiveProfiles(),
        repository.observeAllMeasurements(),
        selectedDateFlow,
        activeMemberSession.activeProfileId,
        activeMemberSession.memberLockEnabled,
    ) { profiles, allMeasurements, selDate, activeId, locked ->
        val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        val forMember = if (activeProfile != null) {
            allMeasurements.filter { it.profileId == activeProfile.id }
        } else {
            emptyList()
        }
        val pendingReview = allMeasurements.filter { it.assignmentState == "pending_review" }
        val dates = forMember.mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }.toSet()
        HomeDashboardUiState(
            profiles = profiles,
            activeProfile = activeProfile,
            memberLockEnabled = locked,
            selectedDate = selDate,
            measurements = forMember,
            pendingReviewMeasurements = pendingReview,
            datesWithMeasurements = dates,
        )
    }

    val uiState: StateFlow<HomeDashboardUiState> = combine(
        baseFlow,
        repository.observeDevices(),
        healthContextFlow,
        recoveryContextFlow,
        hcGrantedCountFlow,
    ) { base, devices, hcContext, recContext, hcPerms ->
        TelemetrySnapshotInput(base, devices, hcContext, recContext, hcPerms)
    }.mapLatest { input ->
        val base = input.base
        val latest = base.measurements.firstOrNull { it.localDate == base.selectedDate.toString() }
            ?: base.measurements.firstOrNull()
        val latestMetrics = latest?.let { repository.decodeMetricsJson(it.metricsJson) } ?: emptyMap()
        val rawReport = if (latest != null && base.activeProfile != null) {
            repository.recalculateReportFromStored(latest, base.activeProfile)
        } else {
            null
        }
        val hydratedReport = if (rawReport != null && latest != null) {
            rawReport.copy(
                metrics = rawReport.metrics.map { item ->
                    if (latestMetrics.containsKey(item.id)) {
                        val storedVal = latestMetrics[item.id]
                        item.copy(
                            value = storedVal,
                            formattedValue = BodyMetricsEngine.formatStoredMetricValue(item, storedVal),
                        )
                    } else {
                        item
                    }
                },
            )
        } else {
            null
        }
        val recReport = RecoveryScoreEngine.evaluate(
            RecoveryInput(
                measuredAtEpochMillis = System.currentTimeMillis(),
                sleepDurationMinutes = input.recContext.sleepDurationMinutes,
                sleepStages = input.recContext.sleepStages,
                hrvRmssdMs = input.recContext.hrvRmssdMs,
                hrvBaseline30dMs = input.recContext.hrvBaseline30dMs,
                restingHrBpm = input.recContext.restingHrBpm,
                restingHrBaseline30dBpm = input.recContext.restingHrBaseline30dBpm,
                scaleHrBpm = latest?.heartRateBpm,
                workoutsLast48h = input.recContext.workoutsLast48h,
                hasWorkoutHistoryAccess = input.recContext.hasExercisePermission,
                ecwTbwRatio = latestMetrics["ecw_tbw_ratio"],
                tbwPct = latestMetrics["tbw_pct"],
                sexIsMale = base.activeProfile?.biologicalSex != "female",
            ),
        )
        base.copy(
            latestReport = hydratedReport,
            savedDevices = input.devices,
            dailyHealthContext = input.hcContext,
            recoveryWithContext = RecoveryWithContext(input.recContext, recReport),
            hcGrantedCount = input.hcPerms,
        )
    }.combine(missingHcCountFlow) { state, missing ->
        state.copy(missingHcPermissionsCount = missing)
    }.combine(syncEngine.status) { state, sync ->
        state.copy(syncStatus = sync)
    }.combine(repository.observePendingOutboxCount()) { state, outboxCount ->
        state.copy(pendingOutboxCount = outboxCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeDashboardUiState())

    private data class TelemetrySnapshotInput(
        val base: HomeDashboardUiState,
        val devices: List<ScaleDeviceEntity>,
        val hcContext: DailyHealthContext,
        val recContext: RecoveryHealthContext,
        val hcPerms: Int,
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultProfileIfEmpty(syncEngine.currentAccountIdOrGuest())
            refreshHealthContext(LocalDate.now())
        }
    }

    fun selectActiveProfile(profileId: String) {
        activeMemberSession.selectActiveProfile(profileId)
    }

    fun setMemberLockEnabled(enabled: Boolean) {
        activeMemberSession.setMemberLockEnabled(enabled)
    }

    fun selectDate(date: LocalDate) {
        selectedDateFlow.value = date
        viewModelScope.launch { refreshHealthContext(date) }
    }

    fun refreshRecoveryOnResume() {
        viewModelScope.launch { refreshHealthContext(selectedDateFlow.value) }
    }

    private suspend fun refreshHealthContext(date: LocalDate) {
        val includeRhr = activeMemberSession.restingHrOptInEnabled.value
        val includeBg = activeMemberSession.backgroundHcReadEnabled.value
        val summary = runCatching {
            healthConnectGateway.getPermissionSummary(
                includeRestingHr = includeRhr,
                includeBackgroundRead = includeBg,
            )
        }.getOrNull()
        hcGrantedCountFlow.value = summary?.grantedCount
            ?: runCatching { healthConnectGateway.getGrantedPermissions().size }.getOrDefault(0)
        missingHcCountFlow.value = summary?.missingPermissions?.size ?: 0
        healthContextFlow.value = healthConnectGateway.readTodayContext(date, includeRestingHr = includeRhr)
        recoveryContextFlow.value = healthConnectGateway.readTodayRecoveryContext(date, includeRestingHr = includeRhr)
    }

    suspend fun reassignPendingMeasurement(measurementId: String, profileId: String) {
        healthConnectGateway.reassignMeasurementAndSyncHealthConnect(measurementId, profileId)
        syncEngine.enqueueOutboxDrain()
    }

    fun decodeMetric(m: MeasurementEntity, key: String): Double? =
        repository.decodeMetricsJson(m.metricsJson)[key]
}

@Composable
fun HomeScreen(
    onOpenWeighIn: () -> Unit,
    onOpenMeasurementDetail: (String) -> Unit,
    onOpenProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    capabilityMode: ScaleCapabilityMode = ScaleCapabilityMode.PRO,
    onRequestHealthConnectPermissions: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeScreenContent(
        state = state,
        decodeMetric = viewModel::decodeMetric,
        onSelectDate = viewModel::selectDate,
        onSelectProfile = viewModel::selectActiveProfile,
        onToggleMemberLock = viewModel::setMemberLockEnabled,
        onReassignPending = viewModel::reassignPendingMeasurement,
        onOpenWeighIn = onOpenWeighIn,
        onOpenMeasurementDetail = onOpenMeasurementDetail,
        onOpenProfiles = onOpenProfiles,
        capabilityMode = capabilityMode,
        onRequestHealthConnectPermissions = onRequestHealthConnectPermissions,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreenContent(
    state: HomeDashboardUiState,
    decodeMetric: (MeasurementEntity, String) -> Double?,
    onSelectDate: (LocalDate) -> Unit,
    onSelectProfile: (String) -> Unit,
    onToggleMemberLock: (Boolean) -> Unit,
    onReassignPending: suspend (String, String) -> Unit,
    onOpenWeighIn: () -> Unit,
    onOpenMeasurementDetail: (String) -> Unit,
    onOpenProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    capabilityMode: ScaleCapabilityMode = ScaleCapabilityMode.PRO,
    onRequestHealthConnectPermissions: () -> Unit = {},
) {
    val colors = OpenCultTheme.colors
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val largeFont = LocalDensity.current.fontScale >= 1.25f

    var showCalendar by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var showRecoverySheet by remember { mutableStateOf(false) }
    var inspectedHomeMetric by remember { mutableStateOf<BodyMetricItem?>(null) }
    var pendingAssignTarget by remember { mutableStateOf<MeasurementEntity?>(null) }
    var overviewPage by remember { mutableIntStateOf(0) }
    var musclePage by remember { mutableIntStateOf(0) }

    val latest = remember(state.measurements, state.selectedDate) {
        state.measurements.firstOrNull { it.localDate == state.selectedDate.toString() }
            ?: state.measurements.firstOrNull()
    }
    val previous = remember(state.measurements, latest) {
        if (latest == null) null else state.measurements.drop(1).firstOrNull()
    }

    val visibleReportMetrics = remember(state.latestReport, capabilityMode) {
        state.latestReport?.metrics?.filterForCapability(capabilityMode).orEmpty()
    }
    val metricById = remember(visibleReportMetrics) {
        visibleReportMetrics.associateBy { it.id }
    }

    fun metricNum(key: String): Double? =
        metricById[key]?.value ?: latest?.let { decodeMetric(it, key) }

    val sparkBars: ImmutableList<SparkBarEntry> = remember(state.measurements) {
        val recent = state.measurements.take(9).reversed()
        recent.mapIndexed { idx, m ->
            val prev = if (idx > 0) recent[idx - 1].weightKg else m.weightKg
            SparkBarEntry(
                value = m.weightKg.toFloat(),
                isSpike = idx > 0 && abs(m.weightKg - prev) >= 0.8,
            )
        }.toImmutableList()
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
        // Minimalist Header: Member Switcher Pill + Calendar button only
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(OpenCultTheme.shapes.pill)
                    .background(colors.cardSurface)
                    .openCultMicroPress(pressedScale = OpenCultMotion.RowPressScale, role = Role.Button) {
                        showProfileSheet = true
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.brandCobalt),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = state.activeProfile?.displayName?.take(1)?.uppercase() ?: "M",
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.dockActiveIcon,
                    )
                }
                Text(
                    text = state.activeProfile?.displayName ?: "Member",
                    style = OpenCultTheme.typography.buttonLabel,
                    color = colors.textPrimary,
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.cardSurface)
                    .openCultMicroPress(role = Role.Button) { showCalendar = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = "Open calendar",
                    tint = colors.textPrimary,
                )
            }
        }

        // Pending Ambiguous Household Match Banner (INV-09)
        state.pendingReviewMeasurements.firstOrNull()?.let { pending ->
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = colors.cobaltSubtle,
                borderColor = colors.brandCobalt,
                onClick = { pendingAssignTarget = pending },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Confirm Weigh-In Member",
                            style = OpenCultTheme.typography.sectionTitle,
                            color = colors.brandCobalt,
                        )
                        Text(
                            text = String.format(Locale.US, "%.2f kg needs member confirmation", pending.weightKg),
                            style = OpenCultTheme.typography.body,
                            color = colors.textPrimary,
                        )
                    }
                    OpenCultStatusChip(label = "Assign")
                }
            }
        }

        // DRD:C-01 Hero Weight Card (28.dp squircle)
        OpenCultBentoCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = colors.elevatedSurface,
            shape = OpenCultTheme.shapes.heroSquircle,
            contentPadding = OpenCultTheme.spacing.cardLargePadding,
            onClick = { if (latest != null) onOpenMeasurementDetail(latest.id) else onOpenWeighIn() },
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OpenCultStatusChip(
                    label = when (latest?.source) {
                        ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
                        ScaleTier.CULT_BF01_4E.sourceWireName -> if (capabilityMode == ScaleCapabilityMode.PRO && latest.impedance50KhzOhm == null) {
                            "Cult Smart Scale Pro (Foot Sensors)"
                        } else {
                            "Cult Smart Scale"
                        }
                        "health_connect_import" -> "Google Health Connect"
                        else -> "No Reading Today"
                    },
                )
                Text(
                    text = state.selectedDate.toString(),
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
            Spacer(Modifier.height(10.dp))
            if (latest != null) {
                val delta = previous?.let { latest.weightKg - it.weightKg }
                val animatedHeroWeight by animateFloatAsState(
                    targetValue = latest.weightKg.toFloat(),
                    animationSpec = OpenCultMotion.telemetryGlide(OpenCultTheme.reducedMotion),
                    label = "hero_weight_roll",
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2f", animatedHeroWeight.toDouble()),
                        style = OpenCultTheme.typography.heroMetric,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "kg",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    if (delta != null) {
                        val sign = if (delta >= 0) "+" else ""
                        OpenCultStatusChip(
                            label = String.format(Locale.US, "%s%.2f kg", sign, delta),
                            containerColor = if (abs(delta) >= 0.8) colors.bentoPeachSurface else colors.bentoSageSurface,
                            contentColor = if (abs(delta) >= 0.8) colors.bentoPeachFlame else colors.bentoSageMuted,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                HeroWeightSparkChart(entries = sparkBars)
            } else {
                Text(
                    text = "--.- kg",
                    style = OpenCultTheme.typography.heroMetric,
                    color = colors.textMuted,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Step onto your ${if (capabilityMode == ScaleCapabilityMode.PRO) "Cult Smart Scale Pro" else "Cult Smart Scale"} anytime to capture a full reading automatically.",
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                OpenCultStatusChip(
                    label = if (state.savedDevices.isNotEmpty()) "Auto-Connect Ready" else "Tap + to Pair Scale",
                    containerColor = colors.cobaltSubtle,
                    contentColor = colors.brandCobalt,
                )
            }
        }

        // DRD:C-02 Overview Bento Grid
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
        ) {
            val bf = metricNum("body_fat_pct")
            val smm = metricNum("skeletal_muscle_mass_kg")
            val tbw = metricNum("tbw_pct")
            val overviewMetricTitle = when (overviewPage % 3) {
                0 -> "Body Fat"
                1 -> "Skeletal Muscle"
                else -> "Body Water"
            }
            val overviewMetricVal = when {
                latest == null -> "--"
                overviewPage % 3 == 0 -> bf?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
                overviewPage % 3 == 1 -> smm?.let { String.format(Locale.US, "%.1f kg", it) } ?: "--"
                else -> tbw?.let { String.format(Locale.US, "%.1f%%", it) } ?: "--"
            }
            val waveSeries = remember(state.measurements, overviewPage) {
                val key = when (overviewPage % 3) {
                    0 -> "body_fat_pct"
                    1 -> "skeletal_muscle_mass_kg"
                    else -> "tbw_pct"
                }
                val pts = state.measurements.take(8).reversed().mapNotNull { decodeMetric(it, key)?.toFloat() }
                if (pts.size >= 2) pts.toImmutableList() else persistentListOf(1f, 1f)
            }

            OpenCultBentoCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                containerColor = colors.bentoLavenderSurface,
                borderColor = colors.bentoLavenderWave.copy(alpha = 0.35f),
                onClick = { if (latest != null) onOpenMeasurementDetail(latest.id) else onOpenWeighIn() },
            ) {
                Text(
                    text = overviewMetricTitle,
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = overviewMetricVal,
                    style = OpenCultTheme.typography.bentoStat,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .openCultMicroPress(role = Role.Button) { overviewPage = (overviewPage + 2) % 3 }
                            .semantics { contentDescription = "Previous overview metric" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.cardSurface.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .openCultMicroPress(role = Role.Button) { overviewPage = (overviewPage + 1) % 3 }
                            .semantics { contentDescription = "Next overview metric" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(colors.cardSurface.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                OverviewWaveSparkline(values = waveSeries)
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
            ) {
                val ecwRatio = metricNum("ecw_tbw_ratio")
                val bmr = metricNum("bmr_kcal")
                val compScore = metricNum("composite_score")
                val showProEcw = capabilityMode == ScaleCapabilityMode.PRO && musclePage % 2 == 1
                val sageTitle = when {
                    musclePage % 2 == 0 -> "Basal Metabolic"
                    showProEcw -> "Water Balance"
                    else -> "Body Score"
                }
                val sageValue = when {
                    latest == null -> if (musclePage % 2 == 0) "-- kcal" else "--"
                    musclePage % 2 == 0 -> bmr?.let { "${it.toInt()} kcal" } ?: "-- kcal"
                    showProEcw -> ecwRatio?.let { String.format(Locale.US, "%.3f", it) } ?: "--"
                    else -> compScore?.let { "${it.toInt()} / 100" } ?: "-- / 100"
                }

                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.bentoSageSurface,
                    borderColor = colors.bentoSageAccent.copy(alpha = 0.35f),
                    onClick = { musclePage = (musclePage + 1) % 2 },
                ) {
                    Text(
                        text = sageTitle,
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = sageValue,
                        style = OpenCultTheme.typography.bentoStat,
                        color = colors.textPrimary,
                    )
                }

                // Health Connect Context Card (Steps, Sleep, Calories)
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.bentoPeachSurface,
                    borderColor = colors.bentoPeachFlame.copy(alpha = 0.35f),
                    onClick = {
                        if (state.hcGrantedCount == 0 || state.dailyHealthContext.steps == null) {
                            onRequestHealthConnectPermissions()
                        } else {
                            showRecoverySheet = true
                        }
                    },
                ) {
                    Text(
                        text = "Activity Context",
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    val steps = state.dailyHealthContext.steps
                    val sleepMins = state.dailyHealthContext.sleepMinutes
                    val kcal = state.dailyHealthContext.totalCaloriesKcal
                    Text(
                        text = steps?.let { "$it steps" } ?: "Health Connect",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    val secondaryCtx = buildList {
                        sleepMins?.let { add("${it / 60}h ${it % 60}m sleep") }
                        kcal?.let { add("$it kcal") }
                    }.joinToString(" | ")
                    Text(
                        text = secondaryCtx.ifBlank { "Tap to sync Steps & Sleep" },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        // Body Composition Breakdown Stacked Bar Card (Custom Canvas)
        if (latest != null) {
            val muscleKg = metricNum("muscle_mass_kg") ?: metricNum("skeletal_muscle_mass_kg")
            val fatKg = metricNum("fat_mass_kg") ?: metricNum("body_fat_mass_kg")
            val waterKg = metricNum("tbw_kg")
            val boneKg = metricNum("bone_mass_kg")
            val segList = listOfNotNull(
                muscleKg?.takeIf { it > 0.0 }?.let { CompositionBarSegment("Muscle", it.toFloat(), colors.brandCobalt) },
                fatKg?.takeIf { it > 0.0 }?.let { CompositionBarSegment("Body Fat", it.toFloat(), colors.coralAlert) },
                waterKg?.takeIf { it > 0.0 }?.let { CompositionBarSegment("Water", it.toFloat(), colors.bentoLavenderWave) },
                boneKg?.takeIf { it > 0.0 }?.let { CompositionBarSegment("Bone", it.toFloat(), colors.emerald) },
            )
            if (segList.isNotEmpty()) {
                val totalSum = segList.sumOf { it.fraction.toDouble() }.toFloat().coerceAtLeast(1f)
                val normalized = segList.map { it.copy(fraction = it.fraction / totalSum) }.toImmutableList()
                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Body Composition Breakdown",
                            style = OpenCultTheme.typography.sectionTitle,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        OpenCultStatusChip(label = String.format(Locale.US, "%.1f kg", latest.weightKg))
                    }
                    Spacer(Modifier.height(10.dp))
                    CompositionBreakdownBarCanvas(segments = normalized)
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val kgPairs = listOfNotNull(
                            muscleKg?.let { Triple("Muscle", it, colors.brandCobalt) },
                            fatKg?.let { Triple("Body Fat", it, colors.coralAlert) },
                            waterKg?.let { Triple("Water", it, colors.bentoLavenderWave) },
                            boneKg?.let { Triple("Bone & Minerals", it, colors.emerald) },
                        )
                        kgPairs.forEach { (name, kg, dotColor) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Text(
                                    text = "$name ${String.format(Locale.US, "%.1f kg", kg)}",
                                    style = OpenCultTheme.typography.microLabel,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Weight & Body Goals Card
            val weightCtrl = metricNum("weight_control_kg")
            val fatCtrl = metricNum("fat_control_kg")
            val muscleCtrl = metricNum("muscle_control_kg")
            val bodyTypeStatus = metricById["body_type_code"]?.statusLabel ?: "Balanced"
            if (weightCtrl != null || fatCtrl != null || muscleCtrl != null) {
                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Weight & Body Goals",
                            style = OpenCultTheme.typography.sectionTitle,
                            color = colors.textPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        OpenCultStatusChip(
                            label = bodyTypeStatus,
                            containerColor = colors.cobaltSubtle,
                            contentColor = colors.brandCobalt,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val goalsList = listOf(
                        "Weight Control" to weightCtrl,
                        "Fat Control" to fatCtrl,
                        "Muscle Control" to muscleCtrl,
                    )
                    if (largeFont) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            goalsList.forEach { (label, valKg) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(label, style = OpenCultTheme.typography.body, color = colors.textSecondary)
                                    Text(
                                        text = formatSignedKg(valKg),
                                        style = OpenCultTheme.typography.numericInline,
                                        color = colors.textPrimary,
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            goalsList.forEach { (label, valKg) ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = OpenCultTheme.typography.microLabel,
                                        color = colors.textSecondary,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = formatSignedKg(valKg),
                                        style = OpenCultTheme.typography.numericInline,
                                        color = colors.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recovery Readiness Meter
        val recBundle = state.recoveryWithContext
        val recReport = recBundle?.report
        val recAccent = when (recReport?.tier) {
            RecoveryReadinessTier.PEAK -> colors.emerald
            RecoveryReadinessTier.BALANCED -> colors.brandCobalt
            RecoveryReadinessTier.STRAINED -> colors.goldAmber
            RecoveryReadinessTier.RECOVER -> colors.coralAlert
            null -> colors.borderStrong
        }
        OpenCultBentoCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = colors.bentoSkySurface,
            borderColor = recAccent.copy(alpha = 0.45f),
            onClick = { showRecoverySheet = true },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    RecoveryReadinessGaugeCanvas(
                        score = recReport?.overallScore,
                        accentColor = recAccent,
                    )
                    val animatedRecScore by animateFloatAsState(
                        targetValue = (recReport?.overallScore ?: 0).toFloat(),
                        animationSpec = OpenCultMotion.telemetryGlide(OpenCultTheme.reducedMotion),
                        label = "recovery_score_roll",
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (recReport?.overallScore != null) {
                                kotlin.math.round(animatedRecScore).toInt().toString()
                            } else {
                                "--"
                            },
                            style = OpenCultTheme.typography.bentoStat,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "/100",
                            style = OpenCultTheme.typography.microLabel,
                            color = colors.textSecondary,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Recovery Readiness",
                            style = OpenCultTheme.typography.microLabel,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        OpenCultStatusChip(
                            label = recReport?.tier?.label ?: "Connect",
                            containerColor = colors.cardSurface.copy(alpha = 0.85f),
                            contentColor = if (recReport?.tier != null) recAccent else colors.textSecondary,
                        )
                    }
                    Text(
                        text = recReport?.summaryHeadline ?: "Connect Health Connect signals",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = recReport?.actionGuidance ?: "Allow Sleep, Exercise, and HRV access for daily readiness tracking.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val recCtx = recBundle?.context
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OpenCultStatusChip(
                    label = recCtx?.sleepDurationMinutes?.let { "Sleep ${it / 60}h ${it % 60}m" } ?: "Sleep --",
                    modifier = Modifier.weight(1f),
                )
                OpenCultStatusChip(
                    label = recCtx?.hrvRmssdMs?.let { "HRV ${it.toInt()} ms" } ?: "HRV --",
                    modifier = Modifier.weight(1f),
                )
                OpenCultStatusChip(
                    label = if (recCtx?.hasExercisePermission == true) "${recCtx.workoutsLast48h.size} / 48h" else "Workouts --",
                    modifier = Modifier.weight(1f),
                )
            }
            if (state.missingHcPermissionsCount > 0) {
                Spacer(Modifier.height(8.dp))
                OpenCultStatusChip(
                    label = "Grant ${state.missingHcPermissionsCount} missing Health Connect signals",
                    containerColor = colors.cobaltSubtle,
                    contentColor = colors.brandCobalt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .openCultMicroPress(role = Role.Button, onClick = onRequestHealthConnectPermissions),
                )
            }
        }

        // All Active Body Parameters Visual Matrix right on Home (zero jargon, zero ellipsis, zero Pro-only placeholders on Standard)
        val matrixMetrics = remember(visibleReportMetrics) {
            visibleReportMetrics.filter { it.value != null }
        }
        if (matrixMetrics.isNotEmpty()) {
            OpenCultSectionHeader(
                title = "All Body Parameters",
                subtitle = "${matrixMetrics.size} measured metrics",
                trailing = {
                    if (latest != null) {
                        OpenCultStatusChip(
                            label = "Full Sheet",
                            modifier = Modifier.openCultMicroPress(role = Role.Button) {
                                onOpenMeasurementDetail(latest.id)
                            },
                        )
                    }
                },
            )

            MetricCategory.entries.forEach { category ->
                val catRows = matrixMetrics.filter { it.category == category }
                if (catRows.isNotEmpty()) {
                    Text(
                        text = category.title,
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    if (largeFont) {
                        catRows.forEach { metric ->
                            HomeMetricGridCard(
                                metric = metric,
                                onClick = { inspectedHomeMetric = metric },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        catRows.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
                            ) {
                                pair.forEach { metric ->
                                    HomeMetricGridCard(
                                        metric = metric,
                                        onClick = { inspectedHomeMetric = metric },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Log entries
        OpenCultSectionHeader(
            title = "Recent Measurements",
            subtitle = "${state.measurements.size} recorded entries",
            trailing = {
                OpenCultStatusChip(
                    label = "Settings",
                    modifier = Modifier.openCultMicroPress(role = Role.Button) { onOpenProfiles() },
                )
            },
        )

        if (state.measurements.isEmpty()) {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No weigh-ins saved yet for ${state.activeProfile?.displayName ?: "this profile"}. Step onto your scale or tap + below.",
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                )
            }
        } else {
            val fmt = remember { DateTimeFormatter.ofPattern("MMM dd, HH:mm") }
            state.measurements.take(8).forEach { m ->
                val bf = decodeMetric(m, "body_fat_pct")
                val score = decodeMetric(m, "composite_score")?.toInt()
                val timeStr = Instant.ofEpochMilli(m.measuredAtMs).atZone(ZoneId.systemDefault()).format(fmt)

                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenMeasurementDetail(m.id) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.2f kg", m.weightKg),
                                style = OpenCultTheme.typography.sectionTitle,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "$timeStr  |  ${if (bf != null) String.format(Locale.US, "Fat %.1f%%", bf) else "--"}",
                                style = OpenCultTheme.typography.body,
                                color = colors.textSecondary,
                            )
                        }
                        OpenCultStatusChip(
                            label = when {
                                score != null -> "Score $score"
                                m.assignmentState == "pending_review" -> "Assign Member"
                                else -> "Verified"
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCalendar) {
        OpenCultCalendarSheet(
            selectedDate = state.selectedDate,
            datesWithMeasurements = state.datesWithMeasurements.toImmutableSet(),
            onSelectDate = onSelectDate,
            onDismiss = { showCalendar = false },
        )
    }

    if (showProfileSheet && state.profiles.isNotEmpty()) {
        ModalBottomSheet(
            onDismissRequest = { showProfileSheet = false },
            containerColor = colors.elevatedSurface,
            shape = OpenCultTheme.shapes.sheetSquircle,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Switch Household Member",
                    style = OpenCultTheme.typography.pageTitle,
                    color = colors.textPrimary,
                )
                state.profiles.forEach { p ->
                    val isSelected = p.id == state.activeProfile?.id
                    OpenCultBentoCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (isSelected) colors.cobaltSubtle else colors.cardSurface,
                        borderColor = if (isSelected) colors.brandCobalt else colors.borderSubtle,
                        onClick = {
                            onSelectProfile(p.id)
                            showProfileSheet = false
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.displayName, style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                                Text(
                                    text = "${p.biologicalSex.replaceFirstChar { it.uppercase() }} - ${p.heightCm.toInt()} cm",
                                    style = OpenCultTheme.typography.body,
                                    color = colors.textSecondary,
                                )
                            }
                            if (isSelected) {
                                OpenCultStatusChip(label = "Active")
                            }
                        }
                    }
                }

                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (state.memberLockEnabled) colors.cobaltSubtle else colors.subtlePillSurface,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Always save weigh-ins to ${state.activeProfile?.displayName ?: "Member"}",
                                style = OpenCultTheme.typography.buttonLabel,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Off matches household members automatically by weight.",
                                style = OpenCultTheme.typography.microLabel,
                                color = colors.textSecondary,
                            )
                        }
                        Switch(
                            checked = state.memberLockEnabled,
                            onCheckedChange = onToggleMemberLock,
                        )
                    }
                }
            }
        }
    }

    val assignTarget = pendingAssignTarget
    if (assignTarget != null && state.profiles.isNotEmpty()) {
        OpenCultPillSelectorSheet(
            title = String.format(Locale.US, "Assign %.2f kg to Member", assignTarget.weightKg),
            options = state.profiles.map { p ->
                PillOption(p.id, p.displayName, if (p.isPrimaryHcUser) "Primary Health Connect user" else null)
            }.toImmutableList(),
            selected = assignTarget.profileId,
            onSelect = { chosenProfileId ->
                scope.launch {
                    onReassignPending(assignTarget.id, chosenProfileId)
                }
            },
            onDismiss = { pendingAssignTarget = null },
        )
    }

    val inspected = inspectedHomeMetric
    if (inspected != null) {
        val dayFmt = remember { DateTimeFormatter.ofPattern("d/M") }
        val points = remember(state.measurements, inspected.id) {
            state.measurements.take(30).reversed().mapNotNull { row ->
                val v = if (inspected.id == "weight_kg") row.weightKg else decodeMetric(row, inspected.id)
                v ?: return@mapNotNull null
                val lbl = Instant.ofEpochMilli(row.measuredAtMs).atZone(ZoneId.systemDefault()).format(dayFmt)
                MetricTrendPoint(
                    label = lbl,
                    value = v.toFloat(),
                    badgeText = "${BodyMetricsEngine.formatStoredMetricValue(inspected, v)} ${inspected.unit}".trim(),
                )
            }.toImmutableList()
        }
        var selectedPointIdx by remember(points) { mutableIntStateOf((points.size - 1).coerceAtLeast(0)) }

        ModalBottomSheet(
            onDismissRequest = { inspectedHomeMetric = null },
            containerColor = colors.elevatedSurface,
            shape = OpenCultTheme.shapes.sheetSquircle,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = inspected.label,
                            style = OpenCultTheme.typography.pageTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = inspected.statusLabel,
                            style = OpenCultTheme.typography.body,
                            color = colors.textSecondary,
                        )
                    }
                    OpenCultStatusChip(
                        label = "${inspected.formattedValue} ${inspected.unit}".trim(),
                        containerColor = colors.cobaltSubtle,
                        contentColor = colors.brandCobalt,
                    )
                }

                if (inspected.description.isNotBlank()) {
                    Text(
                        text = inspected.description,
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }

                val range = inspected.referenceRange
                val numericVal = inspected.value
                if (range != null && numericVal != null) {
                    OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Healthy Range", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                            Text(
                                text = "${BodyMetricsEngine.formatStoredMetricValue(inspected, range.lowOptimal)} - ${BodyMetricsEngine.formatStoredMetricValue(inspected, range.highOptimal)} ${inspected.unit}".trim(),
                                style = OpenCultTheme.typography.numericInline,
                                color = colors.textPrimary,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        MetricSpectrumGaugeBarCanvas(
                            value = numericVal,
                            min = range.min,
                            lowOptimal = range.lowOptimal,
                            highOptimal = range.highOptimal,
                            max = range.max,
                            accentColor = metricStatusColor(inspected),
                        )
                    }
                }

                if (points.size >= 2) {
                    OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                        Text("History Trend", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                        Spacer(Modifier.height(6.dp))
                        MetricTrendLineChart(
                            points = points,
                            selectedIndex = selectedPointIdx,
                            onSelectIndex = { selectedPointIdx = it },
                        )
                    }
                }
            }
        }
    }

    val recDetail = state.recoveryWithContext
    if (showRecoverySheet && recDetail != null) {
        ModalBottomSheet(
            onDismissRequest = { showRecoverySheet = false },
            containerColor = colors.elevatedSurface,
            shape = OpenCultTheme.shapes.sheetSquircle,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Recovery & Strain Breakdown",
                    style = OpenCultTheme.typography.pageTitle,
                    color = colors.textPrimary,
                )
                Text(
                    text = recDetail.report.actionGuidance,
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                )

                val stages = recDetail.context.sleepStages
                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Sleep Architecture", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    if (stages != null && stages.inBedTotalMinutes > 0) {
                        val total = stages.inBedTotalMinutes.toFloat().coerceAtLeast(1f)
                        SleepStagesBreakdownBar(
                            stages = persistentListOf(
                                SleepStageSegment("Deep", stages.deepMinutes, stages.deepMinutes / total, colors.brandCobalt),
                                SleepStageSegment("REM", stages.remMinutes, stages.remMinutes / total, colors.bentoLavenderWave),
                                SleepStageSegment("Light", stages.lightMinutes, stages.lightMinutes / total, colors.emerald),
                                SleepStageSegment("Awake", stages.awakeMinutes, stages.awakeMinutes / total, colors.goldAmber),
                            ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Deep ${stages.deepMinutes}m  |  REM ${stages.remMinutes}m  |  Light ${stages.lightMinutes}m  |  Awake ${stages.awakeMinutes}m",
                            style = OpenCultTheme.typography.microLabel,
                            color = colors.textSecondary,
                        )
                    } else {
                        Text(
                            text = recDetail.context.sleepDurationMinutes?.let {
                                "Total sleep logged: ${it / 60}h ${it % 60}m."
                            } ?: "No sleep record synced from Health Connect for this date.",
                            style = OpenCultTheme.typography.body,
                            color = colors.textSecondary,
                        )
                    }
                }

                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Workouts (Last 48h)", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    val workouts = recDetail.context.workoutsLast48h
                    if (!recDetail.context.hasExercisePermission) {
                        Text("Workout access is not enabled yet.", style = OpenCultTheme.typography.body, color = colors.textSecondary)
                    } else if (workouts.isEmpty()) {
                        Text("0 workouts logged in the last 48 hours.", style = OpenCultTheme.typography.body, color = colors.textSecondary)
                    } else {
                        workouts.take(5).forEach { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${w.category}: ${w.title}", style = OpenCultTheme.typography.body, color = colors.textPrimary)
                                OpenCultStatusChip(label = "${w.durationMinutes} min")
                            }
                        }
                    }
                }

                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Weighted Signal Contributions", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    recDetail.report.components.forEach { comp ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(comp.title, style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                                Text(comp.summaryText, style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                            }
                            OpenCultStatusChip(
                                label = if (comp.available && comp.score0To100 != null) {
                                    "${comp.score0To100} (${(comp.normalizedWeight * 100).toInt()}%)"
                                } else {
                                    "Missing"
                                },
                                containerColor = if (comp.available) colors.cobaltSubtle else colors.subtlePillSurface,
                                contentColor = if (comp.available) colors.brandCobalt else colors.textMuted,
                            )
                        }
                    }
                }

                if (state.missingHcPermissionsCount > 0) {
                    OpenCultPrimaryButton(
                        text = "Grant Missing Health Connect Access (${state.missingHcPermissionsCount})",
                        onClick = {
                            showRecoverySheet = false
                            onRequestHealthConnectPermissions()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMetricGridCard(
    metric: BodyMetricItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val statusColor = metricStatusColor(metric)
    val range = metric.referenceRange
    val numVal = metric.value

    OpenCultBentoCard(
        modifier = modifier,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = metric.label,
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textSecondary,
                )
                Text(
                    text = if (numVal == null) "--" else "${metric.formattedValue} ${metric.unit}".trim(),
                    style = OpenCultTheme.typography.numericInline,
                    color = colors.textPrimary,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.height(4.dp))
                if (range != null && numVal != null) {
                    MetricSpectrumGaugeBarCanvas(
                        value = numVal,
                        min = range.min,
                        lowOptimal = range.lowOptimal,
                        highOptimal = range.highOptimal,
                        max = range.max,
                        accentColor = statusColor,
                    )
                }
                Text(
                    text = metric.statusLabel,
                    style = OpenCultTheme.typography.microLabel,
                    color = statusColor,
                )
            }
        }
    }
}

@Composable
private fun metricStatusColor(metric: BodyMetricItem): Color {
    val colors = OpenCultTheme.colors
    val lower = metric.statusLabel.lowercase()
    return when {
        "optimal" in lower || "balanced" in lower || "good" in lower || "healthy" in lower -> colors.emerald
        "high" in lower || "elevated" in lower || "excess" in lower || "obese" in lower -> colors.coralAlert
        "low" in lower || "monitor" in lower || "under" in lower -> colors.goldAmber
        else -> colors.brandCobalt
    }
}

private fun formatSignedKg(value: Double?): String =
    value?.let {
        val sign = if (it >= 0.0) "+" else ""
        String.format(Locale.US, "%s%.1f kg", sign, it)
    } ?: "-- kg"

@Preview(name = "Home Empty Daylight", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeEmptyDaylightPreview() {
    OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
        HomeScreenContent(
            state = HomeDashboardUiState(
                dailyHealthContext = DailyHealthContext(LocalDate.now(), 6840L, 425L, 2040),
                hcGrantedCount = 13,
            ),
            decodeMetric = { _, _ -> null },
            onSelectDate = {},
            onSelectProfile = {},
            onToggleMemberLock = {},
            onReassignPending = { _, _ -> },
            onOpenWeighIn = {},
            onOpenMeasurementDetail = {},
            onOpenProfiles = {},
            capabilityMode = ScaleCapabilityMode.STANDARD,
        )
    }
}

@Preview(name = "Home Standard Full Matrix 360dp", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun HomeStandardFullMatrixPreview() {
    val profile = HouseholdProfileEntity(
        id = "p-std",
        accountId = "acc",
        displayName = "Souvik",
        avatarColor = "#2185F7",
        biologicalSex = "male",
        birthDate = "1995-01-01",
        heightCm = 178.0,
        activityLevel = "moderate",
        athleteMode = false,
        targetWeightKg = 72.0,
        createdAtMs = 1L,
        updatedAtMs = 1L,
    )
    val report = BodyMetricsEngine.calculate(
        anthropometry = UserAnthropometry(BiologicalSex.MALE, 31, 178.0, targetWeightKg = 72.0),
        requestedTier = ScaleTier.CULT_BF01_4E,
        weightKg = 74.8,
        heartRateBpm = 66,
        singleFreq50KhzOhm = 485.0,
    )
    val today = LocalDate.now()
    val meas = MeasurementEntity(
        id = "m-std",
        accountId = "acc",
        profileId = "p-std",
        scaleDeviceId = null,
        measuredAtMs = 1_764_250_000_000L,
        localDate = today.toString(),
        source = ScaleTier.CULT_BF01_4E.sourceWireName,
        assignmentState = "confirmed",
        weightKg = 74.8,
        heartRateBpm = 66,
        metricsJson = "{}",
        provenanceJson = "{}",
        mutationId = "mut",
        createdAtMs = 1L,
        updatedAtMs = 1L,
    )
    OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
        HomeScreenContent(
            state = HomeDashboardUiState(
                profiles = listOf(profile),
                activeProfile = profile,
                selectedDate = today,
                measurements = listOf(meas),
                latestReport = report,
                dailyHealthContext = DailyHealthContext(today, 7420L, 450L, 2120),
                hcGrantedCount = 13,
            ),
            decodeMetric = { _, key -> report.metrics.firstOrNull { it.id == key }?.value },
            onSelectDate = {},
            onSelectProfile = {},
            onToggleMemberLock = {},
            onReassignPending = { _, _ -> },
            onOpenWeighIn = {},
            onOpenMeasurementDetail = {},
            onOpenProfiles = {},
            capabilityMode = ScaleCapabilityMode.STANDARD,
        )
    }
}

@Preview(name = "Home Recovery 1.5x Obsidian", widthDp = 360, heightDp = 800, fontScale = 1.5f, showBackground = true)
@Composable
private fun HomeRecovery15Preview() {
    val recCtx = RecoveryHealthContext(
        date = LocalDate.now(),
        sleepDurationMinutes = 465,
        sleepStages = RecoverySleepStageSummary(95, 90, 250, 30),
        hrvRmssdMs = 66.0,
        hrvBaseline30dMs = 58.0,
        workoutsLast48h = listOf(RecoveryWorkoutSummary(0L, 2_700_000L, "Threshold Run", "Run", 45)),
        hasSleepPermission = true,
        hasExercisePermission = true,
        hasHrvPermission = true,
    )
    val recReport = RecoveryScoreEngine.evaluate(
        RecoveryInput(
            measuredAtEpochMillis = 3_600_000L,
            sleepDurationMinutes = 465,
            hrvRmssdMs = 66.0,
            hrvBaseline30dMs = 58.0,
            hasWorkoutHistoryAccess = true,
        ),
    )
    OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
        HomeScreenContent(
            state = HomeDashboardUiState(
                dailyHealthContext = DailyHealthContext(LocalDate.now(), 6840L, 465L, 2040),
                recoveryWithContext = RecoveryWithContext(recCtx, recReport),
                hcGrantedCount = 14,
            ),
            decodeMetric = { _, _ -> null },
            onSelectDate = {},
            onSelectProfile = {},
            onToggleMemberLock = {},
            onReassignPending = { _, _ -> },
            onOpenWeighIn = {},
            onOpenMeasurementDetail = {},
            onOpenProfiles = {},
            capabilityMode = ScaleCapabilityMode.PRO,
        )
    }
}
