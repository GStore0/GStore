/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.main

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.kangrio.extensions.toast
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.navigation.Destination
import com.kangrio.gstore.data.event.InstallerEvent
import com.kangrio.gstore.data.installer.AppInstaller
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.data.room.suite.ExternalApk
import com.kangrio.gstore.patch.ConstantsPatch
import com.kangrio.gstore.patch.compose.composable.PatchProgressDialog
import com.kangrio.gstore.patch.extensions.keepReadPermission
import com.kangrio.gstore.patch.extensions.queryDisplayName
import com.kangrio.gstore.patch.util.Patcher
import com.kangrio.gstore.util.NotificationUtil
import com.kangrio.gstore.util.PackageUtil
import com.kangrio.gstore.util.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

data class PatchingApp(
    val packageName: String,
    val displayName: String,
    val state: InstallerEvent? = null
)

@SuppressLint("LocalContextGetResourceValueCall")
object GMainScreen {
    private const val RECOMMENDED_FILE_MANAGER_PACKAGE = "ru.zdevs.zarchiver"
    private val SUPPORTED_EXTENSIONS = setOf("apk", "apks", "apkm", "xapk")
    private const val ANY_MIME_TYPE = "*/*"
    private var isPatching by mutableStateOf(false)
    private var patchingApp by mutableStateOf(PatchingApp("", ""))
    private var externalFileUri by mutableStateOf<Uri?>(null)

    fun onExternalFileSelected(uri: Uri?) {
        externalFileUri = uri
    }

    fun updatePatchingApp(patching: Boolean, packageName: String, displayName: String, state: InstallerEvent?) {
        isPatching = patching
        patchingApp = PatchingApp(packageName, displayName, state)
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

    @Composable
    fun ExternalApksPatchButton(
        appInstaller: AppInstaller,
        onNavigateTo: (Destination) -> Unit
    ) {
        val context = LocalContext.current
        var showInstallFileManager by remember { mutableStateOf(false) }
        var selectedApk by remember { mutableStateOf<ExternalApkHandler.PreparedApkFile?>(null) }
        var selectedApkState by remember { mutableStateOf<String?>(null) }
        var isProcessingFile by remember { mutableStateOf(false) }
        var processingFileState by remember { mutableStateOf("") }
        var processingStage by remember { mutableIntStateOf(ExternalApkHandler.PreparationState.EXTRACTING_APKS.step) }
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
                        // Wait for the next Compose frame
                        withFrameNanos { }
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
                processingStage = ExternalApkHandler.PreparationState.EXTRACTING_APKS.step
                processingFileError = null
                selectedApkState = null
                selectedApk = null
                AuroraApp.scope.launch(Dispatchers.IO) {
                    try {
                        selectedApk = ExternalApkHandler.prepare(context, uri) { state, detail ->
                            processingStage = state.step
                            processingFileState = detail.ifEmpty {
                                val status = when (state) {
                                    ExternalApkHandler.PreparationState.EXTRACTING_APKS -> R.string.processing_extracting_apks
                                    ExternalApkHandler.PreparationState.READING_METADATA -> R.string.processing_reading_metadata
                                    ExternalApkHandler.PreparationState.LOADING_ICON -> R.string.processing_loading_icon
                                    ExternalApkHandler.PreparationState.READING_SIGNING -> R.string.processing_reading_signing
                                }
                                context.getString(status)
                            }
                        }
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

        LaunchedEffect(Unit) {
            externalFileUri?.let { uri ->
                externalFileUri = null
                handleResult(uri)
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
                            Text(
                                stringResource(R.string.external_apk_must_be_unmodified),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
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

    @Composable
    fun MorpheSwitch() {
        val context = LocalContext.current

        var enabledMorphe by remember {
            mutableStateOf(Preferences.getBoolean(context, ConstantsPatch.USE_MORPHE_PATCH_IF_AVAILABLE, false))
        }

        Box (
            modifier = Modifier
                .requiredSize(54.dp)
        ) {
            Text(
                text = stringResource(R.string.title_morphe),
                modifier = Modifier.align(Alignment.BottomCenter),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Switch(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        scaleX = 0.75f
                        scaleY = 0.75f
                    },
                checked = enabledMorphe,
                onCheckedChange = {
                    enabledMorphe = it
                    Preferences.putBoolean(context, ConstantsPatch.USE_MORPHE_PATCH_IF_AVAILABLE, it)
                    context.toast(R.string.morphe_patches_description, Toast.LENGTH_LONG)
                }
            )
        }
    }
}
