/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.details

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.theme.colorGreen
import com.kangrio.gstore.compose.theme.colorRed
import com.kangrio.gstore.data.event.InstallerEvent

object GAppDetailsScreen {
    @Composable
    fun InstallationStatus(packageName: String) {
        var latestInstallStatus by remember(packageName) {
            mutableStateOf<InstallerEvent?>(null)
        }

        LaunchedEffect(packageName) {
            AuroraApp.events.installerEvent.collect { event ->
                if (event.packageName == packageName) {
                    latestInstallStatus = when (event) {
                        is InstallerEvent.Uninstalled -> null
                        is InstallerEvent.Installing,
                        is InstallerEvent.Installed -> event
                        is InstallerEvent.Failed -> event.takeUnless { it.cancelled }
                        else -> latestInstallStatus
                    }
                }
            }
        }

        Box(
            modifier = Modifier.height(18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            when (latestInstallStatus) {
                is InstallerEvent.Installing -> InstallerStatus(
                    text = stringResource(R.string.status_installing)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.dp
                    )
                }

                is InstallerEvent.Installed -> InstallerStatus(
                    text = stringResource(R.string.installer_status_success),
                    color = colorGreen
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = colorGreen
                    )
                }

                is InstallerEvent.Failed -> InstallerStatus(
                    text = stringResource(R.string.installer_status_failure),
                    color = colorRed
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_cancel),
                        contentDescription = null,
                        tint = colorRed
                    )
                }

                else -> Unit
            }
        }
    }

    @Composable
    private fun InstallerStatus(
        text: String,
        color: Color = MaterialTheme.colorScheme.onSurface,
        icon: @Composable () -> Unit
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = dimensionResource(R.dimen.spacing_medium)
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon()
            Spacer(Modifier.width(dimensionResource(R.dimen.spacing_small)))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = color
            )
        }
    }
}
