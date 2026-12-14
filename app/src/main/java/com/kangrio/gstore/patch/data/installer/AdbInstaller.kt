/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.data.installer

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.kangrio.extensions.TAG
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.R
import com.kangrio.gstore.data.event.InstallerEvent
import com.kangrio.gstore.data.installer.AppInstaller
import com.kangrio.gstore.data.installer.base.InstallerBase
import com.kangrio.gstore.data.model.Installer
import com.kangrio.gstore.data.model.InstallerInfo
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.util.PackageUtil
import dadb.AdbAuthException
import dadb.Dadb
import dadb.orThrow
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.use
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdbInstaller @Inject constructor(
    @ApplicationContext private val context: Context
) : InstallerBase(context) {

    companion object {
        private const val ADB_HOST = "localhost"
        private const val ADB_PORT = 5555
        private const val ADB_CONNECT_TIMEOUT_MS = 5_000
        private const val ADB_TEST_SOCKET_TIMEOUT_MS = 10_000
        private const val PLAY_PACKAGE_NAME = "com.android.vending"
        private val INSTALL_OPTIONS = arrayOf("-i", PLAY_PACKAGE_NAME, "-r")

        val installerInfo: InstallerInfo
            get() = InstallerInfo(
                id = 7,
                installer = Installer.ADB,
                installerPackageNames = listOf(PLAY_PACKAGE_NAME),
                title = R.string.pref_install_mode_adb,
                subtitle = R.string.adb_installer_subtitle,
                description = R.string.adb_installer_desc
            )


        fun adbEnabled(context: Context): Boolean {
            return Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1
        }

        /** Connect once so Android can request and persist authorization when ADB is selected. */
        fun checkAuthorization(): Result<Unit> = runCatching {
            createConnection(socketTimeout = ADB_TEST_SOCKET_TIMEOUT_MS).use { adb ->
                val response = adb.shell("echo gstore")
                check(response.exitCode == 0 && response.output.trim() == "gstore") {
                    "ADB permission check failed: ${response.output.trim().ifBlank { "shell command failed" }}"
                }

                val disableTimeout = adb.shell("settings put global adb_allowed_connection_time 0")
                check(disableTimeout.exitCode == 0) {
                    "Could not disable ADB authorization timeout: ${disableTimeout.output.trim()}"
                }
                val timeout = adb.shell("settings get global adb_allowed_connection_time")
                check(timeout.exitCode == 0 && timeout.output.trim() == "0") {
                    "ADB authorization timeout is still enabled: ${timeout.output.trim()}"
                }
            }
        }

        fun connectable(): Boolean = runBlocking(Dispatchers.IO) {
            try {
                Socket().use {
                    it.connect(InetSocketAddress(ADB_HOST, ADB_PORT), 2000)
                    true
                }
            } catch (e: IOException) {
                Log.e(TAG, "connectable: ADB connection failed", e)
                false
            }
        }

        private fun createConnection(connectTimeout: Int = ADB_CONNECT_TIMEOUT_MS, socketTimeout: Int = 0): Dadb = Dadb.create(
            ADB_HOST,
            ADB_PORT,
            connectTimeout = connectTimeout,
            socketTimeout = socketTimeout
        )
    }

    override fun install(download: Download) {
        super.install(download)
        if (isAlreadyQueued(download.packageName)) {
            Log.i(TAG, "${download.packageName} already queued")
        } else {
            AuroraApp.scope.launch(Dispatchers.IO) {
                download.sharedLibs.forEach { library ->
                    // Shared library packages cannot be updated.
                    if (!PackageUtil.isSharedLibraryInstalled(
                            context,
                            library.packageName,
                            library.versionCode
                        )
                    ) {
                        if (!installPackage(
                                download,
                                library.packageName,
                                library.versionCode,
                                library.packageName
                            )
                        ) return@launch
                    }
                }
                installPackage(download, download.packageName, download.versionCode)
            }
        }
    }

    private fun installPackage(
        download: Download,
        packageName: String,
        versionCode: Long,
        sharedLibPackageName: String = ""
    ): Boolean {
        val target = sharedLibPackageName.ifBlank { packageName }
        Log.i(TAG, "Received ADB install request for $target")

        val files = runCatching {
            getFiles(download.packageName, versionCode, sharedLibPackageName)
        }
            .getOrElse {
                fail(download.packageName, it.localizedMessage)
                return false
            }
        if (files.isEmpty()) {
            fail(download.packageName, context.getString(R.string.installer_status_failure))
            return false
        }

        AuroraApp.events.send(InstallerEvent.Installing(packageName))
        val result = install(files, target)
        result.onSuccess {
            if (sharedLibPackageName.isBlank()) {
                AppInstaller.recordPlayAttributedInstall(context, download.packageName)
                removeFromInstallQueue(download.packageName)
                onInstallationSuccess()
            }
        }.onFailure { error ->
            val authorizationFailed = generateSequence(error as Throwable?) { it.cause }
                .any { it is AdbAuthException }
            if (authorizationFailed) {
                fail(
                    download.packageName,
                    context.getString(R.string.adb_installer_auth_required),
                    context.getString(R.string.adb_installer_auth_help)
                )
            } else {
                fail(download.packageName, error.localizedMessage, error.stackTraceToString())
            }
        }
        return result.isSuccess
    }

    fun install(files: List<File>, packageName: String): Result<Unit> = runCatching {
        require(files.isNotEmpty()) { "No APK files were found" }
        createConnection().use { adb ->
            val result = if (files.size == 1) {
                adb.install(files.first(), *INSTALL_OPTIONS)
            } else {
                adb.installMultiple(files, *INSTALL_OPTIONS)
            }
            result.orThrow()
        }
    }

    private fun fail(packageName: String, error: String?, extra: String? = null) {
        removeFromInstallQueue(packageName)
        postError(
            packageName,
            error ?: context.getString(R.string.installer_status_failure),
            extra ?: context.getString(R.string.adb_installer_desc)
        )
        Log.e(TAG, "ADB install failed for $packageName: $error")
    }
}