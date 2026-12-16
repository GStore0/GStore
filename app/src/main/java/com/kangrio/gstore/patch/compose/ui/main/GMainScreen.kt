/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.main

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.text.format.Formatter
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import com.aurora.gplayapi.model.AppFile
import com.kangrio.extensions.generateX509Certificate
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
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

data class PatchingApp(
    val packageName: String,
    val displayName: String,
    val state: InstallerEvent? = null
)

private data class PreparedApkFile(
    val apkFiles: List<File>,
    val externalApk: ExternalApk,
    val icon: Bitmap?,
    val signingDetails: List<String>
)

@SuppressLint("LocalContextGetResourceValueCall")
object GMainScreen {
    private const val RECOMMENDED_FILE_MANAGER_PACKAGE = "ru.zdevs.zarchiver"
    private val SUPPORTED_EXTENSIONS = setOf("apk", "apks", "apkm", "xapk")
    private const val ANY_MIME_TYPE = "*/*"
    private const val ExternalFilePatchDir = "ExternalFilePatch"
    private var isPatching by mutableStateOf(false)
    private var patchingApp by mutableStateOf(PatchingApp("", ""))

    @Composable
    fun ExternalApksPatchButton(
        appInstaller: AppInstaller,
        onNavigateTo: (Destination) -> Unit
    ) {
        val context = LocalContext.current
        var showInstallFileManager by remember { mutableStateOf(false) }
        var selectedApk by remember { mutableStateOf<PreparedApkFile?>(null) }
        var selectedApkState by remember { mutableStateOf<String?>(null) }
        var isProcessingFile by remember { mutableStateOf(false) }
        var processingFileState by remember { mutableStateOf("") }
        var processingStage by remember { mutableIntStateOf(1) }
        var processingFileError by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(Unit) {
            AuroraApp.events.installerEvent.collect {
                val pkg = it.packageName
                if (pkg != patchingApp.packageName) return@collect

                when (it) {
                    is InstallerEvent.Installing -> {
                        if (patchingApp.state == null) {
                            context.toast(context.getString(R.string.patched_installing, patchingApp.displayName))
                        }
                        selectedApkState = "Installing${if (it.progress > 0) " (${it.progress.toInt()}%)" else "…"}"
                        updatePatchingApp(false, patchingApp.packageName, patchingApp.displayName, InstallerEvent.Installing(pkg))
                    }

                    is InstallerEvent.Installed -> if (patchingApp.state is InstallerEvent.Installing) {
                        selectedApkState = "Installed"
                        // Wait for the next Compose frame
                        withFrameNanos { }
                        context.toast("${patchingApp.displayName} installed")
                        NotificationUtil.notifyInstalled(context, patchingApp.displayName, patchingApp.packageName)
                        updatePatchingApp(false, "", "", null)
                    }

                    is InstallerEvent.Failed -> {
                        selectedApkState = "Installation failed${it.error?.let { error -> ": $error" }.orEmpty()}"
                        context.toast(context.getString(R.string.patch_failed, it.error))
                        NotificationUtil.notifyInstallFailed(context, patchingApp.packageName, patchingApp.displayName, it.error)

                        updatePatchingApp(false, "", "", null)
                    }
                }
            }
        }

        fun handleResult(uri: Uri?) {
            if (uri == null) return

            context.keepReadPermission(uri)

            val name = context.queryDisplayName(uri) ?: uri.lastPathSegment
            val extension = name?.substringAfterLast('.', "")?.lowercase().orEmpty()

            if (name != null && extension in SUPPORTED_EXTENSIONS) {
                isProcessingFile = true
                processingFileState = context.getString(R.string.processing_extracting_apks)
                processingStage = 1
                processingFileError = null
                selectedApkState = null
                selectedApk = null
                AuroraApp.scope.launch(Dispatchers.IO) {
                    try {
                        val apkFiles = extractToDownload(context, uri) {
                            processingFileState = it
                        }
                        processingFileState = context.getString(R.string.processing_reading_metadata)
                        processingStage = 2
                        val externalApk = getExternalApk(context, apkFiles)
                        processingFileState = context.getString(R.string.processing_loading_icon)
                        processingStage = 3
                        val baseApk = apkFiles.first { file ->
                            ApkModule.loadApkFile(file).use { module -> isBaseModule(module) }
                        }
                        val icon = PackageUtil.getPackageArchiveInfo(
                            context,
                            baseApk.absolutePath
                        )?.applicationInfo?.apply {
                            sourceDir = baseApk.absolutePath
                            publicSourceDir = baseApk.absolutePath
                        }?.loadIcon(context.packageManager)?.toBitmap()
                        processingFileState = context.getString(R.string.processing_reading_signing)
                        processingStage = 4
                        selectedApk = PreparedApkFile(
                            apkFiles,
                            externalApk,
                            icon,
                            getSigningDetails(context, baseApk)
                        )
                        isProcessingFile = false
                    } catch (e: Exception) {
                        processingFileError = e.message ?: context.getString(R.string.error)
                        isProcessingFile = false
                        Log.e("onFileSelected", "Failed to inspect selected file", e)
                    }
                }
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

        if (isProcessingFile || processingFileError != null) {
            AlertDialog(
                onDismissRequest = {
                    if (!isProcessingFile) processingFileError = null
                },
                title = {
                    Text(
                        if (isProcessingFile) stringResource(R.string.processing_file)
                        else stringResource(R.string.error)
                    )
                },
                text = {
                    if (isProcessingFile) {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(stringResource(R.string.processing_step, processingStage))
                            LinearProgressIndicator(
                                progress = { (processingStage - 1) / 4f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.requiredSize(20.dp), strokeWidth = 2.dp)
                                Text(processingFileState)
                            }
                        }
                    } else {
                        Text(processingFileError.orEmpty())
                    }
                },
                confirmButton = {
                    if (!isProcessingFile) {
                        TextButton(onClick = { processingFileError = null }) {
                            Text(stringResource(R.string.action_ok))
                        }
                    }
                }
            )
        }

        selectedApk?.let { prepared ->
            val app = prepared.externalApk
            val isInstalled = selectedApkState == "Installed"
            val launchIntent = if (isInstalled) {
                PackageUtil.getLaunchIntent(context, app.packageName)
            } else {
                null
            }

            AlertDialog(
                onDismissRequest = { selectedApk = null },
                title = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        prepared.icon?.let { icon ->
                            Image(
                                bitmap = icon.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .requiredSize(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                        Column {
                            Text(app.displayName, style = MaterialTheme.typography.titleLarge)
                            Text(
                                app.developerName.ifBlank { app.packageName },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "v${app.versionName.ifBlank { app.versionCode.toString() }} (${app.versionCode})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        selectedApkState?.let { state ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (state.contains("failed", ignoreCase = true)) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                }
                            ) {
                                Text(
                                    state,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (state.contains("failed", ignoreCase = true)) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "${prepared.apkFiles.size} APKs",
                                Formatter.formatShortFileSize(
                                    context,
                                    prepared.apkFiles.sumOf { it.length() }
                                ),
                                app.packageName
                            ).forEach { detail ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        detail,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    stringResource(R.string.external_signing_certificate),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (prepared.signingDetails.isEmpty()) {
                                    Text(
                                        stringResource(R.string.external_signing_unavailable),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    prepared.signingDetails.forEachIndexed { index, signer ->
                                        if (prepared.signingDetails.size > 1) {
                                            Text(
                                                stringResource(R.string.external_signer, index + 1),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                        Text(
                                            signer,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { selectedApk = null },
                            enabled = true
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (isInstalled) {
                                    selectedApk = null
                                    launchIntent?.let(context::startActivity)
                                } else {
                                    selectedApkState = "Patching…"
                                    onFileSelected(context, appInstaller, prepared.apkFiles, app) { state ->
                                        selectedApkState = state
                                    }
                                }
                            },
                            enabled = if (isInstalled) launchIntent != null else selectedApkState == null
                        ) {
                            Text(
                                stringResource(
                                    if (isInstalled) R.string.action_open else R.string.action_install
                                )
                            )
                        }
                    }
                }
            )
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

    private fun getSigningDetails(context: Context, apkFile: File): List<String> {
        return try {
            val flags = if (Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val packageInfo = PackageUtil.getPackageArchiveInfo(context, apkFile.absolutePath, flags)
                ?: return emptyList()
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                packageInfo.signingInfo?.apkContentsSigners.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures.orEmpty()
            }

            signatures.mapNotNull { signature ->
                runCatching {
                    val certificate = signature.generateX509Certificate()
                    val fingerprint = MessageDigest.getInstance("SHA-256")
                        .digest(certificate.encoded)
                        .joinToString(":") { byte -> "%02X".format(byte) }
                    "${certificate.subjectX500Principal.name}\nSHA-256: $fingerprint"
                }.getOrNull()
            }
        } catch (e: Exception) {
            Log.w("onFileSelected", "Unable to read APK signing details", e)
            emptyList()
        }
    }

    fun isBaseModule(apkModule: ApkModule): Boolean {
        return apkModule.hasAndroidManifest()
                && !apkModule.getAndroidManifest().isSplit()
    }

    fun extractToDownload(context: Context, uri: Uri, onEach: (String) -> Unit): List<File> {
        val outDir = File(context.cacheDir, ExternalFilePatchDir).apply { deleteRecursively(); mkdirs() }
        val tempZip = File.createTempFile("archive_", ".zip", context.cacheDir)

        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open input stream for $uri")
            input.buffered().use { src ->
                tempZip.outputStream().buffered().use { out ->
                    src.copyTo(out)
                }
            }

            ZipFile(tempZip).use { zip ->
                if (zip.getEntry("AndroidManifest.xml") != null) {
                    val apkFile = File(outDir, "base.apk")
                    tempZip.copyTo(apkFile, overwrite = true)
                    return moveToDownloadDir(context, listOf(apkFile))
                }

                val apkFiles = mutableListOf<File>()

                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name

                    val isRootApk = !entry.isDirectory &&
                            !name.contains('/') &&
                            !name.contains('\\') &&
                            name.endsWith(".apk", ignoreCase = true)

                    if (isRootApk) {
                        val outFile = File(outDir, name)

                        zip.getInputStream(entry).use { src ->
                            outFile.outputStream().buffered().use { out ->
                                src.copyTo(out)
                            }
                        }

                        apkFiles += outFile
                        onEach(name)
                    }
                }

                if (apkFiles.isEmpty()) {
                    throw IllegalStateException("No root .apk entries found in archive")
                }

                return moveToDownloadDir(context, apkFiles)
            }
        } finally {
            tempZip.delete()
        }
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

    private fun onFileSelected(
        context: Context,
        appInstaller: AppInstaller,
        apkFiles: List<File>,
        externalApk: ExternalApk,
        onStateChanged: (String) -> Unit
    ) {
        AuroraApp.scope.launch(Dispatchers.IO) {
            try {
                updatePatchingApp(true, externalApk.packageName, externalApk.displayName, null)
                Patcher(context, apkFiles).use { patcher ->
                    patcher.startWithReplace()
                }

                val download = Download.fromExternalApk(externalApk)
                appInstaller.getPreferredInstaller(true).install(download)
            } catch (e: Exception) {
                onStateChanged("Patching failed: ${e.message}")
                context.toast(context.getString(R.string.patch_failed, e.message))
                Log.e("onFileSelected", "Failed to process selected file", e)
                updatePatchingApp(false, "", "", null)
            }
        }
    }
}