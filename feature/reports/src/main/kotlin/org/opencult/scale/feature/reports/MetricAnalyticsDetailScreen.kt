package org.opencult.scale.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricItem
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.MetricReferenceRange
import org.opencult.scale.core.bia.MetricResearchCatalog
import org.opencult.scale.core.bia.MetricResearchEntry
import org.opencult.scale.core.bia.PeriodAnalyticsEngine
import org.opencult.scale.core.bia.RecoveryScoreEngine
import org.opencult.scale.core.bia.RecoverySignalKey
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.TimeGranularity
import org.opencult.scale.core.bia.TimestampedMetricSample
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.designsystem.components.MetricSpectrumGaugeBarCanvas
import org.opencult.scale.core.designsystem.components.MetricTrendLineChart
import org.opencult.scale.core.designsystem.components.MetricTrendPoint
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorRow
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorSheet
import org.opencult.scale.core.designsystem.components.OpenCultSectionHeader
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.RecoveryHealthContext
import org.opencult.scale.core.samsunghealth.RecoverySignalMerger
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
import org.opencult.scale.core.sync.ActiveMemberSession

data class MetricDetailHistoryItem(
    val measurementId: String,
    val measuredAtMs: Long,
    val value: Double,
    val formattedValue: String,
    val dateLabel: String,
    val scaleLabel: String,
)

data class MetricDetailUiState(
    val metricId: String = "weight_kg",
    val metricMeta: BodyMetricItem? = null,
    val anthropometry: UserAnthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 176.0),
    val latestValue: Double? = null,
    val latestFormatted: String = "--",
    val latestUnit: String = "",
    val latestStatusLabel: String = "Recorded",
    val latestDateLabel: String = "",
    val latestScaleLabel: String = "Cult Smart Scale",
    val isPrimaryMember: Boolean = true,
    val primaryMemberName: String? = null,
    val samples: List<TimestampedMetricSample> = emptyList(),
    val historyItems: List<MetricDetailHistoryItem> = emptyList(),
    val researchEntry: MetricResearchEntry = MetricResearchCatalog.forMetric(
        metricId = "weight_kg",
        anthropometry = UserAnthropometry(BiologicalSex.MALE, 30, 176.0),
        unit = "kilograms",
    ),
)

@HiltViewModel
class MetricDetailViewModel @Inject constructor(
    private val repository: OpenCultRepository,
    private val activeMemberSession: ActiveMemberSession,
    private val healthConnectGateway: HealthConnectGateway,
    private val samsungHealthGateway: SamsungHealthGateway,
) : ViewModel() {

    private val requestedMetricId = MutableStateFlow("weight_kg")
    private val recoveryContextFlow = MutableStateFlow<RecoveryHealthContext?>(null)

    fun setMetricId(id: String) {
        requestedMetricId.value = id
    }

    suspend fun refreshRecoveryContextIfNeeded(id: String) {
        if (RecoverySignalKey.entries.none { it.name == id }) return
        val profiles = repository.getActiveProfiles()
        val activeId = activeMemberSession.activeProfileId.value
        val activeProfile = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        if (activeProfile == null || !activeProfile.isPrimaryHcUser) {
            recoveryContextFlow.value = null
            return
        }
        val today = LocalDate.now()
        val hc = runCatching {
            healthConnectGateway.readTodayRecoveryContext(
                profile = activeProfile,
                date = today,
                includeRestingHr = activeMemberSession.restingHrOptInEnabled.value,
            )
        }.getOrElse { RecoveryHealthContext(today) }
        val sh = runCatching {
            samsungHealthGateway.readDailyAndRecoveryContext(activeProfile, today)
        }.getOrNull()
        val merged = RecoverySignalMerger.merge(today, hcSteps = null, hcRecovery = hc, shData = sh)
        recoveryContextFlow.value = hc.copy(
            sleepDurationMinutes = merged.sleepDurationMinutes,
            sleepStages = merged.sleepStages,
            workoutsLast48h = merged.workoutsLast48h,
            restingHrBpm = merged.restingHrBpm,
            hasExercisePermission = merged.hasWorkoutHistoryAccess,
        )
    }

    val uiState: StateFlow<MetricDetailUiState> = combine(
        requestedMetricId,
        repository.observeActiveProfiles(),
        repository.observeAllMeasurements(),
        activeMemberSession.activeProfileId,
        recoveryContextFlow,
    ) { metricId, profiles, allMeasurements, activeProfileId, recCtx ->
        buildMetricDetailUiState(
            metricId = metricId,
            profiles = profiles,
            allMeasurements = allMeasurements,
            activeProfileId = activeProfileId,
            recoveryContext = recCtx,
            repository = repository,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MetricDetailUiState())

    companion object {
        fun buildMetricDetailUiState(
            metricId: String,
            profiles: List<HouseholdProfileEntity>,
            allMeasurements: List<MeasurementEntity>,
            activeProfileId: String?,
            recoveryContext: RecoveryHealthContext?,
            repository: OpenCultRepository? = null,
        ): MetricDetailUiState {
            val activeProfile = profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
            val primaryMember = profiles.firstOrNull { it.isPrimaryHcUser }
            val isPrimary = activeProfile?.isPrimaryHcUser == true
            val effectiveRecoveryCtx = if (isPrimary) recoveryContext else null
            val anthro = if (activeProfile != null && repository != null) {
                with(repository) { activeProfile.toAnthropometry() }
            } else {
                UserAnthropometry(BiologicalSex.MALE, 30, 176.0)
            }
            val memberMeasurements = if (activeProfile != null) {
                allMeasurements.filter { it.profileId == activeProfile.id }
            } else {
                allMeasurements
            }
            val timeFmt = DateTimeFormatter.ofPattern("MMMM d, yyyy 'at' HH:mm", Locale.US)

            val recoverySignal = RecoverySignalKey.entries.firstOrNull { it.name == metricId }
            if (recoverySignal != null && recoverySignal != RecoverySignalKey.HYDRATION_ECW_TBW) {
                val research = MetricResearchCatalog.forRecoverySignal(recoverySignal, anthro)
                val latestM = memberMeasurements.firstOrNull()
                val latestMap = latestM?.let { repository?.decodeMetricsJson(it.metricsJson) }.orEmpty()
                val evalReport = effectiveRecoveryCtx?.let { ctx ->
                    RecoveryScoreEngine.evaluate(
                        org.opencult.scale.core.bia.RecoveryInput(
                            measuredAtEpochMillis = System.currentTimeMillis(),
                            sleepDurationMinutes = ctx.sleepDurationMinutes,
                            sleepStages = ctx.sleepStages,
                            hrvRmssdMs = ctx.hrvRmssdMs,
                            hrvBaseline30dMs = ctx.hrvBaseline30dMs,
                            restingHrBpm = ctx.restingHrBpm,
                            restingHrBaseline30dBpm = ctx.restingHrBaseline30dBpm,
                            scaleHrBpm = latestM?.heartRateBpm,
                            workoutsLast48h = ctx.workoutsLast48h,
                            hasWorkoutHistoryAccess = ctx.hasExercisePermission,
                            ecwTbwRatio = latestM?.let { repository?.decodeHonestMetric(it, "ecw_tbw_ratio") },
                            tbwPct = latestM?.let { repository?.decodeHonestMetric(it, "tbw_pct") },
                            sexIsMale = anthro.sex == BiologicalSex.MALE,
                        ),
                    )
                }
                val comp = evalReport?.components?.firstOrNull { it.key == recoverySignal }
                val (numVal, fmtVal, unit) = when (recoverySignal) {
                    RecoverySignalKey.SLEEP_DURATION -> {
                        val hours = effectiveRecoveryCtx?.sleepDurationMinutes?.div(60.0)
                        Triple(hours, hours?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "hours")
                    }
                    RecoverySignalKey.SLEEP_ARCHITECTURE -> {
                        val pct = effectiveRecoveryCtx?.sleepStages?.restorativePct
                        Triple(pct, pct?.let { String.format(Locale.US, "%.1f", it) } ?: "--", "percent")
                    }
                    RecoverySignalKey.AUTONOMIC_HRV -> {
                        val hrv = effectiveRecoveryCtx?.hrvRmssdMs
                        Triple(hrv, hrv?.let { String.format(Locale.US, "%.0f", it) } ?: "--", "milliseconds")
                    }
                    RecoverySignalKey.RESTING_HR -> {
                        val rhr = effectiveRecoveryCtx?.restingHrBpm ?: latestM?.heartRateBpm
                        Triple(rhr?.toDouble(), rhr?.toString() ?: "--", "beats per minute")
                    }
                    RecoverySignalKey.TRAINING_STRAIN -> {
                        val mins = effectiveRecoveryCtx?.workoutsLast48h?.sumOf { it.durationMinutes }?.toDouble()
                        Triple(mins, mins?.toInt()?.toString() ?: "--", "minutes")
                    }
                    RecoverySignalKey.HYDRATION_ECW_TBW -> Triple(null, "--", "percent")
                }
                val samples = if (recoverySignal == RecoverySignalKey.RESTING_HR) {
                    memberMeasurements.mapNotNull { m ->
                        m.heartRateBpm?.toDouble()?.let { hr ->
                            TimestampedMetricSample(m.id, m.measuredAtMs, hr)
                        }
                    }
                } else {
                    emptyList()
                }
                val historyItems = samples.sortedByDescending { it.measuredAtMs }.map { s ->
                    val src = memberMeasurements.firstOrNull { it.id == s.measurementId }
                    MetricDetailHistoryItem(
                        measurementId = s.measurementId,
                        measuredAtMs = s.measuredAtMs,
                        value = s.value,
                        formattedValue = "${s.value.toInt()} beats per minute",
                        dateLabel = Instant.ofEpochMilli(s.measuredAtMs).atZone(ZoneId.systemDefault()).format(timeFmt),
                        scaleLabel = src?.let(::consumerSourceName) ?: "Health Sync",
                    )
                }
                return MetricDetailUiState(
                    metricId = metricId,
                    anthropometry = anthro,
                    latestValue = numVal,
                    latestFormatted = fmtVal,
                    latestUnit = unit,
                    latestStatusLabel = if (!isPrimary) {
                        "Private profile (scale only)"
                    } else {
                        comp?.summaryText ?: "Connected Health Signal"
                    },
                    latestDateLabel = "Updated today",
                    latestScaleLabel = if (isPrimary) "Health Connect & Samsung Health" else "Cult Scale Only",
                    isPrimaryMember = isPrimary,
                    primaryMemberName = primaryMember?.displayName,
                    samples = samples,
                    historyItems = historyItems,
                    researchEntry = research,
                )
            }

            val resolvedId = if (metricId == RecoverySignalKey.HYDRATION_ECW_TBW.name) "tbw_pct" else metricId
            val referenceCatalog = BodyMetricsEngine.calculate(
                anthropometry = anthro,
                requestedTier = ScaleTier.CULT_PRO_8E,
                weightKg = memberMeasurements.firstOrNull()?.weightKg ?: 70.0,
                heartRateBpm = 68,
                dualFreqImpedance = org.opencult.scale.core.bia.DualFreqImpedance(
                    307.4, 311.3, 26.8, 242.1, 256.2,
                    267.6, 275.5, 24.5, 219.1, 229.5,
                ),
            ).metrics
            val meta = referenceCatalog.firstOrNull { it.id == resolvedId } ?: referenceCatalog.first()
            val research = MetricResearchCatalog.forMetric(meta.id, anthro, meta.unit)

            val historyItems = memberMeasurements.mapNotNull { m ->
                val v = if (meta.id == "weight_kg") {
                    m.weightKg
                } else {
                    repository?.decodeHonestMetric(m, meta.id)
                } ?: return@mapNotNull null
                MetricDetailHistoryItem(
                    measurementId = m.id,
                    measuredAtMs = m.measuredAtMs,
                    value = v,
                    formattedValue = formatMetricWithUnit(BodyMetricsEngine.formatStoredMetricValue(meta, v), meta.unit),
                    dateLabel = Instant.ofEpochMilli(m.measuredAtMs).atZone(ZoneId.systemDefault()).format(timeFmt),
                    scaleLabel = consumerSourceName(m),
                )
            }
            val samples = historyItems
                .sortedBy { it.measuredAtMs }
                .map { TimestampedMetricSample(it.measurementId, it.measuredAtMs, it.value) }
            val newest = historyItems.firstOrNull()
            val statusLabel = computeStatusLabel(newest?.value, research.referenceRange, meta)

            return MetricDetailUiState(
                metricId = meta.id,
                metricMeta = meta,
                anthropometry = anthro,
                latestValue = newest?.value,
                latestFormatted = newest?.let { BodyMetricsEngine.formatStoredMetricValue(meta, it.value) } ?: "--",
                latestUnit = meta.unit,
                latestStatusLabel = statusLabel,
                latestDateLabel = newest?.dateLabel ?: "No readings yet",
                latestScaleLabel = newest?.scaleLabel ?: "Cult Smart Scale",
                isPrimaryMember = isPrimary,
                primaryMemberName = primaryMember?.displayName,
                samples = samples,
                historyItems = historyItems,
                researchEntry = research,
            )
        }

        private fun computeStatusLabel(
            value: Double?,
            range: MetricReferenceRange,
            meta: BodyMetricItem,
        ): String {
            if (value == null) return "Not Measured"
            return when {
                value < range.lowOptimal -> "Below Suitable Range"
                value <= range.highOptimal -> "Healthy Range"
                else -> "Above Suitable Range"
            }.takeIf { meta.id !in setOf("who_bmi_category", "body_type_code", "fat_grade") }
                ?: BodyMetricsEngine.formatStoredMetricValue(meta, value)
        }

        private fun consumerSourceName(m: MeasurementEntity): String = when (m.source) {
            ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
            "health_connect_import" -> "Google Health Connect"
            "samsung_health_import" -> "Samsung Health"
            else -> "Cult Smart Scale"
        }
    }
}

@Composable
fun MetricAnalyticsDetailScreen(
    metricId: String,
    capabilityMode: ScaleCapabilityMode,
    onBack: () -> Unit,
    onOpenMeasurementDetail: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: MetricDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(metricId, capabilityMode) {
        viewModel.setMetricId(metricId)
        viewModel.refreshRecoveryContextIfNeeded(metricId)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MetricAnalyticsDetailContent(
        state = state,
        onBack = onBack,
        onOpenMeasurementDetail = onOpenMeasurementDetail,
        modifier = modifier,
    )
}

@Composable
fun MetricAnalyticsDetailContent(
    state: MetricDetailUiState,
    onBack: () -> Unit,
    onOpenMeasurementDetail: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    val research = state.researchEntry
    var granularity by remember { mutableStateOf(TimeGranularity.MONTHLY) }
    var compareEnabled by remember { mutableStateOf(true) }
    var customPeriodAId by remember { mutableStateOf<String?>(null) }
    var customPeriodBId by remember { mutableStateOf<String?>(null) }
    var pickingPeriodTarget by remember { mutableStateOf<String?>(null) }

    val buckets = remember(state.samples, granularity) {
        PeriodAnalyticsEngine.aggregateBuckets(state.samples, granularity)
    }
    val defaultComparison = remember(state.samples, granularity, research.plainTitle, state.latestUnit) {
        PeriodAnalyticsEngine.compareDefaultPeriods(
            samples = state.samples,
            granularity = granularity,
            metricLabel = research.plainTitle,
            unit = state.latestUnit,
        )
    }
    val customBucketA = remember(buckets, customPeriodAId) {
        buckets.firstOrNull { it.id == customPeriodAId }
    }
    val customBucketB = remember(buckets, customPeriodBId) {
        buckets.firstOrNull { it.id == customPeriodBId }
    }
    val activeComparison = remember(defaultComparison, customBucketA, customBucketB, research.plainTitle, state.latestUnit) {
        if (customBucketA != null && customBucketB != null && customBucketA.id != customBucketB.id) {
            PeriodAnalyticsEngine.compareBuckets(customBucketA, customBucketB, research.plainTitle, state.latestUnit)
        } else {
            defaultComparison
        }
    }

    val formatNumeric: (Double) -> String = remember(state.metricMeta) {
        { v ->
            val meta = state.metricMeta
            if (meta != null) BodyMetricsEngine.formatStoredMetricValue(meta, v)
            else String.format(Locale.US, "%.1f", v)
        }
    }

    val chartSamples = remember(buckets, state.samples, granularity) {
        if (granularity == TimeGranularity.LIFETIME) {
            state.samples.map { sample ->
                val lbl = Instant.ofEpochMilli(sample.measuredAtMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
                MetricTrendPoint(
                    label = lbl,
                    value = sample.value.toFloat(),
                    badgeText = formatMetricWithUnit(formatNumeric(sample.value), state.latestUnit),
                )
            }
        } else {
            buckets.map { b ->
                MetricTrendPoint(
                    label = b.shortTickLabel,
                    value = b.average.toFloat(),
                    badgeText = "${b.fullLabel}: ${formatMetricWithUnit(formatNumeric(b.average), state.latestUnit)}",
                )
            }
        }
    }.toImmutableList()

    val comparisonSeries = remember(compareEnabled, activeComparison, chartSamples.size, formatNumeric, state.latestUnit) {
        if (!compareEnabled || activeComparison == null || chartSamples.size < 2) {
            null
        } else {
            val baseVal = activeComparison.periodB.average.toFloat()
            val lbl = activeComparison.periodBLabel
            val badge = formatMetricWithUnit(formatNumeric(activeComparison.periodB.average), state.latestUnit)
            listOf(
                MetricTrendPoint(lbl, baseVal, badge),
                MetricTrendPoint(lbl, baseVal, badge),
            ).toImmutableList()
        }
    }

    var selectedPointIdx by remember(chartSamples) { mutableIntStateOf((chartSamples.size - 1).coerceAtLeast(0)) }
    val activeSummaryBucket = remember(buckets, state.samples) {
        buckets.lastOrNull() ?: PeriodAnalyticsEngine.overallSummary(state.samples)
    }

    val tailoredHabits = remember(research, state.latestValue) {
        MetricResearchCatalog.habitsForValue(research, state.latestValue)
    }

    val statusChipColors = when {
        state.latestValue == null -> colors.subtlePillSurface to colors.textSecondary
        state.latestValue in research.referenceRange.lowOptimal..research.referenceRange.highOptimal ->
            colors.bentoSageSurface to colors.bentoSageMuted
        state.latestValue < research.referenceRange.lowOptimal -> colors.cobaltSubtle to colors.brandCobalt
        else -> colors.bentoPeachSurface to colors.bentoPeachFlame
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("metric_detail_list"),
        contentPadding = PaddingValues(
            start = OpenCultTheme.spacing.screenHorizontal,
            end = OpenCultTheme.spacing.screenHorizontal,
            top = 14.dp,
            bottom = 36.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
    ) {
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.cardSurface)
                        .border(1.dp, colors.borderSubtle, CircleShape)
                        .openCultMicroPress(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = research.plainTitle,
                        style = OpenCultTheme.typography.pageTitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = state.latestScaleLabel,
                        style = OpenCultTheme.typography.editorialCaption,
                        color = colors.textSecondary,
                    )
                }
                OpenCultStatusChip(
                    label = state.latestStatusLabel,
                    containerColor = statusChipColors.first,
                    contentColor = statusChipColors.second,
                )
            }
        }

        if (!state.isPrimaryMember) {
            item(key = "private_metric_notice", contentType = "notice") {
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
                        text = "Health Connect and Samsung Health stay connected to ${state.primaryMemberName ?: "the primary member"} only. No phone or watch data is blended here.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        item(key = "hero_value", contentType = "hero") {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.elevatedSurface) {
                Text(
                    text = "Latest Reading",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.latestFormatted,
                        style = OpenCultTheme.typography.heroMetric,
                        color = if (state.latestValue != null) colors.textPrimary else colors.textMuted,
                    )
                    if (state.latestUnit.isNotBlank()) {
                        Text(
                            text = state.latestUnit,
                            style = OpenCultTheme.typography.editorialSubheading,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.latestDateLabel,
                    style = OpenCultTheme.typography.editorialCaption,
                    color = colors.textMuted,
                )
            }
        }

        item(key = "granularity_controls", contentType = "controls") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OpenCultPillSelectorRow(
                    options = TimeGranularity.entries.map { PillOption(it, it.label) }.toImmutableList(),
                    selected = granularity,
                    onSelect = {
                        granularity = it
                        customPeriodAId = null
                        customPeriodBId = null
                    },
                )
                if (activeComparison != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OpenCultStatusChip(
                            label = if (compareEnabled) "Comparison Visible" else "Show Period Comparison",
                            containerColor = if (compareEnabled) colors.cobaltSubtle else colors.subtlePillSurface,
                            contentColor = if (compareEnabled) colors.brandCobalt else colors.textSecondary,
                            modifier = Modifier.openCultMicroPress(role = Role.Button) {
                                compareEnabled = !compareEnabled
                            },
                        )
                        if (compareEnabled && buckets.size >= 2) {
                            OpenCultStatusChip(
                                label = "Compare Two Periods",
                                modifier = Modifier.openCultMicroPress(role = Role.Button) {
                                    pickingPeriodTarget = "A"
                                },
                            )
                        }
                    }
                }
            }
        }

        if (compareEnabled && activeComparison != null) {
            item(key = "period_comparison", contentType = "comparison") {
                PeriodComparisonCard(
                    comparison = activeComparison,
                    formatValue = formatNumeric,
                    unit = state.latestUnit,
                    canPickCustomPeriods = buckets.size >= 2,
                    onPickCustomPeriods = { pickingPeriodTarget = "A" },
                    onResetDefaultComparison = if (customBucketA != null && customBucketB != null) {
                        {
                            customPeriodAId = null
                            customPeriodBId = null
                        }
                    } else {
                        null
                    },
                )
            }
        }

        item(key = "trend_chart", contentType = "chart") {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${granularity.label} Progression",
                    style = OpenCultTheme.typography.sectionTitle,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                if (chartSamples.isEmpty()) {
                    Text(
                        text = "No recorded history for this parameter yet. Complete a weigh-in to start building your timeline.",
                        style = OpenCultTheme.typography.editorialBody,
                        color = colors.textSecondary,
                    )
                } else {
                    MetricTrendLineChart(
                        points = chartSamples,
                        selectedIndex = selectedPointIdx,
                        onSelectIndex = { selectedPointIdx = it },
                        referenceBandLow = research.referenceRange.lowOptimal.toFloat(),
                        referenceBandHigh = research.referenceRange.highOptimal.toFloat(),
                        comparisonPoints = comparisonSeries,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Green shaded band indicates your suitable target range.",
                        style = OpenCultTheme.typography.editorialCaption,
                        color = colors.textMuted,
                    )
                }
            }
        }

        if (activeSummaryBucket != null) {
            item(key = "bucket_stats", contentType = "stats") {
                PeriodBucketStatsGrid(
                    bucket = activeSummaryBucket,
                    formatValue = formatNumeric,
                    unit = state.latestUnit,
                )
            }
        }

        // Samsung Health style plain-English Research & Clinical Reference Section
        item(key = "research_overview", contentType = "research") {
            OpenCultSectionHeader(title = "Research & Suitability Guide")
            Spacer(Modifier.height(6.dp))
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.elevatedSurface) {
                Text(
                    text = "What This Number Tells You",
                    style = OpenCultTheme.typography.editorialHeading,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = research.whatItTellsYou,
                    style = OpenCultTheme.typography.editorialBody,
                    color = colors.textPrimary,
                )
            }
        }

        item(key = "research_range", contentType = "research_range") {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Most Suitable Range For You",
                    style = OpenCultTheme.typography.editorialHeading,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = research.suitableRangeExplanation,
                    style = OpenCultTheme.typography.editorialBody,
                    color = colors.textSecondary,
                )
                if (state.latestValue != null) {
                    Spacer(Modifier.height(12.dp))
                    MetricSpectrumGaugeBarCanvas(
                        value = state.latestValue,
                        min = research.referenceRange.min,
                        lowOptimal = research.referenceRange.lowOptimal,
                        highOptimal = research.referenceRange.highOptimal,
                        max = research.referenceRange.max,
                        accentColor = statusChipColors.second,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    research.suitableZones.forEach { band ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OpenCultTheme.shapes.chipSquircle)
                                .background(colors.subtlePillSurface)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = band.label,
                                    style = OpenCultTheme.typography.editorialSubheading,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = band.valueRangeText,
                                    style = OpenCultTheme.typography.numericInline,
                                    color = colors.brandCobalt,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = band.note,
                                style = OpenCultTheme.typography.editorialCaption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        item(key = "research_habits", contentType = "habits") {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.bentoSageSurface) {
                Text(
                    text = "What To Do Next",
                    style = OpenCultTheme.typography.editorialHeading,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tailoredHabits.forEach { habit ->
                        Text(
                            text = habit,
                            style = OpenCultTheme.typography.editorialBody,
                            color = colors.textPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = research.wellnessNote,
                    style = OpenCultTheme.typography.editorialCaption,
                    color = colors.textSecondary,
                )
            }
        }

        item(key = "research_citations", contentType = "citations") {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Research & Clinical Sources",
                    style = OpenCultTheme.typography.editorialHeading,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    research.citations.forEach { cite ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(OpenCultTheme.shapes.chipSquircle)
                                .background(colors.subtlePillSurface)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = cite.title,
                                style = OpenCultTheme.typography.editorialSubheading,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "${cite.authorsOrBody} (${cite.publication}, ${cite.year})",
                                style = OpenCultTheme.typography.editorialCaption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        if (state.historyItems.isNotEmpty()) {
            item(key = "history_header", contentType = "section_header") {
                OpenCultSectionHeader(
                    title = "Complete Reading History",
                    subtitle = "${state.historyItems.size} entries since Day 1",
                )
            }
            items(
                items = state.historyItems,
                key = { it.measurementId },
                contentType = { "history_row" },
            ) { row ->
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = if (onOpenMeasurementDetail != null) {
                        { onOpenMeasurementDetail(row.measurementId) }
                    } else {
                        null
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.formattedValue,
                                style = OpenCultTheme.typography.editorialSubheading,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "${row.dateLabel}  |  ${row.scaleLabel}",
                                style = OpenCultTheme.typography.editorialCaption,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (pickingPeriodTarget != null && buckets.size >= 2) {
        val pickingA = pickingPeriodTarget == "A"
        OpenCultPillSelectorSheet(
            title = if (pickingA) "Select First Period to Compare" else "Select Second Period to Compare",
            options = buckets.reversed().map { b ->
                PillOption(
                    value = b.id,
                    label = b.fullLabel,
                    subtitle = "Average ${formatMetricWithUnit(formatNumeric(b.average), state.latestUnit)} (${formatReadingCount(b.readingCount)})",
                )
            }.toImmutableList(),
            selected = if (pickingA) {
                customPeriodAId ?: buckets.last().id
            } else {
                customPeriodBId ?: buckets[buckets.lastIndex - 1].id
            },
            onSelect = { chosenId ->
                if (pickingA) {
                    customPeriodAId = chosenId
                    pickingPeriodTarget = "B"
                } else {
                    customPeriodBId = chosenId
                    pickingPeriodTarget = null
                }
            },
            onDismiss = { pickingPeriodTarget = null },
        )
    }
}
