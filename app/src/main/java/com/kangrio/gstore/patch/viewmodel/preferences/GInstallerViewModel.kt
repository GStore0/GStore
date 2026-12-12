/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.viewmodel.preferences

import android.content.Context
import android.util.Log
import com.kangrio.extensions.TAG
import com.kangrio.gstore.R
import com.kangrio.gstore.patch.data.installer.AdbInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext

object GInstallerViewModel {
    suspend fun save(context: Context, _error: MutableSharedFlow<String>): Boolean {
        _error.emit("Trying to check ADB authorization")
        val result = withContext(Dispatchers.IO) {
            AdbInstaller.checkAuthorization()
        }
        result.exceptionOrNull()?.let { error ->
            val message = if (generateSequence(error as Throwable?) { it.cause }
                    .any { it is dadb.AdbAuthException }
            ) {
                context.getString(R.string.adb_installer_auth_help)
            } else {
                context.getString(R.string.adb_installer_auth_required)
            }
            Log.e(TAG, "ADB authorization check failed", error)
            _error.emit(message)
            return false
        }
        return true
    }
}