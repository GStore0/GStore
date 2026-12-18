/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.details

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
                        is InstallerEvent.Installing -> null
                        is InstallerEvent.Uninstalled -> null
                        is InstallerEvent.Installed -> event
                        is InstallerEvent.Failed -> event.takeUnless { it.cancelled }
                        else -> latestInstallStatus
                    }
                }
            }
        }

        when (latestInstallStatus) {
            is InstallerEvent.Installed -> Row(
                modifier = Modifier.padding(
                    horizontal = dimensionResource(R.dimen.spacing_medium)
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colorGreen
                )
                Spacer(Modifier.width(dimensionResource(R.dimen.spacing_small)))
                Text(
                    text = stringResource(R.string.installer_status_success),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorGreen
                )
            }

            is InstallerEvent.Failed -> Row(
                modifier = Modifier.padding(
                    horizontal = dimensionResource(R.dimen.spacing_medium)
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_cancel),
                    contentDescription = null,
                    tint = colorRed
                )
                Spacer(Modifier.width(dimensionResource(R.dimen.spacing_small)))
                Text(
                    text = stringResource(R.string.installer_status_failure),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorRed
                )
            }

            else -> Unit
        }
    }
}
