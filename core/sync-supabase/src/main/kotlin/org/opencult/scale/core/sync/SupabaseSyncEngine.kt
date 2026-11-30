package org.opencult.scale.core.sync

import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.hilt.work.HiltWorker
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.OpenCultRepository
import org.opencult.scale.core.database.entity.HouseholdProfileEntity
import org.opencult.scale.core.database.entity.MeasurementEntity
import org.opencult.scale.core.database.entity.RawBlePacketEntity
import org.opencult.scale.core.database.entity.ScaleDeviceEntity
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AuthActionOutcome {
    data class SignedIn(val accountId: String, val email: String?) : AuthActionOutcome
    data class VerificationEmailSent(val email: String) : AuthActionOutcome
}

/**
 * Offline-first Supabase Auth + Postgrest + Realtime synchronization engine (`TRD:SYNC`).
 * Owns self-echo `mutation_id` suppression and triggers WorkManager outbox draining.
 */
@Singleton
class SupabaseSyncEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val config: SupabaseConfig,
    private val vault: SecureVault,
    private val db: OpenCultDatabase,
    private val repository: OpenCultRepository,
) : CloudSyncProvider {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var realtimeJob: Job? = null

    private val recentLocalMutationIds: MutableSet<String> = Collections.synchronizedSet(LinkedHashSet())

    private val _status = MutableStateFlow(
        SyncStatusSnapshot(
            backendConfigured = config.isConfigured,
            backendKind = if (config.isConfigured) config.backendKind else ByodBackendKind.NONE,
            byodReady = config.isConfigured,
            lastSyncedAtMs = vault.getLastSyncTimestampMs(),
        ),
    )
    override val status: StateFlow<SyncStatusSnapshot> = _status.asStateFlow()

    override val backendKind: ByodBackendKind
        get() = if (config.isConfigured) config.backendKind else ByodBackendKind.NONE

    override val isCloudSyncActive: Boolean
        get() = config.isConfigured

    internal var testHttpEngine: HttpClientEngine? = null
    internal var autoSyncOnAuth: Boolean = true
    private val pullMutex = Mutex()

    val client: SupabaseClient? by lazy {
        if (!config.isConfigured) return@lazy null
        createSupabaseClient(
            supabaseUrl = config.url,
            supabaseKey = config.anonKey,
        ) {
            httpEngine = testHttpEngine ?: OkHttp.create()
            install(Auth) {
                scheme = "opencult"
                host = "auth"
                sessionManager = vault
                codeVerifierCache = vault
            }
            install(Postgrest)
            install(Realtime)
        }.also { sb ->
            sb.auth.sessionStatus
                .onEach { sessionState ->
                    when (sessionState) {
                        is SessionStatus.Authenticated -> {
                            val uid = sessionState.session.user?.id
                            val mail = sessionState.session.user?.email
                            if (autoSyncOnAuth && !uid.isNullOrBlank()) {
                                repository.bindLocalDataToSignedInAccount(uid)
                                startRealtimeChannelIfNeeded(sb)
                                scope.launch { pullRemoteChanges() }
                            }
                            _status.update {
                                it.copy(
                                    isSignedIn = true,
                                    accountId = uid,
                                    userEmail = mail,
                                    lastError = null,
                                )
                            }
                            if (autoSyncOnAuth) {
                                enqueueOutboxDrain()
                            }
                        }
                        is SessionStatus.NotAuthenticated -> {
                            realtimeJob?.cancel()
                            _status.update {
                                it.copy(
                                    isSignedIn = false,
                                    accountId = null,
                                    userEmail = null,
                                    realtimeConnected = false,
                                )
                            }
                        }
                        else -> Unit
                    }
                }
                .launchIn(scope)
        }
    }

    override fun currentAccountIdOrGuest(): String =
        if (!config.isConfigured) {
            GUEST_ACCOUNT_ID
        } else {
            client?.auth?.currentUserOrNull()?.id ?: _status.value.accountId ?: GUEST_ACCOUNT_ID
        }

    val backendTurnstileSiteKey: String
        get() = config.turnstileSiteKey.trim()

    val isTurnstileRequired: Boolean
        get() = config.turnstileEnabled

    suspend fun signInWithEmail(
        email: String,
        password: String,
        captchaToken: String? = null,
    ): Result<Unit> {
        val emailCheck = EmailSecurityValidator.validateEmailForAuth(email)
        if (emailCheck is EmailValidationResult.Invalid) {
            _status.update { st -> st.copy(lastError = emailCheck.reason) }
            return Result.failure(IllegalArgumentException(emailCheck.reason))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your password."))
        }
        val normalized = (emailCheck as EmailValidationResult.Valid).normalizedEmail
        if (config.turnstileEnabled && captchaToken.isNullOrBlank()) {
            val msg = "Complete the Cloudflare Turnstile check before signing in."
            _status.update { it.copy(lastError = msg) }
            return Result.failure(IllegalStateException(msg))
        }
        return runCatching {
            val sb = client ?: error("Supabase is not configured in BuildConfig")
            sb.auth.signInWith(Email) {
                this.email = normalized
                this.password = password
                if (!captchaToken.isNullOrBlank()) {
                    this.captchaToken = captchaToken
                }
            }
            Unit
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { err ->
                val friendly = EmailSecurityValidator.friendlyAuthErrorMessage(err)
                _status.update { it.copy(lastError = friendly) }
                Result.failure(IllegalStateException(friendly, err))
            },
        )
    }

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        captchaToken: String? = null,
    ): Result<AuthActionOutcome> {
        val emailCheck = EmailSecurityValidator.validateEmailForAuth(email)
        if (emailCheck is EmailValidationResult.Invalid) {
            _status.update { it.copy(lastError = emailCheck.reason) }
            return Result.failure(IllegalArgumentException(emailCheck.reason))
        }
        val passCheck = EmailSecurityValidator.validatePasswordForAuth(password)
        if (passCheck is PasswordValidationResult.Invalid) {
            _status.update { it.copy(lastError = passCheck.reason) }
            return Result.failure(IllegalArgumentException(passCheck.reason))
        }
        val normalized = (emailCheck as EmailValidationResult.Valid).normalizedEmail
        if (config.turnstileEnabled && captchaToken.isNullOrBlank()) {
            val msg = "Complete the Cloudflare Turnstile human check before creating an account."
            _status.update { it.copy(lastError = msg) }
            return Result.failure(IllegalStateException(msg))
        }
        return runCatching {
            val sb = client ?: error("Supabase is not configured in BuildConfig")
            sb.auth.signUpWith(Email, redirectUrl = "opencult://auth/callback") {
                this.email = normalized
                this.password = password
                if (!captchaToken.isNullOrBlank()) {
                    this.captchaToken = captchaToken
                }
            }
            val activeSession = sb.auth.currentSessionOrNull()
            val userId = activeSession?.user?.id
            if (activeSession != null && !userId.isNullOrBlank()) {
                AuthActionOutcome.SignedIn(
                    accountId = userId,
                    email = activeSession.user?.email ?: normalized,
                )
            } else {
                AuthActionOutcome.VerificationEmailSent(normalized)
            }
        }.fold(
            onSuccess = { outcome ->
                _status.update { it.copy(lastError = null) }
                Result.success(outcome)
            },
            onFailure = { err ->
                val friendly = EmailSecurityValidator.friendlyAuthErrorMessage(err)
                _status.update { it.copy(lastError = friendly) }
                Result.failure(IllegalStateException(friendly, err))
            },
        )
    }

    suspend fun verifyEmailSignupOtp(email: String, code: String): Result<Unit> {
        val emailCheck = EmailSecurityValidator.validateEmailForAuth(email)
        if (emailCheck is EmailValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(emailCheck.reason))
        }
        val cleanCode = code.trim().replace(" ", "")
        if (cleanCode.length !in 6..8 || !cleanCode.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("Enter the 6-digit verification code from your email."))
        }
        val normalized = (emailCheck as EmailValidationResult.Valid).normalizedEmail
        return runCatching {
            val sb = client ?: error("Supabase is not configured in BuildConfig")
            sb.auth.verifyEmailOtp(
                type = OtpType.Email.SIGNUP,
                email = normalized,
                token = cleanCode,
            )
            Unit
        }.fold(
            onSuccess = {
                _status.update { it.copy(lastError = null) }
                Result.success(Unit)
            },
            onFailure = { err ->
                val friendly = EmailSecurityValidator.friendlyAuthErrorMessage(err)
                _status.update { it.copy(lastError = friendly) }
                Result.failure(IllegalStateException(friendly, err))
            },
        )
    }

    suspend fun resendSignUpConfirmation(
        email: String,
        captchaToken: String? = null,
    ): Result<Unit> {
        val emailCheck = EmailSecurityValidator.validateEmailForAuth(email)
        if (emailCheck is EmailValidationResult.Invalid) {
            return Result.failure(IllegalArgumentException(emailCheck.reason))
        }
        if (config.turnstileEnabled && captchaToken.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Complete the Cloudflare Turnstile check to resend confirmation."))
        }
        val normalized = (emailCheck as EmailValidationResult.Valid).normalizedEmail
        return runCatching {
            val sb = client ?: error("Supabase is not configured in BuildConfig")
            sb.auth.resendEmail(
                type = OtpType.Email.SIGNUP,
                email = normalized,
                redirectUrl = "opencult://auth/callback",
                captchaToken = captchaToken?.takeIf { it.isNotBlank() },
            )
            Unit
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { err ->
                val friendly = EmailSecurityValidator.friendlyAuthErrorMessage(err)
                _status.update { it.copy(lastError = friendly) }
                Result.failure(IllegalStateException(friendly, err))
            },
        )
    }

    suspend fun signOut() {
        runCatching { client?.auth?.signOut() }
        realtimeJob?.cancel()
        _status.update {
            it.copy(isSignedIn = false, accountId = null, userEmail = null, realtimeConnected = false)
        }
    }

    override suspend fun disconnectAndClearCredentials() {
        signOut()
        vault.clearByodEndpointConfig()
    }

    fun handleIncomingIntent(rawIntent: Intent?) {
        if (!config.isConfigured) return
        val safeIntent = OAuthRedirectSanitizer.sanitizeCallbackIntent(rawIntent) ?: return
        client?.handleDeeplinks(safeIntent)
    }

    override fun enqueueOutboxDrain() {
        if (!config.isConfigured) return
        val req = OneTimeWorkRequestBuilder<OutboxSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "opencult_outbox_drain",
                ExistingWorkPolicy.REPLACE,
                req,
            )
        }
    }

    override suspend fun pushPendingOutbox(): Result<Int> = drainOutboxNow()

    fun recordSelfMutationId(mutationId: String) {
        synchronized(recentLocalMutationIds) {
            if (recentLocalMutationIds.size > 200) {
                val first = recentLocalMutationIds.firstOrNull()
                if (first != null) recentLocalMutationIds.remove(first)
            }
            recentLocalMutationIds.add(mutationId)
        }
    }

    fun isSelfEchoMutation(mutationId: String): Boolean = recentLocalMutationIds.contains(mutationId)

    suspend fun drainOutboxNow(): Result<Int> = runCatching {
        val sb = client ?: return Result.success(0)
        val uid = sb.auth.currentUserOrNull()?.id ?: return Result.success(0)
        _status.update { it.copy(isSyncing = true, lastError = null) }

        val outboxDao = db.syncOutboxDao()
        val batch = outboxDao.getReadyBatch(limit = 50)
        if (batch.isEmpty()) {
            _status.update { it.copy(isSyncing = false) }
            return Result.success(0)
        }

        val succeededIds = mutableListOf<String>()
        for (item in batch) {
            runCatching {
                recordSelfMutationId(item.mutationId)
                when (item.entityType) {
                    "profile" -> {
                        val entity = db.householdProfileDao().getById(item.entityId) ?: return@runCatching
                        sb.from("household_profiles").upsert(
                            HouseholdProfileDto(
                                id = entity.id,
                                accountId = uid,
                                displayName = entity.displayName,
                                avatarColor = entity.avatarColor,
                                biologicalSex = entity.biologicalSex,
                                birthDate = entity.birthDate,
                                heightCm = entity.heightCm,
                                activityLevel = entity.activityLevel,
                                athleteMode = entity.athleteMode,
                                autoMatchWindowKg = entity.autoMatchWindowKg,
                                targetWeightKg = entity.targetWeightKg,
                                targetBodyFatPct = entity.targetBodyFatPct,
                                isPrimaryHcUser = entity.isPrimaryHcUser,
                                sortOrder = entity.sortOrder,
                                createdAt = Instant.ofEpochMilli(entity.createdAtMs).toString(),
                                updatedAt = Instant.ofEpochMilli(entity.updatedAtMs).toString(),
                                deletedAt = entity.deletedAtMs?.let { Instant.ofEpochMilli(it).toString() },
                            ),
                        )
                    }
                    "device" -> {
                        val dev = db.scaleDeviceDao().getById(item.entityId)
                            ?: return@runCatching
                        sb.from("scale_devices").upsert(
                            ScaleDeviceDto(
                                id = dev.id,
                                accountId = uid,
                                bleMacOrId = dev.bleMacOrId,
                                advertisedName = dev.advertisedName,
                                modelTier = dev.modelTier,
                                electrodeCount = dev.electrodeCount,
                                firmwareNotes = dev.firmwareNotes,
                                lastBatteryPct = dev.lastBatteryPct,
                                lastSeenAt = dev.lastSeenAtMs?.let { Instant.ofEpochMilli(it).toString() },
                                createdAt = Instant.ofEpochMilli(dev.createdAtMs).toString(),
                                updatedAt = Instant.ofEpochMilli(dev.updatedAtMs).toString(),
                                deletedAt = dev.deletedAtMs?.let { Instant.ofEpochMilli(it).toString() },
                            ),
                        )
                    }
                    "measurement" -> {
                        val m = db.measurementDao().getById(item.entityId) ?: return@runCatching
                        val mJson: JsonElement = json.parseToJsonElement(m.metricsJson)
                        val pJson: JsonElement = json.parseToJsonElement(m.provenanceJson)
                        sb.from("measurements").upsert(
                            MeasurementDto(
                                id = m.id,
                                accountId = uid,
                                profileId = m.profileId,
                                scaleDeviceId = m.scaleDeviceId,
                                measuredAt = Instant.ofEpochMilli(m.measuredAtMs).toString(),
                                source = m.source,
                                assignmentState = m.assignmentState,
                                weightKg = m.weightKg,
                                heartRateBpm = m.heartRateBpm,
                                impedance50KhzOhm = m.impedance50KhzOhm,
                                impedanceHighOhm = m.impedanceHighOhm,
                                metricsJson = mJson,
                                provenanceJson = pJson,
                                notes = m.notes,
                                mutationId = m.mutationId,
                                createdAt = Instant.ofEpochMilli(m.createdAtMs).toString(),
                                updatedAt = Instant.ofEpochMilli(m.updatedAtMs).toString(),
                                deletedAt = m.deletedAtMs?.let { Instant.ofEpochMilli(it).toString() },
                            ),
                        )
                    }
                    "raw_packet" -> {
                        val target = db.rawBlePacketDao().getById(item.entityId)
                        if (target != null) {
                            val imps = runCatching {
                                json.decodeFromString<List<Double>>(target.decodedImpedancesJson)
                            }.getOrDefault(emptyList())
                            sb.from("raw_ble_packets").upsert(
                                RawBlePacketDto(
                                    id = target.id,
                                    accountId = uid,
                                    measurementId = target.measurementId,
                                    seqNo = target.seqNo,
                                    characteristicUuid = target.characteristicUuid,
                                    packetTypeHex = target.packetTypeHex,
                                    payloadHex = target.payloadHex,
                                    checksumValid = target.checksumValid,
                                    decodedImpedancesOhm = imps,
                                    capturedAt = Instant.ofEpochMilli(target.capturedAtMs).toString(),
                                ),
                            )
                        }
                    }
                }
                succeededIds += item.id
            }.onFailure { err ->
                outboxDao.markFailed(
                    id = item.id,
                    error = err.message ?: "Sync failed",
                    nextAttemptMs = System.currentTimeMillis() + 30_000L,
                )
                _status.update { it.copy(lastError = err.message) }
            }
        }
        if (succeededIds.isNotEmpty()) {
            outboxDao.deleteByIds(succeededIds)
            val now = System.currentTimeMillis()
            vault.setLastSyncTimestampMs(now)
            _status.update { it.copy(lastSyncedAtMs = now) }
        }
        _status.update { it.copy(isSyncing = false) }
        succeededIds.size
    }.onFailure { err ->
        _status.update { it.copy(isSyncing = false, lastError = err.message) }
    }

    private fun startRealtimeChannelIfNeeded(sb: SupabaseClient) {
        if (realtimeJob?.isActive == true) return
        realtimeJob = scope.launch {
            runCatching {
                val chan = sb.realtime.channel("opencult_measurements")
                val changes = chan.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "measurements"
                }
                changes.onEach { action ->
                    when (action) {
                        is PostgresAction.Insert -> applyRemoteRecordJson(action.record)
                        is PostgresAction.Update -> applyRemoteRecordJson(action.record)
                        is PostgresAction.Delete -> {
                            val id = action.oldRecord["id"]?.toString()?.trim('"') ?: return@onEach
                            db.measurementDao().softDelete(id, "remote-del", System.currentTimeMillis())
                        }
                        else -> Unit
                    }
                }.launchIn(this)
                chan.subscribe()
                _status.update { it.copy(realtimeConnected = true) }
            }.onFailure { err ->
                _status.update { it.copy(realtimeConnected = false, lastError = err.message) }
            }
        }
    }

    private suspend inline fun <reified T> fetchAllPaginated(
        sb: SupabaseClient,
        table: String,
        orderColumn: String,
        pageSize: Int = PULL_PAGE_SIZE,
    ): List<T> {
        val collected = mutableListOf<T>()
        var offset = 0L
        while (true) {
            val page = sb.from(table).select {
                order(orderColumn, Order.ASCENDING)
                order("id", Order.ASCENDING)
                range(offset, offset + pageSize - 1L)
            }.decodeList<T>()
            collected += page
            if (page.size < pageSize) break
            offset += pageSize
        }
        return collected
    }

    override suspend fun pullRemoteChanges(pageSize: Int): Result<Int> = pullMutex.withLock {
        runCatching {
            val sb = client ?: return@withLock Result.success(0)
            sb.auth.currentUserOrNull()?.id ?: return@withLock Result.success(0)
            var applied = 0

        val remoteProfiles = fetchAllPaginated<HouseholdProfileDto>(
            sb = sb,
            table = "household_profiles",
            orderColumn = "created_at",
            pageSize = pageSize,
        )
        for (dto in remoteProfiles) {
            val updatedAtMs = parseIsoMs(dto.updatedAt)
            val existing = db.householdProfileDao().getById(dto.id)
            if (existing == null || existing.updatedAtMs < updatedAtMs) {
                db.householdProfileDao().upsert(
                    HouseholdProfileEntity(
                        id = dto.id,
                        accountId = dto.accountId,
                        displayName = dto.displayName,
                        avatarColor = dto.avatarColor,
                        biologicalSex = dto.biologicalSex,
                        birthDate = dto.birthDate,
                        heightCm = dto.heightCm,
                        activityLevel = dto.activityLevel,
                        athleteMode = dto.athleteMode,
                        autoMatchWindowKg = dto.autoMatchWindowKg,
                        targetWeightKg = dto.targetWeightKg,
                        targetBodyFatPct = dto.targetBodyFatPct,
                        isPrimaryHcUser = dto.isPrimaryHcUser,
                        sortOrder = dto.sortOrder,
                        createdAtMs = parseIsoMs(dto.createdAt, updatedAtMs),
                        updatedAtMs = updatedAtMs,
                        deletedAtMs = dto.deletedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                    ),
                )
                applied++
            }
        }
        org.opencult.scale.core.database.PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(
            db = db,
            enqueueOutbox = true,
        )

        val remoteDevices = fetchAllPaginated<ScaleDeviceDto>(
            sb = sb,
            table = "scale_devices",
            orderColumn = "created_at",
            pageSize = pageSize,
        )
        for (dto in remoteDevices) {
            val updatedAtMs = parseIsoMs(dto.updatedAt)
            val existing = db.scaleDeviceDao().getById(dto.id)
            if (existing == null || existing.updatedAtMs < updatedAtMs) {
                db.scaleDeviceDao().upsert(
                    ScaleDeviceEntity(
                        id = dto.id,
                        accountId = dto.accountId,
                        bleMacOrId = dto.bleMacOrId,
                        advertisedName = dto.advertisedName,
                        modelTier = dto.modelTier,
                        electrodeCount = dto.electrodeCount,
                        firmwareNotes = dto.firmwareNotes,
                        lastBatteryPct = dto.lastBatteryPct,
                        lastSeenAtMs = dto.lastSeenAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                        createdAtMs = parseIsoMs(dto.createdAt, updatedAtMs),
                        updatedAtMs = updatedAtMs,
                        deletedAtMs = dto.deletedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                    ),
                )
                applied++
            }
        }

        val remoteMeasurements = fetchAllPaginated<MeasurementDto>(
            sb = sb,
            table = "measurements",
            orderColumn = "measured_at",
            pageSize = pageSize,
        )
        for (dto in remoteMeasurements) {
            if (isSelfEchoMutation(dto.mutationId)) continue
            val measuredAtMs = parseIsoMs(dto.measuredAt)
            val updatedAtMs = parseIsoMs(dto.updatedAt, measuredAtMs)
            val existing = db.measurementDao().getById(dto.id)
            if (existing != null && existing.updatedAtMs >= updatedAtMs) continue

            val localDate = Instant.ofEpochMilli(measuredAtMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .toString()
            db.measurementDao().upsert(
                MeasurementEntity(
                    id = dto.id,
                    accountId = dto.accountId,
                    profileId = dto.profileId,
                    scaleDeviceId = dto.scaleDeviceId,
                    measuredAtMs = measuredAtMs,
                    localDate = localDate,
                    source = dto.source,
                    assignmentState = dto.assignmentState,
                    weightKg = dto.weightKg,
                    heartRateBpm = dto.heartRateBpm,
                    impedance50KhzOhm = dto.impedance50KhzOhm,
                    impedanceHighOhm = dto.impedanceHighOhm,
                    metricsJson = dto.metricsJson.toString(),
                    provenanceJson = dto.provenanceJson.toString(),
                    notes = dto.notes,
                    mutationId = dto.mutationId,
                    createdAtMs = parseIsoMs(dto.createdAt, measuredAtMs),
                    updatedAtMs = updatedAtMs,
                    deletedAtMs = dto.deletedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                ),
            )
            applied++
        }

        val remotePackets = fetchAllPaginated<RawBlePacketDto>(
            sb = sb,
            table = "raw_ble_packets",
            orderColumn = "captured_at",
            pageSize = pageSize,
        )
        if (remotePackets.isNotEmpty()) {
            val packetEntities = remotePackets.map { dto ->
                RawBlePacketEntity(
                    id = dto.id,
                    accountId = dto.accountId,
                    measurementId = dto.measurementId,
                    seqNo = dto.seqNo,
                    characteristicUuid = dto.characteristicUuid,
                    packetTypeHex = dto.packetTypeHex,
                    payloadHex = dto.payloadHex,
                    checksumValid = dto.checksumValid,
                    decodedImpedancesJson = json.encodeToString(dto.decodedImpedancesOhm),
                    capturedAtMs = parseIsoMs(dto.capturedAt),
                )
            }
            db.rawBlePacketDao().insertAll(packetEntities)
        }

        val now = System.currentTimeMillis()
        vault.setLastSyncTimestampMs(now)
        _status.update { it.copy(lastSyncedAtMs = now, lastError = null) }
        applied
    }.onFailure { err ->
        _status.update { it.copy(lastError = err.message) }
    }
    }

    internal suspend fun applyRemoteRecordJson(recordJson: kotlinx.serialization.json.JsonObject) {
        val dto = runCatching {
            json.decodeFromJsonElement(MeasurementDto.serializer(), recordJson)
        }.getOrNull() ?: return
        if (isSelfEchoMutation(dto.mutationId)) return

        val measuredAtMs = parseIsoMs(dto.measuredAt)
        val updatedAtMs = parseIsoMs(dto.updatedAt, measuredAtMs)
        val existing = db.measurementDao().getById(dto.id)
        if (existing != null && existing.updatedAtMs >= updatedAtMs) return

        val localDate = Instant.ofEpochMilli(measuredAtMs)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()

        db.measurementDao().upsert(
            MeasurementEntity(
                id = dto.id,
                accountId = dto.accountId,
                profileId = dto.profileId,
                scaleDeviceId = dto.scaleDeviceId,
                measuredAtMs = measuredAtMs,
                localDate = localDate,
                source = dto.source,
                assignmentState = dto.assignmentState,
                weightKg = dto.weightKg,
                heartRateBpm = dto.heartRateBpm,
                impedance50KhzOhm = dto.impedance50KhzOhm,
                impedanceHighOhm = dto.impedanceHighOhm,
                metricsJson = dto.metricsJson.toString(),
                provenanceJson = dto.provenanceJson.toString(),
                notes = dto.notes,
                mutationId = dto.mutationId,
                createdAtMs = parseIsoMs(dto.createdAt, measuredAtMs),
                updatedAtMs = updatedAtMs,
                deletedAtMs = dto.deletedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            ),
        )
    }

    private fun parseIsoMs(iso: String, fallback: Long = System.currentTimeMillis()): Long =
        runCatching { Instant.parse(iso).toEpochMilli() }.getOrElse { fallback }

    companion object {
        const val GUEST_ACCOUNT_ID = "local-guest"
        const val PULL_PAGE_SIZE = 500
    }
}

@HiltWorker
class OutboxSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val syncEngine: SupabaseSyncEngine,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val outcome = syncEngine.drainOutboxNow()
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }
}
