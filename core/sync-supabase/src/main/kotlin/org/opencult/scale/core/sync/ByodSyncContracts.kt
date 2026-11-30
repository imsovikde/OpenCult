package org.opencult.scale.core.sync

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Supported user-owned synchronization targets for future Bring-Your-Own-Database (BYOD) setup.
 * Local-first builds ship with [NONE] so zero maintainer cloud storage is ever touched.
 */
enum class ByodBackendKind(val displayName: String) {
    NONE("Local-First Only (Disabled)"),
    SUPABASE("Bring Your Own Supabase"),
    CLOUDFLARE_D1("Bring Your Own Cloudflare D1"),
}

@Serializable
data class ByodEndpointConfig(
    val backendKind: ByodBackendKind = ByodBackendKind.NONE,
    val endpointUrl: String = "",
    val publicClientKey: String = "",
    val turnstileSiteKey: String = "",
    val enabled: Boolean = false,
) {
    val isValidHttpsEndpoint: Boolean
        get() = endpointUrl.startsWith("https://", ignoreCase = true) &&
            publicClientKey.isNotBlank() &&
            enabled &&
            backendKind != ByodBackendKind.NONE
}

/**
 * Pluggable synchronization boundary separating local Room + Health Connect operations from
 * user-owned BYOD cloud backends (`INV-60`).
 */
interface CloudSyncProvider {
    val status: StateFlow<SyncStatusSnapshot>
    val backendKind: ByodBackendKind
    val isCloudSyncActive: Boolean

    fun currentAccountIdOrGuest(): String
    fun enqueueOutboxDrain()
    suspend fun pushPendingOutbox(): Result<Int>
    suspend fun pullRemoteChanges(pageSize: Int = 500): Result<Int>
    suspend fun disconnectAndClearCredentials()
}
