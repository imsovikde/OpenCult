package org.opencult.scale.core.samsunghealth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.data.AggregatedData
import com.samsung.android.sdk.health.data.data.ChangeType
import com.samsung.android.sdk.health.data.data.DataSource
import com.samsung.android.sdk.health.data.data.Field
import com.samsung.android.sdk.health.data.data.HealthDataPoint
import com.samsung.android.sdk.health.data.data.entries.ExerciseSession
import com.samsung.android.sdk.health.data.data.entries.SleepSession
import com.samsung.android.sdk.health.data.device.AccessoryType
import com.samsung.android.sdk.health.data.device.Device
import com.samsung.android.sdk.health.data.device.DeviceGroup
import com.samsung.android.sdk.health.data.error.AuthorizationException
import com.samsung.android.sdk.health.data.error.ErrorCode
import com.samsung.android.sdk.health.data.error.HealthDataException
import com.samsung.android.sdk.health.data.error.InvalidRequestException
import com.samsung.android.sdk.health.data.error.PlatformInternalException
import com.samsung.android.sdk.health.data.error.ResolvablePlatformException
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.AggregateRequest
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.DeviceRegistrationRequest
import com.samsung.android.sdk.health.data.request.IdFilter
import com.samsung.android.sdk.health.data.request.InstantTimeFilter
import com.samsung.android.sdk.health.data.request.LocalDateFilter
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import com.samsung.android.sdk.health.data.request.Ordering
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencult.scale.core.bia.RecoverySleepStageSummary
import org.opencult.scale.core.bia.RecoveryWorkoutSummary

/**
 * Production Samsung Health Data SDK (`com.samsung.android.sdk.health.data:1.1.0`) bridge
 * compiled exclusively when `samsung-health-data-api*.aar` is staged inside `core/samsunghealth/libs/`.
 */
@Singleton
class SdkEnabledPlatformBridge @Inject constructor() : SamsungHealthPlatformBridge {
    override val isSdkBundled: Boolean = true

    override suspend fun checkPlatformAndConsent(context: Context): SamsungHealthBridgeState =
        withContext(Dispatchers.IO) {
            val installedStatus = detectInstalledPlatform(context)
            if (installedStatus != SamsungHealthPlatformStatus.AVAILABLE) {
                return@withContext SamsungHealthBridgeState(
                    sdkBundled = true,
                    platformStatus = installedStatus,
                    consentState = SamsungHealthConsentState.UNAVAILABLE,
                )
            }
            val allScopes = SamsungHealthCapabilityCoordinator.coreConsentScopes +
                SamsungHealthCapabilityCoordinator.optionalConsentScopes
            val sdkPermissions = allScopes.mapNotNull(::toSdkPermission).toSet()

            runSdkCall {
                val store = HealthDataService.getStore(context)
                val grantedSdk = store.getGrantedPermissions(sdkPermissions)
                val grantedStrings = allScopes.filterTo(linkedSetOf()) { scope ->
                    toSdkPermission(scope) in grantedSdk
                }
                val consent = when {
                    grantedStrings.containsAll(SamsungHealthCapabilityCoordinator.coreConsentScopes) ->
                        SamsungHealthConsentState.CONNECTED
                    grantedStrings.containsAll(SamsungHealthCapabilityCoordinator.readOnlyConsentScopes) ->
                        SamsungHealthConsentState.WRITE_APPROVAL_REQUIRED
                    grantedStrings.isNotEmpty() -> SamsungHealthConsentState.PARTIAL_GRANT
                    else -> SamsungHealthConsentState.CONSENT_MISSING
                }
                SamsungHealthBridgeState(
                    sdkBundled = true,
                    platformStatus = SamsungHealthPlatformStatus.AVAILABLE,
                    consentState = consent,
                    grantedPermissions = grantedStrings,
                )
            }.getOrElse { err ->
                val code = (err as? SamsungHealthSdkException)?.errorCode
                val spec = code?.let { SamsungHealthErrorTranslator.translate(it, err.message) }
                val mappedPlatform = when (code) {
                    ErrorCode.ERR_PLATFORM_NOT_INSTALLED -> SamsungHealthPlatformStatus.NOT_INSTALLED
                    ErrorCode.ERR_OLD_VERSION_PLATFORM -> SamsungHealthPlatformStatus.OLD_VERSION
                    ErrorCode.ERR_PLATFORM_DISABLED -> SamsungHealthPlatformStatus.DISABLED
                    ErrorCode.ERR_PLATFORM_NOT_INITIALIZED -> SamsungHealthPlatformStatus.NOT_INITIALIZED
                    else -> SamsungHealthPlatformStatus.AVAILABLE
                }
                SamsungHealthBridgeState(
                    sdkBundled = true,
                    platformStatus = mappedPlatform,
                    consentState = spec?.consentStateOverride ?: SamsungHealthConsentState.UNAVAILABLE,
                    lastErrorCode = code,
                    lastErrorMessage = spec?.consumerSummary ?: err.message,
                )
            }
        }

    override suspend fun requestPermissions(
        activity: Activity,
        permissions: Set<String>,
    ): Result<Set<String>> = runSdkCall {
        val store = HealthDataService.getStore(activity)
        val sdkPerms = permissions.mapNotNull(::toSdkPermission).toSet()
        val grantedSdk = store.requestPermissions(sdkPerms, activity)
        permissions.filterTo(linkedSetOf()) { scope ->
            toSdkPermission(scope) in grantedSdk
        }
    }

    override suspend fun resolvePlatformError(activity: Activity, errorCode: Int): Result<Unit> =
        withContext(Dispatchers.Main) {
            runCatching {
                val store = HealthDataService.getStore(activity)
                val probePerms = SamsungHealthCapabilityCoordinator.coreConsentScopes
                    .mapNotNull(::toSdkPermission)
                    .toSet()
                try {
                    store.getGrantedPermissions(probePerms)
                } catch (resolvable: ResolvablePlatformException) {
                    if (resolvable.hasResolution) {
                        resolvable.resolve(activity)
                    } else {
                        throw SamsungHealthSdkException(
                            errorCode = resolvable.errorCode ?: errorCode,
                            message = resolvable.errorMessage ?: "Samsung Health platform resolution unavailable",
                        )
                    }
                }
                Unit
            }.recoverCatching { err ->
                throw mapSdkException(err, defaultCode = errorCode)
            }
        }

    override suspend fun registerScaleDevice(
        context: Context,
        scaleModelName: String,
        deviceSeed: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runSdkCall {
            val store = HealthDataService.getStore(context)
            val dm = store.getDeviceManager()
            val ownDevices = runCatching { dm.getOwnDevices().deviceList }.getOrDefault(emptyList())
            val existing = ownDevices.firstOrNull { dev ->
                dev.model == scaleModelName || dev.id == deviceSeed
            }
            if (existing?.id != null) {
                return@runSdkCall existing.id
            }
            val device = Device.builder()
                .setId(deviceSeed)
                .setName(scaleModelName)
                .setManufacturer("Cult.fit")
                .setModel(scaleModelName)
                .setDeviceGroup(DeviceGroup.ACCESSORY)
                .setAccessoryType(AccessoryType.WEIGHT_SCALE)
                .build()
            val request = DeviceRegistrationRequest.registerDevice(device, deviceSeed)
            dm.registerDevice(request)
            dm.getOwnDevices().deviceList
                .firstOrNull { dev -> dev.model == scaleModelName || dev.id == deviceSeed }
                ?.id
                ?: deviceSeed
        }
    }

    override suspend fun insertBodyComposition(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runSdkCall {
            val store = HealthDataService.getStore(context)
            val zoneOffset = ZoneId.systemDefault().rules.getOffset(payload.measuredAtInstant)
            val builder = HealthDataPoint.builder()
                .setStartTime(payload.measuredAtInstant)
                .setEndTime(payload.measuredAtInstant)
                .setZoneOffset(zoneOffset)
                .setClientDataId(payload.bodyCompClientId)
                .setClientVersion(1)
            if (!registeredDeviceId.isNullOrBlank()) {
                builder.setDataSource(DataSource.of(context.packageName, registeredDeviceId))
            }

            // Strictly 11 writable BodyCompositionType fields; BODY_MASS_INDEX omitted (server-computed).
            putFloatField(builder, DataType.BodyCompositionType.WEIGHT, payload.weightKg)
            payload.heightCm?.let { putFloatField(builder, DataType.BodyCompositionType.HEIGHT, it) }
            payload.bodyFatPct?.let { putFloatField(builder, DataType.BodyCompositionType.BODY_FAT, it) }
            payload.bodyFatMassKg?.let { putFloatField(builder, DataType.BodyCompositionType.BODY_FAT_MASS, it) }
            payload.fatFreePct?.let { putFloatField(builder, DataType.BodyCompositionType.FAT_FREE, it) }
            payload.fatFreeMassKg?.let { putFloatField(builder, DataType.BodyCompositionType.FAT_FREE_MASS, it) }
            payload.muscleMassPct?.let { putFloatField(builder, DataType.BodyCompositionType.MUSCLE_MASS, it) }
            payload.skeletalMusclePct?.let { putFloatField(builder, DataType.BodyCompositionType.SKELETAL_MUSCLE, it) }
            payload.skeletalMuscleMassKg?.let { putFloatField(builder, DataType.BodyCompositionType.SKELETAL_MUSCLE_MASS, it) }
            payload.totalBodyWaterLiters?.let { putFloatField(builder, DataType.BodyCompositionType.TOTAL_BODY_WATER, it) }
            payload.basalMetabolicRateKcal?.let { putIntField(builder, DataType.BodyCompositionType.BASAL_METABOLIC_RATE, it) }

            val req = DataTypes.BODY_COMPOSITION.insertDataRequestBuilder
                .addData(builder.build())
                .build()
            store.insertData(req)

            resolveInsertedUid(
                store = store,
                clientDataId = payload.bodyCompClientId,
                isHeartRate = false,
            ) ?: payload.bodyCompClientId
        }
    }

    override suspend fun insertHeartRate(
        context: Context,
        payload: SamsungHealthOutboundPayload,
        registeredDeviceId: String?,
    ): Result<String> = withContext(Dispatchers.IO) {
        runSdkCall {
            val bpm = payload.heartRateBpm ?: throw SamsungHealthSdkException(
                ErrorCode.ERR_INVALID_INPUT,
                "Heart rate value absent",
            )
            val store = HealthDataService.getStore(context)
            val zoneOffset = ZoneId.systemDefault().rules.getOffset(payload.measuredAtInstant)
            val builder = HealthDataPoint.builder()
                .setStartTime(payload.measuredAtInstant)
                .setEndTime(payload.measuredAtInstant)
                .setZoneOffset(zoneOffset)
                .setClientDataId(payload.heartRateClientId)
                .setClientVersion(1)
            if (!registeredDeviceId.isNullOrBlank()) {
                builder.setDataSource(DataSource.of(context.packageName, registeredDeviceId))
            }
            putFloatField(builder, DataType.HeartRateType.HEART_RATE, bpm)

            val req = DataTypes.HEART_RATE.insertDataRequestBuilder
                .addData(builder.build())
                .build()
            store.insertData(req)

            resolveInsertedUid(
                store = store,
                clientDataId = payload.heartRateClientId,
                isHeartRate = true,
            ) ?: payload.heartRateClientId
        }
    }

    override suspend fun deleteSyncedRecords(
        context: Context,
        clientDataIds: List<String>,
        shdUids: List<String>,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (clientDataIds.isEmpty() && shdUids.isEmpty()) return@withContext Result.success(Unit)
        runCatching {
            val store = HealthDataService.getStore(context)
            val bcIds = clientDataIds.filter { it.endsWith(":bc") || !it.endsWith(":hr") }
            val hrIds = clientDataIds.filter { it.endsWith(":hr") }
            if (bcIds.isNotEmpty() || shdUids.isNotEmpty()) {
                val filter = IdFilter.builder().apply {
                    bcIds.forEach(::addClientDataId)
                    shdUids.forEach(::addDataUid)
                }.build()
                runCatching {
                    store.deleteData(DataTypes.BODY_COMPOSITION.deleteDataRequestBuilder.setIdFilter(filter).build())
                }
            }
            if (hrIds.isNotEmpty() || shdUids.isNotEmpty()) {
                val filter = IdFilter.builder().apply {
                    hrIds.forEach(::addClientDataId)
                    shdUids.forEach(::addDataUid)
                }.build()
                runCatching {
                    store.deleteData(DataTypes.HEART_RATE.deleteDataRequestBuilder.setIdFilter(filter).build())
                }
            }
            Unit
        }
    }

    override suspend fun readDailyAndRecovery(
        context: Context,
        date: LocalDate,
    ): Result<SamsungHealthDailyRecoveryData> = withContext(Dispatchers.IO) {
        runSdkCall {
            val store = HealthDataService.getStore(context)
            val zone = ZoneId.systemDefault()
            val startOfDayLdt = date.atStartOfDay()
            val endOfDayLdt = date.plusDays(1).atStartOfDay()
            val overnightStartLdt = date.minusDays(1).atTime(18, 0)
            val nowInstant = Instant.now()
            val cutoff48h = nowInstant.minusSeconds(48L * 3600L)

            val granted = store.getGrantedPermissions(
                SamsungHealthCapabilityCoordinator.coreConsentScopes
                    .plus(SamsungHealthCapabilityCoordinator.optionalConsentScopes)
                    .mapNotNull(::toSdkPermission)
                    .toSet(),
            )
            fun isGranted(scope: String): Boolean = toSdkPermission(scope) in granted

            val steps: Long? = if (isGranted(SamsungHealthCapabilityCoordinator.PERM_STEPS_READ)) {
                readTotalSteps(store, startOfDayLdt, endOfDayLdt)
            } else {
                null
            }

            var sleepStartMs: Long? = null
            var sleepEndMs: Long? = null
            var sleepMinutes: Int? = null
            var sleepStages: RecoverySleepStageSummary? = null
            var spo2Pct: Double? = null
            var skinTempDeltaC: Double? = null

            if (isGranted(SamsungHealthCapabilityCoordinator.PERM_SLEEP_READ)) {
                val sleepReq = DataTypes.SLEEP.readDataRequestBuilder
                    .setLocalTimeFilter(LocalTimeFilter.of(overnightStartLdt, endOfDayLdt))
                    .setOrdering(Ordering.DESC)
                    .setLimit(5)
                    .build()
                val sleepPoints = runCatching { store.readData(sleepReq).dataList }.getOrDefault(emptyList())
                val bestPoint = sleepPoints.firstOrNull()
                if (bestPoint != null) {
                    val sessions = (bestPoint.getValue(DataType.SleepType.SESSIONS) as? List<*>)
                        ?.filterIsInstance<SleepSession>()
                        .orEmpty()
                    if (sessions.isNotEmpty()) {
                        sleepStartMs = sessions.minOfOrNull { it.startTime.toEpochMilli() }
                        sleepEndMs = sessions.maxOfOrNull { it.endTime.toEpochMilli() }
                        val totalDurMin = sessions.sumOf { it.duration?.toMinutes()?.toInt() ?: 0 }
                        var deep = 0
                        var rem = 0
                        var light = 0
                        var awake = 0
                        sessions.forEach { sess ->
                            sess.stages.orEmpty().forEach { stage ->
                                val mins = ((stage.endTime.toEpochMilli() - stage.startTime.toEpochMilli()) / 60_000L)
                                    .toInt()
                                    .coerceAtLeast(0)
                                when (stage.stage) {
                                    DataType.SleepType.StageType.DEEP -> deep += mins
                                    DataType.SleepType.StageType.REM -> rem += mins
                                    DataType.SleepType.StageType.LIGHT -> light += mins
                                    DataType.SleepType.StageType.AWAKE -> awake += mins
                                    else -> Unit
                                }
                            }
                        }
                        if (totalDurMin > 0) sleepMinutes = totalDurMin
                        if (deep + rem + light + awake > 0) {
                            sleepStages = RecoverySleepStageSummary(
                                deepMinutes = deep,
                                remMinutes = rem,
                                lightMinutes = light,
                                awakeMinutes = awake,
                            )
                        }
                    } else {
                        val rawDur = bestPoint.getValue(DataType.SleepType.DURATION)
                        sleepMinutes = when (rawDur) {
                            is java.time.Duration -> rawDur.toMinutes().toInt()
                            is Number -> rawDur.toInt()
                            else -> null
                        }
                        sleepStartMs = bestPoint.startTime.toEpochMilli()
                        sleepEndMs = bestPoint.endTime.toEpochMilli()
                    }

                    val sleepUid = bestPoint.uid
                    if (!sleepUid.isNullOrBlank() &&
                        (isGranted(SamsungHealthCapabilityCoordinator.PERM_BLOOD_OXYGEN_READ) ||
                            isGranted(SamsungHealthCapabilityCoordinator.PERM_SKIN_TEMPERATURE_READ))
                    ) {
                        val assocBuilder = DataTypes.SLEEP.associatedReadRequestBuilder
                            .setIdFilter(IdFilter.fromDataUid(sleepUid))
                        if (isGranted(SamsungHealthCapabilityCoordinator.PERM_BLOOD_OXYGEN_READ)) {
                            assocBuilder.addAssociatedDataType(DataType.SleepType.Associates.BLOOD_OXYGEN)
                        }
                        if (isGranted(SamsungHealthCapabilityCoordinator.PERM_SKIN_TEMPERATURE_READ)) {
                            assocBuilder.addAssociatedDataType(DataType.SleepType.Associates.SKIN_TEMPERATURE)
                        }
                        val assoc = runCatching { store.readAssociatedData(assocBuilder.build()).dataList }
                            .getOrDefault(emptyList())
                            .firstOrNull()
                        if (assoc != null) {
                            val spo2Points = runCatching { assoc.getDataPointOf(DataTypes.BLOOD_OXYGEN) }.getOrNull().orEmpty()
                            spo2Pct = spo2Points.mapNotNull { pt ->
                                (pt.getValue(DataType.BloodOxygenType.OXYGEN_SATURATION) as? Number)?.toDouble()
                            }.average().takeIf { !it.isNaN() }
                            val tempPoints = runCatching { assoc.getDataPointOf(DataTypes.SKIN_TEMPERATURE) }.getOrNull().orEmpty()
                            skinTempDeltaC = tempPoints.mapNotNull { pt ->
                                (pt.getValue(DataType.SkinTemperatureType.SKIN_TEMPERATURE) as? Number)?.toDouble()
                            }.lastOrNull()
                        }
                    }
                }
            }

            if (spo2Pct == null && isGranted(SamsungHealthCapabilityCoordinator.PERM_BLOOD_OXYGEN_READ)) {
                val req = DataTypes.BLOOD_OXYGEN.readDataRequestBuilder
                    .setInstantTimeFilter(InstantTimeFilter.of(overnightStartLdt.atZone(zone).toInstant(), nowInstant))
                    .setOrdering(Ordering.DESC)
                    .setLimit(5)
                    .build()
                spo2Pct = runCatching { store.readData(req).dataList }.getOrDefault(emptyList())
                    .mapNotNull { (it.getValue(DataType.BloodOxygenType.OXYGEN_SATURATION) as? Number)?.toDouble() }
                    .firstOrNull()
            }

            val energyScore: Int? = if (isGranted(SamsungHealthCapabilityCoordinator.PERM_ENERGY_SCORE_READ)) {
                val req = DataTypes.ENERGY_SCORE.readDataRequestBuilder
                    .setLocalDateFilter(LocalDateFilter.of(date, date))
                    .setLimit(1)
                    .build()
                runCatching { store.readData(req).dataList }.getOrDefault(emptyList())
                    .firstOrNull()
                    ?.let { (it.getValue(DataType.EnergyScoreType.ENERGY_SCORE) as? Number)?.toInt() }
            } else {
                null
            }

            val hasExerciseAccess = isGranted(SamsungHealthCapabilityCoordinator.PERM_EXERCISE_READ)
            val workoutsLast48h: List<RecoveryWorkoutSummary> = if (hasExerciseAccess) {
                val req = DataTypes.EXERCISE.readDataRequestBuilder
                    .setInstantTimeFilter(InstantTimeFilter.of(cutoff48h, nowInstant))
                    .setOrdering(Ordering.DESC)
                    .setLimit(20)
                    .build()
                runCatching { store.readData(req).dataList }.getOrDefault(emptyList())
                    .flatMap { pt ->
                        val fallbackTitle = pt.getValue(DataType.ExerciseType.CUSTOM_TITLE) as? String
                        val sessions = (pt.getValue(DataType.ExerciseType.SESSIONS) as? List<*>)
                            ?.filterIsInstance<ExerciseSession>()
                            .orEmpty()
                        if (sessions.isNotEmpty()) {
                            sessions.map { s ->
                                val startMs = s.startTime.toEpochMilli()
                                val endMs = s.endTime.toEpochMilli()
                                val categoryName = s.exerciseType?.name
                                    ?.lowercase(Locale.US)
                                    ?.replace('_', ' ')
                                    ?.replaceFirstChar { it.titlecase(Locale.US) }
                                    ?: "Exercise"
                                val durationMin = s.duration?.toMinutes()?.toInt()
                                    ?: ((endMs - startMs) / 60_000L).toInt().coerceAtLeast(1)
                                RecoveryWorkoutSummary(
                                    startEpochMillis = startMs,
                                    endEpochMillis = endMs,
                                    title = s.customTitle ?: fallbackTitle ?: categoryName,
                                    category = categoryName,
                                    durationMinutes = durationMin,
                                )
                            }
                        } else {
                            val startMs = pt.startTime.toEpochMilli()
                            val endMs = pt.endTime.toEpochMilli()
                            val categoryName = (pt.getValue(DataType.ExerciseType.EXERCISE_TYPE) as? DataType.ExerciseType.PredefinedExerciseType)
                                ?.name
                                ?.lowercase(Locale.US)
                                ?.replace('_', ' ')
                                ?.replaceFirstChar { it.titlecase(Locale.US) }
                                ?: "Exercise"
                            listOf(
                                RecoveryWorkoutSummary(
                                    startEpochMillis = startMs,
                                    endEpochMillis = endMs,
                                    title = fallbackTitle ?: categoryName,
                                    category = categoryName,
                                    durationMinutes = ((endMs - startMs) / 60_000L).toInt().coerceAtLeast(1),
                                ),
                            )
                        }
                    }
            } else {
                emptyList()
            }

            val heartRateBpm: Int? = if (isGranted(SamsungHealthCapabilityCoordinator.PERM_HEART_RATE_READ)) {
                val req = DataTypes.HEART_RATE.readDataRequestBuilder
                    .setLocalTimeFilter(LocalTimeFilter.of(startOfDayLdt, endOfDayLdt))
                    .setOrdering(Ordering.DESC)
                    .setLimit(5)
                    .build()
                runCatching { store.readData(req).dataList }.getOrDefault(emptyList())
                    .firstNotNullOfOrNull { (it.getValue(DataType.HeartRateType.HEART_RATE) as? Number)?.toInt() }
            } else {
                null
            }

            val waterMl: Int? = if (isGranted(SamsungHealthCapabilityCoordinator.PERM_WATER_INTAKE_READ)) {
                readTotalWaterMl(store, startOfDayLdt, endOfDayLdt)
            } else {
                null
            }

            var sysMmHg: Int? = null
            var diaMmHg: Int? = null
            if (isGranted(SamsungHealthCapabilityCoordinator.PERM_BLOOD_PRESSURE_READ)) {
                val req = DataTypes.BLOOD_PRESSURE.readDataRequestBuilder
                    .setLocalTimeFilter(LocalTimeFilter.of(overnightStartLdt, endOfDayLdt))
                    .setOrdering(Ordering.DESC)
                    .setLimit(1)
                    .build()
                val bpPoint = runCatching { store.readData(req).dataList }.getOrDefault(emptyList()).firstOrNull()
                if (bpPoint != null) {
                    sysMmHg = (bpPoint.getValue(DataType.BloodPressureType.SYSTOLIC) as? Number)?.toInt()
                    diaMmHg = (bpPoint.getValue(DataType.BloodPressureType.DIASTOLIC) as? Number)?.toInt()
                }
            }

            val floors: Int? = if (isGranted(SamsungHealthCapabilityCoordinator.PERM_FLOORS_CLIMBED_READ)) {
                readTotalFloors(store, startOfDayLdt, endOfDayLdt)
            } else {
                null
            }

            SamsungHealthDailyRecoveryData(
                date = date,
                steps = steps,
                sleepSessionStartMs = sleepStartMs,
                sleepSessionEndMs = sleepEndMs,
                sleepDurationMinutes = sleepMinutes,
                sleepStages = sleepStages,
                spo2Pct = spo2Pct,
                skinTempDeltaC = skinTempDeltaC,
                energyScore = energyScore,
                workoutsLast48h = workoutsLast48h,
                heartRateBpm = heartRateBpm,
                waterIntakeMl = waterMl,
                bloodPressureSystolicMmHg = sysMmHg,
                bloodPressureDiastolicMmHg = diaMmHg,
                floorsClimbed = floors,
                hasWorkoutHistoryAccess = hasExerciseAccess,
            )
        }
    }

    override suspend fun readUserProfile(context: Context): Result<SamsungHealthUserProfileSeed?> =
        withContext(Dispatchers.IO) {
            runSdkCall {
                val store = HealthDataService.getStore(context)
                val req = DataTypes.USER_PROFILE.readDataRequestBuilder.build()
                val pt = store.readData(req).dataList.firstOrNull() ?: return@runSdkCall null
                val heightCm = (pt.getValue(DataType.UserProfileDataType.HEIGHT) as? Number)?.toDouble()
                val genderEnum = pt.getValue(DataType.UserProfileDataType.GENDER) as? DataType.UserProfileDataType.Gender
                val gender = when (genderEnum) {
                    DataType.UserProfileDataType.Gender.GENDER_MALE -> "male"
                    DataType.UserProfileDataType.Gender.GENDER_FEMALE -> "female"
                    else -> null
                }
                val dob = pt.getValue(DataType.UserProfileDataType.DATE_OF_BIRTH)?.toString()
                SamsungHealthUserProfileSeed(
                    heightCm = heightCm,
                    gender = gender,
                    birthDateIso = dob,
                )
            }
        }

    override suspend fun pullBodyCompositionChanges(
        context: Context,
        sinceToken: String?,
        selfPackageName: String,
    ): Result<SamsungHealthChangesBatch<SamsungHealthExternalBodyCompSample>> = withContext(Dispatchers.IO) {
        runSdkCall {
            val store = HealthDataService.getStore(context)
            val builder = DataTypes.BODY_COMPOSITION.changedDataRequestBuilder.setPageSize(100)
            if (!sinceToken.isNullOrBlank()) {
                builder.setPageToken(sinceToken)
            }
            val response = store.readChanges(builder.build())
            val events = response.dataList.mapNotNull { change ->
                when (change.changeType) {
                    ChangeType.UPSERT -> {
                        val pt = change.upsertDataPoint as? HealthDataPoint ?: return@mapNotNull null
                        val weightKg = (pt.getValue(DataType.BodyCompositionType.WEIGHT) as? Number)?.toDouble()
                            ?: return@mapNotNull null
                        val appId = pt.dataSource?.appId
                        if (!appId.isNullOrBlank() && appId.equals(selfPackageName, ignoreCase = true)) {
                            return@mapNotNull null
                        }
                        SamsungHealthChangedEvent.Upsert(
                            SamsungHealthExternalBodyCompSample(
                                uid = pt.uid ?: return@mapNotNull null,
                                clientDataId = pt.clientDataId,
                                sourceAppId = appId,
                                measuredAtMs = pt.startTime.toEpochMilli(),
                                weightKg = weightKg,
                                bodyFatPct = (pt.getValue(DataType.BodyCompositionType.BODY_FAT) as? Number)?.toDouble(),
                                skeletalMuscleMassKg = (pt.getValue(DataType.BodyCompositionType.SKELETAL_MUSCLE_MASS) as? Number)?.toDouble(),
                                totalBodyWaterLiters = (pt.getValue(DataType.BodyCompositionType.TOTAL_BODY_WATER) as? Number)?.toDouble(),
                                bmrKcal = (pt.getValue(DataType.BodyCompositionType.BASAL_METABOLIC_RATE) as? Number)?.toInt(),
                            ),
                        )
                    }
                    ChangeType.DELETE -> {
                        val deletedUid = change.deleteDataUid ?: return@mapNotNull null
                        SamsungHealthChangedEvent.Delete(uid = deletedUid)
                    }
                    else -> null
                }
            }
            SamsungHealthChangesBatch(
                events = events,
                nextPageToken = response.pageToken ?: sinceToken,
            )
        }
    }

    private suspend fun resolveInsertedUid(
        store: HealthDataStore,
        clientDataId: String,
        isHeartRate: Boolean,
    ): String? = runCatching {
        val idFilter = IdFilter.fromClientDataId(clientDataId)
        val req = if (isHeartRate) {
            DataTypes.HEART_RATE.readDataRequestBuilder.setIdFilter(idFilter).setLimit(1).build()
        } else {
            DataTypes.BODY_COMPOSITION.readDataRequestBuilder.setIdFilter(idFilter).setLimit(1).build()
        }
        store.readData(req).dataList.firstOrNull()?.uid
    }.getOrNull()

    private suspend fun readTotalSteps(
        store: HealthDataStore,
        start: LocalDateTime,
        end: LocalDateTime,
    ): Long? = runCatching {
        val builder = DataType.StepsType.TOTAL.requestBuilder as AggregateRequest.LocalTimeBuilder
        val req = builder.setLocalTimeFilter(LocalTimeFilter.of(start, end)).build()
        val list = store.aggregateData(req).dataList
        list.sumOf { (it as? AggregatedData<*>)?.value.let { v -> (v as? Number)?.toLong() ?: 0L } }
            .takeIf { list.isNotEmpty() }
    }.getOrNull()

    private suspend fun readTotalWaterMl(
        store: HealthDataStore,
        start: LocalDateTime,
        end: LocalDateTime,
    ): Int? = runCatching {
        val builder = DataType.WaterIntakeType.TOTAL.requestBuilder as AggregateRequest.DualTimeBuilder
        val req = builder.setLocalTimeFilter(LocalTimeFilter.of(start, end)).build()
        val list = store.aggregateData(req).dataList
        list.sumOf { (it as? AggregatedData<*>)?.value.let { v -> (v as? Number)?.toDouble() ?: 0.0 } }
            .toInt()
            .takeIf { list.isNotEmpty() }
    }.getOrNull()

    private suspend fun readTotalFloors(
        store: HealthDataStore,
        start: LocalDateTime,
        end: LocalDateTime,
    ): Int? = runCatching {
        val builder = DataType.FloorsClimbedType.TOTAL.requestBuilder as AggregateRequest.LocalTimeBuilder
        val req = builder.setLocalTimeFilter(LocalTimeFilter.of(start, end)).build()
        val list = store.aggregateData(req).dataList
        list.sumOf { (it as? AggregatedData<*>)?.value.let { v -> (v as? Number)?.toDouble() ?: 0.0 } }
            .toInt()
            .takeIf { list.isNotEmpty() }
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun putFloatField(
        builder: HealthDataPoint.Builder,
        field: Field<*>,
        value: Float,
    ) {
        builder.addFieldData(field as Field<Float>, value)
    }

    @Suppress("UNCHECKED_CAST")
    private fun putIntField(
        builder: HealthDataPoint.Builder,
        field: Field<*>,
        value: Int,
    ) {
        builder.addFieldData(field as Field<Int>, value)
    }

    private fun toSdkPermission(scope: String): Permission? = when (scope) {
        SamsungHealthCapabilityCoordinator.PERM_BODY_COMPOSITION_READ ->
            Permission.of(DataTypes.BODY_COMPOSITION, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_BODY_COMPOSITION_WRITE ->
            Permission.of(DataTypes.BODY_COMPOSITION, AccessType.WRITE)
        SamsungHealthCapabilityCoordinator.PERM_HEART_RATE_READ ->
            Permission.of(DataTypes.HEART_RATE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_HEART_RATE_WRITE ->
            Permission.of(DataTypes.HEART_RATE, AccessType.WRITE)
        SamsungHealthCapabilityCoordinator.PERM_STEPS_READ ->
            Permission.of(DataTypes.STEPS, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_ACTIVITY_SUMMARY_READ ->
            Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_SLEEP_READ ->
            Permission.of(DataTypes.SLEEP, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_EXERCISE_READ ->
            Permission.of(DataTypes.EXERCISE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_USER_PROFILE_READ ->
            Permission.of(DataTypes.USER_PROFILE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_ENERGY_SCORE_READ ->
            Permission.of(DataTypes.ENERGY_SCORE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_BLOOD_OXYGEN_READ ->
            Permission.of(DataTypes.BLOOD_OXYGEN, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_SKIN_TEMPERATURE_READ ->
            Permission.of(DataTypes.SKIN_TEMPERATURE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_WATER_INTAKE_READ ->
            Permission.of(DataTypes.WATER_INTAKE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_BLOOD_PRESSURE_READ ->
            Permission.of(DataTypes.BLOOD_PRESSURE, AccessType.READ)
        SamsungHealthCapabilityCoordinator.PERM_FLOORS_CLIMBED_READ ->
            Permission.of(DataTypes.FLOORS_CLIMBED, AccessType.READ)
        else -> null
    }

    private inline fun <T> runSdkCall(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (t: Throwable) {
        Result.failure(mapSdkException(t))
    }

    private fun mapSdkException(
        t: Throwable,
        defaultCode: Int = ErrorCode.ERR_INTERNAL_ERROR,
    ): Throwable = when (t) {
        is SamsungHealthSdkException -> t
        is ResolvablePlatformException -> SamsungHealthSdkException(
            errorCode = t.errorCode ?: ErrorCode.ERR_PLATFORM_NOT_INITIALIZED,
            message = t.errorMessage ?: t.message ?: "Samsung Health setup required",
            resolvableHint = if (t.hasResolution) "RESOLVABLE" else null,
        )
        is AuthorizationException -> SamsungHealthSdkException(
            errorCode = t.errorCode ?: ErrorCode.ERR_NO_USER_PERMISSION,
            message = t.errorMessage ?: t.message ?: "Samsung Health permission error",
        )
        is InvalidRequestException -> SamsungHealthSdkException(
            errorCode = t.errorCode ?: ErrorCode.ERR_INVALID_INPUT,
            message = t.errorMessage ?: t.message ?: "Samsung Health request invalid",
        )
        is PlatformInternalException -> SamsungHealthSdkException(
            errorCode = t.errorCode ?: defaultCode,
            message = t.errorMessage ?: t.message ?: "Samsung Health connection error",
        )
        is HealthDataException -> SamsungHealthSdkException(
            errorCode = t.errorCode ?: defaultCode,
            message = t.errorMessage ?: t.message ?: "Samsung Health error",
        )
        else -> SamsungHealthSdkException(
            errorCode = defaultCode,
            message = t.message ?: "Samsung Health error",
        )
    }

    private fun detectInstalledPlatform(context: Context): SamsungHealthPlatformStatus {
        val pm = context.packageManager
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo("com.sec.android.app.shealth", PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo("com.sec.android.app.shealth", 0)
            }
        }.getOrNull() ?: return SamsungHealthPlatformStatus.NOT_INSTALLED

        val appEnabled = info.applicationInfo?.enabled ?: true
        if (!appEnabled) return SamsungHealthPlatformStatus.DISABLED
        val versionCode = info.longVersionCode
        return if (versionCode >= 6_270_000L) {
            SamsungHealthPlatformStatus.AVAILABLE
        } else {
            SamsungHealthPlatformStatus.OLD_VERSION
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SamsungHealthBridgeModule {
    @Binds
    @Singleton
    abstract fun bindSamsungHealthPlatformBridge(
        impl: SdkEnabledPlatformBridge,
    ): SamsungHealthPlatformBridge
}
