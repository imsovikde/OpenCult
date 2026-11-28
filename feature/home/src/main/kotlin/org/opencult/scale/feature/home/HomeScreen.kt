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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opencult.scale.core.bia.RecoveryInput
import org.opencult.scale.core.bia.RecoveryReadinessTier
import org.opencult.scale.core.bia.RecoveryScoreEngine
import org.opencult.scale.core.bia.RecoverySignalKey
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.designsystem.components.HeroWeightSparkChart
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
        val latest = base.measurements.firstOrNull { it.localDate == base.selectedDate.toString() }
            ?: base.measurements.firstOrNull()
        val latestMetrics = latest?.let { repository.decodeMetricsJson(it.metricsJson) } ?: emptyMap()
        val recReport = RecoveryScoreEngine.evaluate(
            RecoveryInput(
                measuredAtEpochMillis = System.currentTimeMillis(),
                sleepDurationMinutes = recContext.sleepDurationMinutes,
                sleepStages = recContext.sleepStages,
                hrvRmssdMs = recContext.hrvRmssdMs,
                hrvBaseline30dMs = recContext.hrvBaseline30dMs,
                restingHrBpm = recContext.restingHrBpm,
                restingHrBaseline30dBpm = recContext.restingHrBaseline30dBpm,
                scaleHrBpm = latest?.heartRateBpm,
                workoutsLast48h = recContext.workoutsLast48h,
                hasWorkoutHistoryAccess = recContext.hasExercisePermission,
                ecwTbwRatio = latestMetrics["ecw_tbw_ratio"],
                tbwPct = latestMetrics["tbw_pct"],
                sexIsMale = base.activeProfile?.biologicalSex != "female",
            ),
        )
        base.copy(
            savedDevices = devices,
            dailyHealthContext = hcContext,
            recoveryWithContext = RecoveryWithContext(recContext, recReport),
            hcGrantedCount = hcPerms,
        )
    }.combine(missingHcCountFlow) { state, missing ->
        state.copy(missingHcPermissionsCount = missing)
    }.combine(syncEngine.status) { state, sync ->
        state.copy(syncStatus = sync)
    }.combine(repository.observePendingOutboxCount()) { state, outboxCount ->
        state.copy(pendingOutboxCount = outboxCount)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeDashboardUiState())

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
    onOpenInspector: () -> Unit,
    onOpenProfiles: () -> Unit,
    modifier: Modifier = Modifier,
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
        onOpenInspector = onOpenInspector,
        onOpenProfiles = onOpenProfiles,
        onRequestHealthConnectPermissions = onRequestHealthConnectPermissions,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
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
    onOpenInspector: () -> Unit,
    onOpenProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    onRequestHealthConnectPermissions: () -> Unit = {},
) {
    val colors = OpenCultTheme.colors
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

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
        // Header Row: Member Switcher Pill + Member Lock + Calendar + Inspector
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
                        text = state.activeProfile?.displayName?.take(1)?.uppercase() ?: "O",
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.dockActiveIcon,
                    )
                }
                Text(
                    text = state.activeProfile?.displayName ?: "OpenCult",
                    style = OpenCultTheme.typography.buttonLabel,
                    color = colors.textPrimary,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (state.memberLockEnabled) colors.cobaltSubtle else colors.cardSurface)
                        .openCultMicroPress(role = Role.Switch) { onToggleMemberLock(!state.memberLockEnabled) }
                        .semantics { contentDescription = "Lock weigh-ins to active member" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.memberLockEnabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = if (state.memberLockEnabled) colors.brandCobalt else colors.textSecondary,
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
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.cardSurface)
                        .openCultMicroPress(role = Role.Button) { onOpenInspector() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.syncStatus.isSignedIn) Icons.Rounded.CloudDone else Icons.Rounded.Tune,
                        contentDescription = "Open Inspector and Sync",
                        tint = if (state.pendingOutboxCount > 0) colors.brandCobalt else colors.textPrimary,
                    )
                }
            }
        }

        // Member Lock / Health Connect active strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OpenCultStatusChip(
                label = if (state.memberLockEnabled) {
                    "Locked -> ${state.activeProfile?.displayName ?: "Member"}"
                } else {
                    "Auto-Match On"
                },
                containerColor = if (state.memberLockEnabled) colors.cobaltSubtle else colors.subtlePillSurface,
                contentColor = if (state.memberLockEnabled) colors.brandCobalt else colors.textSecondary,
            )
            OpenCultStatusChip(
                label = if (state.hcGrantedCount > 0) "HC Connected (${state.hcGrantedCount})" else "HC Needs Perms",
                containerColor = if (state.hcGrantedCount > 0) colors.bentoSageSurface else colors.bentoPeachSurface,
                contentColor = if (state.hcGrantedCount > 0) colors.bentoSageMuted else colors.bentoPeachFlame,
                modifier = Modifier.openCultMicroPress(role = Role.Button) { onOpenInspector() },
            )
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
                            text = String.format(Locale.US, "%.2f kg needs manual assignment", pending.weightKg),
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
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OpenCultStatusChip(
                    label = when (latest?.source) {
                        "ble_8e_handles" -> "Cult Pro 8E"
                        "ble_4e_feet" -> "Feet / 4E BIA"
                        "health_connect_import" -> "Health Connect"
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
                    text = "Step on your Cult scale via the + Cobalt button below to capture your first weigh-in.",
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                OpenCultPrimaryButton(
                    text = "Start Weigh-In",
                    onClick = onOpenWeighIn,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // DRD:C-02 Overview Bento Grid — ALWAYS visible even when empty so Health Connect Page 2 shows
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
        ) {
            val bf = latest?.let { decodeMetric(it, "body_fat_pct") }
            val smm = latest?.let { decodeMetric(it, "skeletal_muscle_mass_kg") }
            val tbw = latest?.let { decodeMetric(it, "tbw_pct") }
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
                // 48.dp touch target pager buttons enclosing crisp 32.dp circles (INV-18)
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
                val ecwRatio = latest?.let { decodeMetric(it, "ecw_tbw_ratio") }
                val bmr = latest?.let { decodeMetric(it, "bmr_kcal") }
                val sageTitle = if (musclePage % 2 == 0) "Lean / BMR" else "Hydration ECW"
                val sageValue = when {
                    latest == null -> "-- kcal"
                    musclePage % 2 == 0 -> bmr?.let { "${it.toInt()} kcal" } ?: "-- kcal"
                    else -> ecwRatio?.let { String.format(Locale.US, "%.3f", it) } ?: "8E Only"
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

                // Health Connect Page 2 Context Card (Steps, Sleep, Active/Total Calories)
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.bentoPeachSurface,
                    borderColor = colors.bentoPeachFlame.copy(alpha = 0.35f),
                    onClick = onOpenInspector,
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
                        text = steps?.let { "$it steps" } ?: "Connect HC",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    val secondaryCtx = buildList {
                        sleepMins?.let { add("${it / 60}h ${it % 60}m sleep") }
                        kcal?.let { add("$it kcal") }
                    }.joinToString(" | ")
                    Text(
                        text = secondaryCtx.ifBlank { "Tap to grant Steps & Sleep" },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        // Recovery Readiness Meter (Sleep Stages + 48h Workouts + 30d HRV/RHR + 8E Hydration)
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
                            label = recReport?.tier?.label ?: "HC Sync",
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
                        text = recReport?.actionGuidance ?: "Grant Sleep, Exercise, and HRV permissions for readiness tracking.",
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

        // Recent Log entries
        OpenCultSectionHeader(
            title = "Recent Measurements",
            subtitle = "${state.measurements.size} recorded entries",
            trailing = {
                OpenCultStatusChip(
                    label = "All Profiles",
                    modifier = Modifier.openCultMicroPress { onOpenProfiles() },
                )
            },
        )

        if (state.measurements.isEmpty()) {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No weigh-ins saved yet for ${state.activeProfile?.displayName ?: "this profile"}. Use + below to pair your scale or import from Health Connect.",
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
                            label = if (score != null) "Score $score" else m.assignmentState,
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
        OpenCultPillSelectorSheet(
            title = "Switch Household Member",
            options = state.profiles.map { p ->
                PillOption(
                    value = p.id,
                    label = p.displayName,
                    subtitle = "${p.biologicalSex.replaceFirstChar { it.uppercase() }} - ${p.heightCm.toInt()} cm",
                )
            }.toImmutableList(),
            selected = state.activeProfile?.id ?: "",
            onSelect = onSelectProfile,
            onDismiss = { showProfileSheet = false },
        )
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
                                "Total sleep logged: ${it / 60}h ${it % 60}m (stage breakdown not provided by source)."
                            } ?: "No SleepSessionRecord recorded in Health Connect for this date.",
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
                        Text("Read Exercise permission not yet granted.", style = OpenCultTheme.typography.body, color = colors.textSecondary)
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
            onOpenInspector = {},
            onOpenProfiles = {},
        )
    }
}

@Preview(name = "Home Recovery 1.5x", widthDp = 360, heightDp = 800, fontScale = 1.5f, showBackground = true)
@Composable
private fun HomeRecovery15Preview() {
    val recCtx = RecoveryHealthContext(
        date = LocalDate.now(),
        sleepDurationMinutes = 465,
        hrvRmssdMs = 66.0,
        hrvBaseline30dMs = 58.0,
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
    OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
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
            onOpenInspector = {},
            onOpenProfiles = {},
        )
    }
}
