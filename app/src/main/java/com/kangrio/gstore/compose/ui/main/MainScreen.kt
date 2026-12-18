/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.compose.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kangrio.gstore.AuroraApp
import com.kangrio.extensions.requiresObbDir
import com.kangrio.extensions.toast
import com.kangrio.gstore.MainViewModel
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.composable.InsufficientStorageDialog
import com.kangrio.gstore.compose.composable.PermissionUpdateWarningDialog
import com.kangrio.gstore.compose.composable.TopAppBar
import com.kangrio.gstore.compose.composable.TrackerUpdateWarningDialog
import com.kangrio.gstore.compose.composition.LocalNetworkStatus
import com.kangrio.gstore.compose.navigation.Destination
import com.kangrio.gstore.compose.ui.apps.AppsGamesScreen
import com.kangrio.gstore.compose.ui.commons.MoreSheet
import com.kangrio.gstore.compose.ui.commons.NetworkScreen
import com.kangrio.gstore.compose.ui.sheets.AppUpdateSheet
import com.kangrio.gstore.compose.ui.updates.UpdatesScreen
import com.kangrio.gstore.data.model.ExodusTracker
import com.kangrio.gstore.data.model.NetworkStatus
import com.kangrio.gstore.data.model.PermissionType
import com.kangrio.gstore.data.model.StorageRequirement
import com.kangrio.gstore.data.providers.PermissionProvider.Companion.isGranted
import com.kangrio.gstore.data.room.update.Update
import com.kangrio.gstore.patch.ConstantsPatch
import com.kangrio.gstore.patch.compose.composable.WelcomeDialog
import com.kangrio.gstore.patch.compose.ui.main.GMainScreen
import com.kangrio.gstore.patch.compose.ui.playstore.PlayStoreScreen
import com.kangrio.gstore.patch.morphe.MorpheUtils
import com.kangrio.gstore.util.PackageUtil
import com.kangrio.gstore.util.Preferences
import com.kangrio.gstore.util.Preferences.PREFERENCE_UPDATES_WARN_PERMISSIONS
import com.kangrio.gstore.util.Preferences.PREFERENCE_UPDATES_WARN_TRACKERS
import com.kangrio.gstore.util.StorageUtil
import com.kangrio.gstore.viewmodel.all.UpdatesViewModel
import com.kangrio.gstore.viewmodel.notifications.NotificationsViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class MainTab(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int
) {
    APPS(R.string.title_apps, R.drawable.ic_apps),
    GAMES(R.string.title_games, R.drawable.ic_games),
    UPDATES(R.string.title_updates, R.drawable.ic_updates),
    PLAYSTORE(R.string.title_playstore, R.drawable.ic_play_store)
}

@Composable
fun MainScreen(
    initialTab: Int = 0,
    mainViewModel: MainViewModel = hiltViewModel(),
    updatesViewModel: UpdatesViewModel = hiltViewModel(),
    notificationsViewModel: NotificationsViewModel = hiltViewModel(),
    onNavigateTo: (Destination) -> Unit = {}
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val networkStatus = LocalNetworkStatus.current
    val updates by mainViewModel.updateHelper.updates.collectAsStateWithLifecycle(
        initialValue = null
    )
    val updateCount = updates?.size ?: 0
    val notificationCount by notificationsViewModel.unreadCount.collectAsStateWithLifecycle()
    val downloads by updatesViewModel.downloadsList.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialTab.coerceIn(
            0,
            MainTab.entries.size - 1
        )
    ) {
        MainTab.entries.size
    }

    var showMoreSheet by remember { mutableStateOf(false) }
    val warnPermissions = remember {
        Preferences.getBoolean(context, PREFERENCE_UPDATES_WARN_PERMISSIONS, false)
    }
    var appUpdateTarget by remember { mutableStateOf<Update?>(null) }
    var trackerWarning by remember {
        mutableStateOf<Pair<Update, List<ExodusTracker>>?>(null)
    }
    var permissionWarning by remember { mutableStateOf<Update?>(null) }
    var storageWarning by remember { mutableStateOf<StorageRequirement?>(null) }
    val checkingJobs = remember { mutableStateMapOf<String, Job>() }

    val playWebViewHolder = remember { mainViewModel.playWebViewHolder }
    var enabledPlayStore by remember {
        mutableStateOf(Preferences.getBoolean(context, ConstantsPatch.PREFERENCE_ENABLE_PLAY_TAB, false))
    }

    LaunchedEffect(enabledPlayStore) {
        if (!enabledPlayStore) {
            playWebViewHolder.destroy()
        }
    }

    LaunchedEffect(Unit) {
        AuroraApp.scope.launch {
            MorpheUtils.storeLatestPatch(context)
        }
    }

    // A blocked update never produces a download, so the effect below can't clear its marker.
    LaunchedEffect(Unit) {
        updatesViewModel.storageWarning.collect {
            storageWarning = it
            checkingJobs.clear()
        }
    }

    // Once the download a check kicked off actually appears, drop the "checking" marker so the
    // item's in-progress state is driven purely by the download (no flash back to "Update").
    LaunchedEffect(downloads) {
        checkingJobs.keys.toList().forEach { pkg ->
            if (downloads.any { it.packageName == pkg && !it.isFinished }) {
                checkingJobs.remove(pkg)
            }
        }
    }

    fun handleNavigation(destination: Destination) {
        when (destination) {
            is Destination.AppUpdate -> appUpdateTarget = destination.update
            else -> onNavigateTo(destination)
        }
    }

    fun performUpdate(update: Update) {
        if (update.fileList.requiresObbDir() &&
            !isGranted(context, PermissionType.STORAGE_MANAGER)
        ) {
            checkingJobs.remove(update.packageName)
            onNavigateTo(
                Destination.PermissionRationale(setOf(PermissionType.STORAGE_MANAGER))
            )
        } else {
            updatesViewModel.download(update)
        }
    }

    fun checkTrackersThenUpdate(update: Update) {
        if (!Preferences.getBoolean(context, PREFERENCE_UPDATES_WARN_TRACKERS, false)) {
            performUpdate(update)
            return
        }
        checkingJobs[update.packageName] = coroutineScope.launch {
            val installedVc = PackageUtil.getInstalledVersionCode(context, update.packageName)
            val trackers = updatesViewModel.getNewTrackers(update.packageName, installedVc)
            if (trackers.isEmpty()) {
                performUpdate(update)
            } else {
                trackerWarning = update to trackers
            }
        }
    }

    if (networkStatus == NetworkStatus.UNAVAILABLE) {
        NetworkScreen()
        return
    }

    if (showMoreSheet) {
        MoreSheet(
            onDismiss = { showMoreSheet = false },
            onNavigateTo = { destination ->
                showMoreSheet = false
                onNavigateTo(destination)
            }
        )
    }

    appUpdateTarget?.let { app ->
        AppUpdateSheet(
            update = app,
            onDismiss = { appUpdateTarget = null },
            onNavigateTo = { destination ->
                appUpdateTarget = null
                onNavigateTo(destination)
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = stringResource(MainTab.entries[pagerState.currentPage].labelRes),
                showNavigationIcon = false,
                actions = {
                    GMainScreen.MorpheSwitch()
                    IconButton(onClick = { onNavigateTo(Destination.Notifications) }) {
                        BadgedBox(
                            badge = {
                                if (notificationCount > 0) Badge { Text("$notificationCount") }
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_notifications),
                                contentDescription = stringResource(R.string.title_notifications)
                            )
                        }
                    }
                    IconButton(onClick = { onNavigateTo(Destination.Downloads) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download_manager),
                            contentDescription = stringResource(R.string.title_download_manager)
                        )
                    }
                    IconButton(onClick = { showMoreSheet = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings_account),
                            contentDescription = stringResource(R.string.title_more)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (MainTab.entries[pagerState.currentPage] != MainTab.PLAYSTORE) {
                Row {
                    GMainScreen.ExternalApksPatchButton(mainViewModel.appInstaller, onNavigateTo)
                    FloatingActionButton(onClick = { onNavigateTo(Destination.Search()) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_round_search),
                            contentDescription = stringResource(R.string.action_search)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEachIndexed { index, tab ->
                    if (index == MainTab.PLAYSTORE.ordinal && !enabledPlayStore) return@forEachIndexed

                    NavigationBarItem(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            coroutineScope.launch { pagerState.animateScrollToPage(index) }
                        },
                        icon = {
                            if (tab == MainTab.UPDATES && updateCount > 0) {
                                BadgedBox(badge = { Badge { Text("$updateCount") } }) {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = null
                                    )
                                }
                            } else {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = null
                                )
                            }
                        },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
                .fillMaxSize()
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = false,
                beyondViewportPageCount = MainTab.entries.size - 1,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (MainTab.entries[page]) {
                    MainTab.APPS -> AppsGamesScreen(
                        pageType = 0,
                        onNavigateTo = onNavigateTo
                    )
                    MainTab.GAMES -> AppsGamesScreen(
                        pageType = 1,
                        onNavigateTo = ::handleNavigation
                    )
                    MainTab.UPDATES -> {
                        UpdatesScreen(
                            viewModel = updatesViewModel,
                            onNavigateTo = ::handleNavigation,
                            onRequestUpdate = { update ->
                                if (warnPermissions && update.newPermissions.isNotEmpty()) {
                                    permissionWarning = update
                                } else {
                                    checkTrackersThenUpdate(update)
                                }
                            },
                            onRequestUpdateAll = { selectedUpdates ->
                                val needsObb = selectedUpdates.any {
                                    it.fileList.requiresObbDir()
                                }
                                if (needsObb &&
                                    !isGranted(context, PermissionType.STORAGE_MANAGER)
                                ) {
                                    onNavigateTo(
                                        Destination.PermissionRationale(
                                            setOf(PermissionType.STORAGE_MANAGER)
                                        )
                                    )
                                } else {
                                    val (heldBack, toUpdate) = selectedUpdates.partition {
                                        warnPermissions && it.newPermissions.isNotEmpty()
                                    }
                                    if (heldBack.isNotEmpty()) {
                                        context.toast(
                                            resources.getQuantityString(
                                                R.plurals.updates_skipped_new_permissions,
                                                heldBack.size,
                                                heldBack.size
                                            )
                                        )
                                    }
                                    updatesViewModel.downloadAll(toUpdate)
                                }
                            },
                            onCancelUpdate = { packageName ->
                                if (downloads.any {
                                        it.packageName == packageName && !it.isFinished
                                    }
                                ) {
                                    checkingJobs.remove(packageName)
                                    updatesViewModel.cancelDownload(packageName)
                                } else {
                                    checkingJobs.remove(packageName)?.cancel()
                                }
                            },
                            onCancelAll = { updatesViewModel.cancelAll() },
                            checkingPackages = checkingJobs.keys
                        )
                    }
                    MainTab.PLAYSTORE -> {
                        if (page == pagerState.currentPage && enabledPlayStore) {
                            PlayStoreScreen(
                                playWebViewHolder,
                                onNavigateTo = ::handleNavigation
                            )
                        }
                    }
                }
            }
        }
    }

    permissionWarning?.let { update ->
        PermissionUpdateWarningDialog(
            permissions = update.newPermissions,
            onConfirm = {
                permissionWarning = null
                checkTrackersThenUpdate(update)
            },
            onDismiss = { permissionWarning = null }
        )
    }

    trackerWarning?.let { (update, trackers) ->
        TrackerUpdateWarningDialog(
            trackers = trackers,
            onConfirm = {
                val pending = update
                trackerWarning = null
                performUpdate(pending)
            },
            onDismiss = {
                trackerWarning = null
                checkingJobs.remove(update.packageName)
            }
        )
    }

    storageWarning?.let { requirement ->
        InsufficientStorageDialog(
            requirement = requirement,
            onFreeUpSpace = {
                storageWarning = null
                StorageUtil.openFreeUpSpace(context)
            },
            onDismiss = { storageWarning = null }
        )
    }
    WelcomeDialog.Dialog()
}
