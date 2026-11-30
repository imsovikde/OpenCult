package org.opencult.scale.core.ble

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.welie.blessed.BluetoothCentralManager
import com.welie.blessed.BluetoothCentralManagerCallback
import com.welie.blessed.BluetoothPeripheral
import com.welie.blessed.BluetoothPeripheralCallback
import com.welie.blessed.GattStatus
import com.welie.blessed.HciStatus
import com.welie.blessed.ScanFailure
import com.welie.blessed.WriteType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.opencult.scale.core.bia.BiologicalSex
import org.opencult.scale.core.bia.ScaleTier
import org.opencult.scale.core.bia.UserAnthropometry
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredScaleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val suggestedTier: ScaleTier,
    val rawAdvertisedName: String = name,
)

data class SavedScaleTarget(
    val address: String,
    val advertisedName: String,
    val tier: ScaleTier,
)

data class BleHardwareUiState(
    val hasPermissions: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val isPassiveAutoConnecting: Boolean = false,
    val discoveredDevices: List<DiscoveredScaleDevice> = emptyList(),
    val session: ScaleSessionSnapshot = ScaleSessionSnapshot(),
)

private enum class HandshakeProtocol {
    ONEBYONE_FFF0,
    CHIPSEA_CA,
    RUNSTAR_FFB0,
}

private data class PendingHandshake(
    val protocol: HandshakeProtocol,
    val expectedNotifyCount: Int,
    var confirmedNotifyCount: Int = 0,
    var executed: Boolean = false,
    var fallbackJob: Job? = null,
)

/**
 * Coordinates `blessed-kotlin` GATT scanning, CCCD-gated initialization handshakes
 * (`0xFFF0`/`0xFFF1`/`0xFFF4` OneByone/Cult Pro, `0xFFF1`/`0xFFF2` Chipsea `0xCA`,
 * `0xFFB0` Runstar), filtered scan rate-limiting (max 5 scans / 30s), RPA-resilient
 * foreground passive auto-reconnect, and [ScaleSessionStateMachine] strictly on
 * a single `OpenCultBleThread` looper.
 */
@Singleton
class CultBleController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val bleContext: Context = BleReceiverCompatContext(context)
    private val bleThread = HandlerThread("OpenCultBleThread").apply {
        uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, throwable ->
            _state.update {
                it.copy(
                    isScanning = false,
                    isPassiveAutoConnecting = false,
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Scale connection interrupted: ${throwable.message ?: "please retry."}",
                    ),
                )
            }
        }
        start()
    }
    private val bleHandler = Handler(bleThread.looper)
    private val bleDispatcher = bleHandler.asCoroutineDispatcher("OpenCultBle")
    private val coroutineErrorHandler = CoroutineExceptionHandler { _, throwable ->
        _state.update {
            it.copy(
                isScanning = false,
                session = it.session.copy(
                    phase = WeighInPhase.ERROR,
                    errorMessage = "Scale background sync encountered an error. Please try again.",
                ),
            )
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + bleDispatcher + coroutineErrorHandler)

    private var centralManager: BluetoothCentralManager? = null
    private var activePeripheral: BluetoothPeripheral? = null
    private var stateMachine: ScaleSessionStateMachine? = null
    private var activeAnthropometry: UserAnthropometry? = null
    private var settleTimeoutJob: Job? = null
    private var activeSettleTimerPhase: WeighInPhase? = null
    private var maxPostLockJob: Job? = null
    private var dfGraceJob: Job? = null
    private var deferredScanJob: Job? = null
    private var queuedWriteTimeoutJob: Job? = null

    private var passiveDesired: Boolean = false
    private var cachedSavedTargets: List<SavedScaleTarget> = emptyList()
    private var passiveReconnectTargetMacs: Map<String, SavedScaleTarget> = emptyMap()
    private var passiveAnthropometryProvider: (suspend () -> UserAnthropometry)? = null

    private val scanStartTimestampsMs = ArrayDeque<Long>()
    private val pendingHandshakes = HashMap<String, PendingHandshake>()
    private val retriedServiceCacheAddresses = HashSet<String>()
    private val postCommitCooldownUntilMs = HashMap<String, Long>()
    private val runstarOutgoingSeq = AtomicInteger(0)

    private val _state = MutableStateFlow(BleHardwareUiState())
    val state: StateFlow<BleHardwareUiState> = _state.asStateFlow()

    private val discoveredMap = LinkedHashMap<String, DiscoveredScaleDevice>()
    private val peripheralCache = HashMap<String, BluetoothPeripheral>()

    private inline fun onBleThread(crossinline block: () -> Unit) {
        if (Looper.myLooper() == bleThread.looper) {
            block()
        } else {
            bleHandler.post { block() }
        }
    }

    internal fun flushBleLooperForTest(timeoutMs: Long = 2_000L): Boolean {
        if (Looper.myLooper() == bleThread.looper) return true
        val latch = CountDownLatch(1)
        bleHandler.post { latch.countDown() }
        return latch.await(timeoutMs, TimeUnit.MILLISECONDS)
    }

    private fun hasBlePermissions(): Boolean {
        val scanGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_SCAN,
        ) == PackageManager.PERMISSION_GRANTED
        val connectGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
        return scanGranted && connectGranted
    }

    private fun readAdapterEnabledSafely(): Boolean =
        runCatching {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btManager?.adapter?.isEnabled == true
        }.getOrDefault(false)

    fun refreshPermissionAndAdapterState() {
        val granted = hasBlePermissions()
        val btOn = readAdapterEnabledSafely()
        _state.update { it.copy(hasPermissions = granted, isBluetoothEnabled = btOn) }
    }

    @SuppressLint("MissingPermission")
    fun startScan(targetAnthropometry: UserAnthropometry, preferredTier: ScaleTier = ScaleTier.CULT_PRO_8E) {
        refreshPermissionAndAdapterState()
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(
                    isScanning = false,
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Allow Bluetooth & Nearby Devices to connect your scale.",
                    ),
                )
            }
            return
        }
        onBleThread {
            startScanOnBleLooper(targetAnthropometry, preferredTier)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startScanOnBleLooper(
        targetAnthropometry: UserAnthropometry,
        preferredTier: ScaleTier,
    ) {
        val mgr = ensureCentralManager() ?: return
        val btOn = runCatching { mgr.isBluetoothEnabled }.getOrDefault(false)
        if (!btOn) {
            _state.update {
                it.copy(
                    isBluetoothEnabled = false,
                    isScanning = false,
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Turn on Bluetooth to connect your Cult scale.",
                    ),
                )
            }
            return
        }
        synchronized(postCommitCooldownUntilMs) {
            postCommitCooldownUntilMs.clear()
        }
        passiveReconnectTargetMacs = emptyMap()
        discoveredMap.clear()
        activeAnthropometry = targetAnthropometry
        stateMachine = ScaleSessionStateMachine(targetAnthropometry, preferredTier)
        _state.update {
            it.copy(
                isBluetoothEnabled = true,
                isScanning = true,
                isPassiveAutoConnecting = false,
                discoveredDevices = emptyList(),
                session = ScaleSessionSnapshot(phase = WeighInPhase.SCANNING, detectedTier = preferredTier),
            )
        }
        scheduleOrStartScan(mgr, filters = null, passive = false)
    }

    /**
     * Arms foreground-lifecycle-gated passive scanning using OS ScanFilters + RPA fallback
     * so saved Cult scales auto-connect the instant the user steps on from any tab.
     */
    @SuppressLint("MissingPermission")
    fun startPassiveAutoReconnect(
        savedTargets: List<SavedScaleTarget>,
        anthropometryProvider: suspend () -> UserAnthropometry,
    ) {
        if (savedTargets.isEmpty()) return
        refreshPermissionAndAdapterState()
        if (!_state.value.hasPermissions || !_state.value.isBluetoothEnabled) return
        onBleThread {
            cachedSavedTargets = savedTargets
            passiveAnthropometryProvider = anthropometryProvider
            passiveDesired = true
            armPassiveIfIdleOnBleLooper()
        }
    }

    @SuppressLint("MissingPermission")
    private fun armPassiveIfIdleOnBleLooper() {
        if (!passiveDesired || cachedSavedTargets.isEmpty()) return
        val phase = _state.value.session.phase
        if (phase != WeighInPhase.IDLE && phase != WeighInPhase.ERROR) return
        if (!hasBlePermissions()) return
        val mgr = ensureCentralManager() ?: return
        if (!runCatching { mgr.isBluetoothEnabled }.getOrDefault(false)) return

        passiveReconnectTargetMacs = cachedSavedTargets.associateBy { it.address.uppercase() }
        _state.update { it.copy(isScanning = true, isPassiveAutoConnecting = true) }
        val filters = buildPassiveScanFilters(cachedSavedTargets)
        scheduleOrStartScan(mgr, filters = filters, passive = true)
    }

    private fun buildPassiveScanFilters(savedTargets: List<SavedScaleTarget>): List<ScanFilter> {
        val filters = ArrayList<ScanFilter>()
        CultBleConstants.SUPPORTED_SCALE_SERVICE_UUIDS.forEach { uuid ->
            filters.add(
                ScanFilter.Builder()
                    .setServiceUuid(ParcelUuid(uuid))
                    .build(),
            )
        }
        savedTargets.forEach { target ->
            val addrUpper = target.address.uppercase()
            if (BluetoothAdapter.checkBluetoothAddress(addrUpper)) {
                filters.add(
                    ScanFilter.Builder()
                        .setDeviceAddress(addrUpper)
                        .build(),
                )
            }
        }
        return filters
    }

    @SuppressLint("MissingPermission")
    private fun scheduleOrStartScan(
        mgr: BluetoothCentralManager,
        filters: List<ScanFilter>?,
        passive: Boolean,
    ) {
        deferredScanJob?.cancel()
        val now = System.currentTimeMillis()
        while (scanStartTimestampsMs.isNotEmpty() && now - scanStartTimestampsMs.first() >= CultBleConstants.BLE_SCAN_WINDOW_MS) {
            scanStartTimestampsMs.removeFirst()
        }
        if (scanStartTimestampsMs.size >= CultBleConstants.BLE_MAX_SCANS_PER_WINDOW) {
            val oldest = scanStartTimestampsMs.first()
            val waitMs = ((oldest + CultBleConstants.BLE_SCAN_WINDOW_MS) - now + 60L).coerceAtLeast(100L)
            deferredScanJob = scope.launch {
                delay(waitMs)
                scheduleOrStartScan(mgr, filters, passive)
            }
            return
        }
        scanStartTimestampsMs.addLast(now)
        runCatching {
            mgr.stopScan()
            if (!filters.isNullOrEmpty()) {
                mgr.scanForPeripheralsUsingFilters(filters)
            } else {
                mgr.scanForPeripherals()
            }
        }.onFailure { err ->
            if (passive) {
                _state.update { st -> st.copy(isScanning = false, isPassiveAutoConnecting = false) }
            } else {
                _state.update {
                    it.copy(
                        isScanning = false,
                        session = it.session.copy(
                            phase = WeighInPhase.ERROR,
                            errorMessage = "Could not start scale search right now. Step onto the glass and try again.",
                        ),
                    )
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopPassiveAutoReconnect() {
        onBleThread {
            passiveDesired = false
            passiveReconnectTargetMacs = emptyMap()
            deferredScanJob?.cancel()
            if (_state.value.isPassiveAutoConnecting) {
                runCatching { centralManager?.stopScan() }
                _state.update { it.copy(isScanning = false, isPassiveAutoConnecting = false) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        onBleThread {
            deferredScanJob?.cancel()
            runCatching { centralManager?.stopScan() }
            _state.update { it.copy(isScanning = false, isPassiveAutoConnecting = false) }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToDevice(
        address: String,
        anthropometry: UserAnthropometry,
        tier: ScaleTier,
    ) {
        if (!hasBlePermissions()) {
            _state.update {
                it.copy(
                    isScanning = false,
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Bluetooth permissions were revoked. Grant Nearby devices access to connect.",
                    ),
                )
            }
            return
        }
        onBleThread {
            connectToDeviceOnBleLooper(address, anthropometry, tier)
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToDeviceOnBleLooper(
        address: String,
        anthropometry: UserAnthropometry,
        tier: ScaleTier,
        fromPassiveAutoReconnect: Boolean = false,
    ) {
        val peripheral = peripheralCache[address] ?: return
        val mgr = ensureCentralManager() ?: return
        if (!runCatching { mgr.isBluetoothEnabled }.getOrDefault(false)) {
            _state.update {
                it.copy(
                    isBluetoothEnabled = false,
                    isScanning = false,
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Bluetooth adapter is disabled. Enable Bluetooth to connect your Cult scale.",
                    ),
                )
            }
            return
        }
        deferredScanJob?.cancel()
        runCatching { mgr.stopScan() }
        dfGraceJob?.cancel()
        settleTimeoutJob?.cancel()
        activeSettleTimerPhase = null
        maxPostLockJob?.cancel()
        activeAnthropometry = anthropometry
        val resolvedRawName = safePeripheralName(peripheral)
            ?: discoveredMap[address]?.rawAdvertisedName
            ?: "Cult Smart Scale"
        val effectiveTier = if (!CultBleConstants.isProDeviceName(resolvedRawName) &&
            CultBleConstants.isStandardKnownDeviceName(resolvedRawName) &&
            tier == ScaleTier.CULT_PRO_8E
        ) {
            ScaleTier.CULT_BF01_4E
        } else {
            tier
        }
        val displayModelName = CultBleConstants.consumerDiscoveryName(resolvedRawName, effectiveTier)
        val sm = ScaleSessionStateMachine(
            anthropometry = anthropometry,
            requestedTier = effectiveTier,
            requireLiveMotionBeforeStaticLock = fromPassiveAutoReconnect,
        ).also { stateMachine = it }
        val snap = sm.markConnecting(resolvedRawName, address)
        _state.update {
            it.copy(
                isScanning = false,
                isPassiveAutoConnecting = false,
                session = snap,
            )
        }
        retriedServiceCacheAddresses.remove(address.uppercase())
        runCatching {
            mgr.connect(peripheral, peripheralCallback)
        }.onFailure {
            _state.update {
                it.copy(
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Could not connect to $displayModelName. Step briefly on the glass to wake it.",
                    ),
                )
            }
        }
    }

    internal fun recordPostCommitCooldown(
        mac: String,
        nowMs: Long = System.currentTimeMillis(),
        durationMs: Long = CultBleConstants.POST_COMMIT_MAC_COOLDOWN_MS,
    ) {
        if (mac.isBlank() || mac.startsWith("SIM-")) return
        synchronized(postCommitCooldownUntilMs) {
            postCommitCooldownUntilMs[mac.uppercase()] = nowMs + durationMs
        }
    }

    fun isMacInPostCommitCooldown(
        mac: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (mac.isBlank()) return false
        val key = mac.uppercase()
        synchronized(postCommitCooldownUntilMs) {
            val until = postCommitCooldownUntilMs[key] ?: return false
            if (nowMs >= until) {
                postCommitCooldownUntilMs.remove(key)
                return false
            }
            return true
        }
    }

    internal fun isPassiveTargetCoolingDown(
        discoveredAddress: String,
        matchedTarget: SavedScaleTarget?,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean = isMacInPostCommitCooldown(discoveredAddress, nowMs) ||
        (matchedTarget != null && isMacInPostCommitCooldown(matchedTarget.address, nowMs))

    fun confirmEarlySave() {
        onBleThread {
            val sm = stateMachine ?: return@onBleThread
            settleTimeoutJob?.cancel()
            activeSettleTimerPhase = null
            maxPostLockJob?.cancel()
            dfGraceJob?.cancel()
            val snap = sm.confirmEarlySave()
            if (snap.completedReport != null) {
                recordPostCommitCooldown(snap.deviceMac)
            }
            _state.update { it.copy(session = snap) }
        }
    }

    fun confirmFeetOnlyReading() = confirmEarlySave()

    /**
     * Replays an exact captured BLE packet sequence deterministically (usable ONLY from the
     * debug/live-inspector harness when no physical scale is on hand).
     */
    fun replayFixtureSequence(
        anthropometry: UserAnthropometry,
        tier: ScaleTier,
        deviceName: String,
        deviceMac: String,
        frames: List<Pair<String, ByteArray>>,
    ) {
        onBleThread {
            deferredScanJob?.cancel()
            runCatching { centralManager?.stopScan() }
            dfGraceJob?.cancel()
            settleTimeoutJob?.cancel()
            maxPostLockJob?.cancel()
            val sm = ScaleSessionStateMachine(anthropometry, tier).also { stateMachine = it }
            sm.markConnecting(deviceName, deviceMac)
            sm.markConnected()
            sm.onBatteryRead(86)
            scope.launch {
                var latest = sm.current()
                _state.update { it.copy(isScanning = false, isPassiveAutoConnecting = false, session = latest) }
                frames.forEach { (charUuid, bytes) ->
                    delay(180L)
                    latest = sm.onRawPacket(charUuid, bytes)
                    _state.update { it.copy(session = latest) }
                }
                if (sm.has8EImpedanceReadyAndAwaitingDf()) {
                    delay(CultBleConstants.DF_GRACE_DEADLINE_MS)
                    _state.update { it.copy(session = sm.complete8EOnGraceDeadline()) }
                }
            }
        }
    }

    /**
     * Transitions the completed or closed weigh-in session cleanly back to [WeighInPhase.IDLE]
     * and re-arms passive scale monitoring without losing the saved MAC target list.
     */
    @SuppressLint("MissingPermission")
    fun clearCompletedSessionForIdle() {
        onBleThread {
            settleTimeoutJob?.cancel()
            activeSettleTimerPhase = null
            maxPostLockJob?.cancel()
            dfGraceJob?.cancel()
            val finishedMac = stateMachine?.current()?.deviceMac?.takeIf { it.isNotBlank() }
                ?: activePeripheral?.address
            if (!finishedMac.isNullOrBlank()) {
                recordPostCommitCooldown(finishedMac)
            }
            activePeripheral?.let { p ->
                clearHandshake(p.address)
                runCatching { centralManager?.cancelConnection(p) }
            }
            activePeripheral = null
            stateMachine = null
            _state.update { it.copy(session = ScaleSessionSnapshot()) }
            armPassiveIfIdleOnBleLooper()
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnectAndReset() {
        onBleThread {
            settleTimeoutJob?.cancel()
            activeSettleTimerPhase = null
            maxPostLockJob?.cancel()
            dfGraceJob?.cancel()
            deferredScanJob?.cancel()
            passiveDesired = false
            passiveReconnectTargetMacs = emptyMap()
            runCatching { centralManager?.stopScan() }
            activePeripheral?.let { p ->
                clearHandshake(p.address)
                runCatching { centralManager?.cancelConnection(p) }
            }
            activePeripheral = null
            stateMachine = null
            _state.update { it.copy(isScanning = false, isPassiveAutoConnecting = false, session = ScaleSessionSnapshot()) }
        }
    }

    private fun safePeripheralName(
        peripheral: BluetoothPeripheral,
        scanResult: ScanResult? = null,
    ): String? {
        val fromPeripheral = runCatching { peripheral.name.takeIf { it.isNotBlank() } }.getOrNull()
        if (fromPeripheral != null) return fromPeripheral
        return runCatching { scanResult?.scanRecord?.deviceName?.takeIf { it.isNotBlank() } }.getOrNull()
    }

    private fun ensureCentralManager(): BluetoothCentralManager? {
        centralManager?.let { return it }
        return runCatching {
            BluetoothCentralManager(bleContext, centralCallback, bleHandler).also {
                centralManager = it
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isScanning = false,
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Bluetooth stack initialization failed: ${err.message ?: err.javaClass.simpleName}",
                    ),
                )
            }
        }.getOrNull()
    }

    internal fun evaluateDiscoveredScale(
        name: String?,
        serviceUuids: List<UUID>,
        address: String,
        rssi: Int,
        savedTarget: SavedScaleTarget?,
    ): DiscoveredScaleDevice? {
        val supported = savedTarget != null ||
            CultBleConstants.isSupportedDeviceName(name) ||
            CultBleConstants.isSupportedScaleService(serviceUuids)
        if (!supported) return null
        val tier = savedTarget?.tier ?: CultBleConstants.suggestedTierForDiscovery(name, serviceUuids)
        val rawName = name ?: savedTarget?.advertisedName ?: CultBleConstants.consumerModelName(tier)
        val consumerName = CultBleConstants.consumerDiscoveryName(rawName, tier)
        return DiscoveredScaleDevice(
            name = consumerName,
            address = address,
            rssi = rssi,
            suggestedTier = tier,
            rawAdvertisedName = rawName,
        )
    }

    internal fun findPassiveTargetMatch(
        address: String,
        name: String?,
        serviceUuids: List<UUID>,
        passiveTargets: Map<String, SavedScaleTarget>,
    ): SavedScaleTarget? {
        if (passiveTargets.isEmpty()) return null
        passiveTargets[address.uppercase()]?.let { return it }
        return passiveTargets.values.firstOrNull { saved ->
            val nameMatches = name != null && name.equals(saved.advertisedName, ignoreCase = true)
            val serviceSupportedName = CultBleConstants.isSupportedDeviceName(name) &&
                CultBleConstants.isSupportedScaleService(serviceUuids)
            nameMatches || serviceSupportedName
        }
    }

    private val centralCallback: BluetoothCentralManagerCallback = object : BluetoothCentralManagerCallback() {
        override fun onDiscovered(peripheral: BluetoothPeripheral, scanResult: ScanResult) {
            val name = safePeripheralName(peripheral, scanResult)
            val serviceUuids = runCatching {
                scanResult.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
            }.getOrDefault(emptyList())
            val matchedTarget = findPassiveTargetMatch(
                address = peripheral.address,
                name = name,
                serviceUuids = serviceUuids,
                passiveTargets = passiveReconnectTargetMacs,
            )
            val device = evaluateDiscoveredScale(
                name = name,
                serviceUuids = serviceUuids,
                address = peripheral.address,
                rssi = scanResult.rssi,
                savedTarget = matchedTarget,
            ) ?: return

            peripheralCache[peripheral.address] = peripheral
            val existing = discoveredMap[peripheral.address]
            val finalRaw = name ?: existing?.rawAdvertisedName ?: device.rawAdvertisedName
            val finalConsumer = CultBleConstants.consumerDiscoveryName(finalRaw, device.suggestedTier)
            discoveredMap[peripheral.address] = device.copy(name = finalConsumer, rawAdvertisedName = finalRaw)
            val devicesSnapshot = discoveredMap.values.toList()
            _state.update { it.copy(discoveredDevices = devicesSnapshot) }

            if (matchedTarget != null &&
                _state.value.isPassiveAutoConnecting &&
                !isPassiveTargetCoolingDown(peripheral.address, matchedTarget)
            ) {
                passiveReconnectTargetMacs = emptyMap()
                val provider = passiveAnthropometryProvider ?: return
                scope.launch {
                    val anthro = provider()
                    connectToDeviceOnBleLooper(
                        address = peripheral.address,
                        anthropometry = anthro,
                        tier = matchedTarget.tier,
                        fromPassiveAutoReconnect = true,
                    )
                }
            }
        }

        override fun onConnected(peripheral: BluetoothPeripheral) {
            activePeripheral = peripheral
            stateMachine?.let { sm ->
                _state.update { it.copy(session = sm.markConnected()) }
            }
        }

        override fun onConnectionFailed(peripheral: BluetoothPeripheral, status: HciStatus) {
            clearHandshake(peripheral.address)
            _state.update {
                it.copy(
                    session = it.session.copy(
                        phase = WeighInPhase.ERROR,
                        errorMessage = "Could not connect to the scale. Step briefly on the glass and try again.",
                    ),
                )
            }
        }

        override fun onDisconnected(peripheral: BluetoothPeripheral, status: HciStatus) {
            clearHandshake(peripheral.address)
            activePeripheral = null
            settleTimeoutJob?.cancel()
            activeSettleTimerPhase = null
            maxPostLockJob?.cancel()
            dfGraceJob?.cancel()
            val sm = stateMachine
            if (sm != null) {
                val cur = sm.current()
                if (cur.completedReport == null && cur.liveWeightKg != null) {
                    val finalized = if (sm.has8EImpedanceReadyAndAwaitingDf()) {
                        sm.complete8EOnGraceDeadline()
                    } else {
                        sm.confirmEarlySave()
                    }
                    if (finalized.completedReport != null) {
                        recordPostCommitCooldown(finalized.deviceMac.ifBlank { peripheral.address })
                    }
                    _state.update { it.copy(session = finalized) }
                    return
                }
                if (cur.completedReport != null) {
                    recordPostCommitCooldown(cur.deviceMac.ifBlank { peripheral.address })
                    return
                }
            }
            stateMachine = null
            _state.update { it.copy(session = ScaleSessionSnapshot()) }
            armPassiveIfIdleOnBleLooper()
        }

        override fun onScanFailed(scanFailure: ScanFailure) {
            if (_state.value.isPassiveAutoConnecting) {
                _state.update { it.copy(isScanning = false, isPassiveAutoConnecting = false) }
            } else {
                _state.update {
                    it.copy(
                        isScanning = false,
                        isPassiveAutoConnecting = false,
                        session = it.session.copy(
                            phase = WeighInPhase.ERROR,
                            errorMessage = "Scale scan interrupted. Make sure Bluetooth is on and step onto the glass.",
                        ),
                    )
                }
            }
        }
    }

    private fun clearHandshake(address: String) {
        val removed = pendingHandshakes.remove(address.uppercase())
        removed?.fallbackJob?.cancel()
        queuedWriteTimeoutJob?.cancel()
        queuedWriteTimeoutJob = null
    }

    private fun resolveWriteType(characteristic: BluetoothGattCharacteristic?): WriteType {
        val props = characteristic?.properties ?: return WriteType.WITHOUT_RESPONSE
        return if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            WriteType.WITHOUT_RESPONSE
        } else if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
            WriteType.WITH_RESPONSE
        } else {
            WriteType.WITHOUT_RESPONSE
        }
    }

    private fun hasNotifyOrIndicate(ch: BluetoothGattCharacteristic): Boolean =
        (ch.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0

    private val peripheralCallback: BluetoothPeripheralCallback = object : BluetoothPeripheralCallback() {
        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(peripheral: BluetoothPeripheral) {
            runCatching {
                val addrKey = peripheral.address.uppercase()
                val services = runCatching { peripheral.services }.getOrDefault(emptyList())
                if (services.isEmpty() && retriedServiceCacheAddresses.add(addrKey)) {
                    peripheral.clearServicesCache()
                    scope.launch {
                        delay(200L)
                        centralManager?.connect(peripheral, this@CultBleController.peripheralCallback)
                    }
                    return
                }

                val fff0Service = services.firstOrNull { it.uuid == CultBleConstants.SERVICE_SCALE }
                val ffb0Service = services.firstOrNull { it.uuid == CultBleConstants.SERVICE_RUNSTAR_FFB0 }
                val devName = safePeripheralName(peripheral)

                if (fff0Service != null) {
                    val fff4Notify = peripheral.getCharacteristic(CultBleConstants.SERVICE_SCALE, CultBleConstants.CHAR_NOTIFY)
                    val fff1Char = peripheral.getCharacteristic(CultBleConstants.SERVICE_SCALE, CultBleConstants.CHAR_WRITE)
                    val fff2Fallback = peripheral.getCharacteristic(CultBleConstants.SERVICE_SCALE, CultBleConstants.CHAR_CHIPSEA_TX)
                    val isChipsea = CultBleConstants.isChipseaDeviceName(devName) ||
                        ((fff4Notify == null || !hasNotifyOrIndicate(fff4Notify)) && fff1Char != null && hasNotifyOrIndicate(fff1Char))

                    if (isChipsea && fff1Char != null) {
                        scheduleHandshakeAfterCccd(peripheral, HandshakeProtocol.CHIPSEA_CA, expectedNotifyCount = 1)
                        peripheral.observe(fff1Char, true) { bytes ->
                            handleNotification(peripheral, CultBleConstants.CHAR_CHIPSEA_RX_SHORT, bytes)
                        }
                    } else if (fff4Notify != null) {
                        val fff2NotifyChar = fff2Fallback?.takeIf { hasNotifyOrIndicate(it) }
                        scheduleHandshakeAfterCccd(
                            peripheral,
                            HandshakeProtocol.ONEBYONE_FFF0,
                            expectedNotifyCount = if (fff2NotifyChar != null) 2 else 1,
                        )
                        peripheral.observe(fff4Notify, true) { bytes ->
                            handleNotification(peripheral, CultBleConstants.CHAR_NOTIFY_SHORT, bytes)
                        }
                        if (fff2NotifyChar != null) {
                            peripheral.observe(fff2NotifyChar, true) { bytes ->
                                handleNotification(peripheral, CultBleConstants.CHAR_CHIPSEA_TX_SHORT, bytes)
                            }
                        }
                    }
                } else if (ffb0Service != null) {
                    var count = 0
                    val liveChar = peripheral.getCharacteristic(CultBleConstants.SERVICE_RUNSTAR_FFB0, CultBleConstants.CHAR_RUNSTAR_LIVE)
                    val resultChar = peripheral.getCharacteristic(CultBleConstants.SERVICE_RUNSTAR_FFB0, CultBleConstants.CHAR_RUNSTAR_RESULT)
                    if (liveChar != null) count++
                    if (resultChar != null) count++
                    if (count > 0) {
                        scheduleHandshakeAfterCccd(peripheral, HandshakeProtocol.RUNSTAR_FFB0, expectedNotifyCount = count)
                    }
                    liveChar?.let { ch ->
                        peripheral.observe(ch, true) { bytes ->
                            handleNotification(peripheral, CultBleConstants.CHAR_RUNSTAR_LIVE_SHORT, bytes)
                        }
                    }
                    resultChar?.let { ch ->
                        peripheral.observe(ch, true) { bytes ->
                            handleNotification(peripheral, CultBleConstants.CHAR_RUNSTAR_RESULT_SHORT, bytes)
                        }
                    }
                } else {
                    services.forEach { svc ->
                        svc.characteristics.orEmpty().forEach { ch ->
                            if (hasNotifyOrIndicate(ch)) {
                                val shortUuid = ch.uuid.toString().take(8)
                                runCatching {
                                    peripheral.observe(ch, true) { bytes ->
                                        handleNotification(peripheral, shortUuid, bytes)
                                    }
                                }
                            }
                        }
                    }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        session = it.session.copy(
                            phase = WeighInPhase.ERROR,
                            errorMessage = "Scale communication was interrupted before finishing. Please step back on.",
                        ),
                    )
                }
            }
        }

        override fun onNotificationStateUpdate(
            peripheral: BluetoothPeripheral,
            characteristic: BluetoothGattCharacteristic,
            status: GattStatus,
        ) {
            val plan = pendingHandshakes[peripheral.address.uppercase()] ?: return
            if (status == GattStatus.SUCCESS) {
                plan.confirmedNotifyCount += 1
                if (plan.confirmedNotifyCount >= 1) {
                    executePendingHandshakeOnce(peripheral)
                }
            }
        }

        private fun scheduleHandshakeAfterCccd(
            peripheral: BluetoothPeripheral,
            protocol: HandshakeProtocol,
            expectedNotifyCount: Int,
        ) {
            val addrKey = peripheral.address.uppercase()
            clearHandshake(addrKey)
            val plan = PendingHandshake(
                protocol = protocol,
                expectedNotifyCount = expectedNotifyCount,
            )
            plan.fallbackJob = scope.launch {
                delay(CultBleConstants.CCCD_INIT_FALLBACK_DELAY_MS)
                executePendingHandshakeOnce(peripheral)
            }
            pendingHandshakes[addrKey] = plan
        }

        @SuppressLint("MissingPermission")
        private fun executePendingHandshakeOnce(peripheral: BluetoothPeripheral) {
            val plan = pendingHandshakes[peripheral.address.uppercase()] ?: return
            if (plan.executed) return
            plan.executed = true
            plan.fallbackJob?.cancel()
            when (plan.protocol) {
                HandshakeProtocol.ONEBYONE_FFF0 -> writeOneByoneInitCommands(peripheral)
                HandshakeProtocol.CHIPSEA_CA -> writeChipseaInitCommand(peripheral)
                HandshakeProtocol.RUNSTAR_FFB0 -> readBatteryDeferred(peripheral)
            }
        }

        @SuppressLint("MissingPermission")
        private fun readBatteryDeferred(peripheral: BluetoothPeripheral) {
            runCatching {
                peripheral.getCharacteristic(
                    CultBleConstants.SERVICE_BATTERY,
                    CultBleConstants.CHAR_BATTERY_LEVEL,
                )?.let { batteryChar ->
                    peripheral.readCharacteristic(batteryChar) { bytes, status ->
                        if (status == GattStatus.SUCCESS && bytes.isNotEmpty()) {
                            val pct = bytes[0].toInt() and 0xFF
                            stateMachine?.let { sm -> _state.update { it.copy(session = sm.onBatteryRead(pct)) } }
                        }
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        private fun writeQueuedOneByoneCommands(
            peripheral: BluetoothPeripheral,
            writeChar: BluetoothGattCharacteristic,
            commands: List<Pair<ByteArray, WriteType>>,
            index: Int = 0,
            onQueueComplete: () -> Unit,
        ) {
            if (activePeripheral?.address != peripheral.address) {
                queuedWriteTimeoutJob?.cancel()
                return
            }
            if (index >= commands.size) {
                queuedWriteTimeoutJob?.cancel()
                onQueueComplete()
                return
            }
            val (payload, type) = commands[index]
            val advanced = AtomicBoolean(false)
            fun advance() {
                if (!advanced.compareAndSet(false, true)) return
                queuedWriteTimeoutJob?.cancel()
                onBleThread {
                    writeQueuedOneByoneCommands(peripheral, writeChar, commands, index + 1, onQueueComplete)
                }
            }
            queuedWriteTimeoutJob?.cancel()
            queuedWriteTimeoutJob = scope.launch {
                delay(320L)
                advance()
            }
            val initiated = runCatching {
                peripheral.writeCharacteristic(writeChar, payload, type) { _, _ ->
                    advance()
                }
            }.getOrDefault(false)
            if (!initiated) {
                advance()
            }
        }

        @SuppressLint("MissingPermission")
        private fun writeOneByoneInitCommands(peripheral: BluetoothPeripheral) {
            val writeChar = peripheral.getCharacteristic(
                CultBleConstants.SERVICE_SCALE,
                CultBleConstants.CHAR_WRITE,
            ) ?: run {
                readBatteryDeferred(peripheral)
                return
            }
            val writeType = resolveWriteType(writeChar)
            val zdt = Instant.now().atZone(ZoneId.systemDefault())
            val tier = stateMachine?.current()?.detectedTier
            val devName = safePeripheralName(peripheral)
            val anthro = activeAnthropometry

            val queue = ArrayList<Pair<ByteArray, WriteType>>(4)
            queue.add(CultBleConstants.buildModeSetupCommand(unitCode = CultBleConstants.UNIT_KG) to writeType)
            queue.add(
                CultBleConstants.buildRtcSyncCommand(
                    year = zdt.year,
                    month = zdt.monthValue,
                    day = zdt.dayOfMonth,
                    hour = zdt.hour,
                    minute = zdt.minute,
                    second = zdt.second,
                ) to writeType,
            )
            if (anthro != null && (tier == ScaleTier.CULT_PRO_8E || devName?.contains("BODYPOD", ignoreCase = true) == true)) {
                queue.add(
                    CultBleConstants.buildLefuUserProfileCommand(
                        isMale = anthro.sex == BiologicalSex.MALE,
                        activityOrdinal = anthro.activityLevel.ordinal,
                        heightCm = anthro.heightCm.toInt(),
                        ageYears = anthro.ageYears,
                    ) to WriteType.WITH_RESPONSE,
                )
            }
            if (tier == ScaleTier.CULT_BF01_4E || CultBleConstants.isOneByoneOrBf01DeviceName(devName)) {
                queue.add(CultBleConstants.buildRequestHistoryCommand() to writeType)
            }
            writeQueuedOneByoneCommands(
                peripheral = peripheral,
                writeChar = writeChar,
                commands = queue,
            ) {
                readBatteryDeferred(peripheral)
            }
        }

        @SuppressLint("MissingPermission")
        private fun writeChipseaInitCommand(peripheral: BluetoothPeripheral) {
            val txChar = peripheral.getCharacteristic(
                CultBleConstants.SERVICE_SCALE,
                CultBleConstants.CHAR_CHIPSEA_TX,
            ) ?: run {
                readBatteryDeferred(peripheral)
                return
            }
            val anthro = activeAnthropometry ?: run {
                readBatteryDeferred(peripheral)
                return
            }
            val zdt = Instant.now().atZone(ZoneId.systemDefault())
            val payload = CultBleConstants.buildChipseaUserSyncV10(
                userId = 1,
                isMale = anthro.sex == BiologicalSex.MALE,
                ageYears = anthro.ageYears,
                heightCm = anthro.heightCm.toInt(),
                yearTwoDigits = zdt.year % 100,
                month = zdt.monthValue,
                day = zdt.dayOfMonth,
                hour = zdt.hour,
                minute = zdt.minute,
                second = zdt.second,
            )
            peripheral.writeCharacteristic(txChar, payload, resolveWriteType(txChar)) { _, _ ->
                onBleThread { readBatteryDeferred(peripheral) }
            }
        }

        private fun handleNotification(
            peripheral: BluetoothPeripheral,
            charUuid: String,
            bytes: ByteArray,
        ) {
            val sm = stateMachine ?: return
            if (charUuid == CultBleConstants.CHAR_RUNSTAR_LIVE_SHORT ||
                charUuid == CultBleConstants.CHAR_RUNSTAR_RESULT_SHORT
            ) {
                maybeAckRunstarFrame(peripheral, bytes)
            }
            val updated = sm.onRawPacket(charUuid, bytes)
            _state.update { it.copy(session = updated) }

            if (updated.completedReport != null) {
                dfGraceJob?.cancel()
                settleTimeoutJob?.cancel()
                activeSettleTimerPhase = null
                maxPostLockJob?.cancel()
                recordPostCommitCooldown(updated.deviceMac.ifBlank { peripheral.address })
                return
            }

            if (sm.has8EImpedanceReadyAndAwaitingDf()) {
                if (dfGraceJob?.isActive != true) {
                    dfGraceJob = scope.launch {
                        delay(CultBleConstants.DF_GRACE_DEADLINE_MS)
                        maxPostLockJob?.cancel()
                        val completed = sm.complete8EOnGraceDeadline()
                        if (completed.completedReport != null) {
                            recordPostCommitCooldown(completed.deviceMac.ifBlank { peripheral.address })
                        }
                        _state.update { it.copy(session = completed) }
                    }
                }
            } else if (
                updated.phase == WeighInPhase.MEASURING_HEART_RATE ||
                updated.phase == WeighInPhase.MEASURING_BODY_COMPOSITION ||
                updated.phase == WeighInPhase.WEIGHT_ONLY_LOCKED ||
                updated.phase == WeighInPhase.HOLD_HANDLES_BIA
            ) {
                // Keep live GATT communication open across settling, foot repositioning, and Phase 2 HR
                // resetting the inactivity safety timer on every live scale packet until completion or scale power-off.
                settleTimeoutJob?.cancel()
                activeSettleTimerPhase = null
                maxPostLockJob?.cancel()
                maxPostLockJob = scope.launch {
                    delay(CultBleConstants.MAX_POST_LOCK_SESSION_MS)
                    val curPhase = stateMachine?.current()?.phase
                    if (curPhase == WeighInPhase.MEASURING_HEART_RATE ||
                        curPhase == WeighInPhase.MEASURING_BODY_COMPOSITION ||
                        curPhase == WeighInPhase.HOLD_HANDLES_BIA ||
                        curPhase == WeighInPhase.WEIGHT_ONLY_LOCKED
                    ) {
                        confirmEarlySave()
                    }
                }
            } else if (activeSettleTimerPhase != null) {
                settleTimeoutJob?.cancel()
                activeSettleTimerPhase = null
            }
        }

        private fun maybeAckRunstarFrame(peripheral: BluetoothPeripheral, bytes: ByteArray) {
            if (bytes.size != 20) return
            val checksumValid = (bytes[19].toInt() and 0x1F) == CultBleConstants.runstarChecksum(bytes)
            if (!checksumValid) return
            val partFlag = bytes[2].toInt() and 0xFF
            val frameType = bytes[3].toInt() and 0xFF
            val needsAck = partFlag == 0x01 || (partFlag == 0x00 && (frameType == 0xA1 || frameType == 0xA3))
            if (!needsAck) return
            val writeChar = runCatching {
                peripheral.getCharacteristic(
                    CultBleConstants.SERVICE_RUNSTAR_FFB0,
                    CultBleConstants.CHAR_RUNSTAR_WRITE,
                )
            }.getOrNull() ?: return
            val writeType = resolveWriteType(writeChar)
            val seqToAck = bytes[0].toInt() and 0xFF
            runCatching {
                peripheral.writeCharacteristic(
                    writeChar,
                    CultBleConstants.buildRunstarAck(
                        seqToAck = seqToAck,
                        outgoingSeq = runstarOutgoingSeq.getAndIncrement(),
                    ),
                    writeType,
                )
                if (partFlag == 0x00 && frameType == 0xA1) {
                    val anthro = activeAnthropometry
                    if (anthro != null) {
                        peripheral.writeCharacteristic(
                            writeChar,
                            CultBleConstants.buildRunstarUserInfoFrame(
                                outgoingSeq = runstarOutgoingSeq.getAndIncrement(),
                                epochSeconds = System.currentTimeMillis() / 1000L,
                                heightCm = anthro.heightCm.toInt(),
                                ageYears = anthro.ageYears,
                                isMale = anthro.sex == BiologicalSex.MALE,
                            ),
                            writeType,
                        )
                    }
                }
            }
        }
    }
}
