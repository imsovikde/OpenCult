package org.opencult.scale.core.samsunghealth

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencult.scale.core.database.CloudOutboxEnabled
import org.opencult.scale.core.database.OpenCultDatabase
import org.opencult.scale.core.database.PrimaryOwnershipPolicy
import org.opencult.scale.core.healthconnect.HealthConnectGateway

data class IsolationPurgeReport(
    val normalizedPrimaryProfileId: String?,
    val purgedMeasurementIds: Set<String>,
)

/**
 * Startup & primary-ownership reassignment auditor guaranteeing zero orphaned records linger in
 * Google Health Connect or Samsung Health for non-primary, pending-review, or deleted weigh-ins.
 */
@Singleton
class ExternalHealthIsolationAuditor @Inject constructor(
    private val db: OpenCultDatabase,
    private val healthConnectGateway: HealthConnectGateway,
    private val samsungHealthGateway: SamsungHealthGateway,
    @param:CloudOutboxEnabled private val cloudOutboxEnabled: Boolean,
) {
    constructor(
        db: OpenCultDatabase,
        healthConnectGateway: HealthConnectGateway,
        samsungHealthGateway: SamsungHealthGateway,
    ) : this(db, healthConnectGateway, samsungHealthGateway, false)

    suspend fun purgeNonPrimarySyncedRecords(accountId: String? = null): IsolationPurgeReport =
        withContext(Dispatchers.IO) {
            val winner = PrimaryOwnershipPolicy.normalizeIfMultiplePrimaries(
                db = db,
                accountId = accountId,
                enqueueOutbox = cloudOutboxEnabled,
            )
            val activeProfiles = db.householdProfileDao().getActiveProfiles()
                .filter { accountId == null || it.accountId == accountId }
            val primaryIds = activeProfiles
                .groupBy { it.accountId }
                .mapNotNull { (_, members) ->
                    members.singleOrNull { it.isPrimaryHcUser }?.id
                }
                .toSet()

            val hcMeasurementIds = db.healthConnectLedgerDao().getAll()
                .filter { it.syncStatus == "synced" || it.syncStatus == "pending" }
                .map { it.measurementId }
            val shMeasurementIds = db.samsungHealthLedgerDao().getAll()
                .filter { it.syncStatus == "synced" || it.syncStatus == "retry_scheduled" || it.syncStatus == "pending" }
                .map { it.measurementId }

            val candidateIds = (hcMeasurementIds + shMeasurementIds).distinct()
            val purged = linkedSetOf<String>()
            for (mId in candidateIds) {
                val m = db.measurementDao().getById(mId)
                val valid = m != null &&
                    m.deletedAtMs == null &&
                    m.assignmentState == "confirmed" &&
                    m.profileId in primaryIds
                if (!valid) {
                    healthConnectGateway.deleteSyncedRecordsForMeasurement(mId)
                    samsungHealthGateway.deleteSyncedRecordsForMeasurement(mId)
                    purged += mId
                }
            }
            IsolationPurgeReport(
                normalizedPrimaryProfileId = winner?.id ?: primaryIds.firstOrNull(),
                purgedMeasurementIds = purged,
            )
        }
}
