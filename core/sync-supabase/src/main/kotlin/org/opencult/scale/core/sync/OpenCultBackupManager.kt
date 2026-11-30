package org.opencult.scale.core.sync

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencult.scale.core.database.backup.BackupImportMode
import org.opencult.scale.core.database.backup.BackupImportResult
import org.opencult.scale.core.database.backup.BackupInspectionResult
import org.opencult.scale.core.database.backup.BackupSummary
import org.opencult.scale.core.database.backup.OpenCultBackupEngine
import org.opencult.scale.core.database.backup.OpenCultFullBackupV2
import org.opencult.scale.core.samsunghealth.ExternalHealthIsolationAuditor
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface BackupRestoreUiState {
    object Idle : BackupRestoreUiState
    data class NeedsPassphrase(
        val rawEnvelopeText: String,
        val fileName: String?,
        val errorMessage: String? = null,
    ) : BackupRestoreUiState

    data class ReadyPreview(
        val summary: BackupSummary,
        val bundle: OpenCultFullBackupV2,
        val isEncrypted: Boolean,
        val isLegacyV1: Boolean,
        val fileName: String?,
    ) : BackupRestoreUiState

    data class Error(val message: String) : BackupRestoreUiState
}

@Singleton
class OpenCultBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupEngine: OpenCultBackupEngine,
    private val vault: SecureVault,
    private val activeMemberSession: ActiveMemberSession,
    private val cloudSyncProvider: CloudSyncProvider,
    private val externalHealthIsolationAuditor: ExternalHealthIsolationAuditor,
) {
    suspend fun exportEncryptedToUri(
        uri: Uri,
        appVersion: String,
        passphrase: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = backupEngine.exportEncryptedBackupText(
                appVersion = appVersion,
                preferences = vault.exportPortablePreferences(),
                passphrase = passphrase,
            )
            writeTextToUri(uri, payload)
            resolveDisplayName(uri) ?: "Encrypted OpenCult Backup"
        }
    }

    suspend fun exportPlainJsonToUri(
        uri: Uri,
        appVersion: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = backupEngine.exportPlainBackupText(
                appVersion = appVersion,
                preferences = vault.exportPortablePreferences(),
            )
            writeTextToUri(uri, payload)
            resolveDisplayName(uri) ?: "Plain OpenCult Backup"
        }
    }

    suspend fun exportCsvToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val csv = backupEngine.exportMeasurementsCsv()
            writeTextToUri(uri, csv)
            resolveDisplayName(uri) ?: "OpenCult Spreadsheet"
        }
    }

    suspend fun createShareableEncryptedFile(
        appVersion: String,
        passphrase: String,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = backupEngine.exportEncryptedBackupText(
                appVersion = appVersion,
                preferences = vault.exportPortablePreferences(),
                passphrase = passphrase,
            )
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "opencult-backup-${System.currentTimeMillis()}.opencult")
            file.writeText(payload, Charsets.UTF_8)
            file
        }
    }

    suspend fun createShareablePlainJsonFile(appVersion: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = backupEngine.exportPlainBackupText(
                appVersion = appVersion,
                preferences = vault.exportPortablePreferences(),
            )
            val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "opencult-backup-${System.currentTimeMillis()}.json")
            file.writeText(payload, Charsets.UTF_8)
            file
        }
    }

    suspend fun inspectBackupUri(uri: Uri): BackupRestoreUiState = withContext(Dispatchers.IO) {
        val fileName = resolveDisplayName(uri)
        val rawText = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                require(bytes.size <= MAX_BACKUP_BYTES) {
                    "Backup file exceeds 64 MB safety limit."
                }
                String(bytes, Charsets.UTF_8)
            } ?: error("Unable to open the selected file.")
        }.getOrElse { err ->
            return@withContext BackupRestoreUiState.Error(err.message ?: "Unable to read backup file.")
        }

        when (val inspected = backupEngine.inspectBackupText(rawText)) {
            is BackupInspectionResult.EncryptedRequiresPassphrase ->
                BackupRestoreUiState.NeedsPassphrase(
                    rawEnvelopeText = inspected.rawEnvelopeText,
                    fileName = fileName,
                )
            is BackupInspectionResult.ReadyToImport ->
                BackupRestoreUiState.ReadyPreview(
                    summary = inspected.summary,
                    bundle = inspected.bundle,
                    isEncrypted = inspected.isEncrypted,
                    isLegacyV1 = inspected.isLegacyV1,
                    fileName = fileName,
                )
            is BackupInspectionResult.Invalid ->
                BackupRestoreUiState.Error(inspected.reason)
        }
    }

    suspend fun unlockEncryptedBackup(
        rawEnvelopeText: String,
        passphrase: String,
        fileName: String?,
    ): BackupRestoreUiState = withContext(Dispatchers.IO) {
        when (val result = backupEngine.decryptAndInspectEncryptedBackup(rawEnvelopeText, passphrase)) {
            is BackupInspectionResult.ReadyToImport ->
                BackupRestoreUiState.ReadyPreview(
                    summary = result.summary,
                    bundle = result.bundle,
                    isEncrypted = true,
                    isLegacyV1 = false,
                    fileName = fileName,
                )
            is BackupInspectionResult.Invalid ->
                BackupRestoreUiState.NeedsPassphrase(
                    rawEnvelopeText = rawEnvelopeText,
                    fileName = fileName,
                    errorMessage = result.reason,
                )
            is BackupInspectionResult.EncryptedRequiresPassphrase ->
                BackupRestoreUiState.NeedsPassphrase(
                    rawEnvelopeText = rawEnvelopeText,
                    fileName = fileName,
                )
        }
    }

    suspend fun commitImport(
        bundle: OpenCultFullBackupV2,
        mode: BackupImportMode,
    ): Result<BackupImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val accountId = cloudSyncProvider.currentAccountIdOrGuest()
            val outcome = backupEngine.importBackup(
                bundle = bundle,
                mode = mode,
                targetAccountId = accountId,
            )
            outcome.appliedPreferences?.let { prefs ->
                vault.restorePortablePreferences(
                    prefsRecord = prefs,
                    resolvedActiveProfileId = outcome.resolvedActiveProfileId,
                )
            } ?: outcome.resolvedActiveProfileId?.let { activeId ->
                if (activeMemberSession.activeProfileId.value == null) {
                    vault.setActiveProfileId(activeId)
                }
            }
            activeMemberSession.syncAllFromVault()
            externalHealthIsolationAuditor.purgeNonPrimarySyncedRecords(accountId)
            outcome
        }
    }

    private fun writeTextToUri(uri: Uri, content: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Unable to open output stream for selected file.")
        stream.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.flush()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
    }.getOrNull()

    companion object {
        private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024
    }
}
