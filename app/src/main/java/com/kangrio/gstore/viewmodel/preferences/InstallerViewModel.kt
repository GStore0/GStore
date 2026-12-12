/*
 * SPDX-FileCopyrightText: 2025 The Calyx Institute
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.viewmodel.preferences

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kangrio.extensions.TAG
import com.kangrio.extensions.isMIUI
import com.kangrio.extensions.isMiuiOptimizationDisabled
import com.kangrio.extensions.observeAsStateFlow
import com.kangrio.gstore.R
import com.kangrio.gstore.data.installer.AppInstaller
import com.kangrio.gstore.data.model.Installer
import com.kangrio.gstore.data.model.InstallerInfo
import com.kangrio.gstore.patch.viewmodel.preferences.GInstallerViewModel
import com.kangrio.gstore.util.Preferences
import com.kangrio.gstore.util.Preferences.PREFERENCE_INSTALLER_ID
import com.kangrio.gstore.util.save
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import rikka.sui.Sui

@HiltViewModel
class InstallerViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel(),
    Shizuku.OnBinderReceivedListener,
    Shizuku.OnBinderDeadListener,
    Shizuku.OnRequestPermissionResultListener {

    private val sharedPreferences = Preferences.getPrefs(context)
    private var isShizukuAlive = Sui.isSui()

    /** Set while a Shizuku permission request is outstanding, for [onResumed] to finish. */
    private var awaitingShizukuGrant = false

    private val _error = MutableSharedFlow<String>()
    val error = _error.asSharedFlow()

    private var installerId: Int
        get() = sharedPreferences.getInt(PREFERENCE_INSTALLER_ID, 0)
        set(value) = sharedPreferences.edit { putInt(PREFERENCE_INSTALLER_ID, value) }

    val currentInstaller = sharedPreferences.observeAsStateFlow(
        key = PREFERENCE_INSTALLER_ID,
        scope = viewModelScope,
        initial = AppInstaller.getCurrentInstaller(context).ordinal,
        valueProvider = { installerId }
    )

    private val _availableInstallers = MutableStateFlow<List<InstallerInfo>>(emptyList())
    val availableInstallers = _availableInstallers.asStateFlow()

    init {
        Shizuku.addBinderReceivedListenerSticky(this)
        Shizuku.addBinderDeadListener(this)
        Shizuku.addRequestPermissionResultListener(this)
    }

    private fun refreshInstallers() {
        viewModelScope.launch(Dispatchers.IO) {
            // Root is probed last: it waits on the root manager's prompt for as long as it shows
            _availableInstallers.value =
                AppInstaller.getAvailableInstallersInfo(context, rootAccess = false)
            _availableInstallers.value = AppInstaller.getAvailableInstallersInfo(
                context,
                rootAccess = AppInstaller.hasRootAccess(recheck = true)
            )
        }
    }

    override fun onBinderReceived() {
        isShizukuAlive = true
    }

    override fun onBinderDead() {
        isShizukuAlive = false
    }

    override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
        awaitingShizukuGrant = false
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            save(Installer.SHIZUKU)
        } else {
            viewModelScope.launch {
                Log.e(TAG, "Permission denied for shizuku")
                _error.emit(context.getString(R.string.permissions_denied))
            }
        }
    }

    /**
     * Completes a Shizuku selection waiting on a permission granted since, on return from the
     * manager's screen. Acts only once the permission is held, so a denial does not loop.
     */
    fun onResumed() {
        refreshInstallers()
        if (!awaitingShizukuGrant) return
        if (AppInstaller.hasShizukuPerm(context)) save(Installer.SHIZUKU)
    }

    fun save(installer: Installer) {
        viewModelScope.launch {
            // Error handling for different installers
            when (installer) {
                Installer.SESSION -> {
                    if (isMIUI && !isMiuiOptimizationDisabled) {
                        Log.e(TAG, "Trying to set session installer with MIUI optimizations")
                        _error.emit(context.getString(R.string.device_miui_description))
                        return@launch
                    }
                }

                Installer.ROOT -> {
                    if (!withContext(Dispatchers.IO) { AppInstaller.hasRootAccess() }) {
                        Log.e(TAG, "Trying to set root installer without root access")
                        _error.emit(context.getString(R.string.installer_root_unavailable))
                        return@launch
                    }
                }

                Installer.SERVICE -> {
                    if (!AppInstaller.hasAuroraService(context)) {
                        Log.e(TAG, "Trying to set service installer without companion app")
                        _error.emit(context.getString(R.string.installer_service_unavailable))
                        return@launch
                    }
                }

                Installer.SHIZUKU -> {
                    if (AppInstaller.hasShizukuOrSui(context) && isShizukuAlive) {
                        if (!AppInstaller.hasShizukuPerm(context)) {
                            Log.i(TAG, "Requesting permission for shizuku")
                            awaitingShizukuGrant = true
                            Shizuku.requestPermission(9000)
                            return@launch
                        }
                    } else {
                        Log.e(TAG, "Trying to set shizuku installer without appropriate setup")
                        _error.emit(context.getString(R.string.installer_shizuku_unavailable))
                        return@launch
                    }
                }

                Installer.AM -> {
                    if (!AppInstaller.hasAppManager(context)) {
                        Log.e(TAG, "Trying to set AM installer without companion app")
                        _error.emit(context.getString(R.string.installer_am_unavailable))
                        return@launch
                    }
                }

                Installer.ADB -> {
                    if (!GInstallerViewModel.save(context, _error)) return@launch
                }

                else -> Log.i(TAG, "Trying to set ${installer.name} installer without any checks")
            }

            awaitingShizukuGrant = false
            context.save(PREFERENCE_INSTALLER_ID, installer.ordinal)
        }
    }
}
