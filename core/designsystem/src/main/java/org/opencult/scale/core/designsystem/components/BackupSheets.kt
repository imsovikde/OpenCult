package org.opencult.scale.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import org.opencult.scale.core.designsystem.theme.OpenCultTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenCultPassphraseSheet(
    title: String,
    subtitle: String,
    confirmLabel: String,
    requireConfirmation: Boolean,
    errorText: String? = null,
    busy: Boolean = false,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OpenCultTheme.colors
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val displayedError = localError ?: errorText

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedSurface,
        shape = OpenCultTheme.shapes.sheetSquircle,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = colors.brandCobalt)
                Text(title, style = OpenCultTheme.typography.sectionTitle, color = colors.textPrimary)
            }
            Text(subtitle, style = OpenCultTheme.typography.body, color = colors.textSecondary)

            OpenCultTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    localError = null
                },
                label = "Backup Passphrase",
                placeholder = "At least 6 characters",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                errorText = if (!requireConfirmation) displayedError else null,
                trailingContent = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .openCultMicroPress(role = Role.Button) { visible = !visible },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (visible) "Hide passphrase" else "Show passphrase",
                            tint = colors.textSecondary,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (requireConfirmation) {
                OpenCultTextField(
                    value = confirmPassphrase,
                    onValueChange = {
                        confirmPassphrase = it
                        localError = null
                    },
                    label = "Confirm Passphrase",
                    placeholder = "Re-enter passphrase",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    errorText = displayedError,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenCultSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                OpenCultPrimaryButton(
                    text = if (busy) "Working..." else confirmLabel,
                    enabled = !busy && passphrase.isNotEmpty(),
                    onClick = {
                        if (requireConfirmation && passphrase.length < 6) {
                            localError = "Passphrase must be at least 6 characters."
                            return@OpenCultPrimaryButton
                        }
                        if (requireConfirmation && passphrase != confirmPassphrase) {
                            localError = "Passphrases do not match."
                            return@OpenCultPrimaryButton
                        }
                        onSubmit(passphrase)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenCultRestorePreviewSheet(
    fileName: String?,
    exportedAtIso: String,
    activeProfiles: Int,
    activeDevices: Int,
    activeMeasurements: Int,
    rawPacketCount: Int,
    ledgerRowCount: Int,
    hasPreferences: Boolean,
    isEncrypted: Boolean,
    isLegacyV1: Boolean,
    allowReplaceAll: Boolean,
    busy: Boolean = false,
    onConfirmRestore: (replaceAll: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = OpenCultTheme.colors
    var replaceAll by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedSurface,
        shape = OpenCultTheme.shapes.sheetSquircle,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Restore OpenCult Backup",
                style = OpenCultTheme.typography.sectionTitle,
                color = colors.textPrimary,
            )
            if (!fileName.isNullOrBlank()) {
                Text(
                    text = fileName,
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textMuted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OpenCultStatusChip(
                    label = if (isEncrypted) "Encrypted Backup" else if (isLegacyV1) "Legacy Backup" else "Verified File",
                    containerColor = colors.bentoSageSurface,
                    contentColor = colors.bentoSageMuted,
                )
                if (hasPreferences) {
                    OpenCultStatusChip(label = "Includes App Settings")
                }
            }

            OpenCultBentoCard(modifier = Modifier.fillMaxWidth(), containerColor = colors.subtlePillSurface) {
                Text(
                    text = "Contents Verified",
                    style = OpenCultTheme.typography.buttonLabel,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$activeProfiles household members, $activeDevices paired scales, $activeMeasurements weigh-ins, $rawPacketCount raw sensor frames, and $ledgerRowCount health sync records.",
                    style = OpenCultTheme.typography.body,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Exported: $exportedAtIso",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textMuted,
                )
            }

            if (allowReplaceAll) {
                OpenCultPillSelectorRow(
                    options = persistentListOf(
                        PillOption(false, "Smart Merge"),
                        PillOption(true, "Replace All"),
                    ),
                    selected = replaceAll,
                    onSelect = { replaceAll = it },
                )
                Text(
                    text = if (replaceAll) {
                        "Replaces all current members, scales, and weigh-ins on this phone with the backup snapshot."
                    } else {
                        "Preserves existing members and readings on this phone and safely adds missing items from the backup."
                    },
                    style = OpenCultTheme.typography.microLabel,
                    color = if (replaceAll) colors.coralAlert else colors.textSecondary,
                )
            } else {
                Text(
                    text = "Restores all household members, paired scales, weigh-ins, raw sensor frames, and preferences onto this device.",
                    style = OpenCultTheme.typography.microLabel,
                    color = colors.textSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OpenCultSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                OpenCultPrimaryButton(
                    text = if (busy) "Restoring..." else "Restore Now",
                    enabled = !busy,
                    onClick = { onConfirmRestore(replaceAll) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
