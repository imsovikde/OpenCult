package org.opencult.scale.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.BodyMetricItem
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.MetricCategory
import org.opencult.scale.core.bia.MetricResearchCatalog
import org.opencult.scale.core.bia.PeriodAnalyticsEngine
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.TimeGranularity
import org.opencult.scale.core.bia.TimestampedMetricSample
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.bia.filterForCapability
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.designsystem.components.BodyFatArcGauge
import org.opencult.scale.core.designsystem.components.MetricTrendLineChart
import org.opencult.scale.core.designsystem.components.MetricTrendPoint
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultCalendarSheet
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorRow
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorSheet
import org.opencult.scale.core.designsystem.components.OpenCultSectionHeader
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.StippledBarChart
import org.opencult.scale.core.designsystem.components.StippledBarEntry
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.sync.ActiveMemberSession

enum class ReportRange(val days: Int?, val label: String) {
    DAYS_7(7, "7 Days"),
    DAYS_30(30, "30 Days"),
    DAYS_90(90, "90 Days"),
    DAYS_365(365, "1 Year"),
    ALL(null, "All Time"),
}

enum class ReportSourceFilter(val wireSource: String?, val label: String) {
    ALL(null, "All Readings"),
    PRO_8E("ble_8e_handles", "Cult Smart Scale Pro"),
    FEET_4E("ble_4e_feet", "Cult Smart Scale"),
    HC_IMPORT("health_connect_import", "Health Connect"),
}

data class ReportsUiState(
    val profiles: List<HouseholdProfileEntity> = emptyList(),
    val activeProfile: HouseholdProfileEntity? = null,
    val allMeasurements: List<MeasurementEntity> = emptyList(),
    val selectableMetrics: List<BodyMetricItem> = BodyMetricsEngine.calculate(
        UserAnthropometry(BiologicalSex.MALE, 30, 176.0),
        ScaleTier.CULT_PRO_8E,
        74.0,
        heartRateBpm = 68,
        dualFreqImpedance = org.opencult.scale.core.bia.DualFreqImpedance(
            307.4, 311.3, 26.8, 242.1, 256.2,
            267.6, 275.5, 24.5, 219.1, 229.5,
        ),
    ).metrics.filter { it.id !in setOf("who_bmi_category", "body_type_code", "fat_grade") },
)

@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val repository: OpenCultRepository,
    activeMemberSession: ActiveMemberSession,
) : ViewModel() {

    val uiState: StateFlow<ReportsUiState> = combine(
        repository.observeActiveProfiles(),
        repository.observeAllMeasurements(),
        activeMemberSession.activeProfileId,
    ) { profiles, all, activeId ->
        val p = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        ReportsUiState(
            profiles = profiles,
            activeProfile = p,
            allMeasurements = all,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReportsUiState())

    fun metricValue(m: MeasurementEntity, metricId: String): Double? =
        repository.decodeHonestMetric(m, metricId)
}

@Composable
fun ReportsScreen(
    modifier: Modifier = Modifier,
    capabilityMode: ScaleCapabilityMode = ScaleCapabilityMode.PRO,
    onOpenMetricDetail: (String) -> Unit = {},
    onOpenMeasurementDetail: (String) -> Unit = {},
    viewModel: ReportsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ReportsScreenContent(
        state = state,
        metricLookup = viewModel::metricValue,
        capabilityMode = capabilityMode,
        onOpenMetricDetail = onOpenMetricDetail,
        onOpenMeasurementDetail = onOpenMeasurementDetail,
        modifier = modifier,
    )
}

@Composable
fun ReportsScreenContent(
    state: ReportsUiState,
    metricLookup: (MeasurementEntity, String) -> Double?,
    modifier: Modifier = Modifier,
    capabilityMode: ScaleCapabilityMode = ScaleCapabilityMode.PRO,
    onOpenMetricDetail: (String) -> Unit = {},
    onOpenMeasurementDetail: (String) -> Unit = {},
) {
    val colors = OpenCultTheme.colors

    val visibleMetrics = remember(state.selectableMetrics, capabilityMode) {
        state.selectableMetrics.filterForCapability(capabilityMode)
    }
    var granularity by remember { mutableStateOf(TimeGranularity.WEEKLY) }
    var sourceFilter by remember { mutableStateOf(ReportSourceFilter.ALL) }
    var selectedMetricId by remember { mutableStateOf("weight_kg") }
    var selectedMemberFilterId by remember(state.activeProfile?.id) {
        mutableStateOf(state.activeProfile?.id ?: "ALL_MEMBERS")
    }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var showCalendar by remember { mutableStateOf(false) }
    var showMetricPicker by remember { mutableStateOf(false) }
    var customPeriodAId by remember { mutableStateOf<String?>(null) }
    var customPeriodBId by remember { mutableStateOf<String?>(null) }
    var pickingPeriodTarget by remember { mutableStateOf<String?>(null) }
    var selectedTimelineMonth by remember { mutableStateOf("ALL_MONTHS") }

    val effectiveSourceFilter = if (capabilityMode == ScaleCapabilityMode.STANDARD && sourceFilter == ReportSourceFilter.PRO_8E) {
        ReportSourceFilter.ALL
    } else {
        sourceFilter
    }

    val activeMetricMeta = remember(selectedMetricId, visibleMetrics) {
        visibleMetrics.firstOrNull { it.id == selectedMetricId } ?: visibleMetrics.first()
    }

    val anthropometry = remember(state.activeProfile) {
        val prof = state.activeProfile
        if (prof == null) {
            UserAnthropometry(BiologicalSex.MALE, 30, 176.0)
        } else {
            val sex = if (prof.biologicalSex.equals("female", ignoreCase = true)) BiologicalSex.FEMALE else BiologicalSex.MALE
            val birth = runCatching { LocalDate.parse(prof.birthDate) }.getOrElse { LocalDate.of(1995, 1, 1) }
            val age = java.time.Period.between(birth, LocalDate.now()).years.coerceIn(10, 110)
            UserAnthropometry(sex = sex, ageYears = age, heightCm = prof.heightCm)
        }
    }
    val researchForActive = remember(activeMetricMeta.id, anthropometry, activeMetricMeta.unit) {
        MetricResearchCatalog.forMetric(activeMetricMeta.id, anthropometry, activeMetricMeta.unit)
    }

    val memberScoped = remember(state.allMeasurements, selectedMemberFilterId) {
        if (selectedMemberFilterId == "ALL_MEMBERS") {
            state.allMeasurements
        } else {
            state.allMeasurements.filter { it.profileId == selectedMemberFilterId }
        }
    }

    val filteredAscending = remember(memberScoped, effectiveSourceFilter, selectedDate) {
        val zone = ZoneId.systemDefault()
        val endMs = selectedDate?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        memberScoped
            .filter { m ->
                val inTime = endMs == null || m.measuredAtMs < endMs
                val inSource = effectiveSourceFilter.wireSource == null || m.source == effectiveSourceFilter.wireSource
                inTime && inSource
            }
            .sortedBy { it.measuredAtMs }
    }

    val samples = remember(filteredAscending, activeMetricMeta.id) {
        filteredAscending.mapNotNull { m ->
            val v = metricLookup(m, activeMetricMeta.id) ?: return@mapNotNull null
            TimestampedMetricSample(m.id, m.measuredAtMs, v)
        }
    }

    val buckets = remember(samples, granularity) {
        PeriodAnalyticsEngine.aggregateBuckets(samples, granularity)
    }
    val formatNumeric: (Double) -> String = remember(activeMetricMeta) {
        { v -> BodyMetricsEngine.formatStoredMetricValue(activeMetricMeta, v) }
    }

    val bars = remember(buckets, formatNumeric, activeMetricMeta.unit) {
        buckets.map { b ->
            StippledBarEntry(
                id = b.id,
                label = b.shortTickLabel,
                value = b.average.toFloat(),
                badgeText = "${b.fullLabel}: ${formatMetricWithUnit(formatNumeric(b.average), activeMetricMeta.unit)} (${b.readingCount})",
            )
        }.toImmutableList()
    }
    var selectedBarIndex by remember(bars) { mutableIntStateOf((bars.size - 1).coerceAtLeast(0)) }

    val selectedBucket = remember(buckets, selectedBarIndex, samples) {
        buckets.getOrNull(selectedBarIndex.coerceIn(0, (buckets.lastIndex).coerceAtLeast(0)))
            ?: PeriodAnalyticsEngine.overallSummary(samples)
    }

    val trendPoints = remember(buckets, samples, granularity, formatNumeric, activeMetricMeta.unit) {
        if (granularity == TimeGranularity.LIFETIME) {
            samples.map { s ->
                val d = Instant.ofEpochMilli(s.measuredAtMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
                MetricTrendPoint(
                    label = d,
                    value = s.value.toFloat(),
                    badgeText = formatMetricWithUnit(formatNumeric(s.value), activeMetricMeta.unit),
                )
            }.toImmutableList()
        } else {
            buckets.map { b ->
                MetricTrendPoint(
                    label = b.shortTickLabel,
                    value = b.average.toFloat(),
                    badgeText = formatMetricWithUnit(formatNumeric(b.average), activeMetricMeta.unit),
                )
            }.toImmutableList()
        }
    }
    var selectedTrendIndex by remember(trendPoints) { mutableIntStateOf((trendPoints.size - 1).coerceAtLeast(0)) }

    val defaultComparison = remember(samples, granularity, activeMetricMeta.label, activeMetricMeta.unit) {
        PeriodAnalyticsEngine.compareDefaultPeriods(
            samples = samples,
            granularity = granularity,
            metricLabel = activeMetricMeta.label,
            unit = activeMetricMeta.unit,
        )
    }
    val customBucketA = remember(buckets, customPeriodAId) { buckets.firstOrNull { it.id == customPeriodAId } }
    val customBucketB = remember(buckets, customPeriodBId) { buckets.firstOrNull { it.id == customPeriodBId } }
    val activeComparison = remember(defaultComparison, customBucketA, customBucketB, activeMetricMeta) {
        if (customBucketA != null && customBucketB != null && customBucketA.id != customBucketB.id) {
            PeriodAnalyticsEngine.compareBuckets(customBucketA, customBucketB, activeMetricMeta.label, activeMetricMeta.unit)
        } else {
            defaultComparison
        }
    }
    val comparisonSeries = remember(activeComparison, trendPoints.size, formatNumeric, activeMetricMeta.unit) {
        if (activeComparison == null || trendPoints.size < 2) {
            null
        } else {
            val baseVal = activeComparison.periodB.average.toFloat()
            val lbl = activeComparison.periodBLabel
            val badge = formatMetricWithUnit(formatNumeric(activeComparison.periodB.average), activeMetricMeta.unit)
            listOf(MetricTrendPoint(lbl, baseVal, badge), MetricTrendPoint(lbl, baseVal, badge)).toImmutableList()
        }
    }

    val latestFiltered = filteredAscending.lastOrNull()
    val latestBf = latestFiltered?.let { metricLookup(it, "body_fat_pct") }
    val isFemale = anthropometry.sex == BiologicalSex.FEMALE
    val bfOptimalUpper = if (isFemale) 25.0 else 18.0
    val bfElevatedUpper = if (isFemale) 32.0 else 25.0
    val bfZoneLabel = when {
        latestBf == null -> "No Readings"
        latestBf <= bfOptimalUpper -> "Optimal"
        latestBf <= bfElevatedUpper -> "Elevated"
        else -> "High"
    }

    val groupedCategories = remember(visibleMetrics, capabilityMode) {
        MetricCategory.entries
            .filter { cat ->
                capabilityMode == ScaleCapabilityMode.PRO ||
                    (cat != MetricCategory.SEGMENTAL && cat != MetricCategory.CIRCUMFERENCE_INDICES)
            }
            .mapNotNull { cat ->
                val items = visibleMetrics.filter { it.category == cat }
                if (items.isEmpty()) null else cat to items
            }
    }

    val timelineDescending = remember(filteredAscending) { filteredAscending.reversed() }
    val timelineMonths = remember(timelineDescending) {
        timelineDescending.map { m ->
            YearMonth.from(Instant.ofEpochMilli(m.measuredAtMs).atZone(ZoneId.systemDefault()).toLocalDate())
        }.distinct()
    }
    val visibleTimeline = remember(timelineDescending, selectedTimelineMonth) {
        if (selectedTimelineMonth == "ALL_MONTHS") {
            timelineDescending
        } else {
            timelineDescending.filter { m ->
                YearMonth.from(Instant.ofEpochMilli(m.measuredAtMs).atZone(ZoneId.systemDefault()).toLocalDate())
                    .toString() == selectedTimelineMonth
            }
        }
    }
    val timelineTimeFmt = remember { DateTimeFormatter.ofPattern("MMMM d, yyyy  HH:mm", Locale.US) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("analysis_list"),
        contentPadding = PaddingValues(
            start = OpenCultTheme.spacing.screenHorizontal,
            end = OpenCultTheme.spacing.screenHorizontal,
            top = 14.dp,
            bottom = 128.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
    ) {
        item(key = "analysis_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Analysis",
                    style = OpenCultTheme.typography.pageTitle,
                    color = colors.textPrimary,
                )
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
                        contentDescription = "Calendar filter",
                        tint = colors.textPrimary,
                    )
                }
            }
        }

        selectedDate?.let { filterDate ->
            item(key = "date_filter_chip", contentType = "chip") {
                OpenCultStatusChip(
                    label = "Up to $filterDate (Tap to Show All Time)",
                    containerColor = colors.cobaltSubtle,
                    contentColor = colors.brandCobalt,
                    modifier = Modifier.openCultMicroPress(role = Role.Button) { selectedDate = null },
                )
            }
        }

        val activeMember = state.activeProfile
        if (activeMember != null && !activeMember.isPrimaryHcUser) {
            item(key = "private_profile_notice", contentType = "notice") {
                val primaryOwnerName = state.profiles.firstOrNull { it.isPrimaryHcUser }?.displayName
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
                        text = "Health Connect and Samsung Health stay linked exclusively to ${primaryOwnerName ?: "the primary member"}. ${activeMember.displayName}'s charts use OpenCult scale history only.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        item(key = "bf_arc_gauge", contentType = "gauge") {
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = colors.elevatedSurface,
                onClick = { onOpenMetricDetail("body_fat_pct") },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Body Fat Percentage", style = OpenCultTheme.typography.microLabel, color = colors.textSecondary)
                        Text(
                            text = latestBf?.let { String.format(Locale.US, "%.1f percent", it) } ?: "No reading",
                            style = OpenCultTheme.typography.bentoStat,
                            color = if (latestBf != null) colors.textPrimary else colors.textMuted,
                        )
                    }
                    OpenCultStatusChip(
                        label = bfZoneLabel,
                        containerColor = if (latestBf == null) colors.subtlePillSurface else colors.cobaltSubtle,
                        contentColor = if (latestBf == null) colors.textSecondary else colors.brandCobalt,
                    )
                }
                Spacer(Modifier.height(4.dp))
                BodyFatArcGauge(
                    bodyFatPct = latestBf?.toFloat() ?: bfOptimalUpper.toFloat(),
                    minPct = if (isFemale) 12f else 6f,
                    optimalUpperPct = bfOptimalUpper.toFloat(),
                    elevatedUpperPct = bfElevatedUpper.toFloat(),
                    maxPct = 42f,
                    hasData = latestBf != null,
                )
                if (latestBf == null) {
                    Text(
                        text = if (filteredAscending.isNotEmpty()) {
                            "Weight Only readings recorded for this filter. Step barefoot onto the electrodes to capture Body Fat."
                        } else {
                            "No measurements yet for this filter. Step onto your scale or adjust filters below."
                        },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }

        item(key = "filters", contentType = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap)) {
                OpenCultPillSelectorRow(
                    options = TimeGranularity.entries.map { PillOption(it, it.label) }.toImmutableList(),
                    selected = granularity,
                    onSelect = {
                        granularity = it
                        customPeriodAId = null
                        customPeriodBId = null
                    },
                )

                val sourceOptions = if (capabilityMode == ScaleCapabilityMode.PRO) {
                    persistentListOf(
                        PillOption(ReportSourceFilter.ALL, "All Readings"),
                        PillOption(ReportSourceFilter.PRO_8E, "Cult Smart Scale Pro"),
                        PillOption(ReportSourceFilter.FEET_4E, "Cult Smart Scale"),
                        PillOption(ReportSourceFilter.HC_IMPORT, "Health Connect"),
                    )
                } else {
                    persistentListOf(
                        PillOption(ReportSourceFilter.ALL, "All Readings"),
                        PillOption(ReportSourceFilter.FEET_4E, "Cult Smart Scale"),
                        PillOption(ReportSourceFilter.HC_IMPORT, "Health Connect"),
                    )
                }
                OpenCultPillSelectorRow(
                    options = sourceOptions,
                    selected = effectiveSourceFilter,
                    onSelect = { sourceFilter = it },
                )

                if (state.profiles.size > 1) {
                    val memberOpts = (
                        listOf(PillOption("ALL_MEMBERS", "All Members")) +
                            state.profiles.map { PillOption(it.id, it.displayName) }
                        ).toImmutableList()
                    OpenCultPillSelectorRow(
                        options = memberOpts,
                        selected = selectedMemberFilterId,
                        onSelect = { selectedMemberFilterId = it },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(modifier = Modifier.weight(1f)) {
                        OpenCultPillSelectorRow(
                            options = persistentListOf(
                                PillOption("weight_kg", "Weight"),
                                PillOption("body_fat_pct", "Body Fat"),
                                PillOption("skeletal_muscle_mass_kg", "Skeletal Muscle"),
                                PillOption("visceral_fat_index", "Visceral Fat"),
                            ),
                            selected = selectedMetricId,
                            onSelect = { selectedMetricId = it },
                        )
                    }
                    OpenCultStatusChip(
                        label = "All Metrics",
                        modifier = Modifier.openCultMicroPress(role = Role.Button) { showMetricPicker = true },
                    )
                }
            }
        }

        item(key = "stippled_bar_card", contentType = "chart") {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = activeMetricMeta.label,
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    OpenCultStatusChip(label = formatReadingCount(samples.size))
                    OpenCultStatusChip(
                        label = "Full Guide",
                        containerColor = colors.cobaltSubtle,
                        contentColor = colors.brandCobalt,
                        modifier = Modifier.openCultMicroPress(role = Role.Button) {
                            onOpenMetricDetail(activeMetricMeta.id)
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (bars.isEmpty()) {
                    Text(
                        text = "No values for ${activeMetricMeta.label} inside this selection.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                } else {
                    StippledBarChart(
                        entries = bars,
                        selectedIndex = selectedBarIndex,
                        onSelectIndex = { selectedBarIndex = it },
                    )
                }
            }
        }

        if (selectedBucket != null) {
            item(key = "selected_bucket_summary", contentType = "stats") {
                PeriodBucketStatsGrid(
                    bucket = selectedBucket,
                    formatValue = formatNumeric,
                    unit = activeMetricMeta.unit,
                )
            }
        }

        if (activeComparison != null) {
            item(key = "period_comparison", contentType = "comparison") {
                PeriodComparisonCard(
                    comparison = activeComparison,
                    formatValue = formatNumeric,
                    unit = activeMetricMeta.unit,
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

        if (trendPoints.size >= 2) {
            item(key = "lifetime_line_trend", contentType = "line_chart") {
                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${granularity.label} Progression (${trendPoints.size} points)",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    MetricTrendLineChart(
                        points = trendPoints,
                        selectedIndex = selectedTrendIndex,
                        onSelectIndex = { selectedTrendIndex = it },
                        referenceBandLow = researchForActive.referenceRange.lowOptimal.toFloat(),
                        referenceBandHigh = researchForActive.referenceRange.highOptimal.toFloat(),
                        comparisonPoints = comparisonSeries,
                    )
                }
            }
        }

        item(key = "all_body_metrics_header", contentType = "section_header") {
            OpenCultSectionHeader(
                title = "All Body Metrics",
                subtitle = "Tap any metric for trends and research",
            )
        }

        groupedCategories.forEach { (category, categoryItems) ->
            item(key = "cat_title_${category.name}", contentType = "category_header") {
                Text(
                    text = category.title,
                    style = OpenCultTheme.typography.sectionTitle,
                    color = colors.textPrimary,
                )
            }
            items(
                items = categoryItems,
                key = { "metric_${it.id}" },
                contentType = { "metric_explorer_row" },
            ) { metric ->
                val latestVal = latestFiltered?.let { metricLookup(it, metric.id) }
                val fmtLatest = latestVal?.let {
                    formatMetricWithUnit(BodyMetricsEngine.formatStoredMetricValue(metric, it), metric.unit)
                } ?: "Not Measured"
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenMetricDetail(metric.id) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = metric.label,
                                style = OpenCultTheme.typography.buttonLabel,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "Open trends & guide",
                                style = OpenCultTheme.typography.editorialCaption,
                                color = colors.textMuted,
                            )
                        }
                        OpenCultStatusChip(
                            label = fmtLatest,
                            containerColor = if (latestVal != null) colors.cobaltSubtle else colors.subtlePillSurface,
                            contentColor = if (latestVal != null) colors.brandCobalt else colors.textSecondary,
                        )
                    }
                }
            }
        }

        item(key = "timeline_header", contentType = "section_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenCultSectionHeader(
                    title = "Lifetime Weigh-In Timeline",
                    subtitle = "${timelineDescending.size} ${if (timelineDescending.size == 1) "total reading" else "total readings"} from Day 1",
                )
                if (timelineMonths.size > 1) {
                    val monthOpts = (
                        listOf(PillOption("ALL_MONTHS", "All Months")) +
                            timelineMonths.map { ym ->
                                PillOption(
                                    ym.toString(),
                                    "${ym.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${ym.year}",
                                )
                            }
                        ).toImmutableList()
                    OpenCultPillSelectorRow(
                        options = monthOpts,
                        selected = selectedTimelineMonth,
                        onSelect = { selectedTimelineMonth = it },
                    )
                }
            }
        }

        if (visibleTimeline.isEmpty()) {
            item(key = "timeline_empty", contentType = "empty") {
                OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "No weigh-in history recorded yet.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        } else {
            items(
                items = visibleTimeline,
                key = { "timeline_${it.id}" },
                contentType = { "timeline_row" },
            ) { m ->
                val dateText = Instant.ofEpochMilli(m.measuredAtMs).atZone(ZoneId.systemDefault()).format(timelineTimeFmt)
                val bfVal = metricLookup(m, "body_fat_pct")
                val sourceLabel = when (m.source) {
                    ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
                    "health_connect_import" -> "Google Health Connect"
                    else -> "Cult Smart Scale"
                }
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenMeasurementDetail(m.id) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = String.format(Locale.US, "%.2f kilograms", m.weightKg),
                                style = OpenCultTheme.typography.sectionTitle,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = "$dateText  |  $sourceLabel",
                                style = OpenCultTheme.typography.editorialCaption,
                                color = colors.textSecondary,
                            )
                        }
                        if (bfVal != null) {
                            OpenCultStatusChip(
                                label = String.format(Locale.US, "%.1f percent fat", bfVal),
                            )
                        } else {
                            OpenCultStatusChip(
                                label = "Weight Only",
                                containerColor = colors.subtlePillSurface,
                                contentColor = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCalendar) {
        val dates = memberScoped.mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }.toImmutableSet()
        OpenCultCalendarSheet(
            selectedDate = selectedDate ?: LocalDate.now(),
            datesWithMeasurements = dates,
            onSelectDate = { selectedDate = it },
            onDismiss = { showCalendar = false },
        )
    }

    if (showMetricPicker) {
        OpenCultPillSelectorSheet(
            title = "Choose Body Metric",
            options = visibleMetrics.map {
                PillOption(it.id, it.label, it.category.title)
            }.toImmutableList(),
            selected = selectedMetricId,
            onSelect = { selectedMetricId = it },
            onDismiss = { showMetricPicker = false },
        )
    }

    if (pickingPeriodTarget != null && buckets.size >= 2) {
        val pickingA = pickingPeriodTarget == "A"
        OpenCultPillSelectorSheet(
            title = if (pickingA) "Select First Period to Compare" else "Select Second Period to Compare",
            options = buckets.reversed().map { b ->
                PillOption(
                    value = b.id,
                    label = b.fullLabel,
                    subtitle = "Average ${formatMetricWithUnit(formatNumeric(b.average), activeMetricMeta.unit)} (${formatReadingCount(b.readingCount)})",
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

@Preview(name = "Analysis Empty Honest Daylight", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun ReportsEmptyPreview() {
    OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
        ReportsScreenContent(
            state = ReportsUiState(),
            metricLookup = { _, _ -> null },
        )
    }
}
