/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.main

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.aurora.gplayapi.model.AppFile
import com.kangrio.extensions.toast
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.navigation.Destination
import com.kangrio.gstore.data.event.InstallerEvent
import com.kangrio.gstore.data.installer.AppInstaller
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.data.room.suite.ExternalApk
import com.kangrio.gstore.patch.compose.composable.PatchProgressDialog
import com.kangrio.gstore.patch.extensions.keepReadPermission
import com.kangrio.gstore.patch.extensions.queryDisplayName
import com.kangrio.gstore.patch.util.Patcher
import com.kangrio.gstore.util.NotificationUtil
import com.kangrio.gstore.util.PackageUtil
import com.kangrio.gstore.util.PathUtil
import com.reandroid.apk.ApkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class PickedApkFile(
    val uri: Uri,
    val name: String
)

data class PatchingApp(
    val packageName: String,
    val displayName: String,
    val state: InstallerEvent? = null
)

object GMainScreen {
    private const val RECOMMENDED_FILE_MANAGER_PACKAGE = "ru.zdevs.zarchiver"
    private val SUPPORTED_EXTENSIONS = setOf("apk", "apks", "apkm", "xapk")
    private const val ANY_MIME_TYPE = "*/*"
    private const val ExternalFilePatchDir = "ExternalFilePatch"
    private var isPatching by mutableStateOf(false)
    private var patchingApp by mutableStateOf(PatchingApp("", ""))

    @SuppressLint("LocalContextGetResourceValueCall")
    @Composable
    fun ExternalApksPatchButton(
        appInstaller: AppInstaller,
        onNavigateTo: (Destination) -> Unit
    ) {
        val context = LocalContext.current
        var showInstallFileManager by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            AuroraApp.events.installerEvent.onEach {
                val pkg = it.packageName
                if (pkg != patchingApp.packageName) return@onEach

                when (it) {
                    is InstallerEvent.Installing -> if (patchingApp.state == null) {
                        context.toast(context.getString(R.string.patched_installing, patchingApp.displayName))

                        updatePatchingApp(false, patchingApp.packageName, patchingApp.displayName, InstallerEvent.Installing(pkg))
                    }

                    is InstallerEvent.Installed -> if (patchingApp.state is InstallerEvent.Installing) {
                        context.toast("${patchingApp.displayName} installed")
                        NotificationUtil.notifyInstalled(context, patchingApp.packageName, patchingApp.displayName)

                        updatePatchingApp(false, "", "", null)
                    }

                    is InstallerEvent.Failed -> {
                        context.toast(context.getString(R.string.patch_failed, it.error))
                        NotificationUtil.notifyInstallFailed(context, patchingApp.packageName, patchingApp.displayName, it.error)

                        updatePatchingApp(false, "", "", null)
                    }
                }
            }.launchIn(AuroraApp.scope)
        }

        fun handleResult(uri: Uri?) {
            if (uri == null) return

            context.keepReadPermission(uri)

            val name = context.queryDisplayName(uri) ?: uri.lastPathSegment
            val extension = name?.substringAfterLast('.', "")?.lowercase().orEmpty()

            if (name != null && extension in SUPPORTED_EXTENSIONS) {
                onFileSelected(context, appInstaller, PickedApkFile(uri, name))
            } else {
                context.toast("Unsupported file. Choose an ${SUPPORTED_EXTENSIONS.joinToString(", ")} file")
            }
        }

        val getContentLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri: Uri? ->
            handleResult(uri)
        }

        val openDocumentLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            handleResult(uri)
        }

        fun launchPicker(): Boolean {
            try {
                openDocumentLauncher.launch(arrayOf(ANY_MIME_TYPE))
                return true
            } catch (e: ActivityNotFoundException) {
                try {
                    getContentLauncher.launch(ANY_MIME_TYPE)
                    return true
                } catch (e2: ActivityNotFoundException) {
                    context.toast("No file manager found on this device")
                    return false
                }
            }
        }

        if (isPatching) {
            PatchProgressDialog(patchingApp.packageName, patchingApp.displayName)
        }

        if (showInstallFileManager) {
            AlertDialog(
                onDismissRequest = { showInstallFileManager = false },
                title = {
                    Text(
                        text = stringResource(R.string.file_manager_required)
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.file_manager_message)
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onNavigateTo(Destination.AppDetails(RECOMMENDED_FILE_MANAGER_PACKAGE))
                            showInstallFileManager = false
                        }
                    ) {
                        Text(stringResource(R.string.action_install))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showInstallFileManager = false }
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            )
        }

        FloatingActionButton(
            modifier = Modifier.padding(end = 8.dp),
            onClick = {
                val success = launchPicker()
                showInstallFileManager = !success
                if (success) {
                    context.toast(context.getString(R.string.choose_file_desc, SUPPORTED_EXTENSIONS.joinToString(", ")))
                }
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_apk_install),
                contentDescription = stringResource(R.string.action_choose_file)
            )
        }
    }

    fun updatePatchingApp(patching: Boolean, packageName: String, displayName: String, state: InstallerEvent?) {
        isPatching = patching
        patchingApp = PatchingApp(packageName, displayName, state)
    }

    fun getExternalApk(context: Context, apksFile: List<File>): ExternalApk {
        val base = apksFile.first { file ->
            ApkModule.loadApkFile(file).use { apkModule ->
                isBaseModule(apkModule)
            }
        }

        val packageInfo = PackageUtil.getPackageArchiveInfo(context, base.absolutePath)
            ?: throw IllegalStateException("Unable to get package info for ${base.absolutePath}")

        val appInfo = packageInfo.applicationInfo?.apply {
            sourceDir = base.absolutePath
            publicSourceDir = base.absolutePath
        }

        val versionCode: Long = if (Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }

        val displayName = appInfo?.loadLabel(context.packageManager)?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: packageInfo.packageName

        return ApkModule.loadApkFile(base).use {
            ExternalApk(
                packageName = packageInfo.packageName,
                versionCode = versionCode,
                versionName = packageInfo.versionName ?: "",
                displayName = displayName,
                iconURL = "",
                developerName = "",
                fileList = apksFile.map { file ->
                    AppFile(
                        name = file.name,
                        url = file.absolutePath.toUri().toString(),
                        size = file.length(),
                        type = if (file.absolutePath == base.absolutePath) {
                            AppFile.Type.BASE
                        } else {
                            AppFile.Type.SPLIT
                        }
                    )
                }
            )
        }
    }

    fun isBaseModule(apkModule: ApkModule): Boolean {
        return apkModule.hasAndroidManifest()
                && !apkModule.getAndroidManifest().isSplit()
    }

    fun extractToDownload(context: Context, uri: Uri): List<File> {
        val outDir = File(context.cacheDir, ExternalFilePatchDir).apply { deleteRecursively(); mkdirs() }

        if (isApk(context, uri)) {
            val apkFile = File(outDir, "base.apk")
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open input stream for $uri")
            input.buffered().use { src ->
                apkFile.outputStream().buffered().use { out -> src.copyTo(out) }
            }
            return moveToDownloadDir(context, listOf(apkFile))
        }

        val apkFiles = mutableListOf<File>()

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open input stream for $uri")

        ZipInputStream(input.buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                val isRootApk = !entry.isDirectory &&
                        !name.contains('/') &&
                        !name.contains('\\') &&
                        name.endsWith(".apk", ignoreCase = true)

                if (isRootApk) {
                    val outFile = File(outDir, name)
                    outFile.outputStream().buffered().use { out ->
                        zip.copyTo(out)
                    }
                    apkFiles += outFile
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        if (apkFiles.isEmpty()) {
            Log.w("onFileSelected", "No root .apk entries found in archive")
            throw IllegalStateException("No root .apk entries found in archive")
        }

        return moveToDownloadDir(context, apkFiles)
    }

    private fun isApk(context: Context, uri: Uri): Boolean {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open input stream for $uri")
        ZipInputStream(input.buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == "AndroidManifest.xml") return true
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return false
    }

    private fun moveToDownloadDir(context: Context, apkFiles: List<File>): List<File> {
        val externalApk = getExternalApk(context, apkFiles)
        val appDownloadDir = PathUtil.getAppDownloadDir(
            context,
            externalApk.packageName,
            externalApk.versionCode
        ).apply { deleteRecursively(); mkdirs() }

        return apkFiles.map {
            val out = File(appDownloadDir, it.name)
            it.renameTo(out)
            out
        }
    }

    fun onFileSelected(context: Context, appInstaller: AppInstaller, pickedApkFile: PickedApkFile) {
        val uri = pickedApkFile.uri

        AuroraApp.scope.launch(Dispatchers.IO) {
            context.toast(context.getString(R.string.processing_file))
            try {
                val apkFiles = extractToDownload(context, uri)
                val externalApk = getExternalApk(context, apkFiles)

                updatePatchingApp(true, externalApk.packageName, externalApk.displayName, null)
                Patcher(context, apkFiles).use { patcher ->
                    patcher.startWithReplace()
                }

                val download = Download.fromExternalApk(externalApk)
                appInstaller.getPreferredInstaller(true).install(download)
            } catch (e: Exception) {
                context.toast(context.getString(R.string.patch_failed, e.message))
                Log.e("onFileSelected", "Failed to process selected file", e)
                updatePatchingApp(false, "", "", null)
            }
        }
    }
}