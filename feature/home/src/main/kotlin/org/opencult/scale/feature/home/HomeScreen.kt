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
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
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
import org.opencult.scale.core.database.HouseholdMatcher
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.designsystem.components.CompositionBarSegment
import org.opencult.scale.core.designsystem.components.CompositionBreakdownBarCanvas
import org.opencult.scale.core.designsystem.components.HeroWeightSparkChart
import org.opencult.scale.core.designsystem.components.MetricSpectrumGaugeBarCanvas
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
import org.opencult.scale.core.samsunghealth.RecoverySignalMerger
import org.opencult.scale.core.samsunghealth.SamsungHealthDailyRecoveryData
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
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
    val primaryMemberName: String? = null,
    val memberLockEnabled: Boolean = false,
    val selectedDate: LocalDate = LocalDate.now(),
    val measurements: List<MeasurementEntity> = emptyList(),
    val latestReport: FullBodyCompositionReport? = null,
    val pendingReviewMeasurements: List<MeasurementEntity> = emptyList(),
    val recentConfirmedWeightByProfileId: Map<String, Double> = emptyMap(),
    val datesWithMeasurements: Set<LocalDate> = emptySet(),
    val savedDevices: List<ScaleDeviceEntity> = emptyList(),
    val dailyHealthContext: DailyHealthContext = DailyHealthContext(LocalDate.now(), null, null, null),
    val shRecoveryData: SamsungHealthDailyRecoveryData? = null,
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
    private val samsungHealthGateway: SamsungHealthGateway,
    private val syncEngine: SupabaseSyncEngine,
) : ViewModel() {

    private val selectedDateFlow = MutableStateFlow(LocalDate.now())
    private val healthContextFlow = MutableStateFlow(DailyHealthContext(LocalDate.now(), null, null, null))
    private val recoveryContextFlow = MutableStateFlow(RecoveryHealthContext(LocalDate.now()))
    private val shRecoveryDataFlow = MutableStateFlow<SamsungHealthDailyRecoveryData?>(null)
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
        val primaryMemberName = profiles.firstOrNull { it.isPrimaryHcUser }?.displayName
        val forMember = if (activeProfile != null) {
            allMeasurements.filter { it.profileId == activeProfile.id }
        } else {
            emptyList()
        }
        val pendingReview = allMeasurements.filter { it.assignmentState == "pending_review" }
        val nowMs = System.currentTimeMillis()
        val recentConfirmedByProfile = buildMap<String, Double> {
            profiles.forEach { profile ->
                val latestConfirmed = allMeasurements.firstOrNull {
                    it.profileId == profile.id &&
                        it.assignmentState == "confirmed" &&
                        it.deletedAtMs == null &&
                        (nowMs - it.measuredAtMs) in 0L..HouseholdMatcher.RECENT_WEIGHT_JUMP_WINDOW_MS
                }
                if (latestConfirmed != null) {
                    put(profile.id, latestConfirmed.weightKg)
                }
            }
        }
        val dates = forMember.mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }.toSet()
        HomeDashboardUiState(
            profiles = profiles,
            activeProfile = activeProfile,
            primaryMemberName = primaryMemberName,
            memberLockEnabled = locked,
            selectedDate = selDate,
            measurements = forMember,
            pendingReviewMeasurements = pendingReview,
            recentConfirmedWeightByProfileId = recentConfirmedByProfile,
            datesWithMeasurements = dates,
        )
    }

    val uiState: StateFlow<HomeDashboardUiState> = combine(
        baseFlow,
        repository.observeDevices(),
        healthContextFlow,
        recoveryContextFlow,
        shRecoveryDataFlow,
    ) { base, devices, hcContext, recContext, shRec ->
        TelemetrySnapshotInput(base, devices, hcContext, recContext, shRec, hcGrantedCountFlow.value)
    }.mapLatest { input ->
        val base = input.base
        val latest = base.measurements.firstOrNull { it.localDate == base.selectedDate.toString() }
            ?: base.measurements.firstOrNull()
        val rawReport = if (latest != null && base.activeProfile != null) {
            repository.recalculateReportFromStored(latest, base.activeProfile)
        } else {
            null
        }
        val hydratedReport = if (rawReport != null && latest != null) {
            rawReport.copy(
                metrics = rawReport.metrics.map { item ->
                    val honestVal = repository.decodeHonestMetric(latest, item.id)
                    when {
                        honestVal != null -> item.copy(
                            value = honestVal,
                            formattedValue = BodyMetricsEngine.formatStoredMetricValue(item, honestVal),
                        )
                        !rawReport.hasMeasuredBia && item.value == null -> item
                        else -> item
                    }
                },
            )
        } else {
            null
        }
        val isPrimary = base.activeProfile?.isPrimaryHcUser == true
        val effectiveHcContext = if (isPrimary) input.hcContext else DailyHealthContext(base.selectedDate, null, null, null)
        val effectiveHcRec = if (isPrimary) input.recContext else RecoveryHealthContext(base.selectedDate)
        val effectiveShRec = if (isPrimary) input.shRec else null
        val mergedRecovery = RecoverySignalMerger.merge(
            date = base.selectedDate,
            hcSteps = effectiveHcContext.steps,
            hcRecovery = effectiveHcRec,
            shData = effectiveShRec,
        )
        val mergedDailyContext = if (isPrimary) {
            effectiveHcContext.copy(
                steps = mergedRecovery.steps ?: effectiveHcContext.steps,
                sleepMinutes = mergedRecovery.sleepDurationMinutes?.toLong() ?: effectiveHcContext.sleepMinutes,
                restingHeartRateBpm = mergedRecovery.restingHrBpm ?: effectiveHcContext.restingHeartRateBpm,
            )
        } else {
            effectiveHcContext
        }
        val mergedRecContextForReport = effectiveHcRec.copy(
            sleepDurationMinutes = mergedRecovery.sleepDurationMinutes,
            sleepStages = mergedRecovery.sleepStages,
            workoutsLast48h = mergedRecovery.workoutsLast48h,
            restingHrBpm = mergedRecovery.restingHrBpm,
            hasExercisePermission = mergedRecovery.hasWorkoutHistoryAccess,
        )
        val recReport = RecoveryScoreEngine.evaluate(
            RecoveryInput(
                measuredAtEpochMillis = System.currentTimeMillis(),
                sleepDurationMinutes = mergedRecContextForReport.sleepDurationMinutes,
                sleepStages = mergedRecContextForReport.sleepStages,
                hrvRmssdMs = mergedRecContextForReport.hrvRmssdMs,
                hrvBaseline30dMs = mergedRecContextForReport.hrvBaseline30dMs,
                restingHrBpm = mergedRecContextForReport.restingHrBpm,
                restingHrBaseline30dBpm = mergedRecContextForReport.restingHrBaseline30dBpm,
                scaleHrBpm = latest?.heartRateBpm,
                workoutsLast48h = mergedRecContextForReport.workoutsLast48h,
                hasWorkoutHistoryAccess = mergedRecContextForReport.hasExercisePermission,
                ecwTbwRatio = if (latest?.source == ScaleTier.CULT_PRO_8E.sourceWireName) {
                    latest?.let { repository.decodeHonestMetric(it, "ecw_tbw_ratio") }
                } else {
                    null
                },
                tbwPct = latest?.let { repository.decodeHonestMetric(it, "tbw_pct") },
                sexIsMale = base.activeProfile?.biologicalSex != "female",
            ),
        )
        base.copy(
            latestReport = hydratedReport,
            savedDevices = input.devices,
            dailyHealthContext = mergedDailyContext,
            shRecoveryData = effectiveShRec,
            recoveryWithContext = RecoveryWithContext(mergedRecContextForReport, recReport),
            hcGrantedCount = input.hcPerms,
        )
    }.combine(hcGrantedCountFlow) { state, hcPerms ->
        state.copy(hcGrantedCount = hcPerms)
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
        val shRec: SamsungHealthDailyRecoveryData?,
        val hcPerms: Int,
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultProfileIfEmpty(syncEngine.currentAccountIdOrGuest())
            refreshHealthContext(LocalDate.now())
        }
        combine(
            repository.observeActiveProfiles(),
            activeMemberSession.activeProfileId,
        ) { profiles, activeId ->
            profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        }
            .distinctUntilChangedBy { it?.id to it?.isPrimaryHcUser }
            .onEach { refreshHealthContext(selectedDateFlow.value) }
            .launchIn(viewModelScope)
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
        val profiles = repository.getActiveProfiles()
        val activeId = activeMemberSession.activeProfileId.value
        val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        if (activeProfile == null || !activeProfile.isPrimaryHcUser) {
            hcGrantedCountFlow.value = 0
            missingHcCountFlow.value = 0
            healthContextFlow.value = DailyHealthContext(date, null, null, null)
            recoveryContextFlow.value = RecoveryHealthContext(date)
            shRecoveryDataFlow.value = null
            return
        }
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
        healthContextFlow.value = healthConnectGateway.readTodayContext(
            profile = activeProfile,
            date = date,
            includeRestingHr = includeRhr,
        )
        recoveryContextFlow.value = healthConnectGateway.readTodayRecoveryContext(
            profile = activeProfile,
            date = date,
            includeRestingHr = includeRhr,
        )
        shRecoveryDataFlow.value = runCatching {
            samsungHealthGateway.readDailyAndRecoveryContext(activeProfile, date)
        }.getOrNull()
    }

    suspend fun reassignPendingMeasurement(measurementId: String, profileId: String) {
        samsungHealthGateway.deleteSyncedRecordsForMeasurement(measurementId)
        val updated = healthConnectGateway.reassignMeasurementAndSyncHealthConnect(measurementId, profileId)
        if (updated != null) {
            val target = repository.getProfile(profileId)
            if (target?.isPrimaryHcUser == true) {
                val model = if (updated.source == ScaleTier.CULT_PRO_8E.sourceWireName) {
                    "Cult Smart Scale Pro"
                } else {
                    "Cult Smart Scale"
                }
                samsungHealthGateway.syncMeasurement(updated, target, model)
            }
        }
        syncEngine.enqueueOutboxDrain()
    }

    fun decodeMetric(m: MeasurementEntity, key: String): Double? =
        repository.decodeHonestMetric(m, key)
}

@Composable
fun HomeScreen(
    onOpenWeighIn: () -> Unit,
    onOpenMeasurementDetail: (String) -> Unit,
    onOpenProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenMetricDetail: (String) -> Unit = {},
    onOpenAnalysis: () -> Unit = {},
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
        onOpenMetricDetail = onOpenMetricDetail,
        onOpenAnalysis = onOpenAnalysis,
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
    onOpenMetricDetail: (String) -> Unit = {},
    onOpenAnalysis: () -> Unit = {},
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

        // Pending Ambiguous Household Match / Weight-Jump Confirmation Banner (INV-09)
        state.pendingReviewMeasurements.firstOrNull()?.let { pending ->
            val proposedProfile = state.profiles.firstOrNull { it.id == pending.profileId }
            val recentConfirmedKg = state.recentConfirmedWeightByProfileId[pending.profileId]
            val deltaKg = recentConfirmedKg?.let { pending.weightKg - it }
            val weightJumpInfo = if (
                proposedProfile != null &&
                deltaKg != null &&
                abs(deltaKg) > HouseholdMatcher.RECENT_WEIGHT_JUMP_CONFIRM_KG
            ) {
                proposedProfile to deltaKg
            } else {
                null
            }
            val bannerTitle = if (weightJumpInfo != null) {
                "Is this really ${weightJumpInfo.first.displayName}'s weight?"
            } else {
                "Confirm Weigh-In Member"
            }
            val bannerSubtitle = if (weightJumpInfo != null) {
                String.format(
                    Locale.US,
                    "%.2f kilograms (%+.2f kg vs recent %.2f kg). Tap to confirm.",
                    pending.weightKg,
                    weightJumpInfo.second,
                    recentConfirmedKg,
                )
            } else {
                String.format(Locale.US, "%.2f kilograms needs member confirmation", pending.weightKg)
            }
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
                            text = bannerTitle,
                            style = OpenCultTheme.typography.sectionTitle,
                            color = colors.brandCobalt,
                        )
                        Text(
                            text = bannerSubtitle,
                            style = OpenCultTheme.typography.body,
                            color = colors.textPrimary,
                        )
                    }
                    OpenCultStatusChip(label = if (weightJumpInfo != null) "Confirm" else "Assign")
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
            val latestHasBia = remember(latest, state.latestReport) {
                when {
                    latest == null -> false
                    state.latestReport != null -> state.latestReport.hasMeasuredBia
                    else -> decodeMetric(latest, "body_fat_pct") != null
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OpenCultStatusChip(
                        label = when (latest?.source) {
                            ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
                            ScaleTier.CULT_BF01_4E.sourceWireName -> "Cult Smart Scale"
                            "health_connect_import" -> "Google Health Connect"
                            "samsung_health_import" -> "Samsung Health"
                            else -> "No Reading Today"
                        },
                    )
                    if (latest != null && !latestHasBia) {
                        OpenCultStatusChip(
                            label = "Weight Only",
                            containerColor = colors.subtlePillSurface,
                            contentColor = colors.textSecondary,
                        )
                    }
                }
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
                        text = "kilograms",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    if (delta != null) {
                        val sign = if (delta >= 0) "+" else ""
                        OpenCultStatusChip(
                            label = String.format(Locale.US, "%s%.2f kilograms", sign, delta),
                            containerColor = if (abs(delta) >= 0.8) colors.bentoPeachSurface else colors.bentoSageSurface,
                            contentColor = if (abs(delta) >= 0.8) colors.bentoPeachFlame else colors.bentoSageMuted,
                        )
                    }
                }
                if (!latestHasBia) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Weight Only reading. Step barefoot onto all four metal pads for Body Fat, Muscle, Hydration, and Burn.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                HeroWeightSparkChart(entries = sparkBars)
            } else {
                Text(
                    text = "--.- kilograms",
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
            val overviewMetricKey = when (overviewPage % 3) {
                0 -> "body_fat_pct"
                1 -> "skeletal_muscle_mass_kg"
                else -> "tbw_pct"
            }
            val overviewMetricTitle = when (overviewPage % 3) {
                0 -> "Body Fat"
                1 -> "Skeletal Muscle"
                else -> "Body Water"
            }
            val overviewMetricUnit = when (overviewPage % 3) {
                0 -> "percent"
                1 -> "kilograms"
                else -> "percent"
            }
            val overviewMetricVal = when {
                latest == null -> "--"
                overviewPage % 3 == 0 -> bf?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
                overviewPage % 3 == 1 -> smm?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
                else -> tbw?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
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
                onClick = { if (latest != null) onOpenMetricDetail(overviewMetricKey) else onOpenWeighIn() },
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
                Text(
                    text = overviewMetricUnit,
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textSecondary,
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
                val sageKey = when {
                    musclePage % 2 == 0 -> "bmr_kcal"
                    showProEcw -> "ecw_tbw_ratio"
                    else -> "composite_score"
                }
                val sageTitle = when {
                    musclePage % 2 == 0 -> "Resting Calorie Burn"
                    showProEcw -> "Cellular Water Balance"
                    else -> "Overall Body Score"
                }
                val sageValue = when {
                    latest == null -> "--"
                    musclePage % 2 == 0 -> bmr?.let { "${it.toInt()}" } ?: "--"
                    showProEcw -> ecwRatio?.let { String.format(Locale.US, "%.3f", it) } ?: "--"
                    else -> compScore?.let { "${it.toInt()}" } ?: "--"
                }
                val sageUnit = when {
                    musclePage % 2 == 0 -> "calories per day"
                    showProEcw -> "ratio"
                    else -> "out of 100"
                }

                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.bentoSageSurface,
                    borderColor = colors.bentoSageAccent.copy(alpha = 0.35f),
                    onClick = {
                        if (latest != null) {
                            onOpenMetricDetail(sageKey)
                        } else {
                            musclePage = (musclePage + 1) % 2
                        }
                    },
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
                    Text(
                        text = sageUnit,
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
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
                        text = "Daily Activity",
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
                        sleepMins?.let { add("${it / 60} hours ${it % 60} minutes of sleep") }
                        kcal?.let { add("$it calories burned") }
                    }.joinToString(" | ")
                    Text(
                        text = secondaryCtx.ifBlank { "Tap to sync Steps and Sleep" },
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
                        OpenCultStatusChip(label = String.format(Locale.US, "%.1f kilograms", latest.weightKg))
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
                                    text = "$name ${String.format(Locale.US, "%.1f kilograms", kg)}",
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

        val isPrimaryMember = state.activeProfile?.isPrimaryHcUser == true
        if (state.activeProfile != null && !isPrimaryMember) {
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = colors.subtlePillSurface,
                borderColor = colors.borderSubtle,
            ) {
                Text(
                    text = "Private Scale Profile",
                    style = OpenCultTheme.typography.sectionTitle,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Health Connect and Samsung Health stay linked exclusively to ${state.primaryMemberName ?: "the primary member"}. ${state.activeProfile.displayName}'s measurements stay private in OpenCult.",
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                )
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
                            label = if (!isPrimaryMember) "Private" else (recReport?.tier?.label ?: "Connect"),
                            containerColor = colors.cardSurface.copy(alpha = 0.85f),
                            contentColor = if (!isPrimaryMember) colors.textSecondary else if (recReport?.tier != null) recAccent else colors.textSecondary,
                        )
                    }
                    Text(
                        text = if (!isPrimaryMember) {
                            "Scale recovery signals only"
                        } else {
                            recReport?.summaryHeadline ?: "Connect Health Connect signals"
                        },
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = if (!isPrimaryMember) {
                            "External sleep and workout feeds are hidden to keep your household data separate."
                        } else {
                            recReport?.actionGuidance ?: "Allow Sleep, Exercise, and Heart Rate Variability access for daily readiness tracking."
                        },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val recCtx = recBundle?.context
            val shRec = state.shRecoveryData
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isPrimaryMember) {
                    OpenCultStatusChip(
                        label = recCtx?.sleepDurationMinutes?.let { "Sleep ${it / 60} hours ${it % 60} minutes" } ?: "Sleep pending",
                    )
                    OpenCultStatusChip(
                        label = recCtx?.hrvRmssdMs?.let { "Heart Rate Variability ${it.toInt()} milliseconds" } ?: "Heart Rate Variability pending",
                    )
                    OpenCultStatusChip(
                        label = if (recCtx?.hasExercisePermission == true) {
                            val count = recCtx.workoutsLast48h.size
                            "$count ${if (count == 1) "workout" else "workouts"} in 48 hours"
                        } else {
                            "Workouts pending"
                        },
                    )
                    shRec?.spo2Pct?.let { spo2 ->
                        OpenCultStatusChip(
                            label = String.format(Locale.US, "Blood Oxygen %.0f percent", spo2),
                        )
                    }
                    shRec?.energyScore?.let { energy ->
                        OpenCultStatusChip(
                            label = "Energy Score $energy",
                        )
                    }
                } else {
                    OpenCultStatusChip(label = "Scale Heart Rate and Hydration Only")
                }
            }
            if (isPrimaryMember && state.missingHcPermissionsCount > 0) {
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

        // All Active Body Metrics Matrix right on Home (zero jargon, zero ellipsis, zero Pro-only placeholders on Standard)
        val matrixMetrics = remember(visibleReportMetrics) {
            visibleReportMetrics.filter { it.value != null }
        }
        if (matrixMetrics.isNotEmpty()) {
            val matrixIsWeightOnly = latest != null && state.latestReport?.hasMeasuredBia == false
            OpenCultSectionHeader(
                title = "All Body Metrics",
                subtitle = if (matrixIsWeightOnly) {
                    "Weight Only (${matrixMetrics.size} measurements)"
                } else {
                    "${matrixMetrics.size} measured metrics"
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
                                onClick = { onOpenMetricDetail(metric.id) },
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
                                        onClick = { onOpenMetricDetail(metric.id) },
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

        // Recent Weigh-Ins preview linking directly into Lifetime Analysis
        OpenCultSectionHeader(
            title = "Recent Weigh-Ins",
            subtitle = "${state.measurements.size} recorded entries",
            trailing = {
                OpenCultStatusChip(
                    label = "See All History",
                    modifier = Modifier.openCultMicroPress(role = Role.Button) { onOpenAnalysis() },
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
            val fmt = remember { DateTimeFormatter.ofPattern("MMMM d, HH:mm", Locale.US) }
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
                                text = String.format(Locale.US, "%.2f kilograms", m.weightKg),
                                style = OpenCultTheme.typography.sectionTitle,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "$timeStr  |  ${if (bf != null) String.format(Locale.US, "Body Fat %.1f percent", bf) else "Weight Only"}",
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
        val proposedProfile = state.profiles.firstOrNull { it.id == assignTarget.profileId }
        val recentConfirmedKg = state.recentConfirmedWeightByProfileId[assignTarget.profileId]
        val deltaKg = recentConfirmedKg?.let { assignTarget.weightKg - it }
        val isWeightJump = proposedProfile != null &&
            deltaKg != null &&
            abs(deltaKg) > HouseholdMatcher.RECENT_WEIGHT_JUMP_CONFIRM_KG
        val sheetTitle = if (isWeightJump) {
            "Is this really ${proposedProfile.displayName}'s weight?"
        } else {
            String.format(Locale.US, "Assign %.2f kilograms to Member", assignTarget.weightKg)
        }
        OpenCultPillSelectorSheet(
            title = sheetTitle,
            options = state.profiles.map { p ->
                val optionLabel = if (isWeightJump && p.id == assignTarget.profileId) {
                    "Yes, this is ${p.displayName}"
                } else {
                    p.displayName
                }
                val optionSub = when {
                    isWeightJump && p.id == assignTarget.profileId && deltaKg != null ->
                        String.format(
                            Locale.US,
                            "%.2f kg vs recent %.2f kg (%+.2f kg)",
                            assignTarget.weightKg,
                            recentConfirmedKg,
                            deltaKg,
                        )
                    p.isPrimaryHcUser -> "Primary Health Connect user"
                    else -> null
                }
                PillOption(p.id, optionLabel, optionSub)
            }.toImmutableList(),
            selected = assignTarget.profileId,
            onSelect = { chosenProfileId ->
                scope.launch {
                    onReassignPending(assignTarget.id, chosenProfileId)
                    pendingAssignTarget = null
                }
            },
            onDismiss = { pendingAssignTarget = null },
        )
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
                    Text("Sleep Stages", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    if (stages != null && stages.inBedTotalMinutes > 0) {
                        val total = stages.inBedTotalMinutes.toFloat().coerceAtLeast(1f)
                        SleepStagesBreakdownBar(
                            stages = persistentListOf(
                                SleepStageSegment("Deep", stages.deepMinutes, stages.deepMinutes / total, colors.brandCobalt),
                                SleepStageSegment("Rapid Eye Movement", stages.remMinutes, stages.remMinutes / total, colors.bentoLavenderWave),
                                SleepStageSegment("Light", stages.lightMinutes, stages.lightMinutes / total, colors.emerald),
                                SleepStageSegment("Awake", stages.awakeMinutes, stages.awakeMinutes / total, colors.goldAmber),
                            ),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Deep ${stages.deepMinutes} minutes  |  Rapid Eye Movement ${stages.remMinutes} minutes  |  Light ${stages.lightMinutes} minutes  |  Awake ${stages.awakeMinutes} minutes",
                            style = OpenCultTheme.typography.microLabel,
                            color = colors.textSecondary,
                        )
                    } else {
                        Text(
                            text = recDetail.context.sleepDurationMinutes?.let {
                                "Total sleep logged: ${it / 60} hours ${it % 60} minutes."
                            } ?: "No sleep record synced from Health Connect for this date.",
                            style = OpenCultTheme.typography.body,
                            color = colors.textSecondary,
                        )
                    }
                }

                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Workouts (Past 48 Hours)", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    val workouts = recDetail.context.workoutsLast48h
                    if (!recDetail.context.hasExercisePermission) {
                        Text("Workout access is not enabled yet.", style = OpenCultTheme.typography.body, color = colors.textSecondary)
                    } else if (workouts.isEmpty()) {
                        Text("0 workouts logged in the past 48 hours.", style = OpenCultTheme.typography.body, color = colors.textSecondary)
                    } else {
                        workouts.take(5).forEach { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${w.category}: ${w.title}", style = OpenCultTheme.typography.body, color = colors.textPrimary)
                                OpenCultStatusChip(label = "${w.durationMinutes} minutes")
                            }
                        }
                    }
                }

                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Recovery Signal Breakdown", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    recDetail.report.components.forEach { comp ->
                        val targetId = if (comp.key == org.opencult.scale.core.bia.RecoverySignalKey.HYDRATION_ECW_TBW) {
                            if (capabilityMode == ScaleCapabilityMode.PRO) "ecw_tbw_ratio" else "tbw_pct"
                        } else {
                            comp.key.name
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .openCultMicroPress(role = Role.Button) {
                                    showRecoverySheet = false
                                    onOpenMetricDetail(targetId)
                                }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(comp.title, style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                                Text(comp.summaryText, style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                            }
                            OpenCultStatusChip(
                                label = if (comp.available && comp.score0To100 != null) {
                                    "${comp.score0To100} out of 100 (${(comp.normalizedWeight * 100).toInt()} percent)"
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
        String.format(Locale.US, "%s%.1f kilograms", sign, it)
    } ?: "-- kilograms"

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
        displayName = "Alex",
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
