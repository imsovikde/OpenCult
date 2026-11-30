package org.opencult.scale

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.opencult.scale.core.bia.isProScaleAdvertisedName
import org.opencult.scale.core.audio.OpenCultSoundCue
import org.opencult.scale.core.audio.OpenCultSoundEngine
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.resolveScaleCapabilityMode
import org.opencult.scale.core.ble.CultBleController
import org.opencult.scale.core.ble.SavedScaleTarget
import org.opencult.scale.core.ble.WeighInPhase
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.RawPacketDraft
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.healthconnect.HealthConnectAvailability
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.HealthConnectPermissionSummary
import org.opencult.scale.core.samsunghealth.ExternalHealthIsolationAuditor
import org.opencult.scale.core.samsunghealth.RecoverySignalMerger
import org.opencult.scale.core.samsunghealth.SamsungHealthCapabilityCoordinator
import org.opencult.scale.core.samsunghealth.SamsungHealthCapabilitySnapshot
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
import org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus
import org.opencult.scale.core.sync.ActiveMemberSession
import org.opencult.scale.core.sync.SecureVault
import org.opencult.scale.core.sync.SupabaseSyncEngine
import org.opencult.scale.core.sync.WeighInCommitCoordinator
import org.opencult.scale.core.sync.WeighInCommitInput
import org.opencult.scale.core.sync.WeighInCommitResult
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: SecureVault,
    private val activeMemberSession: ActiveMemberSession,
    private val repository: OpenCultRepository,
    private val db: OpenCultDatabase,
    private val soundEngine: OpenCultSoundEngine,
    private val bleController: CultBleController,
    private val healthConnectGateway: HealthConnectGateway,
    private val samsungHealthGateway: SamsungHealthGateway,
    private val externalHealthIsolationAuditor: ExternalHealthIsolationAuditor,
    private val syncEngine: SupabaseSyncEngine,
    private val commitCoordinator: WeighInCommitCoordinator,
) : ViewModel() {

    private val _isOnboarded = MutableStateFlow(vault.isOnboardingCompleted())
    val isOnboarded: StateFlow<Boolean> = _isOnboarded.asStateFlow()

    val themeMode: StateFlow<OpenCultThemeMode> = activeMemberSession.themeModeName
        .combine(_isOnboarded) { name, _ -> parseThemeMode(name) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = parseThemeMode(vault.getThemeModePreference()),
        )

    private val _bleGranted = MutableStateFlow(checkBleGranted())
    val bleGranted: StateFlow<Boolean> = _bleGranted.asStateFlow()

    private val _bluetoothEnabled = MutableStateFlow(false)
    val bluetoothEnabled: StateFlow<Boolean> = _bluetoothEnabled.asStateFlow()

    private val _hcGrantedCount = MutableStateFlow(0)
    val hcGrantedCount: StateFlow<Int> = _hcGrantedCount.asStateFlow()

    private val _hcPermissionSummary = MutableStateFlow(
        HealthConnectPermissionSummary(
            grantedCount = 0,
            totalRequested = HealthConnectGateway.ALL_PERMISSIONS.size,
            missingPermissions = HealthConnectGateway.ALL_PERMISSIONS,
        ),
    )
    val hcPermissionSummary: StateFlow<HealthConnectPermissionSummary> = _hcPermissionSummary.asStateFlow()

    private val _hcAvailability = MutableStateFlow(healthConnectGateway.availability())
    val hcAvailability: StateFlow<HealthConnectAvailability> = _hcAvailability.asStateFlow()

    private val _shSnapshot = MutableStateFlow(
        SamsungHealthCapabilitySnapshot(
            scaleModelName = "Cult Smart Scale",
            capabilityMode = ScaleCapabilityMode.STANDARD,
            sdkBundled = false,
            platformStatus = SamsungHealthPlatformStatus.STUB_UNBUNDLED,
            consentState = org.opencult.scale.core.samsunghealth.SamsungHealthConsentState.UNAVAILABLE,
            consumerParameters = SamsungHealthCapabilityCoordinator.buildConsumerParameterScope(ScaleCapabilityMode.STANDARD),
        ),
    )
    val shSnapshot: StateFlow<SamsungHealthCapabilitySnapshot> = _shSnapshot.asStateFlow()

    private val _autoOpenWeighInRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val autoOpenWeighInRequests: SharedFlow<Unit> = _autoOpenWeighInRequests.asSharedFlow()

    private val _autoCommitResult = MutableStateFlow<WeighInCommitResult?>(null)
    val autoCommitResult: StateFlow<WeighInCommitResult?> = _autoCommitResult.asStateFlow()

    private val appForegroundFlow = MutableStateFlow(false)
    private val deviceRepairCompleted = MutableStateFlow(false)
    private var autoOpenedCurrentSession = false
    private var lastAutoCommittedKey: String? = null

    val appVersionLabel: String = "Version ${BuildConfig.VERSION_NAME}"

    val capabilityMode: StateFlow<ScaleCapabilityMode> = combine(
        repository.observeDevices(),
        repository.observeAllMeasurements(),
        activeMemberSession.preferredScaleModel,
    ) { devices, measurements, preferredModel ->
        val hasProHistory = measurements.any { row ->
            row.source == ScaleTier.CULT_PRO_8E.sourceWireName
        }
        resolveScaleCapabilityMode(
            pairedModelTiers = devices.map { it.modelTier },
            preferredTierPref = preferredModel,
            hasProHistory = hasProHistory,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ScaleCapabilityMode.PRO)

    init {
        soundEngine.isEnabled = activeMemberSession.soundFeedbackEnabled.value
        activeMemberSession.soundFeedbackEnabled
            .onEach { enabled -> soundEngine.isEnabled = enabled }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            val accountId = syncEngine.currentAccountIdOrGuest()
            val repaired = repository.repairMisclassifiedBf01Devices(accountId)
            val devicesAfterRepair = repository.observeDevices().first()
            if (devicesAfterRepair.isNotEmpty() && devicesAfterRepair.none { it.modelTier == "cult_pro_8e" }) {
                if (activeMemberSession.preferredScaleModel.value != ScaleTier.CULT_BF01_4E.name || repaired > 0) {
                    activeMemberSession.setPreferredScaleModel(ScaleTier.CULT_BF01_4E.name)
                }
            }
            deviceRepairCompleted.value = true
            validateOrRepairActiveMember()
        }

        combine(
            appForegroundFlow,
            _isOnboarded,
            _bleGranted,
            _bluetoothEnabled,
            repository.observeDevices(),
        ) { fg, onboarded, bleOk, btOn, devices ->
            AppPassiveBleGate(fg, onboarded, bleOk, btOn, devices)
        }.combine(deviceRepairCompleted) { gate, repairDone ->
            gate to repairDone
        }.onEach { (gate, repairDone) ->
            if (gate.shouldMonitor && repairDone) {
                val targets = gate.devices.map { dev ->
                    val resolvedTier = if (
                        dev.modelTier == "cult_bf01_4e" ||
                        (dev.modelTier == "cult_pro_8e" && !isProScaleAdvertisedName(dev.advertisedName))
                    ) {
                        ScaleTier.CULT_BF01_4E
                    } else {
                        ScaleTier.CULT_PRO_8E
                    }
                    SavedScaleTarget(
                        address = dev.bleMacOrId,
                        advertisedName = dev.advertisedName,
                        tier = resolvedTier,
                    )
                }
                bleController.startPassiveAutoReconnect(targets) {
                    val profile = validateOrRepairActiveMember()
                    val steps = if (profile.isPrimaryHcUser) {
                        runCatching {
                            val today = LocalDate.now()
                            val hcSteps = healthConnectGateway.readTodayContext(profile, today).steps
                            val shSteps = samsungHealthGateway.readDailyAndRecoveryContext(profile, today).steps
                            RecoverySignalMerger.mergeSteps(hcSteps, shSteps)?.toInt()
                        }.getOrNull()
                    } else {
                        null
                    }
                    with(repository) { profile.toAnthropometry(steps) }
                }
            } else {
                bleController.stopPassiveAutoReconnect()
            }
        }.launchIn(viewModelScope)

        bleController.state
            .onEach { ble ->
                val snap = ble.session
                val isRealScaleSession = snap.deviceMac.isNotBlank() && !snap.deviceMac.startsWith("SIM-")
                if (snap.phase == WeighInPhase.IDLE || snap.phase == WeighInPhase.SCANNING) {
                    autoOpenedCurrentSession = false
                }
                if (_isOnboarded.value && appForegroundFlow.value && isRealScaleSession) {
                    val coolingDown = bleController.isMacInPostCommitCooldown(snap.deviceMac)
                    val wakeupPhase = shouldAutoOpenWeighIn(snap.phase, snap.liveWeightKg)
                    if (wakeupPhase && !coolingDown && !autoOpenedCurrentSession) {
                        autoOpenedCurrentSession = true
                        _autoOpenWeighInRequests.tryEmit(Unit)
                    }
                    val report = snap.completedReport
                    if (snap.phase == WeighInPhase.LOCKED_COMPLETE && report != null) {
                        val sessionKey = snap.sessionId
                        if (lastAutoCommittedKey != sessionKey) {
                            lastAutoCommittedKey = sessionKey
                            val committed = commitCoordinator.commitWeighIn(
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
                                    sessionFingerprint = sessionKey,
                                ),
                            )
                            _autoCommitResult.value = committed
                            if (committed.isAmbiguous) {
                                soundEngine.play(OpenCultSoundCue.AMBIGUOUS_MEMBER_PROMPT)
                            } else if (report.effectiveTier == ScaleTier.CULT_PRO_8E) {
                                soundEngine.play(OpenCultSoundCue.METRICS_LOGGED_PRO_50)
                            } else {
                                soundEngine.play(OpenCultSoundCue.METRICS_LOGGED_BASIC_20)
                            }
                        }
                    }
                }
            }
            .launchIn(viewModelScope)

        refreshRuntimePermissions()
        if (syncEngine.isCloudSyncActive) {
            syncEngine.client
        }
    }

    private suspend fun validateOrRepairActiveMember() = run {
        val accountId = syncEngine.currentAccountIdOrGuest()
        val fallback = repository.ensureDefaultProfileIfEmpty(accountId)
        val profiles = db.householdProfileDao().getActiveProfiles()
        val savedId = activeMemberSession.activeProfileId.value
        val valid = profiles.firstOrNull { it.id == savedId }
            ?: profiles.firstOrNull { it.isPrimaryHcUser }
            ?: profiles.firstOrNull()
            ?: fallback
        if (valid.id != savedId) {
            activeMemberSession.selectActiveProfile(valid.id)
        }
        valid
    }

    fun onAppStart() {
        appForegroundFlow.value = true
        activeMemberSession.syncPreferredScaleModelFromVault()
        refreshRuntimePermissions()
    }

    fun onAppStop() {
        appForegroundFlow.value = false
    }

    fun clearCompletedWeighInSession() {
        autoOpenedCurrentSession = false
        lastAutoCommittedKey = null
        commitCoordinator.clearSessionDedup()
        _autoCommitResult.value = null
        bleController.clearCompletedSessionForIdle()
    }

    suspend fun resolveAmbiguousAutoCommit(measurementId: String, profileId: String) {
        commitCoordinator.resolveAmbiguousMember(measurementId, profileId)
        _autoCommitResult.value = null
    }

    fun requestedHcPermissions(): Set<String> = healthConnectGateway.supportedRequestedPermissions(
        includeRestingHr = activeMemberSession.restingHrOptInEnabled.value,
        includeBackgroundRead = activeMemberSession.backgroundHcReadEnabled.value,
    )

    fun refreshRuntimePermissions() {
        activeMemberSession.syncPreferredScaleModelFromVault()
        _bleGranted.value = checkBleGranted()
        bleController.refreshPermissionAndAdapterState()
        _bluetoothEnabled.value = bleController.state.value.isBluetoothEnabled
        val avail = healthConnectGateway.availability()
        _hcAvailability.value = avail
        viewModelScope.launch {
            val summary = runCatching {
                healthConnectGateway.getPermissionSummary(
                    includeRestingHr = activeMemberSession.restingHrOptInEnabled.value,
                    includeBackgroundRead = activeMemberSession.backgroundHcReadEnabled.value,
                )
            }.getOrElse {
                val req = requestedHcPermissions()
                HealthConnectPermissionSummary(0, req.size, req)
            }
            _hcPermissionSummary.value = summary
            _hcGrantedCount.value = summary.grantedCount
            val primaryName = repository.getActiveProfiles()
                .firstOrNull { it.isPrimaryHcUser }
                ?.displayName
            _shSnapshot.value = samsungHealthGateway.inspectCapabilitySnapshot(
                capabilityMode = capabilityMode.value,
                primaryMemberName = primaryName,
            )
        }
    }

    suspend fun requestSamsungHealthPermissions(activity: Activity): Result<Set<String>> {
        val result = samsungHealthGateway.requestPermissions(activity)
        val primaryName = repository.getActiveProfiles()
            .firstOrNull { it.isPrimaryHcUser }
            ?.displayName
        _shSnapshot.value = samsungHealthGateway.inspectCapabilitySnapshot(
            capabilityMode = capabilityMode.value,
            primaryMemberName = primaryName,
        )
        return result
    }

    suspend fun resolveSamsungHealthError(activity: Activity, errorCode: Int): Result<Unit> {
        val result = samsungHealthGateway.resolvePlatformError(activity, errorCode)
        refreshRuntimePermissions()
        return result
    }

    fun auditExternalIsolation() {
        viewModelScope.launch {
            runCatching { externalHealthIsolationAuditor.purgeNonPrimarySyncedRecords() }
        }
    }

    fun setThemeMode(mode: OpenCultThemeMode) {
        activeMemberSession.setThemeModePreference(mode.name)
    }

    fun markOnboarded() {
        activeMemberSession.syncAllFromVault()
        vault.setOnboardingCompleted(true)
        _isOnboarded.value = true
    }

    fun handleIncomingOAuthIntent(intent: Intent?) {
        syncEngine.handleIncomingIntent(intent)
    }

    private fun checkBleGranted(): Boolean {
        val scan = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_SCAN,
        ) == PackageManager.PERMISSION_GRANTED
        val connect = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
        return scan && connect
    }

    private fun parseThemeMode(raw: String): OpenCultThemeMode =
        runCatching { OpenCultThemeMode.valueOf(raw) }.getOrDefault(OpenCultThemeMode.DAYLIGHT)

    companion object {
        internal fun shouldAutoOpenWeighIn(
            phase: WeighInPhase,
            liveWeightKg: Double?,
        ): Boolean {
            if ((liveWeightKg ?: 0.0) < 2.0) return false
            return phase in setOf(
                WeighInPhase.WEIGHING_SETTLING,
                WeighInPhase.MEASURING_BODY_COMPOSITION,
                WeighInPhase.HOLD_HANDLES_BIA,
                WeighInPhase.MEASURING_HEART_RATE,
                WeighInPhase.WEIGHT_ONLY_LOCKED,
            )
        }
    }

    private data class AppPassiveBleGate(
        val appInForeground: Boolean,
        val isOnboarded: Boolean,
        val bleGranted: Boolean,
        val bluetoothEnabled: Boolean,
        val devices: List<ScaleDeviceEntity>,
    ) {
        val shouldMonitor: Boolean
            get() = appInForeground && isOnboarded && bleGranted && bluetoothEnabled && devices.isNotEmpty()
    }
}
