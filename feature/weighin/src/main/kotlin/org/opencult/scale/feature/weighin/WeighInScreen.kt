package org.opencult.scale.feature.weighin

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opencult.scale.core.bia.isProScaleAdvertisedName
import org.opencult.scale.core.audio.OpenCultSoundCue
import org.opencult.scale.core.audio.OpenCultSoundEngine
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import org.opencult.scale.core.ble.BleHardwareUiState
import org.opencult.scale.core.ble.CultBleConstants
import org.opencult.scale.core.ble.CultBleController
import org.opencult.scale.core.ble.DiscoveredScaleDevice
import org.opencult.scale.core.ble.ElectrodeContactStatus
import org.opencult.scale.core.ble.ElectrodeSegment
import org.opencult.scale.core.ble.ScaleSessionSnapshot
import org.opencult.scale.core.ble.WeighInPhase
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.RawPacketDraft
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorSheet
import org.opencult.scale.core.designsystem.components.OpenCultPrimaryButton
import org.opencult.scale.core.designsystem.components.OpenCultSecondaryButton
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.Scale3dCadVisualizer
import org.opencult.scale.core.designsystem.components.ScaleCadModel
import org.opencult.scale.core.designsystem.components.ScaleCadSegment
import org.opencult.scale.core.designsystem.components.ScaleCadStage
import org.opencult.scale.core.designsystem.components.ScaleCadUiState
import org.opencult.scale.core.designsystem.components.openCultMicroPress
import org.opencult.scale.core.designsystem.theme.OpenCultMotion
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.sync.ActiveMemberSession
import org.opencult.scale.core.sync.SecureVault
import org.opencult.scale.core.sync.SupabaseSyncEngine
import org.opencult.scale.core.sync.WeighInCommitCoordinator
import org.opencult.scale.core.sync.WeighInCommitInput
import org.opencult.scale.core.sync.WeighInCommitResult
import java.util.Locale
import javax.inject.Inject

data class WeighInMemberContext(
    val profiles: List<HouseholdProfileEntity> = emptyList(),
    val activeProfile: HouseholdProfileEntity? = null,
    val memberLockEnabled: Boolean = false,
)

@HiltViewModel
class WeighInViewModel @Inject constructor(
    private val bleController: CultBleController,
    private val repository: OpenCultRepository,
    private val db: OpenCultDatabase,
    private val syncEngine: SupabaseSyncEngine,
    private val activeMemberSession: ActiveMemberSession,
    private val soundEngine: OpenCultSoundEngine,
    private val commitCoordinator: WeighInCommitCoordinator,
    vault: SecureVault,
) : ViewModel() {

    val initialPreferredTier: ScaleTier =
        when (vault.getPreferredScaleModel()) {
            ScaleTier.CULT_PRO_8E.name, ScaleTier.CULT_PRO_FEET_ONLY.name -> ScaleTier.CULT_PRO_8E
            else -> ScaleTier.CULT_BF01_4E
        }

    private val _resolvedPreferredTier = MutableStateFlow(initialPreferredTier)
    val resolvedPreferredTier: StateFlow<ScaleTier> = _resolvedPreferredTier.asStateFlow()

    init {
        viewModelScope.launch {
            val devices = runCatching { repository.observeDevices().first() }.getOrDefault(emptyList())
            if (devices.isNotEmpty() && devices.none { it.modelTier == "cult_pro_8e" && isProScaleAdvertisedName(it.advertisedName) }) {
                _resolvedPreferredTier.value = ScaleTier.CULT_BF01_4E
                if (activeMemberSession.preferredScaleModel.value != ScaleTier.CULT_BF01_4E.name) {
                    activeMemberSession.setPreferredScaleModel(ScaleTier.CULT_BF01_4E.name)
                }
            }
        }
    }

    fun persistPreferredTier(tier: ScaleTier) {
        _resolvedPreferredTier.value = tier
        activeMemberSession.setPreferredScaleModel(tier.name)
    }

    val bleState = bleController.state

    private val _lastCommitResult = MutableStateFlow<WeighInCommitResult?>(null)
    val lastCommitResult: StateFlow<WeighInCommitResult?> = _lastCommitResult.asStateFlow()

    val memberContext: StateFlow<WeighInMemberContext> = combine(
        repository.observeActiveProfiles(),
        activeMemberSession.activeProfileId,
        activeMemberSession.memberLockEnabled,
    ) { profiles, activeId, locked ->
        val chosen = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()
        WeighInMemberContext(profiles = profiles, activeProfile = chosen, memberLockEnabled = locked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WeighInMemberContext())

    fun selectActiveProfile(profileId: String) {
        activeMemberSession.selectActiveProfile(profileId)
    }

    fun setMemberLockEnabled(enabled: Boolean) {
        activeMemberSession.setMemberLockEnabled(enabled)
    }

    fun playCue(cue: OpenCultSoundCue) {
        soundEngine.play(cue)
    }

    suspend fun getActiveAnthropometry(): UserAnthropometry {
        val activeId = activeMemberSession.activeProfileId.value
        val profiles = db.householdProfileDao().getActiveProfiles()
        val p = profiles.firstOrNull { it.id == activeId }
            ?: profiles.firstOrNull()
            ?: repository.ensureDefaultProfileIfEmpty(syncEngine.currentAccountIdOrGuest())
        return with(repository) { p.toAnthropometry() }
    }

    fun refreshPermissions() {
        bleController.refreshPermissionAndAdapterState()
    }

    fun startRealBleScan(tier: ScaleTier, anthro: UserAnthropometry) {
        commitCoordinator.clearSessionDedup()
        _lastCommitResult.value = null
        bleController.startScan(anthro, tier)
    }

    fun stopScan() {
        bleController.stopScan()
    }

    fun connectToDiscovered(address: String, tier: ScaleTier, anthro: UserAnthropometry) {
        commitCoordinator.clearSessionDedup()
        _lastCommitResult.value = null
        activeMemberSession.setPreferredScaleModel(tier.name)
        bleController.connectToDevice(address, anthro, tier)
    }

    fun confirmEarlySave() {
        bleController.confirmEarlySave()
    }

    fun confirmFeetOnly() {
        confirmEarlySave()
    }

    suspend fun commitCompletedSession(overrideProfileId: String? = null): WeighInCommitResult? {
        val snap = bleController.state.value.session
        val report = snap.completedReport ?: return null
        val result = commitCoordinator.commitWeighIn(
            WeighInCommitInput(
                deviceName = snap.deviceName,
                deviceMac = snap.deviceMac,
                detectedTier = snap.detectedTier,
                batteryPct = snap.batteryPct,
                report = report,
                rawPackets = snap.capturedFrames.map {
                    RawPacketDraft(
                        seqNo = it.seqNo,
                        characteristicUuid = it.characteristicUuid,
                        packetTypeHex = it.packetTypeHex,
                        payloadHex = it.payloadHex,
                        checksumValid = it.checksumValid,
                        decodedImpedancesOhm = it.decodedImpedancesOhm,
                        capturedAtMs = it.capturedAtEpochMs,
                    )
                },
                sessionFingerprint = snap.sessionId,
            ),
            overrideProfileId = overrideProfileId,
        )
        _lastCommitResult.value = result
        if (result.isAmbiguous) {
            soundEngine.play(OpenCultSoundCue.AMBIGUOUS_MEMBER_PROMPT)
        }
        return result
    }

    suspend fun resolveAmbiguousMember(measurementId: String, profileId: String) {
        commitCoordinator.resolveAmbiguousMember(measurementId, profileId)
    }

    fun clearSessionForIdle() {
        commitCoordinator.clearSessionDedup()
        _lastCommitResult.value = null
        bleController.clearCompletedSessionForIdle()
    }
}

@Composable
fun WeighInScreen(
    onRequestBlePermissions: () -> Unit,
    onClose: () -> Unit,
    onMeasurementCommitted: (String) -> Unit,
    modifier: Modifier = Modifier,
    bleGranted: Boolean = true,
    bluetoothEnabled: Boolean = true,
    onEnableBluetooth: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    viewModel: WeighInViewModel = hiltViewModel(),
) {
    val bleState by viewModel.bleState.collectAsStateWithLifecycle()
    val memberContext by viewModel.memberContext.collectAsStateWithLifecycle()
    val lastCommitResult by viewModel.lastCommitResult.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var selectedTier by remember(viewModel.initialPreferredTier) { mutableStateOf(viewModel.initialPreferredTier) }
    val syncedPreferredTier by viewModel.resolvedPreferredTier.collectAsStateWithLifecycle()
    LaunchedEffect(syncedPreferredTier, bleState.session.phase) {
        if (bleState.session.phase == WeighInPhase.IDLE || bleState.session.phase == WeighInPhase.SCANNING) {
            selectedTier = syncedPreferredTier
        }
    }
    var ambiguousCommitResult by remember { mutableStateOf<WeighInCommitResult?>(null) }
    var disambiguationDevice by remember { mutableStateOf<DiscoveredScaleDevice?>(null) }
    var isCommitting by remember { mutableStateOf(false) }

    var prevPhase by remember { mutableStateOf(WeighInPhase.IDLE) }
    var prevStreak by remember { mutableIntStateOf(0) }
    var lastHapticMeasurementId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(bleGranted, bluetoothEnabled) {
        viewModel.refreshPermissions()
    }

    val effectiveBleGranted = bleGranted && bleState.hasPermissions
    val effectiveBtOn = bluetoothEnabled && bleState.isBluetoothEnabled

    LaunchedEffect(effectiveBleGranted, effectiveBtOn, bleState.session.phase, bleState.isScanning) {
        if (effectiveBleGranted && effectiveBtOn && bleState.session.phase == WeighInPhase.IDLE && !bleState.isScanning) {
            val anthro = viewModel.getActiveAnthropometry()
            viewModel.startRealBleScan(selectedTier, anthro)
        }
    }

    LaunchedEffect(lastCommitResult?.measurementId, lastCommitResult?.isAmbiguous, ambiguousCommitResult) {
        val res = lastCommitResult
        if (res != null && !res.isAmbiguous && ambiguousCommitResult == null) {
            delay(1500L)
            viewModel.clearSessionForIdle()
            onClose()
        }
    }

    LaunchedEffect(bleState.session.phase, bleState.session.completedReport) {
        val snap = bleState.session
        if (snap.phase == WeighInPhase.LOCKED_COMPLETE && snap.completedReport != null && !isCommitting) {
            isCommitting = true
            val res = viewModel.commitCompletedSession()
            isCommitting = false
            if (res != null && res.isAmbiguous && res.ambiguousCandidates.isNotEmpty()) {
                ambiguousCommitResult = res
            }
        }
    }

    LaunchedEffect(lastCommitResult?.measurementId) {
        val committedId = lastCommitResult?.measurementId
        if (committedId != null && committedId != lastHapticMeasurementId) {
            lastHapticMeasurementId = committedId
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LaunchedEffect(bleState.session.phase, bleState.session.stableFrameCount) {
        val s = bleState.session
        if (s.phase != prevPhase) {
            when (s.phase) {
                WeighInPhase.STEP_ON -> viewModel.playCue(OpenCultSoundCue.SCALE_CONNECTED)
                WeighInPhase.MEASURING_BODY_COMPOSITION,
                WeighInPhase.HOLD_HANDLES_BIA,
                WeighInPhase.MEASURING_HEART_RATE,
                WeighInPhase.WEIGHT_ONLY_LOCKED -> {
                    if (prevPhase == WeighInPhase.WEIGHING_SETTLING || prevPhase == WeighInPhase.STEP_ON) {
                        viewModel.playCue(OpenCultSoundCue.WEIGHT_LOCKED)
                    }
                }
                WeighInPhase.LOCKED_COMPLETE -> {
                    val cue = if (s.completedReport?.effectiveTier == ScaleTier.CULT_PRO_8E) {
                        OpenCultSoundCue.METRICS_LOGGED_PRO_50
                    } else {
                        OpenCultSoundCue.METRICS_LOGGED_BASIC_20
                    }
                    viewModel.playCue(cue)
                }
                WeighInPhase.ERROR -> viewModel.playCue(OpenCultSoundCue.CAPTURE_ERROR)
                else -> Unit
            }
            prevPhase = s.phase
        } else if (s.phase == WeighInPhase.WEIGHING_SETTLING && s.stableFrameCount > prevStreak) {
            viewModel.playCue(OpenCultSoundCue.SETTLING_TICK)
        }
        prevStreak = s.stableFrameCount
    }

    WeighInContent(
        bleState = bleState,
        memberContext = memberContext,
        selectedTier = selectedTier,
        bleGranted = effectiveBleGranted,
        bluetoothEnabled = effectiveBtOn,
        isCommitting = isCommitting,
        commitResult = lastCommitResult,
        onSelectTier = { selectedTier = it },
        onSelectProfile = { viewModel.selectActiveProfile(it) },
        onToggleMemberLock = { viewModel.setMemberLockEnabled(it) },
        onScanOrGateClick = {
            when {
                !effectiveBleGranted -> onRequestBlePermissions()
                !effectiveBtOn -> onEnableBluetooth()
                bleState.isScanning -> viewModel.stopScan()
                else -> scope.launch {
                    val anthro = viewModel.getActiveAnthropometry()
                    viewModel.startRealBleScan(selectedTier, anthro)
                }
            }
        },
        onRequestBlePermissions = onRequestBlePermissions,
        onOpenAppSettings = onOpenAppSettings,
        onConnectDiscovered = { dev ->
            when {
                !effectiveBleGranted -> onRequestBlePermissions()
                !effectiveBtOn -> onEnableBluetooth()
                CultBleConstants.needsTierDisambiguation(dev.rawAdvertisedName.ifBlank { dev.name }) -> {
                    disambiguationDevice = dev
                }
                else -> scope.launch {
                    selectedTier = dev.suggestedTier
                    val anthro = viewModel.getActiveAnthropometry()
                    viewModel.connectToDiscovered(dev.address, dev.suggestedTier, anthro)
                }
            }
        },
        onConfirmFeetOnly = { viewModel.confirmFeetOnly() },
        onCommitMeasurement = {
            isCommitting = true
            scope.launch {
                val res = viewModel.commitCompletedSession()
                isCommitting = false
                if (res != null) {
                    if (res.isAmbiguous && res.ambiguousCandidates.isNotEmpty()) {
                        ambiguousCommitResult = res
                    } else {
                        viewModel.clearSessionForIdle()
                        onMeasurementCommitted(res.measurementId)
                    }
                }
            }
        },
        onViewCommittedReport = { id ->
            viewModel.clearSessionForIdle()
            onMeasurementCommitted(id)
        },
        onClose = {
            viewModel.clearSessionForIdle()
            onClose()
        },
        modifier = modifier,
    )

    val pendingConfirmation = ambiguousCommitResult
    if (pendingConfirmation != null && pendingConfirmation.ambiguousCandidates.isNotEmpty()) {
        WeighInMemberConfirmationSheet(
            result = pendingConfirmation,
            onConfirmProfile = { profileId ->
                scope.launch {
                    viewModel.resolveAmbiguousMember(pendingConfirmation.measurementId, profileId)
                    ambiguousCommitResult = null
                    viewModel.clearSessionForIdle()
                    onClose()
                }
            },
            onDismiss = {
                ambiguousCommitResult = null
                viewModel.clearSessionForIdle()
                onClose()
            },
        )
    }

    val pendingScaleDisambiguation = disambiguationDevice
    if (pendingScaleDisambiguation != null) {
        OpenCultPillSelectorSheet(
            title = "Confirm Your Scale Model",
            options = persistentListOf(
                PillOption(
                    ScaleTier.CULT_BF01_4E.name,
                    "Cult Smart Scale",
                    "4 foot sensors on the glass platform",
                ),
                PillOption(
                    ScaleTier.CULT_PRO_8E.name,
                    "Cult Smart Scale Pro",
                    "8 sensors including the pull-up handle",
                ),
            ),
            selected = selectedTier.name,
            onSelect = { tierName ->
                val chosen = if (tierName == ScaleTier.CULT_PRO_8E.name) ScaleTier.CULT_PRO_8E else ScaleTier.CULT_BF01_4E
                selectedTier = chosen
                viewModel.persistPreferredTier(chosen)
                val targetDev = pendingScaleDisambiguation
                disambiguationDevice = null
                scope.launch {
                    val anthro = viewModel.getActiveAnthropometry()
                    viewModel.connectToDiscovered(targetDev.address, chosen, anthro)
                }
            },
            onDismiss = { disambiguationDevice = null },
        )
    }
}

@Composable
fun WeighInContent(
    bleState: BleHardwareUiState,
    memberContext: WeighInMemberContext,
    selectedTier: ScaleTier,
    bleGranted: Boolean,
    bluetoothEnabled: Boolean,
    isCommitting: Boolean,
    onSelectTier: (ScaleTier) -> Unit,
    onToggleMemberLock: (Boolean) -> Unit,
    onScanOrGateClick: () -> Unit,
    onRequestBlePermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onConnectDiscovered: (DiscoveredScaleDevice) -> Unit,
    onConfirmFeetOnly: () -> Unit,
    onCommitMeasurement: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    commitResult: WeighInCommitResult? = null,
    onSelectProfile: (String) -> Unit = {},
    onViewCommittedReport: (String) -> Unit = {},
) {
    val colors = OpenCultTheme.colors
    val reducedMotion = OpenCultTheme.reducedMotion
    val scroll = rememberScrollState()
    val session = bleState.session
    var showMemberSwitcherSheet by remember { mutableStateOf(false) }

    val stageIndex = when (session.phase) {
        WeighInPhase.IDLE, WeighInPhase.SCANNING, WeighInPhase.CONNECTING, WeighInPhase.ERROR -> 0
        WeighInPhase.STEP_ON, WeighInPhase.WEIGHING_SETTLING -> 1
        WeighInPhase.MEASURING_BODY_COMPOSITION,
        WeighInPhase.HOLD_HANDLES_BIA,
        WeighInPhase.MEASURING_HEART_RATE,
        WeighInPhase.WEIGHT_ONLY_LOCKED -> 2
        WeighInPhase.LOCKED_COMPLETE -> 3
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Live Weigh-In",
                    style = OpenCultTheme.typography.pageTitle,
                    color = colors.textPrimary,
                )
                OpenCultStatusChip(
                    label = "${memberContext.activeProfile?.displayName ?: "Primary"}  (Switch)",
                    containerColor = colors.cobaltSubtle,
                    contentColor = colors.brandCobalt,
                    modifier = Modifier.openCultMicroPress(role = Role.Button) {
                        if (memberContext.profiles.isNotEmpty()) showMemberSwitcherSheet = true
                    },
                )
            }
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(CircleShape)
                    .background(colors.elevatedSurface)
                    .border(1.dp, colors.borderSubtle, CircleShape)
                    .openCultMicroPress(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close weigh-in",
                    tint = colors.textPrimary,
                )
            }
        }

        // 4-step workflow progression stepper: Search -> Settle -> Contact -> Synced
        WeighInStepperBar(currentStep = stageIndex)

        // Hero stage card with zero-overlap stacked radar + separate text/status column
        OpenCultBentoCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = colors.elevatedSurface,
            shape = OpenCultTheme.shapes.heroSquircle,
        ) {
            AnimatedContent(
                targetState = stageIndex,
                transitionSpec = { OpenCultMotion.tabContentTransition(forward = targetState >= initialState, reducedMotion = reducedMotion) },
                label = "weigh_in_hero_stage",
            ) { stage ->
                when (stage) {
                    0 -> WeighInStageSearchCard(
                        bleState = bleState,
                        selectedTier = selectedTier,
                        bleGranted = bleGranted,
                        bluetoothEnabled = bluetoothEnabled,
                        reducedMotion = reducedMotion,
                    )
                    1 -> WeighInStageSettleCard(
                        session = session,
                        selectedTier = selectedTier,
                        reducedMotion = reducedMotion,
                    )
                    2 -> WeighInStageContactCard(
                        session = session,
                        selectedTier = selectedTier,
                        reducedMotion = reducedMotion,
                        onConfirmEarlySave = onConfirmFeetOnly,
                    )
                    else -> WeighInStageCompleteCard(
                        session = session,
                        selectedTier = selectedTier,
                    )
                }
            }
        }

        if (session.completedReport != null) {
            if (commitResult != null && !commitResult.isAmbiguous) {
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.bentoSageSurface,
                    borderColor = colors.bentoSageAccent.copy(alpha = 0.45f),
                ) {
                    Text(
                        text = "Saved & Synced to Health Connect",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.bentoSageMuted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Saved for ${commitResult.assignedProfileName}. Returning to Home...",
                        style = OpenCultTheme.typography.body,
                        color = colors.textPrimary,
                    )
                }
                OpenCultSecondaryButton(
                    text = "View Full Report",
                    onClick = { onViewCommittedReport(commitResult.measurementId) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OpenCultBentoCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = colors.cobaltSubtle,
                ) {
                    Text(
                        text = "Saving & syncing reading...",
                        style = OpenCultTheme.typography.buttonLabel,
                        color = colors.brandCobalt,
                    )
                }
            }
        }

        // Show action CTA only when a permission/adapter/error needs user action
        if (!bleGranted || !bluetoothEnabled || session.phase == WeighInPhase.ERROR) {
            val largeFont = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f
            val primaryLabel = when {
                !bleGranted -> "Allow Bluetooth Access"
                !bluetoothEnabled -> "Turn On Bluetooth"
                else -> "Try Again"
            }
            if (largeFont || bleGranted) {
                OpenCultPrimaryButton(
                    text = primaryLabel,
                    onClick = onScanOrGateClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!bleGranted) {
                    OpenCultSecondaryButton(
                        text = "Open App Settings",
                        onClick = onOpenAppSettings,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OpenCultPrimaryButton(
                        text = primaryLabel,
                        onClick = onScanOrGateClick,
                        modifier = Modifier.weight(1f),
                    )
                    OpenCultSecondaryButton(
                        text = "Settings",
                        onClick = onOpenAppSettings,
                        modifier = Modifier.weight(0.55f),
                    )
                }
            }
        }

        bleState.discoveredDevices.forEach { dev ->
            val signalLabel = when {
                dev.rssi >= -60 -> "Strong signal"
                dev.rssi >= -75 -> "Good signal"
                else -> "Nearby"
            }
            val displayScaleName = CultBleConstants.consumerDiscoveryName(
                rawName = dev.rawAdvertisedName.ifBlank { dev.name },
                tier = dev.suggestedTier,
            )
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onConnectDiscovered(dev) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        tint = colors.brandCobalt,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayScaleName,
                            style = OpenCultTheme.typography.buttonLabel,
                            color = colors.textPrimary,
                            maxLines = 2,
                        )
                        Text(
                            text = signalLabel,
                            style = OpenCultTheme.typography.microLabel,
                            color = colors.textMuted,
                            maxLines = 1,
                        )
                    }
                    OpenCultStatusChip(label = "Connect")
                }
            }
        }

        OpenCultBentoCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = if (memberContext.memberLockEnabled) colors.cobaltSubtle else colors.cardSurface,
            borderColor = if (memberContext.memberLockEnabled) colors.brandCobalt else colors.borderSubtle,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Always save to ${memberContext.activeProfile?.displayName ?: "Primary"}",
                        style = OpenCultTheme.typography.buttonLabel,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = if (memberContext.memberLockEnabled) {
                            "This reading will be assigned directly to ${memberContext.activeProfile?.displayName ?: "your active profile"}."
                        } else {
                            "Automatically matches household members by weight, or switch above."
                        },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                Switch(
                    checked = memberContext.memberLockEnabled,
                    onCheckedChange = onToggleMemberLock,
                )
            }
        }
    }

    if (showMemberSwitcherSheet && memberContext.profiles.isNotEmpty()) {
        OpenCultPillSelectorSheet(
            title = "Switch Active Member",
            options = memberContext.profiles.map { p ->
                PillOption(
                    value = p.id,
                    label = p.displayName,
                    subtitle = "${p.biologicalSex.replaceFirstChar { it.uppercase() }}, ${p.heightCm.toInt()} centimeters",
                )
            }.toImmutableList(),
            selected = memberContext.activeProfile?.id ?: "",
            onSelect = { id ->
                onSelectProfile(id)
                showMemberSwitcherSheet = false
            },
            onDismiss = { showMemberSwitcherSheet = false },
        )
    }
}

@Composable
private fun WeighInStepperBar(currentStep: Int) {
    val colors = OpenCultTheme.colors
    val largeFont = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.25f
    val steps = listOf("Search", "Settle", "Contact", "Synced")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(OpenCultTheme.shapes.bentoSquircle)
            .background(colors.cardSurface)
            .border(1.dp, colors.borderSubtle, OpenCultTheme.shapes.bentoSquircle)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { idx, label ->
            val done = idx < currentStep
            val active = idx == currentStep
            val itemWeight = if (largeFont) {
                if (active) 2.4f else 0.7f
            } else {
                when (idx) {
                    2 -> 1.15f
                    else -> 0.95f
                }
            }
            Row(
                modifier = Modifier.weight(itemWeight),
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                active -> colors.brandCobalt
                                done -> colors.bentoSageAccent
                                else -> colors.subtlePillSurface
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.dockActiveIcon,
                            modifier = Modifier.size(11.dp),
                        )
                    } else {
                        Text(
                            text = "${idx + 1}",
                            style = OpenCultTheme.typography.microLabel,
                            color = if (active) colors.dockActiveIcon else colors.textMuted,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                if (!largeFont || active) {
                    Text(
                        text = label,
                        style = OpenCultTheme.typography.microLabel,
                        color = if (active || done) colors.textPrimary else colors.textMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun ElectrodeSegment.toCadSegment(): ScaleCadSegment = when (this) {
    ElectrodeSegment.LEFT_FOOT_PAD -> ScaleCadSegment.LEFT_FOOT_PAD
    ElectrodeSegment.RIGHT_FOOT_PAD -> ScaleCadSegment.RIGHT_FOOT_PAD
    ElectrodeSegment.LEFT_HANDLE -> ScaleCadSegment.LEFT_HANDLE
    ElectrodeSegment.RIGHT_HANDLE -> ScaleCadSegment.RIGHT_HANDLE
    ElectrodeSegment.TRUNK -> ScaleCadSegment.TRUNK
}

private fun ElectrodeSegment.consumerSegmentLabel(): String = when (this) {
    ElectrodeSegment.LEFT_FOOT_PAD -> "Left foot pad"
    ElectrodeSegment.RIGHT_FOOT_PAD -> "Right foot pad"
    ElectrodeSegment.LEFT_HANDLE -> "Left handle grip"
    ElectrodeSegment.RIGHT_HANDLE -> "Right handle grip"
    ElectrodeSegment.TRUNK -> "Center bridge"
}

private fun ScaleSessionSnapshot.toScaleCadState(
    selectedTier: ScaleTier,
    deviceDetected: Boolean = phase != WeighInPhase.IDLE && phase != WeighInPhase.SCANNING,
): ScaleCadUiState {
    val activeTier = if (phase == WeighInPhase.IDLE || phase == WeighInPhase.SCANNING) {
        selectedTier
    } else {
        detectedTier
    }
    val model = if (activeTier == ScaleTier.CULT_PRO_8E) {
        ScaleCadModel.PRO_8E
    } else {
        ScaleCadModel.STANDARD_4E
    }
    val diag = electrodeDiagnostics
    val isPartialStatus = diag.status == ElectrodeContactStatus.PARTIAL_CONTACT
    val isBrokenStatus = diag.status == ElectrodeContactStatus.CIRCUIT_OPEN ||
        diag.status == ElectrodeContactStatus.PARTIAL_CONTACT ||
        diag.status == ElectrodeContactStatus.CONTACT_LOST ||
        diag.status == ElectrodeContactStatus.SEGMENTAL_FAULT
    val footFaultDefaults = setOf(ScaleCadSegment.LEFT_FOOT_PAD, ScaleCadSegment.RIGHT_FOOT_PAD)
    val mappedActive = diag.activeSegments.map { it.toCadSegment() }.toMutableSet()
    val mappedFault = diag.faultSegments.map { it.toCadSegment() }.toMutableSet()
    if (!isBrokenStatus && hasElectrodeContact && mappedActive.isEmpty()) {
        mappedActive.add(ScaleCadSegment.LEFT_FOOT_PAD)
        mappedActive.add(ScaleCadSegment.RIGHT_FOOT_PAD)
    }

    val footClosed = !isBrokenStatus && (hasElectrodeContact || diag.footCircuitClosed)
    val stage = when (phase) {
        WeighInPhase.IDLE, WeighInPhase.SCANNING, WeighInPhase.CONNECTING, WeighInPhase.ERROR ->
            ScaleCadStage.DETECTING_SCAN
        WeighInPhase.STEP_ON -> ScaleCadStage.STEP_ON
        WeighInPhase.WEIGHING_SETTLING -> ScaleCadStage.SETTLING_WEIGHT
        WeighInPhase.WEIGHT_ONLY_LOCKED -> {
            if (mappedFault.isEmpty()) mappedFault.addAll(footFaultDefaults)
            ScaleCadStage.ELECTRODE_WARNING
        }
        WeighInPhase.HOLD_HANDLES_BIA -> when {
            diag.status == ElectrodeContactStatus.SEGMENTAL_FAULT -> ScaleCadStage.ELECTRODE_WARNING
            activeTier == ScaleTier.CULT_PRO_8E && !diag.handlebarCircuitClosed -> ScaleCadStage.HOLD_HANDLES
            else -> ScaleCadStage.MEASURING_BIA
        }
        WeighInPhase.MEASURING_BODY_COMPOSITION -> if (!footClosed) {
            if (mappedFault.isEmpty()) mappedFault.addAll(footFaultDefaults)
            ScaleCadStage.ELECTRODE_WARNING
        } else {
            ScaleCadStage.MEASURING_BIA
        }
        WeighInPhase.MEASURING_HEART_RATE -> if (!footClosed) {
            if (mappedFault.isEmpty()) mappedFault.addAll(footFaultDefaults)
            ScaleCadStage.ELECTRODE_WARNING
        } else {
            ScaleCadStage.MEASURING_HEART_RATE
        }
        WeighInPhase.LOCKED_COMPLETE -> ScaleCadStage.LOCKED_COMPLETE
    }

    val handleClosed = diag.handlebarCircuitClosed || dfPacketCount > 0 ||
        (phase == WeighInPhase.LOCKED_COMPLETE && completedReport?.hasMeasuredBia == true && activeTier == ScaleTier.CULT_PRO_8E)

    return ScaleCadUiState(
        model = model,
        stage = stage,
        deviceDetected = deviceDetected,
        footCircuitClosed = footClosed,
        handlebarCircuitClosed = handleClosed,
        liveWeightKg = liveWeightKg,
        heartRateBpm = heartRateBpm,
        activeSegments = mappedActive,
        faultSegments = mappedFault,
        isPartialContact = isPartialStatus,
    )
}

@Composable
private fun WeighInStageSearchCard(
    bleState: BleHardwareUiState,
    selectedTier: ScaleTier,
    bleGranted: Boolean,
    bluetoothEnabled: Boolean,
    reducedMotion: Boolean,
) {
    val colors = OpenCultTheme.colors
    val session = bleState.session
    val radarActive = (bleState.isScanning || session.phase == WeighInPhase.CONNECTING) && bleGranted && bluetoothEnabled
    val cadState = session.toScaleCadState(
        selectedTier = selectedTier,
        deviceDetected = session.phase == WeighInPhase.CONNECTING ||
            session.phase == WeighInPhase.STEP_ON ||
            bleState.discoveredDevices.isNotEmpty(),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Dedicated radar + 3D scale container separated vertically from headline & status labels
        Box(
            modifier = Modifier
                .size(196.dp)
                .testTag("weighin_radar_container"),
            contentAlignment = Alignment.Center,
        ) {
            AmbientRadarRings(
                active = radarActive,
                reducedMotion = reducedMotion,
                sizeDp = 196.dp,
            )
            Scale3dCadVisualizer(
                state = cadState,
                modifier = Modifier
                    .size(168.dp)
                    .testTag("weighin_3d_visualizer"),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weighin_status_container"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val headline = when {
                !bleGranted -> "Bluetooth Access Needed"
                !bluetoothEnabled -> "Bluetooth Is Off"
                session.phase == WeighInPhase.CONNECTING -> "Connecting to Scale..."
                session.phase == WeighInPhase.ERROR -> "Connection Interrupted"
                bleState.isScanning -> "Searching for Your Scale..."
                else -> "Step Onto Your Scale"
            }
            Text(
                text = headline,
                style = OpenCultTheme.typography.pageTitle,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            OpenCultStatusChip(
                label = when {
                    !bleGranted -> "Permission Needed"
                    !bluetoothEnabled -> "Bluetooth Off"
                    session.phase == WeighInPhase.CONNECTING -> CultBleConstants.consumerDiscoveryName(
                        rawName = session.deviceName,
                        tier = session.detectedTier,
                    )
                    session.phase == WeighInPhase.ERROR -> "Retry Available"
                    bleState.isScanning -> "Listening Nearby"
                    else -> "Ready to Pair"
                },
                containerColor = if (session.phase == WeighInPhase.ERROR) colors.bentoPeachSurface else colors.cobaltSubtle,
                contentColor = if (session.phase == WeighInPhase.ERROR) colors.bentoPeachFlame else colors.brandCobalt,
            )
            Text(
                text = when {
                    !bleGranted -> "Allow Bluetooth access above so OpenCult can find your scale."
                    !bluetoothEnabled -> "Turn on Bluetooth to connect your Cult Smart Scale."
                    session.phase == WeighInPhase.ERROR -> session.errorMessage ?: "Unable to reach the scale. Step back onto the glass."
                    bleState.isScanning -> "Step barefoot onto the glass platform to begin."
                    else -> "Step briefly onto the scale to wake it and begin automatically."
                },
                style = OpenCultTheme.typography.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun WeighInStageSettleCard(
    session: ScaleSessionSnapshot,
    selectedTier: ScaleTier,
    reducedMotion: Boolean,
) {
    val colors = OpenCultTheme.colors
    val targetFraction = (session.stableFrameCount.coerceIn(0, 3) / 3f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = OpenCultMotion.telemetryGlide(reducedMotion),
        label = "settle_progress",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OpenCultStatusChip(label = "Stabilizing Weight")
        Scale3dCadVisualizer(
            state = session.toScaleCadState(selectedTier = selectedTier, deviceDetected = true),
            modifier = Modifier
                .size(196.dp)
                .testTag("weighin_3d_visualizer"),
        )
        val animatedSettleWeight by animateFloatAsState(
            targetValue = (session.liveWeightKg ?: 0.0).toFloat(),
            animationSpec = OpenCultMotion.telemetryGlide(reducedMotion),
            label = "settle_weight_roll",
        )
        Text(
            text = if (session.liveWeightKg != null) String.format(Locale.US, "%.2f kilograms", animatedSettleWeight.toDouble()) else "--.-- kilograms",
            style = OpenCultTheme.typography.heroMetric,
            color = colors.textPrimary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .height(8.dp)
                .clip(OpenCultTheme.shapes.pill)
                .background(colors.subtlePillSurface),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction.coerceIn(0.08f, 1f))
                    .fillMaxHeight()
                    .clip(OpenCultTheme.shapes.pill)
                    .background(colors.brandCobalt),
            )
        }
        Text(
            text = "Hold steady until your weight locks",
            style = OpenCultTheme.typography.body,
            color = colors.textSecondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeighInStageContactCard(
    session: ScaleSessionSnapshot,
    selectedTier: ScaleTier,
    reducedMotion: Boolean,
    onConfirmEarlySave: () -> Unit = {},
) {
    val colors = OpenCultTheme.colors
    val isMeasuringHr = session.phase == WeighInPhase.MEASURING_HEART_RATE
    val isWeightOnly = session.phase == WeighInPhase.WEIGHT_ONLY_LOCKED
    val showHandlebars = session.phase == WeighInPhase.HOLD_HANDLES_BIA &&
        session.detectedTier != ScaleTier.CULT_BF01_4E
    val diag = session.electrodeDiagnostics
    val isPartialContact = diag.status == ElectrodeContactStatus.PARTIAL_CONTACT
    val isBrokenStatus = diag.status == ElectrodeContactStatus.CIRCUIT_OPEN ||
        isPartialContact ||
        diag.status == ElectrodeContactStatus.CONTACT_LOST ||
        diag.status == ElectrodeContactStatus.SEGMENTAL_FAULT
    val hasContact = if (isBrokenStatus) {
        false
    } else {
        session.hasElectrodeContact || showHandlebars || session.dfPacketCount > 0
    }
    val cadState = session.toScaleCadState(selectedTier = selectedTier, deviceDetected = true)

    val sweepFraction = when {
        isWeightOnly -> 1.0f
        isMeasuringHr -> if (session.heartRateBpm != null) 0.96f else 0.78f
        showHandlebars -> (session.dfPacketCount.coerceIn(0, 4) / 4f).coerceAtLeast(0.25f)
        else -> (session.stableFrameCount.coerceIn(1, 5) / 5f).coerceAtLeast(0.45f)
    }
    val sweepAnimated by animateFloatAsState(
        targetValue = sweepFraction,
        animationSpec = OpenCultMotion.telemetryGlide(reducedMotion),
        label = "contact_sweep_progress",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val headerChip = when {
            showHandlebars -> "Hold Handlebar Grips"
            isMeasuringHr -> "Measuring Heart Rate"
            isWeightOnly -> "Weight Locked"
            session.hasElectrodeContact || hasContact -> "Measuring Body Composition"
            else -> "Measuring Weight"
        }
        OpenCultStatusChip(
            label = headerChip,
            containerColor = if (isWeightOnly || !hasContact) colors.bentoPeachSurface else colors.cobaltSubtle,
            contentColor = if (isWeightOnly || !hasContact) colors.bentoPeachFlame else colors.brandCobalt,
        )
        Text(
            text = session.liveWeightKg?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--.-- kilograms",
            style = OpenCultTheme.typography.heroMetric,
            color = colors.textPrimary,
        )
        Scale3dCadVisualizer(
            state = cadState,
            modifier = Modifier
                .fillMaxWidth()
                .height(224.dp)
                .testTag("weighin_3d_visualizer"),
        )
        if (isWeightOnly || !hasContact) {
            Text(
                text = "Step barefoot on the foot electrodes to measure body composition.",
                style = OpenCultTheme.typography.body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = colors.bentoPeachSurface,
                borderColor = colors.bentoPeachFlame.copy(alpha = 0.45f),
            ) {
                Text(
                    text = when (diag.status) {
                        ElectrodeContactStatus.PARTIAL_CONTACT ->
                            "Partial corner pad contact detected. Place both bare heels and forefeet evenly across all four corner metal pads."
                        ElectrodeContactStatus.CONTACT_LOST ->
                            "Electrode circuit broke while moving. Keep both bare feet planted steadily across all four corner metal pads."
                        else ->
                            "Open bare-foot circuit. Ensure bare soles and heels touch all four silver pads; holding live connection until sensors close or the scale powers off."
                    },
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.bentoPeachFlame,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val hrPulseScale = if (isMeasuringHr && !reducedMotion) {
                val pulse = rememberInfiniteTransition(label = "hr_stage_pulse")
                val v by pulse.animateFloat(
                    initialValue = 0.92f,
                    targetValue = 1.18f,
                    animationSpec = infiniteRepeatable(
                        animation = OpenCultMotion.heartBeatHalfCycleSpec(session.heartRateBpm),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "hr_heart_scale",
                )
                v
            } else {
                1f
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = colors.coralAlert,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer(scaleX = hrPulseScale, scaleY = hrPulseScale),
                )
                Text(
                    text = when {
                        session.heartRateBpm != null -> "${session.heartRateBpm} beats per minute"
                        isMeasuringHr -> "Measuring Heart Rate..."
                        else -> "Detecting heart rate..."
                    },
                    style = OpenCultTheme.typography.numericInline,
                    color = if (session.heartRateBpm != null) colors.coralAlert else colors.textSecondary,
                )
            }
            if (isMeasuringHr) {
                Text(
                    text = "Stay still until heart rate completes or the scale finishes automatically.",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                )
            }
            if (showHandlebars && diag.faultSegments.isNotEmpty()) {
                val missingText = diag.faultSegments.joinToString(", ") { it.consumerSegmentLabel() }
                Text(
                    text = "Re-check contact on: $missingText",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.bentoPeachFlame,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 8.dp.toPx()
                drawArc(
                    color = colors.subtlePillSurface,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                drawArc(
                    color = if (isWeightOnly || !hasContact) colors.bentoPeachFlame else colors.brandCobalt,
                    startAngle = -90f,
                    sweepAngle = 360f * sweepAnimated,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
            when {
                isMeasuringHr -> {
                    Text(
                        text = "Pulse",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                }
                isWeightOnly -> {
                    Text(
                        text = "Ready",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                }
                showHandlebars -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(session.dfPacketCount * 25).coerceIn(20, 100)}",
                            style = OpenCultTheme.typography.sectionTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = "percent",
                            style = OpenCultTheme.typography.microLabel,
                            color = colors.textSecondary,
                        )
                    }
                }
                else -> {
                    Text(
                        text = "Scanning",
                        style = OpenCultTheme.typography.sectionTitle,
                        color = colors.textPrimary,
                    )
                }
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (hasContact && !isWeightOnly) {
                OpenCultStatusChip(
                    label = "Foot Sensors Active",
                    containerColor = colors.bentoSageSurface,
                    contentColor = colors.bentoSageMuted,
                )
            } else {
                OpenCultStatusChip(
                    label = if (isPartialContact) "Partial Pad Contact" else "Electrodes Not Touched",
                    containerColor = colors.bentoPeachSurface,
                    contentColor = colors.bentoPeachFlame,
                )
            }
            OpenCultStatusChip(
                label = when {
                    showHandlebars -> "Handlebars Active"
                    isMeasuringHr -> "Hold Still for Heart Rate"
                    isWeightOnly -> "Weight Only"
                    else -> "Body Composition Active"
                },
            )
        }
        if (session.liveWeightKg != null) {
            val earlySaveLabel = when {
                isWeightOnly -> "Save Weight Only Now"
                isMeasuringHr -> "Save Now (Skip Heart Rate)"
                showHandlebars -> "Save Without Handlebars"
                else -> "Save Reading Now"
            }
            WeighInEarlySaveTickButton(
                label = earlySaveLabel,
                onClick = onConfirmEarlySave,
            )
        }
    }
}

@Composable
private fun WeighInEarlySaveTickButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OpenCultTheme.colors
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("weighin_early_save_tick")
            .clip(OpenCultTheme.shapes.pill)
            .background(colors.cobaltSubtle)
            .border(1.dp, colors.brandCobalt.copy(alpha = 0.4f), OpenCultTheme.shapes.pill)
            .openCultMicroPress(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.brandCobalt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Save measurement now",
                tint = colors.dockActiveIcon,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = OpenCultTheme.typography.buttonLabel,
            color = colors.brandCobalt,
        )
    }
}

@Composable
private fun WeighInStageCompleteCard(
    session: ScaleSessionSnapshot,
    selectedTier: ScaleTier,
) {
    val colors = OpenCultTheme.colors
    val report = session.completedReport
    val hasMeasuredBia = report?.hasMeasuredBia == true
    val metricCount = report?.metrics?.count { it.value != null } ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OpenCultStatusChip(
            label = if (hasMeasuredBia) "Measurement Complete" else "Weight Only Saved",
            containerColor = colors.bentoSageSurface,
            contentColor = colors.bentoSageMuted,
        )
        Scale3dCadVisualizer(
            state = session.toScaleCadState(selectedTier = selectedTier, deviceDetected = true),
            modifier = Modifier
                .size(152.dp)
                .testTag("weighin_3d_visualizer"),
        )
        Text(
            text = (report?.weightKg ?: session.liveWeightKg)?.let { String.format(Locale.US, "%.2f kilograms", it) } ?: "--.-- kilograms",
            style = OpenCultTheme.typography.heroMetric,
            color = colors.textPrimary,
        )
        session.heartRateBpm?.let { hr ->
            Text("$hr beats per minute", style = OpenCultTheme.typography.numericInline, color = colors.coralAlert)
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OpenCultStatusChip(
                label = if (hasMeasuredBia) {
                    "$metricCount metrics"
                } else {
                    if (metricCount == 1) "Weight Only (1 measurement)" else "Weight Only ($metricCount measurements)"
                },
            )
            OpenCultStatusChip(
                label = CultBleConstants.consumerModelName(
                    tier = session.detectedTier,
                    hardwareWasProFeetOnly = false,
                ),
            )
        }
    }
}

@Composable
private fun AmbientRadarRings(
    active: Boolean,
    reducedMotion: Boolean,
    sizeDp: Dp = 148.dp,
) {
    val colors = OpenCultTheme.colors
    if (reducedMotion || !active) {
        Canvas(modifier = Modifier.size(sizeDp)) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
            listOf(0.48f, 0.74f, 0.98f).forEach { factor ->
                drawCircle(
                    color = colors.brandCobalt.copy(alpha = 0.28f),
                    radius = (size.minDimension / 2f) * factor,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = dash),
                )
            }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "radar_pulse")
    val p1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(OpenCultMotion.AmbientRadarCycleMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_1",
    )
    val p2 = ((p1 - 0.33f) + 1f) % 1f
    val p3 = ((p1 - 0.66f) + 1f) % 1f

    Canvas(modifier = Modifier.size(sizeDp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = size.minDimension / 2f
        listOf(p1, p2, p3).forEach { phase ->
            drawCircle(
                color = colors.brandCobalt.copy(alpha = (1f - phase) * 0.45f),
                radius = maxR * phase,
                center = center,
                style = Stroke(width = 2.5.dp.toPx()),
            )
        }
    }
}

@Preview(name = "WeighIn Stage 1 Daylight 360dp", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
private fun WeighInDaylight360Preview() {
    OpenCultTheme(mode = OpenCultThemeMode.DAYLIGHT, reducedMotionOverride = true) {
        WeighInContent(
            bleState = BleHardwareUiState(
                hasPermissions = true,
                isBluetoothEnabled = true,
                isScanning = true,
                discoveredDevices = listOf(
                    DiscoveredScaleDevice("Cult Smart Scale Pro", "AA:BB:CC:DD:EE:01", -52, ScaleTier.CULT_PRO_8E),
                ),
                session = ScaleSessionSnapshot(phase = WeighInPhase.SCANNING),
            ),
            memberContext = WeighInMemberContext(memberLockEnabled = false),
            selectedTier = ScaleTier.CULT_PRO_8E,
            bleGranted = true,
            bluetoothEnabled = true,
            isCommitting = false,
            onSelectTier = {},
            onToggleMemberLock = {},
            onScanOrGateClick = {},
            onRequestBlePermissions = {},
            onOpenAppSettings = {},
            onConnectDiscovered = {},
            onConfirmFeetOnly = {},
            onCommitMeasurement = {},
            onClose = {},
        )
    }
}

@Composable
internal fun WeighInMemberConfirmationSheet(
    result: WeighInCommitResult,
    onConfirmProfile: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val candidates = result.ambiguousCandidates
    if (candidates.isEmpty()) return
    val primary = candidates.first()
    val title = if (result.weightJumpConfirmationRequired) {
        val targetName = result.proposedProfileName ?: primary.displayName
        "Is this really $targetName's weight?"
    } else {
        "Multiple Members Within Weight Window"
    }
    val options = candidates.mapIndexed { idx, profile ->
        if (result.weightJumpConfirmationRequired && idx == 0) {
            val deltaText = result.weightDeltaKg?.let { d ->
                val prev = result.previousConfirmedWeightKg
                val curr = result.measuredWeightKg
                if (prev != null && curr != null) {
                    String.format(Locale.US, "%.2f kg vs recent %.2f kg (%+.2f kg)", curr, prev, d)
                } else {
                    String.format(Locale.US, "Weight changed by %+.2f kg", d)
                }
            } ?: "Confirm weigh-in for ${profile.displayName}"
            PillOption(profile.id, "Yes, this is ${profile.displayName}", deltaText)
        } else if (result.weightJumpConfirmationRequired) {
            PillOption(profile.id, "No, assign to ${profile.displayName}", "Switch member and recalculate metrics")
        } else {
            PillOption(profile.id, profile.displayName, "Confirm assignment")
        }
    }.toImmutableList()

    OpenCultPillSelectorSheet(
        title = title,
        options = options,
        selected = primary.id,
        onSelect = onConfirmProfile,
        onDismiss = onDismiss,
    )
}

@Preview(name = "WeighIn Obsidian 1.5x", widthDp = 360, heightDp = 800, fontScale = 1.5f, showBackground = true)
@Composable
private fun WeighInObsidian15Preview() {
    OpenCultTheme(mode = OpenCultThemeMode.OBSIDIAN, reducedMotionOverride = true) {
        WeighInContent(
            bleState = BleHardwareUiState(
                hasPermissions = true,
                isBluetoothEnabled = true,
                isScanning = false,
                session = ScaleSessionSnapshot(
                    phase = WeighInPhase.HOLD_HANDLES_BIA,
                    liveWeightKg = 74.80,
                    heartRateBpm = 68,
                    dfPacketCount = 2,
                ),
            ),
            memberContext = WeighInMemberContext(memberLockEnabled = true),
            selectedTier = ScaleTier.CULT_PRO_8E,
            bleGranted = true,
            bluetoothEnabled = true,
            isCommitting = false,
            onSelectTier = {},
            onToggleMemberLock = {},
            onScanOrGateClick = {},
            onRequestBlePermissions = {},
            onOpenAppSettings = {},
            onConnectDiscovered = {},
            onConfirmFeetOnly = {},
            onCommitMeasurement = {},
            onClose = {},
        )
    }
}
