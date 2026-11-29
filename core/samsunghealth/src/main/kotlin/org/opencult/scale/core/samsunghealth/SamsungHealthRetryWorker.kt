package org.opencult.scale.core.samsunghealth

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.PrimaryOwnershipPolicy

/**
 * Exponential-backoff retry worker for transient `ERR_CONNECTION_FAIL` (`9004`..`9007`) failures.
 * Re-verifies strict single-primary ownership BEFORE retrying and purges any stale Samsung Health
 * records if primary ownership changed away while offline (`INV-46`).
 */
@HiltWorker
class SamsungHealthRetryWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val db: OpenCultDatabase,
    private val samsungHealthGateway: SamsungHealthGateway,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val measurementId = inputData.getString(KEY_MEASUREMENT_ID) ?: return Result.failure()
        val expectedProfileId = inputData.getString(KEY_PROFILE_ID) ?: return Result.failure()
        val scaleModelName = inputData.getString(KEY_SCALE_MODEL_NAME) ?: "Cult Smart Scale"

        val measurement = db.measurementDao().getById(measurementId)
        val profile = db.householdProfileDao().getById(expectedProfileId)

        if (measurement == null || profile == null) {
            samsungHealthGateway.deleteSyncedRecordsForMeasurement(measurementId)
            return Result.success()
        }

        PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(db, measurement.accountId)
        val singlePrimary = db.householdProfileDao().getActiveProfiles()
            .filter { it.accountId == measurement.accountId && it.isPrimaryHcUser }
            .singleOrNull()

        val eligible = profile.deletedAtMs == null &&
            profile.isPrimaryHcUser &&
            singlePrimary?.id == profile.id &&
            measurement.profileId == profile.id &&
            measurement.assignmentState == "confirmed" &&
            measurement.deletedAtMs == null

        if (!eligible) {
            samsungHealthGateway.deleteSyncedRecordsForMeasurement(measurementId)
            return Result.success()
        }

        val outcome = samsungHealthGateway.syncMeasurement(
            measurement = measurement,
            profile = profile,
            scaleModelName = scaleModelName,
            retryAttempt = runAttemptCount + 1,
            scheduleRetryOnTransient = false,
        )

        return if (outcome.retryScheduled && runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        const val KEY_MEASUREMENT_ID = "measurement_id"
        const val KEY_PROFILE_ID = "profile_id"
        const val KEY_SCALE_MODEL_NAME = "scale_model_name"
        private const val MAX_RETRIES = 4

        fun enqueue(
            context: Context,
            measurementId: String,
            profileId: String,
            scaleModelName: String,
        ) {
            val data = Data.Builder()
                .putString(KEY_MEASUREMENT_ID, measurementId)
                .putString(KEY_PROFILE_ID, profileId)
                .putString(KEY_SCALE_MODEL_NAME, scaleModelName)
                .build()

            val request = OneTimeWorkRequestBuilder<SamsungHealthRetryWorker>()
                .setInputData(data)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    "sh_retry_$measurementId",
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }
    }
}
