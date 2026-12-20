/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.dialog

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kangrio.gstore.R
import com.kangrio.gstore.patch.ConstantsPatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import androidx.core.net.toUri

object LogcatAlertDialog {
    private val logcatAuthorityCache = mutableMapOf<String, String?>()

    @Composable
    fun Dialog(onDismiss: () -> Unit) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var apps by remember { mutableStateOf<List<LogcatApp>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }
        var pendingExport by remember { mutableStateOf<LogcatApp?>(null) }
        var exportedUri by remember { mutableStateOf<Uri?>(null) }
        var feedbackMessage by remember { mutableStateOf<Int?>(null) }

        LaunchedEffect(Unit) {
            apps = withContext(Dispatchers.IO) { findLogcatApps(context) }
            isLoading = false
        }

        val exportLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/plain")
        ) { destination ->
            val app = pendingExport
            if (destination != null && app != null) {
                scope.launch {
                    val exported = withContext(Dispatchers.IO) {
                        runCatching { exportLogcat(context, app, destination) }.isSuccess
                    }
                    exportedUri = destination.takeIf { exported }
                    feedbackMessage = if (exported) {
                        R.string.logcat_export_success
                    } else {
                        R.string.logcat_export_failed
                    }
                }
            }
            pendingExport = null
        }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.title_logcat)) },
            text = {
                when {
                    feedbackMessage != null -> Text(
                        modifier = Modifier
                            .fillMaxWidth(),
                        text = stringResource(feedbackMessage ?: R.string.logcat_export_failed)
                    )

                    isLoading -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }

                    apps.isEmpty() -> Text(
                        modifier = Modifier
                            .fillMaxWidth(),
                        text = stringResource(R.string.logcat_empty)
                    )

                    else -> LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        items(apps, key = { it.packageName }) { app ->
                            ListItem(
                                colors = ListItemDefaults.colors(
                                    containerColor = Color.Transparent
                                ),
                                leadingContent = {
                                    AsyncImage(
                                        model = app.icon,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .requiredSize(48.dp)
                                            .padding(4.dp)
                                    )
                                },
                                trailingContent = {
                                    Button(
                                        onClick = {
                                            val ts = System.currentTimeMillis()
                                            pendingExport = app
                                            exportLauncher.launch("${app.packageName}_${ts}_logcat.txt")
                                        }
                                    ) {
                                        Text(stringResource(R.string.action_export))
                                    }
                                },
                                supportingContent = { Text(app.versionName.ifBlank { "—" }) },
                                headlineContent = {
                                    Text(app.name)
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                val uri = exportedUri
                if (feedbackMessage == R.string.logcat_export_success && uri != null) {
                    TextButton(onClick = {
                        if (openExported(context, uri)) {
                            onDismiss()
                        } else {
                            feedbackMessage = R.string.logcat_open_failed
                        }
                    }) {
                        Text(stringResource(R.string.action_open))
                    }
                } else {
                    TextButton(onClick = {
                        if (feedbackMessage != null) feedbackMessage = null else onDismiss()
                    }) {
                        Text(
                            stringResource(
                                if (feedbackMessage != null) android.R.string.ok
                                else R.string.action_close
                            )
                        )
                    }
                }
            },
            dismissButton = {
                val uri = exportedUri
                if (feedbackMessage == R.string.logcat_export_success && uri != null) {
                    TextButton(onClick = {
                        if (shareExported(context, uri)) {
                            onDismiss()
                        } else {
                            feedbackMessage = R.string.logcat_share_failed
                        }
                    }) {
                        Text(stringResource(R.string.action_share))
                    }
                }
            }
        )
    }

    private fun resolveLogcatAuthority(
        context: Context,
        packageName: String
    ): String? {
        return logcatAuthorityCache.getOrPut(packageName) {
            val authority = "$packageName.extension.provider.ProviderProxy"

            val provider = context.packageManager
                .resolveContentProvider(authority, PackageManager.GET_META_DATA)
                ?: return@getOrPut null

            authority.takeIf {
                provider.metaData?.getBoolean("com.kangrio.gstore.logcat") == true
            }
        }
    }

    private fun findLogcatApps(context: Context): List<LogcatApp> {
        val packageManager = context.packageManager

        @Suppress("DEPRECATION")
        return packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
            .mapNotNull { packageInfo ->
                val applicationInfo = packageInfo.applicationInfo
                    ?: return@mapNotNull null

                if (applicationInfo.metaData?.containsKey(ConstantsPatch.META_DATA_SPOOFED_CERTIFICATES) != true) {
                    return@mapNotNull null
                }

                val packageName = packageInfo.packageName
                val authority = resolveLogcatAuthority(context, packageName)
                    ?: return@mapNotNull null

                runCatching {
                    LogcatApp(
                        packageName = packageName,
                        name = applicationInfo.loadLabel(packageManager).toString(),
                        versionName = packageInfo.versionName.orEmpty(),
                        icon = applicationInfo.loadIcon(packageManager),
                        logcatAuthority = authority
                    )
                }.getOrNull()
            }
            .sortedBy { it.name.lowercase() }
    }

    private fun exportLogcat(
        context: Context,
        app: LogcatApp,
        destination: Uri
    ) {
        if (resolveLogcatAuthority(context, app.packageName) != app.logcatAuthority) {
            throw FileNotFoundException("No logcat provider for ${app.packageName}")
        }

        val source = "content://${app.logcatAuthority}/gstore/logcat/export".toUri()
        context.contentResolver.openInputStream(source)?.use { input ->
            val output = context.contentResolver.openOutputStream(destination)
                ?: throw FileNotFoundException("Could not open $destination")
            output.use { target -> input.copyTo(target) }
        } ?: throw FileNotFoundException("Could not open $source")
    }

    private fun openExported(context: Context, uri: Uri): Boolean = try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "text/plain")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private fun shareExported(context: Context, uri: Uri): Boolean = try {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "Logcat", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(sendIntent, null))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    private data class LogcatApp(
        val packageName: String,
        val name: String,
        val versionName: String,
        val icon: Drawable,
        val logcatAuthority: String
    )
}