/*
 * SPDX-FileCopyrightText: 2025 The Calyx Institute
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.compose.ui.preferences.installation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewWrapper
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.composable.InstallerListItem
import com.kangrio.gstore.compose.composable.TopAppBar
import com.kangrio.gstore.compose.preview.ThemePreviewProvider
import com.kangrio.gstore.compose.ui.commons.MicroGInstallerPrerequisiteDialog
import com.kangrio.gstore.data.installer.SessionInstaller
import com.kangrio.gstore.data.model.Installer
import com.kangrio.gstore.data.model.InstallerInfo
import com.kangrio.gstore.patch.compose.ui.preferences.installation.GInstallerScreen
import com.kangrio.gstore.viewmodel.preferences.InstallerViewModel

@Composable
fun InstallerScreen(viewModel: InstallerViewModel = hiltViewModel()) {
    val currentInstallerId by viewModel.currentInstaller.collectAsStateWithLifecycle()
    val availableInstallers by viewModel.availableInstallers.collectAsStateWithLifecycle()
    val snackBarHostState = remember { SnackbarHostState() }

    LaunchedEffect(key1 = Unit) {
        viewModel.error.collect { error ->
            snackBarHostState.showSnackbar(message = error)
        }
    }

    // The manager grants in its own screen, and its result callback may never reach us
    LifecycleResumeEffect(Unit) {
        viewModel.onResumed()
        onPauseOrDispose {}
    }

    ScreenContent(
        snackBarHostState = snackBarHostState,
        currentInstaller = Installer.entries[currentInstallerId],
        availableInstallers = availableInstallers,
        onInstallerSelected = { installer -> viewModel.save(installer) }
    )
}

@Composable
private fun ScreenContent(
    snackBarHostState: SnackbarHostState = SnackbarHostState(),
    currentInstaller: Installer = Installer.SESSION,
    availableInstallers: List<InstallerInfo> = emptyList(),
    onInstallerSelected: (installer: Installer) -> Unit = {}
) {
    val snackBarHostState = remember { snackBarHostState }
    var showMicroGPrerequisite by remember { mutableStateOf(false) }

    if (showMicroGPrerequisite) {
        MicroGInstallerPrerequisiteDialog(
            onConfirm = {
                showMicroGPrerequisite = false
                onInstallerSelected(Installer.MICROG)
            },
            onDismiss = { showMicroGPrerequisite = false }
        )
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackBarHostState)
        },
        topBar = {
            TopAppBar(
                title = stringResource(R.string.pref_install_mode_title)
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(vertical = dimensionResource(R.dimen.spacing_medium))
        ) {
            items(items = availableInstallers, key = { i -> i.id }) { installerInfo ->
                InstallerListItem(
                    installerInfo = installerInfo,
                    isSelected = installerInfo.installer == currentInstaller,
                    onClick = {
                        if (installerInfo.installer == Installer.MICROG) {
                            showMicroGPrerequisite = true
                        } else if (installerInfo.installer == Installer.ADB) {
                            GInstallerScreen.showAdbAuthorizationPrompt = true
                        } else {
                            onInstallerSelected(installerInfo.installer)
                        }
                    }
                )
            }
        }
    }

    GInstallerScreen.AdbAlertDialog(
        onInstallerSelected = onInstallerSelected
    )
}

@PreviewWrapper(ThemePreviewProvider::class)
@Preview
@Composable
private fun InstallerScreenPreview() {
    ScreenContent(
        availableInstallers = listOf(SessionInstaller.installerInfo)
    )
}
