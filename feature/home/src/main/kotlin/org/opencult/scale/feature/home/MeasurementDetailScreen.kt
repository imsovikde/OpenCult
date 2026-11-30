package org.opencult.scale.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import org.opencult.scale.core.bia.BodyMetricItem
import org.opencult.scale.core.bia.BodyMetricsEngine
import org.opencult.scale.core.bia.MetricCategory
import org.opencult.scale.core.bia.MetricProvenance
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.filterForCapability
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HealthConnectSyncLedgerEntity
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.RawBlePacketEntity
import org.opencult.scale.core.database.entity.SamsungHealthSyncLedgerEntity
import org.opencult.scale.core.designsystem.components.MetricTrendLineChart
import org.opencult.scale.core.designsystem.components.MetricTrendPoint
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorRow
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorSheet
import org.opencult.scale.core.designsystem.components.OpenCultSecondaryButton
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
import org.opencult.scale.core.sync.SupabaseSyncEngine
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class MeasurementDetailState(
    val measurement: MeasurementEntity? = null,
    val profile: HouseholdProfileEntity? = null,
    val allProfiles: List<HouseholdProfileEntity> = emptyList(),
    val profileHistory: List<MeasurementEntity> = emptyList(),
    val metricsByCategory: Map<MetricCategory, List<BodyMetricItem>> = emptyMap(),
    val rawPackets: List<RawBlePacketEntity> = emptyList(),
    val hcLedger: List<HealthConnectSyncLedgerEntity> = emptyList(),
    val shLedger: List<SamsungHealthSyncLedgerEntity> = emptyList(),
)

@HiltViewModel
class MeasurementDetailViewModel @Inject constructor(
    private val repository: OpenCultRepository,
    private val db: OpenCultDatabase,
    private val healthConnectGateway: HealthConnectGateway,
    private val samsungHealthGateway: SamsungHealthGateway,
    private val syncEngine: SupabaseSyncEngine,
) : ViewModel() {

    suspend fun load(measurementId: String): MeasurementDetailState {
        val m = repository.getMeasurement(measurementId) ?: return MeasurementDetailState()
        val profile = repository.getProfile(m.profileId)
        val profiles = db.householdProfileDao().getActiveProfiles()
        val pkts = repository.getPacketsForMeasurement(measurementId)
        val ledger = db.healthConnectLedgerDao().getForMeasurement(measurementId)
        val shLedger = db.samsungHealthLedgerDao().getForMeasurement(measurementId)
        val history = repository.getAllMeasurementsForProfile(m.profileId).reversed()

        val storedMap = repository.decodeMetricsJson(m.metricsJson)
        val provMap = repository.decodeProvenanceJson(m.provenanceJson)

        val baseReport = repository.recalculateReportFromStored(m, profile)
        val catalog = baseReport?.metrics ?: BodyMetricsEngine.calculate(
            anthropometry = org.opencult.scale.core.bia.UserAnthropometry(
                org.opencult.scale.core.bia.BiologicalSex.MALE,
                30,
                176.0,
            ),
            requestedTier = ScaleTier.CULT_BF01_4E,
            weightKg = m.weightKg,
            heartRateBpm = m.heartRateBpm,
        ).metrics

        val resolved = catalog.map { base ->
            val v = repository.decodeHonestMetric(m, base.id)
            val prov = provMap[base.id] ?: base.provenance
            val resolvedValue = when {
                v != null -> v
                base.value == null -> null
                else -> base.value
            }
            val effectiveProv = if (resolvedValue == null) base.provenance else prov
            val fmtVal = BodyMetricsEngine.formatStoredMetricValue(base, resolvedValue)
            base.copy(
                value = resolvedValue,
                formattedValue = fmtVal,
                provenance = effectiveProv,
                statusLabel = when {
                    resolvedValue == null -> "Electrodes Not Touched"
                    base.statusLabel.isNotBlank() && effectiveProv == base.provenance -> base.statusLabel
                    effectiveProv == MetricProvenance.DIRECT_HARDWARE -> "Measured"
                    effectiveProv == MetricProvenance.DERIVED_8E_BIA -> "Body Scan"
                    effectiveProv == MetricProvenance.DERIVED_4E_BIA -> "Body Scan"
                    effectiveProv == MetricProvenance.ANTHROPOMETRIC_ESTIMATE -> "Estimated"
                    else -> "Measured"
                },
            )
        }.groupBy { it.category }

        return MeasurementDetailState(
            measurement = m,
            profile = profile,
            allProfiles = profiles,
            profileHistory = history,
            metricsByCategory = resolved,
            rawPackets = pkts,
            hcLedger = ledger,
            shLedger = shLedger,
        )
    }

    fun buildTrendSeries(
        history: List<MeasurementEntity>,
        metric: BodyMetricItem,
    ): ImmutableList<MetricTrendPoint> {
        val dayFmt = DateTimeFormatter.ofPattern("d/M")
        return history.mapNotNull { row ->
            val v = repository.decodeHonestMetric(row, metric.id)
            v ?: return@mapNotNull null
            val lbl = Instant.ofEpochMilli(row.measuredAtMs).atZone(ZoneId.systemDefault()).format(dayFmt)
            MetricTrendPoint(
                label = lbl,
                value = v.toFloat(),
                badgeText = "${BodyMetricsEngine.formatStoredMetricValue(metric, v)} ${metric.unit}".trim(),
            )
        }.toImmutableList()
    }

    suspend fun reassign(measurementId: String, newProfileId: String) {
        samsungHealthGateway.deleteSyncedRecordsForMeasurement(measurementId)
        val reassigned = healthConnectGateway.reassignMeasurementAndSyncHealthConnect(measurementId, newProfileId)
        if (reassigned != null) {
            val target = repository.getProfile(newProfileId)
            if (target?.isPrimaryHcUser == true) {
                val model = if (reassigned.source == ScaleTier.CULT_PRO_8E.sourceWireName) {
                    "Cult Smart Scale Pro"
                } else {
                    "Cult Smart Scale"
                }
                samsungHealthGateway.syncMeasurement(reassigned, target, model)
            }
        }
        syncEngine.enqueueOutboxDrain()
    }

    suspend fun deleteMeasurement(measurementId: String) {
        samsungHealthGateway.deleteSyncedRecordsForMeasurement(measurementId)
        healthConnectGateway.deleteSyncedRecordsForMeasurement(measurementId)
        repository.softDeleteMeasurement(measurementId)
        syncEngine.enqueueOutboxDrain()
    }

    suspend fun syncMeasurementToHealthConnect(measurementId: String): String {
        val m = repository.getMeasurement(measurementId) ?: return "Measurement not found"
        val profile = repository.getProfile(m.profileId) ?: return "Profile not found"
        val modelName = when (m.source) {
            ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
            ScaleTier.CULT_BF01_4E.sourceWireName -> if (m.impedance50KhzOhm == null) {
                "Cult Smart Scale Pro (Foot Sensors)"
            } else {
                "Cult Smart Scale"
            }
            else -> "OpenCult Reading"
        }
        val summary = healthConnectGateway.syncMeasurement(m, profile, modelName)
        return if (summary.writtenRecords > 0) {
            "Synced ${summary.writtenRecords} records to Health Connect."
        } else {
            summary.skippedReason ?: "Health Connect sync skipped."
        }
    }
}

private enum class DetailMetricFilter {
    ALL,
    ACTIVE_ONLY,
}

/**
 * DRD:S-02 Measurement Detail: all 61 parameters grouped across 7 accordion categories,
 * true stored tier/decimals precision, clickable Canvas Trend Explorer drill-down per metric,
 * orphan-safe member reassignment, Health Connect sync ledger, and raw BLE packet link.
 */
@Composable
fun MeasurementDetailScreen(
    measurementId: String,
    onBack: () -> Unit,
    onOpenInspector: () -> Unit = {},
    onOpenMetricDetail: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    capabilityMode: ScaleCapabilityMode = ScaleCapabilityMode.PRO,
    viewModel: MeasurementDetailViewModel = hiltViewModel(),
) {
    val colors = OpenCultTheme.colors
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    var detail by remember { mutableStateOf(MeasurementDetailState()) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showReassign by remember { mutableStateOf(false) }
    var metricFilter by remember { mutableStateOf(DetailMetricFilter.ALL) }
    val expandedCategories = remember {
        mutableStateMapOf(
            MetricCategory.CORE_WEIGHT to true,
            MetricCategory.ADIPOSITY to true,
            MetricCategory.FLUID_BALANCE to true,
            MetricCategory.MUSCLE_METABOLIC to true,
            MetricCategory.SKELETAL_PROTEIN to true,
            MetricCategory.SEGMENTAL to true,
            MetricCategory.CIRCUMFERENCE_INDICES to true,
        )
    }

    LaunchedEffect(measurementId) {
        detail = viewModel.load(measurementId)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = OpenCultTheme.spacing.screenHorizontal, vertical = 14.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(OpenCultTheme.spacing.bentoGap),
    ) {
        val m = detail.measurement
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
                    .openCultMicroPress(role = Role.Button) { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                )
            }
            Text(
                text = "Measurement Detail",
                style = OpenCultTheme.typography.pageTitle,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (m != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.cardSurface)
                        .openCultMicroPress(role = Role.Button) { showOverflowMenu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Measurement actions",
                        tint = colors.textPrimary,
                    )
                }
            }
        }

        if (m == null) {
            Text("Measurement not found or deleted.", style = OpenCultTheme.typography.body, color = colors.textSecondary)
            return@Column
        }

        val allItems = remember(detail.metricsByCategory, capabilityMode) {
            detail.metricsByCategory.values.flatten().filterForCapability(capabilityMode)
        }
        val hasMeasuredBia = remember(detail.metricsByCategory) {
            detail.metricsByCategory.values.flatten().any { it.id == "body_fat_pct" && it.value != null }
        }
        OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.elevatedSurface) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2f", m.weightKg),
                        style = OpenCultTheme.typography.heroMetric,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "kilograms",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                OpenCultStatusChip(label = detail.profile?.displayName ?: "Unassigned")
            }
            val sourceTitle = when (m.source) {
                ScaleTier.CULT_PRO_8E.sourceWireName -> "Cult Smart Scale Pro"
                ScaleTier.CULT_BF01_4E.sourceWireName -> "Cult Smart Scale"
                "health_connect_import" -> "Google Health Connect"
                "samsung_health_import" -> "Samsung Health"
                else -> "OpenCult Reading"
            }
            val timeFormatted = remember(m.measuredAtMs) {
                Instant.ofEpochMilli(m.measuredAtMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("MMMM d, yyyy 'at' HH:mm", Locale.US))
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$sourceTitle  |  $timeFormatted",
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (!hasMeasuredBia) {
                    OpenCultStatusChip(
                        label = "Weight Only",
                        containerColor = colors.subtlePillSurface,
                        contentColor = colors.textSecondary,
                    )
                }
            }
        }

        val activeCount = allItems.count { it.value != null }
        if (allItems.isNotEmpty()) {
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Body Parameters",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                    OpenCultStatusChip(
                        label = if (hasMeasuredBia) {
                            "$activeCount parameters"
                        } else if (activeCount == 1) {
                            "Weight Only (1 measurement)"
                        } else {
                            "Weight Only ($activeCount measurements)"
                        },
                        containerColor = if (activeCount == allItems.size) colors.bentoSageSurface else colors.cobaltSubtle,
                        contentColor = if (activeCount == allItems.size) colors.bentoSageMuted else colors.brandCobalt,
                    )
                }
                if (!hasMeasuredBia) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Body composition was not measured on this weigh-in because the foot electrodes were not touched.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OpenCultPillSelectorRow(
                    options = persistentListOf(
                        PillOption(DetailMetricFilter.ALL, "All ${allItems.size}"),
                        PillOption(DetailMetricFilter.ACTIVE_ONLY, "Measured ($activeCount)"),
                    ),
                    selected = metricFilter,
                    onSelect = { metricFilter = it },
                )
            }
        }

        if (detail.hcLedger.isNotEmpty() || detail.shLedger.isNotEmpty()) {
            if (detail.hcLedger.isNotEmpty()) {
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.bentoSageSurface,
                    borderColor = colors.bentoSageAccent.copy(alpha = 0.4f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Synced to Google Health Connect",
                            style = OpenCultTheme.typography.buttonLabel,
                            color = colors.bentoSageMuted,
                        )
                        OpenCultStatusChip(
                            label = "${detail.hcLedger.size} metrics",
                            containerColor = colors.cardSurface,
                            contentColor = colors.bentoSageMuted,
                        )
                    }
                }
            }
            if (detail.shLedger.isNotEmpty()) {
                val syncedCount = detail.shLedger.count { it.syncStatus == "synced" }
                val latestStatus = detail.shLedger.firstOrNull()?.syncStatus ?: "pending"
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (syncedCount > 0) colors.bentoSageSurface else colors.cobaltSubtle,
                    borderColor = (if (syncedCount > 0) colors.bentoSageAccent else colors.brandCobalt).copy(alpha = 0.4f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (syncedCount > 0) "Synced to Samsung Health" else "Samsung Health Status",
                                style = OpenCultTheme.typography.buttonLabel,
                                color = if (syncedCount > 0) colors.bentoSageMuted else colors.brandCobalt,
                            )
                            detail.shLedger.firstOrNull()?.lastError?.let { errText ->
                                Text(
                                    text = errText,
                                    style = OpenCultTheme.typography.microLabel,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                        OpenCultStatusChip(
                            label = if (syncedCount > 0) "$syncedCount synced" else latestStatus.replace('_', ' '),
                            containerColor = colors.cardSurface,
                            contentColor = if (syncedCount > 0) colors.bentoSageMuted else colors.brandCobalt,
                        )
                    }
                }
            }
        }

        MetricCategory.entries.forEach { category ->
            val rawRows = detail.metricsByCategory[category].orEmpty().filterForCapability(capabilityMode)
            val rows = if (metricFilter == DetailMetricFilter.ACTIVE_ONLY) {
                rawRows.filter { it.value != null }
            } else {
                rawRows
            }
            if (rows.isNotEmpty()) {
                val isExpanded = expandedCategories[category] ?: false
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { expandedCategories[category] = !isExpanded },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${category.title} (${rows.size})",
                            style = OpenCultTheme.typography.sectionTitle,
                            color = colors.textPrimary,
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle section",
                            tint = colors.textSecondary,
                        )
                    }
                    AnimatedVisibility(visible = isExpanded) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rows.forEach { metric ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .openCultMicroPress(role = Role.Button) {
                                            onOpenMetricDetail(metric.id)
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = metric.label,
                                            style = OpenCultTheme.typography.body,
                                            color = colors.textPrimary,
                                        )
                                        Text(
                                            text = metric.statusLabel,
                                            style = OpenCultTheme.typography.microLabel,
                                            color = colors.textMuted,
                                        )
                                    }
                                    Text(
                                        text = if (metric.value == null) "--" else "${metric.formattedValue} ${metric.unit}".trim(),
                                        style = OpenCultTheme.typography.numericInline,
                                        color = if (metric.value == null) colors.textMuted else colors.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val overflowTarget = detail.measurement
    if (showOverflowMenu && overflowTarget != null) {
        OpenCultPillSelectorSheet(
            title = "Measurement Actions",
            options = persistentListOf(
                PillOption("SWITCH_MEMBER", "Switch Member", "Assign this reading to another household member"),
                PillOption("DELETE_ENTRY", "Delete Measurement", "Remove this weigh-in from your timeline"),
            ),
            selected = "",
            onSelect = { action ->
                showOverflowMenu = false
                when (action) {
                    "SWITCH_MEMBER" -> showReassign = true
                    "DELETE_ENTRY" -> scope.launch {
                        viewModel.deleteMeasurement(overflowTarget.id)
                        onBack()
                    }
                }
            },
            onDismiss = { showOverflowMenu = false },
        )
    }

    val reassignTarget = detail.measurement
    if (showReassign && detail.allProfiles.isNotEmpty() && reassignTarget != null) {
        OpenCultPillSelectorSheet(
            title = "Switch Member",
            options = detail.allProfiles.map { PillOption(it.id, it.displayName) }.toImmutableList(),
            selected = reassignTarget.profileId,
            onSelect = { newId ->
                scope.launch {
                    viewModel.reassign(reassignTarget.id, newId)
                    detail = viewModel.load(measurementId)
                }
            },
            onDismiss = { showReassign = false },
        )
    }
}
