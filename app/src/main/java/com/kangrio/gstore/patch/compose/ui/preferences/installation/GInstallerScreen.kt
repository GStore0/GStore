/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.preferences.installation

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.kangrio.gstore.R
import com.kangrio.gstore.data.model.Installer

object GInstallerScreen {
    var showAdbAuthorizationPrompt by mutableStateOf(false)

    @Composable
    fun AdbAlertDialog(
        onInstallerSelected: (installer: Installer) -> Unit
    ) {
        if (!showAdbAuthorizationPrompt) return

        AlertDialog(
            onDismissRequest = { showAdbAuthorizationPrompt = false },
            title = { Text(stringResource(R.string.adb_installer_auth_title)) },
            text = { Text(stringResource(R.string.adb_installer_auth_help)) },
            confirmButton = {
                TextButton(onClick = {
                    showAdbAuthorizationPrompt = false
                    onInstallerSelected(Installer.ADB)
                }) { Text(stringResource(R.string.action_continue)) }
            },
            dismissButton = {
                TextButton(onClick = { showAdbAuthorizationPrompt = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}