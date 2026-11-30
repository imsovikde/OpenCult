package org.opencult.scale.feature.profiles

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.opencult.scale.core.audio.OpenCultSoundCue
import org.opencult.scale.core.audio.OpenCultSoundEngine
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.ScaleCapabilityMode
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.database.HouseholdMatcher
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.backup.BackupImportMode
import org.opencult.scale.core.database.backup.OpenCultFullBackupV2
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import org.opencult.scale.core.designsystem.components.OpenCultBentoCard
import org.opencult.scale.core.designsystem.components.OpenCultBrandMark
import org.opencult.scale.core.designsystem.components.OpenCultPassphraseSheet
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorRow
import org.opencult.scale.core.designsystem.components.OpenCultPillSelectorSheet
import org.opencult.scale.core.designsystem.components.OpenCultPrimaryButton
import org.opencult.scale.core.designsystem.components.OpenCultRestorePreviewSheet
import org.opencult.scale.core.designsystem.components.OpenCultSecondaryButton
import org.opencult.scale.core.designsystem.components.OpenCultSectionHeader
import org.opencult.scale.core.designsystem.components.OpenCultStatusChip
import org.opencult.scale.core.designsystem.components.OpenCultTextField
import org.opencult.scale.core.designsystem.components.PillOption
import org.opencult.scale.core.designsystem.components.dockScrollClearance
import org.opencult.scale.core.designsystem.theme.OpenCultTheme
import org.opencult.scale.core.designsystem.theme.OpenCultThemeMode
import org.opencult.scale.core.healthconnect.HealthConnectGateway
import org.opencult.scale.core.healthconnect.HealthConnectPermissionSummary
import org.opencult.scale.core.samsunghealth.ExternalHealthIsolationAuditor
import org.opencult.scale.core.samsunghealth.SamsungHealthCapabilityCoordinator
import org.opencult.scale.core.samsunghealth.SamsungHealthCapabilitySnapshot
import org.opencult.scale.core.samsunghealth.SamsungHealthConsentState
import org.opencult.scale.core.samsunghealth.SamsungHealthGateway
import org.opencult.scale.core.samsunghealth.SamsungHealthPlatformStatus
import org.opencult.scale.core.sync.ActiveMemberSession
import org.opencult.scale.core.sync.BackupRestoreUiState
import org.opencult.scale.core.sync.CloudSyncProvider
import org.opencult.scale.core.sync.OpenCultBackupManager
import java.io.File
import java.util.UUID
import javax.inject.Inject

@Serializable
data class LosslessExportBundle(
    val exportedAtIso: String,
    val profiles: List<ExportProfileRow>,
    val measurements: List<ExportMeasurementRow>,
)

@Serializable
data class ExportProfileRow(
    val id: String,
    val displayName: String,
    val biologicalSex: String,
    val birthDate: String,
    val heightCm: Double,
    val activityLevel: String,
    val autoMatchWindowKg: Double,
)

@Serializable
data class ExportMeasurementRow(
    val id: String,
    val profileId: String,
    val measuredAtMs: Long,
    val source: String,
    val assignmentState: String,
    val weightKg: Double,
    val heartRateBpm: Int?,
    val metricsJson: String,
    val provenanceJson: String,
    val rawBlePacketsHex: List<String>,
)

data class ProfilesUiState(
    val profiles: List<HouseholdProfileEntity> = emptyList(),
    val activeProfileId: String? = null,
    val primaryProfile: HouseholdProfileEntity? = null,
    val memberLockEnabled: Boolean = false,
    val soundFeedbackEnabled: Boolean = true,
    val restingHrOptInEnabled: Boolean = false,
    val backgroundHcReadEnabled: Boolean = false,
    val devices: List<ScaleDeviceEntity> = emptyList(),
    val shSyncedCount: Int = 0,
    val shConsentState: SamsungHealthConsentState = SamsungHealthConsentState.UNAVAILABLE,
)

@HiltViewModel
class ProfilesViewModel @Inject constructor(
    private val repository: OpenCultRepository,
    private val db: OpenCultDatabase,
    private val activeMemberSession: ActiveMemberSession,
    private val soundEngine: OpenCultSoundEngine,
    private val healthConnectGateway: HealthConnectGateway,
    private val samsungHealthGateway: SamsungHealthGateway,
    private val externalHealthIsolationAuditor: ExternalHealthIsolationAuditor,
    private val cloudSyncProvider: CloudSyncProvider,
    private val backupManager: OpenCultBackupManager,
) : ViewModel() {

    private val _restoreState = MutableStateFlow<BackupRestoreUiState>(BackupRestoreUiState.Idle)
    val restoreState: StateFlow<BackupRestoreUiState> = _restoreState.asStateFlow()

    val uiState: StateFlow<ProfilesUiState> = combine(
        repository.observeActiveProfiles(),
        repository.observeDevices(),
        activeMemberSession.activeProfileId,
        activeMemberSession.memberLockEnabled,
        activeMemberSession.soundFeedbackEnabled,
    ) { profiles, devices, activeId, locked, soundEnabled ->
        ProfilesUiState(
            profiles = profiles,
            activeProfileId = activeId ?: profiles.firstOrNull()?.id,
            primaryProfile = profiles.singleOrNull { it.isPrimaryHcUser },
            memberLockEnabled = locked,
            soundFeedbackEnabled = soundEnabled,
            devices = devices,
        )
    }.combine(samsungHealthGateway.consentState) { st, consent ->
        st.copy(shConsentState = consent)
    }.combine(repository.observeSamsungHealthLedger(40)) { st, shRows ->
        st.copy(shSyncedCount = shRows.count { it.syncStatus == "synced" })
    }.combine(activeMemberSession.restingHrOptInEnabled) { st, restingOptIn ->
        st.copy(restingHrOptInEnabled = restingOptIn)
    }.combine(activeMemberSession.backgroundHcReadEnabled) { st, backgroundOptIn ->
        st.copy(backgroundHcReadEnabled = backgroundOptIn)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfilesUiState())

    fun selectActiveMember(id: String) {
        activeMemberSession.selectActiveProfile(id)
    }

    fun setMemberLockEnabled(enabled: Boolean) {
        activeMemberSession.setMemberLockEnabled(enabled)
    }

    fun setSoundFeedbackEnabled(enabled: Boolean) {
        activeMemberSession.setSoundFeedbackEnabled(enabled)
        soundEngine.isEnabled = enabled
        if (enabled) {
            soundEngine.play(OpenCultSoundCue.SCALE_CONNECTED)
        }
    }

    fun setRestingHrOptInEnabled(enabled: Boolean) {
        activeMemberSession.setRestingHrOptInEnabled(enabled)
    }

    fun setBackgroundHcReadEnabled(enabled: Boolean) {
        activeMemberSession.setBackgroundHcReadEnabled(enabled)
    }

    suspend fun getHcPermissionSummary(): HealthConnectPermissionSummary =
        runCatching {
            healthConnectGateway.getPermissionSummary(
                includeRestingHr = activeMemberSession.restingHrOptInEnabled.value,
                includeBackgroundRead = activeMemberSession.backgroundHcReadEnabled.value,
            )
        }.getOrElse {
            val req = healthConnectGateway.supportedRequestedPermissions(
                includeRestingHr = activeMemberSession.restingHrOptInEnabled.value,
                includeBackgroundRead = activeMemberSession.backgroundHcReadEnabled.value,
            )
            HealthConnectPermissionSummary(0, req.size, req)
        }

    suspend fun getHcGrantedCount(): Int =
        runCatching { healthConnectGateway.getGrantedPermissions().size }.getOrDefault(0)

    suspend fun setPrimaryMember(profileId: String): Result<String> = runCatching {
        val accountId = cloudSyncProvider.currentAccountIdOrGuest()
        repository.setPrimaryHealthProfile(accountId, profileId)
        externalHealthIsolationAuditor.purgeNonPrimarySyncedRecords(accountId)
        cloudSyncProvider.enqueueOutboxDrain()
        val chosen = repository.getProfile(profileId)?.displayName ?: "Selected member"
        "$chosen is now linked to Health Connect and Samsung Health."
    }

    suspend fun clearPrimaryMember(): Result<String> = runCatching {
        val accountId = cloudSyncProvider.currentAccountIdOrGuest()
        repository.clearAllPrimaryHealthProfiles(accountId)
        externalHealthIsolationAuditor.purgeNonPrimarySyncedRecords(accountId)
        cloudSyncProvider.enqueueOutboxDrain()
        "All members set to private local storage only."
    }

    suspend fun syncPastPrimaryReadings(): String {
        val primary = repository.getActiveProfiles().singleOrNull { it.isPrimaryHcUser }
            ?: return "Choose a Primary Member before syncing past readings."
        val hcCount = healthConnectGateway.backfillRecentMeasurements(primary.id, daysBack = 90)
        val shCount = samsungHealthGateway.backfillRecentMeasurements(primary.id, daysBack = 90)
        return "Synced past readings for ${primary.displayName}: $hcCount to Health Connect, $shCount to Samsung Health."
    }

    suspend fun addMember(
        displayName: String,
        sex: BiologicalSex,
        heightCm: Double,
        autoMatchWindowKg: Double,
        isPrimaryHc: Boolean,
    ): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val count = repository.getProfileCount()
        require(count < HouseholdMatcher.MAX_HOUSEHOLD_PROFILES) {
            "Maximum ${HouseholdMatcher.MAX_HOUSEHOLD_PROFILES} household members allowed."
        }
        val accountId = cloudSyncProvider.currentAccountIdOrGuest()
        val profile = HouseholdProfileEntity(
            id = UUID.randomUUID().toString(),
            accountId = accountId,
            displayName = displayName.trim().ifBlank { "Member ${count + 1}" }.take(60),
            avatarColor = if (sex == BiologicalSex.FEMALE) "#E98258" else "#2185F7",
            biologicalSex = if (sex == BiologicalSex.FEMALE) "female" else "male",
            birthDate = "1995-01-01",
            heightCm = heightCm.coerceIn(50.0, 260.0),
            activityLevel = "moderate",
            athleteMode = false,
            autoMatchWindowKg = autoMatchWindowKg.coerceIn(0.2, 15.0),
            isPrimaryHcUser = isPrimaryHc,
            sortOrder = count,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repository.createOrUpdateProfile(profile)
        externalHealthIsolationAuditor.purgeNonPrimarySyncedRecords(accountId)
        activeMemberSession.selectActiveProfile(profile.id)
        cloudSyncProvider.enqueueOutboxDrain()
    }

    suspend fun switchActiveScaleTier(tier: ScaleTier) {
        activeMemberSession.setPreferredScaleModel(tier.name)
        val wireTier = if (tier == ScaleTier.CULT_BF01_4E) "cult_bf01_4e" else "cult_pro_8e"
        val electrodes = if (tier == ScaleTier.CULT_BF01_4E) 4 else 8
        val now = System.currentTimeMillis()
        uiState.value.devices.forEach { dev ->
            if (dev.modelTier != wireTier) {
                repository.upsertScaleDevice(
                    dev.copy(
                        modelTier = wireTier,
                        electrodeCount = electrodes,
                        updatedAtMs = now,
                    ),
                )
            }
        }
        cloudSyncProvider.enqueueOutboxDrain()
    }

    suspend fun removePairedScale(deviceId: String) {
        repository.softDeleteScaleDevice(deviceId)
        val remaining = db.scaleDeviceDao().getDevices().filter { it.id != deviceId }
        if (remaining.isEmpty()) {
            activeMemberSession.setPreferredScaleModel(ScaleTier.CULT_BF01_4E.name)
        }
        cloudSyncProvider.enqueueOutboxDrain()
    }

    suspend fun exportEncryptedToUri(
        uri: Uri,
        appVersion: String,
        passphrase: String,
    ): Result<String> = backupManager.exportEncryptedToUri(uri, appVersion, passphrase)

    suspend fun exportPlainJsonToUri(
        uri: Uri,
        appVersion: String,
    ): Result<String> = backupManager.exportPlainJsonToUri(uri, appVersion)

    suspend fun exportCsvToUri(uri: Uri): Result<String> = backupManager.exportCsvToUri(uri)

    suspend fun createShareableEncryptedFile(
        appVersion: String,
        passphrase: String,
    ): Result<File> = backupManager.createShareableEncryptedFile(appVersion, passphrase)

    fun inspectBackupUri(uri: Uri) {
        viewModelScope.launch {
            _restoreState.value = backupManager.inspectBackupUri(uri)
        }
    }

    fun unlockBackup(
        rawEnvelopeText: String,
        passphrase: String,
        fileName: String?,
    ) {
        viewModelScope.launch {
            _restoreState.value = backupManager.unlockEncryptedBackup(rawEnvelopeText, passphrase, fileName)
        }
    }

    suspend fun commitBackupImport(
        bundle: OpenCultFullBackupV2,
        replaceAll: Boolean,
    ): Result<String> {
        val mode = if (replaceAll) BackupImportMode.REPLACE_ALL else BackupImportMode.SMART_MERGE
        return backupManager.commitImport(bundle, mode).map { outcome ->
            _restoreState.value = BackupRestoreUiState.Idle
            buildString {
                append("Restored ${outcome.profilesAdded} members, ")
                append("${outcome.devicesAdded} scales, and ")
                append("${outcome.measurementsAdded} weigh-ins.")
                if (outcome.profilesSkippedDueToCap > 0) {
                    append(" (${outcome.profilesSkippedDueToCap} skipped because of the household limit.)")
                }
            }
        }
    }

    fun dismissRestore() {
        _restoreState.value = BackupRestoreUiState.Idle
    }
}

private fun defaultProfilesShSnapshot(): SamsungHealthCapabilitySnapshot = SamsungHealthCapabilitySnapshot(
    scaleModelName = "Cult Smart Scale",
    capabilityMode = ScaleCapabilityMode.STANDARD,
    sdkBundled = false,
    platformStatus = SamsungHealthPlatformStatus.STUB_UNBUNDLED,
    consentState = SamsungHealthConsentState.UNAVAILABLE,
    consumerParameters = SamsungHealthCapabilityCoordinator.buildConsumerParameterScope(ScaleCapabilityMode.STANDARD),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilesScreen(
    currentThemeMode: OpenCultThemeMode,
    onChangeThemeMode: (OpenCultThemeMode) -> Unit,
    onOpenInspector: () -> Unit,
    appVersionLabel: String = "Version 0.6.0",
    modifier: Modifier = Modifier,
    onOpenPairScale: () -> Unit = {},
    capabilityMode: ScaleCapabilityMode = ScaleCapabilityMode.PRO,
    shSnapshot: SamsungHealthCapabilitySnapshot = defaultProfilesShSnapshot(),
    hcGrantedCountExternal: Int? = null,
    hcPermissionSummary: HealthConnectPermissionSummary? = null,
    onRequestHealthConnectPermissions: () -> Unit = {},
    onOpenHealthConnectSettings: () -> Unit = {},
    onRequestSamsungHealthPermissions: () -> Unit = {},
    onResolveSamsungHealthError: (Int) -> Unit = {},
    onRefreshRuntimePermissions: () -> Unit = {},
    onPrimaryOwnershipChanged: () -> Unit = {},
    viewModel: ProfilesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val restoreState by viewModel.restoreState.collectAsStateWithLifecycle()
    val colors = OpenCultTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    var showAddSheet by remember { mutableStateOf(false) }
    var showScaleActionSheet by remember { mutableStateOf(false) }
    var showPartnerSetupDetails by remember { mutableStateOf(false) }
    var showExportPassphraseSheet by remember { mutableStateOf(false) }
    var exportForShareSheet by remember { mutableStateOf(false) }
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var restoreBusy by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newHeight by remember { mutableStateOf("170") }
    var newSex by remember { mutableStateOf(BiologicalSex.FEMALE) }
    var newWindow by remember { mutableStateOf("2.5") }
    var newPrimaryHc by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var hcCount by remember { mutableIntStateOf(0) }
    var localHcSummary by remember { mutableStateOf<HealthConnectPermissionSummary?>(null) }

    val encryptedSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val passphrase = pendingExportPassphrase
        pendingExportPassphrase = null
        if (uri != null && passphrase != null) {
            scope.launch {
                viewModel.exportEncryptedToUri(uri, appVersionLabel, passphrase)
                    .onSuccess { savedName ->
                        statusMessage = "Encrypted backup saved: $savedName"
                    }
                    .onFailure { err ->
                        statusMessage = err.message ?: "Unable to save encrypted backup."
                    }
            }
        }
    }

    val plainSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.exportPlainJsonToUri(uri, appVersionLabel)
                    .onSuccess { savedName ->
                        statusMessage = "Plain backup saved: $savedName"
                    }
                    .onFailure { err ->
                        statusMessage = err.message ?: "Unable to save backup file."
                    }
            }
        }
    }

    val csvSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.exportCsvToUri(uri)
                    .onSuccess { savedName ->
                        statusMessage = "Spreadsheet saved: $savedName"
                    }
                    .onFailure { err ->
                        statusMessage = err.message ?: "Unable to export spreadsheet."
                    }
            }
        }
    }

    val backupOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackupUri(uri)
        }
    }

    LaunchedEffect(state.restingHrOptInEnabled, state.backgroundHcReadEnabled) {
        val summary = viewModel.getHcPermissionSummary()
        localHcSummary = summary
        hcCount = summary.grantedCount
    }

    LaunchedEffect(restoreState) {
        val error = restoreState as? BackupRestoreUiState.Error
        if (error != null) {
            statusMessage = error.message
            viewModel.dismissRestore()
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
        var aboutDevTapCount by remember { mutableIntStateOf(0) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Settings",
                style = OpenCultTheme.typography.pageTitle,
                color = colors.textPrimary,
            )
            OpenCultStatusChip(label = "${state.profiles.size} of ${HouseholdMatcher.MAX_HOUSEHOLD_PROFILES} Members")
        }

        statusMessage?.let { msg ->
            OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.cobaltSubtle) {
                Text(msg, style = OpenCultTheme.typography.body, color = colors.brandCobalt)
            }
        }

        OpenCultSectionHeader(title = "Household Members")
        state.profiles.forEach { profile ->
            val isActive = profile.id == state.activeProfileId
            OpenCultBentoCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = if (isActive) colors.cobaltSubtle else colors.cardSurface,
                borderColor = if (isActive) colors.brandCobalt else colors.borderSubtle,
                onClick = { viewModel.selectActiveMember(profile.id) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.displayName, style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                        Text(
                            text = "${profile.heightCm.toInt()} centimeters  |  Match window within ${profile.autoMatchWindowKg} kilograms",
                            style = OpenCultTheme.typography.body,
                            color = colors.textSecondary,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (profile.isPrimaryHcUser) {
                            OpenCultStatusChip(
                                label = "Primary Sync",
                                containerColor = colors.bentoSageSurface,
                                contentColor = colors.bentoSageMuted,
                            )
                        }
                        if (isActive) {
                            OpenCultStatusChip(label = "Active")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (profile.isPrimaryHcUser) {
                            "Receives two-way Health Connect and Samsung Health sync"
                        } else {
                            "Private local OpenCult storage only"
                        },
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    OpenCultSecondaryButton(
                        text = if (profile.isPrimaryHcUser) "Turn Off Sync" else "Set Primary",
                        onClick = {
                            scope.launch {
                                val res = if (profile.isPrimaryHcUser) {
                                    viewModel.clearPrimaryMember()
                                } else {
                                    viewModel.setPrimaryMember(profile.id)
                                }
                                res.onSuccess { msg ->
                                    statusMessage = msg
                                    onPrimaryOwnershipChanged()
                                }.onFailure { err ->
                                    statusMessage = err.message
                                }
                            }
                        },
                    )
                }
            }
        }

        OpenCultPrimaryButton(
            text = "Add Household Member",
            enabled = state.profiles.size < HouseholdMatcher.MAX_HOUSEHOLD_PROFILES,
            onClick = { showAddSheet = true },
            modifier = Modifier.fillMaxWidth(),
        )

        OpenCultSectionHeader(title = "Audio & Weighing Controls")
        OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Weigh-In Sounds", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = "Calm chime tones for weight lock, progress ticks, and save (respects Silent and Vibrate modes).",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                Switch(
                    checked = state.soundFeedbackEnabled,
                    onCheckedChange = { viewModel.setSoundFeedbackEnabled(it) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Lock Weigh-Ins to Active Member", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = "Send new weigh-ins directly to the selected active member.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                Switch(
                    checked = state.memberLockEnabled,
                    onCheckedChange = { viewModel.setMemberLockEnabled(it) },
                )
            }
        }

        OpenCultSectionHeader(title = "Appearance & Theme")
        OpenCultPillSelectorRow(
            options = persistentListOf(
                PillOption(OpenCultThemeMode.DAYLIGHT, "Daylight"),
                PillOption(OpenCultThemeMode.OBSIDIAN, "Obsidian"),
                PillOption(OpenCultThemeMode.SYSTEM, "System"),
            ),
            selected = currentThemeMode,
            onSelect = onChangeThemeMode,
        )

        val activeScaleTitle = if (capabilityMode == ScaleCapabilityMode.PRO) "Cult Smart Scale Pro" else "Cult Smart Scale"
        val activeScaleSummary = if (capabilityMode == ScaleCapabilityMode.PRO) {
            "8-sensor body analysis with handle sensors, regional muscle and fat map, and cellular fluid balance."
        } else {
            "Whole-body composition analysis for weight, body fat, skeletal muscle, body water, and heart rate."
        }

        OpenCultSectionHeader(title = "My Scale")
        OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
            Text(activeScaleTitle, style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(activeScaleSummary, style = OpenCultTheme.typography.body, color = colors.textSecondary)
            if (state.devices.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                state.devices.forEach { dev ->
                    val cleanModelName = if (dev.modelTier == "cult_bf01_4e") "Cult Smart Scale" else "Cult Smart Scale Pro"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cleanModelName, style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                            Text("Automatic connection enabled", style = OpenCultTheme.typography.microLabel, color = colors.textMuted)
                        }
                        OpenCultStatusChip(
                            label = dev.lastBatteryPct?.let { "Battery $it percent" } ?: "Paired",
                            containerColor = colors.bentoSageSurface,
                            contentColor = colors.bentoSageMuted,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "No paired scale saved yet. Pair nearby or choose your scale model below.",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textMuted,
                )
            }
            Spacer(Modifier.height(10.dp))
            OpenCultSecondaryButton(
                text = "Switch or Pair Scale",
                onClick = { showScaleActionSheet = true },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        val effectiveHcSummary = hcPermissionSummary ?: localHcSummary
        val activeHcCount = effectiveHcSummary?.grantedCount ?: hcGrantedCountExternal ?: hcCount
        val totalHcRequested = effectiveHcSummary?.totalRequested ?: HealthConnectGateway.ALL_PERMISSIONS.size
        val hasPartialHc = activeHcCount > 0 && (
            effectiveHcSummary?.missingPermissions?.isNotEmpty() == true ||
                (effectiveHcSummary == null && activeHcCount < totalHcRequested)
            )
        val primaryName = state.primaryProfile?.displayName
        val shEffectiveConsent = if (state.shConsentState != SamsungHealthConsentState.UNAVAILABLE) {
            state.shConsentState
        } else {
            shSnapshot.consentState
        }
        val shConnected = shSnapshot.sdkBundled && (
            shEffectiveConsent == SamsungHealthConsentState.CONNECTED ||
                shEffectiveConsent == SamsungHealthConsentState.PARTIAL_GRANT ||
                shEffectiveConsent == SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED
            )

        OpenCultSectionHeader(
            title = "Connected Health Apps",
            subtitle = primaryName?.let { "Active for Primary Member: $it" } ?: "No Primary Member Linked Yet",
        )
        OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
            OpenCultStatusChip(
                label = primaryName?.let { "Linked Exclusively to $it" } ?: "Private Storage Only (Select a Primary Member Above)",
                containerColor = if (primaryName != null) colors.cobaltSubtle else colors.subtlePillSurface,
                contentColor = if (primaryName != null) colors.brandCobalt else colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))

            // Google Health Connect row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Google Health Connect", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = when {
                            hasPartialHc -> "${totalHcRequested - activeHcCount} Health Connect permissions are still needed for full sync."
                            activeHcCount > 0 -> "Automatic two-way sync ($activeHcCount active)"
                            else -> "Grant access to sync weight, body composition, sleep, and heart rate"
                        },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                OpenCultStatusChip(
                    label = when {
                        hasPartialHc -> "Partial Access ($activeHcCount of $totalHcRequested active)"
                        activeHcCount > 0 -> "Connected"
                        else -> "Off"
                    },
                    containerColor = when {
                        hasPartialHc -> colors.cobaltSubtle
                        activeHcCount > 0 -> colors.bentoSageSurface
                        else -> colors.bentoPeachSurface
                    },
                    contentColor = when {
                        hasPartialHc -> colors.brandCobalt
                        activeHcCount > 0 -> colors.bentoSageMuted
                        else -> colors.bentoPeachFlame
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            OpenCultSecondaryButton(
                text = when {
                    hasPartialHc -> "Grant All Health Connect Access"
                    activeHcCount > 0 -> "Manage Health Connect"
                    else -> "Connect Health Connect"
                },
                onClick = {
                    if (activeHcCount == 0 || hasPartialHc) {
                        onRequestHealthConnectPermissions()
                    } else {
                        onOpenHealthConnectSettings()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Resting Heart Rate Read", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = "Include wearable resting heart rate from Health Connect in your daily readiness score.",
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
                    )
                }
                Switch(
                    checked = state.restingHrOptInEnabled,
                    onCheckedChange = {
                        viewModel.setRestingHrOptInEnabled(it)
                        onRefreshRuntimePermissions()
                    },
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Background Health Sync", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = "Allow OpenCult to read updated Health Connect sleep and workout totals in the background.",
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
                    )
                }
                Switch(
                    checked = state.backgroundHcReadEnabled,
                    onCheckedChange = {
                        viewModel.setBackgroundHcReadEnabled(it)
                        onRefreshRuntimePermissions()
                    },
                )
            }

            Spacer(Modifier.height(14.dp))

            // Samsung Health row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Samsung Health", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = when {
                            !shSnapshot.sdkBundled -> "This build syncs body composition and standing heart rate via Google Health Connect because the direct Samsung partner library is not bundled."
                            shSnapshot.lastErrorMessage != null -> shSnapshot.lastErrorMessage!!
                            else -> "Writes body composition and standing heart rate and merges daily recovery signals for $activeScaleTitle."
                        },
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
                OpenCultStatusChip(
                    label = when {
                        !shSnapshot.sdkBundled -> "Direct SDK Not Included (Health Connect Sync Active)"
                        shSnapshot.platformStatus != SamsungHealthPlatformStatus.AVAILABLE -> shSnapshot.platformStatus.label
                        else -> shEffectiveConsent.label
                    },
                    containerColor = if (shConnected || !shSnapshot.sdkBundled) colors.bentoSageSurface else colors.cobaltSubtle,
                    contentColor = if (shConnected || !shSnapshot.sdkBundled) colors.bentoSageMuted else colors.brandCobalt,
                )
            }
            Spacer(Modifier.height(8.dp))
            val shResolvableCode = when (shSnapshot.platformStatus) {
                SamsungHealthPlatformStatus.NOT_INSTALLED -> 3000
                SamsungHealthPlatformStatus.OLD_VERSION -> 3001
                SamsungHealthPlatformStatus.DISABLED -> 3002
                SamsungHealthPlatformStatus.NOT_INITIALIZED -> 3003
                else -> shSnapshot.lastErrorCode?.takeIf { it in 3000..3003 }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenCultSecondaryButton(
                    text = when {
                        !shSnapshot.sdkBundled -> "Sync via Health Connect"
                        shResolvableCode != null -> "Resolve Setup"
                        shConnected -> "Manage Access"
                        else -> "Connect Samsung Health"
                    },
                    onClick = {
                        when {
                            !shSnapshot.sdkBundled -> {
                                if (activeHcCount == 0 || hasPartialHc) {
                                    onRequestHealthConnectPermissions()
                                } else {
                                    onOpenHealthConnectSettings()
                                }
                            }
                            shResolvableCode != null -> onResolveSamsungHealthError(shResolvableCode)
                            else -> onRequestSamsungHealthPermissions()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                OpenCultSecondaryButton(
                    text = "Sync Past Readings",
                    enabled = state.primaryProfile != null,
                    onClick = {
                        scope.launch {
                            statusMessage = viewModel.syncPastPrimaryReadings()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            if (!shSnapshot.sdkBundled || shEffectiveConsent == SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED) {
                Spacer(Modifier.height(8.dp))
                OpenCultSecondaryButton(
                    text = if (showPartnerSetupDetails) "Hide Partner Setup Details" else "Partner Setup Details",
                    onClick = { showPartnerSetupDetails = !showPartnerSetupDetails },
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedVisibility(visible = showPartnerSetupDetails) {
                    Text(
                        text = if (!shSnapshot.sdkBundled) {
                            "Direct Samsung Health connection requires an approved Samsung partner library file included at build time. OpenCult connects Samsung Health automatically through Google Health Connect when Health Connect permissions are granted."
                        } else {
                            "Reading from Samsung Health works now. Writing directly into Samsung Health requires partner app approval for this app signature, while Google Health Connect continues syncing your scale records."
                        },
                        style = OpenCultTheme.typography.microLabel,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            val adaptedScope = SamsungHealthCapabilityCoordinator.buildConsumerParameterScope(capabilityMode)
            Text(
                text = if (capabilityMode == ScaleCapabilityMode.PRO) {
                    "Scale Sync Coverage (Cult Smart Scale Pro)"
                } else {
                    "Scale Sync Coverage (Cult Smart Scale)"
                },
                style = OpenCultTheme.typography.buttonLabel,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            adaptedScope.forEach { scopeItem ->
                Text(
                    text = "${scopeItem.label}: ${scopeItem.destinationSummary}",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(2.dp))
            }
        }

        OpenCultSectionHeader(title = "Backup & Data Portability")
        OpenCultBentoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OpenCultStatusChip(
                    label = "Local-First Storage",
                    containerColor = colors.bentoSageSurface,
                    contentColor = colors.bentoSageMuted,
                )
                OpenCultStatusChip(label = "${state.profiles.size} members on device")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Your household members, paired scales, weigh-ins, raw sensor frames, health sync history, and settings stay only on this phone unless you export a backup or attach your own storage later.",
                style = OpenCultTheme.typography.body,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            OpenCultPrimaryButton(
                text = "Export Encrypted Backup",
                onClick = {
                    exportForShareSheet = false
                    showExportPassphraseSheet = true
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenCultSecondaryButton(
                    text = "Restore Backup File",
                    onClick = {
                        viewModel.dismissRestore()
                        backupOpenLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    },
                    modifier = Modifier.weight(1f),
                )
                OpenCultSecondaryButton(
                    text = "Plain File Export",
                    onClick = {
                        plainSaveLauncher.launch("opencult-backup-${System.currentTimeMillis()}.json")
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenCultSecondaryButton(
                    text = "Export Spreadsheet",
                    onClick = {
                        csvSaveLauncher.launch("opencult-measurements-${System.currentTimeMillis()}.csv")
                    },
                    modifier = Modifier.weight(1f),
                )
                OpenCultSecondaryButton(
                    text = "Share Encrypted",
                    onClick = {
                        exportForShareSheet = true
                        showExportPassphraseSheet = true
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        OpenCultBentoCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    aboutDevTapCount += 1
                    if (aboutDevTapCount >= 7) {
                        aboutDevTapCount = 0
                        onOpenInspector()
                    }
                },
            containerColor = colors.subtlePillSurface,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OpenCultBrandMark(size = 40.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("About OpenCult", style = OpenCultTheme.typography.buttonLabel, color = colors.textPrimary)
                    Text(
                        text = "OpenCult $appVersionLabel (GPL-3.0-or-later). Independent open-source companion; not affiliated with Curefit or Cult.fit.",
                        style = OpenCultTheme.typography.body,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            containerColor = colors.elevatedSurface,
            shape = OpenCultTheme.shapes.sheetSquircle,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("New Household Member", style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
                OpenCultTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = "Display Name",
                    placeholder = "Example: Anita",
                    modifier = Modifier.fillMaxWidth(),
                )
                OpenCultPillSelectorRow(
                    options = persistentListOf(
                        PillOption(BiologicalSex.MALE, "Male"),
                        PillOption(BiologicalSex.FEMALE, "Female"),
                    ),
                    selected = newSex,
                    onSelect = { newSex = it },
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OpenCultTextField(
                        value = newHeight,
                        onValueChange = { newHeight = it },
                        label = "Height (centimeters)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    OpenCultTextField(
                        value = newWindow,
                        onValueChange = { newWindow = it },
                        label = "Match Window (kilograms)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Primary Health Connect User", style = OpenCultTheme.typography.body, color = colors.textPrimary)
                    Switch(checked = newPrimaryHc, onCheckedChange = { newPrimaryHc = it })
                }
                OpenCultPrimaryButton(
                    text = "Save Member",
                    onClick = {
                        scope.launch {
                            viewModel.addMember(
                                displayName = newName,
                                sex = newSex,
                                heightCm = newHeight.toDoubleOrNull() ?: 170.0,
                                autoMatchWindowKg = newWindow.toDoubleOrNull() ?: 2.5,
                                isPrimaryHc = newPrimaryHc,
                            ).onSuccess {
                                statusMessage = "Saved household member."
                                newName = ""
                                showAddSheet = false
                            }.onFailure { err ->
                                statusMessage = err.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showScaleActionSheet) {
        val currentSelected = if (capabilityMode == ScaleCapabilityMode.PRO) ScaleTier.CULT_PRO_8E.name else ScaleTier.CULT_BF01_4E.name
        val baseOptions = mutableListOf(
            PillOption(
                ScaleTier.CULT_BF01_4E.name,
                "Use Cult Smart Scale",
                "4 foot sensors on the glass platform",
            ),
            PillOption(
                ScaleTier.CULT_PRO_8E.name,
                "Use Cult Smart Scale Pro",
                "8 sensors including pull-up handle and segmental analysis",
            ),
            PillOption(
                "PAIR_NEW_SCALE",
                "Pair a Nearby Scale",
                "Search and connect a scale over Bluetooth",
            ),
        )
        state.devices.forEach { dev ->
            val name = if (dev.modelTier == "cult_bf01_4e") "Cult Smart Scale" else "Cult Smart Scale Pro"
            baseOptions.add(
                PillOption(
                    "REMOVE:${dev.id}",
                    "Remove $name",
                    "Forget this saved scale from Settings",
                ),
            )
        }
        OpenCultPillSelectorSheet(
            title = "Manage Your Scale",
            options = persistentListOf(*baseOptions.toTypedArray()),
            selected = currentSelected,
            onSelect = { chosen ->
                showScaleActionSheet = false
                when {
                    chosen == ScaleTier.CULT_BF01_4E.name -> scope.launch {
                        viewModel.switchActiveScaleTier(ScaleTier.CULT_BF01_4E)
                        statusMessage = "Switched to Cult Smart Scale."
                    }
                    chosen == ScaleTier.CULT_PRO_8E.name -> scope.launch {
                        viewModel.switchActiveScaleTier(ScaleTier.CULT_PRO_8E)
                        statusMessage = "Switched to Cult Smart Scale Pro."
                    }
                    chosen == "PAIR_NEW_SCALE" -> onOpenPairScale()
                    chosen.startsWith("REMOVE:") -> scope.launch {
                        val id = chosen.removePrefix("REMOVE:")
                        viewModel.removePairedScale(id)
                        statusMessage = "Paired scale removed."
                    }
                }
            },
            onDismiss = { showScaleActionSheet = false },
        )
    }

    if (showExportPassphraseSheet) {
        OpenCultPassphraseSheet(
            title = "Encrypt Personal Backup",
            subtitle = "Protect every household member, paired scale, weigh-in, raw sensor frame, and app preference with a passphrase you choose. Keep this passphrase safe because lost passphrases cannot be recovered.",
            confirmLabel = if (exportForShareSheet) "Create Shareable Backup" else "Choose Save Location",
            requireConfirmation = true,
            onSubmit = { passphrase ->
                showExportPassphraseSheet = false
                if (exportForShareSheet) {
                    scope.launch {
                        viewModel.createShareableEncryptedFile(appVersionLabel, passphrase)
                            .onSuccess { file ->
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file,
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/octet-stream"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                statusMessage = "Encrypted backup ready to share: ${file.name}"
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Encrypted OpenCult Backup"))
                                }
                            }
                            .onFailure { err ->
                                statusMessage = err.message ?: "Unable to create shareable backup."
                            }
                    }
                } else {
                    pendingExportPassphrase = passphrase
                    encryptedSaveLauncher.launch("opencult-backup-${System.currentTimeMillis()}.opencult")
                }
            },
            onDismiss = {
                showExportPassphraseSheet = false
                pendingExportPassphrase = null
            },
        )
    }

    when (val activeRestore = restoreState) {
        is BackupRestoreUiState.NeedsPassphrase -> {
            OpenCultPassphraseSheet(
                title = "Unlock Encrypted Backup",
                subtitle = "Enter the passphrase used to encrypt ${activeRestore.fileName ?: "this backup file"}.",
                confirmLabel = "Unlock",
                requireConfirmation = false,
                errorText = activeRestore.errorMessage,
                busy = restoreBusy,
                onSubmit = { passphrase ->
                    viewModel.unlockBackup(activeRestore.rawEnvelopeText, passphrase, activeRestore.fileName)
                },
                onDismiss = { viewModel.dismissRestore() },
            )
        }
        is BackupRestoreUiState.ReadyPreview -> {
            OpenCultRestorePreviewSheet(
                fileName = activeRestore.fileName,
                exportedAtIso = activeRestore.summary.exportedAtIso,
                activeProfiles = activeRestore.summary.activeProfileCount,
                activeDevices = activeRestore.summary.activeDeviceCount,
                activeMeasurements = activeRestore.summary.activeMeasurementCount,
                rawPacketCount = activeRestore.summary.rawPacketCount,
                ledgerRowCount = activeRestore.summary.ledgerRowCount,
                hasPreferences = activeRestore.summary.hasPreferences,
                isEncrypted = activeRestore.isEncrypted,
                isLegacyV1 = activeRestore.isLegacyV1,
                allowReplaceAll = true,
                busy = restoreBusy,
                onConfirmRestore = { replaceAll ->
                    restoreBusy = true
                    scope.launch {
                        val res = viewModel.commitBackupImport(activeRestore.bundle, replaceAll)
                        restoreBusy = false
                        res.onSuccess { summaryText ->
                            statusMessage = summaryText
                            onPrimaryOwnershipChanged()
                        }.onFailure { err ->
                            statusMessage = err.message ?: "Unable to restore backup."
                        }
                    }
                },
                onDismiss = { viewModel.dismissRestore() },
            )
        }
        else -> Unit
    }
}
