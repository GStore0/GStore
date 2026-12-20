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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import com.kangrio.gstore.BuildConfig
import com.kangrio.gstore.R
import com.kangrio.gstore.patch.ConstantsPatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

object LogcatAlertDialog {
    private val logcatAuthorityCache = mutableMapOf<String, String?>()

    @Composable
    fun Dialog(onDismiss: () -> Unit) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var apps by remember { mutableStateOf<List<LogcatApp>>(emptyList()) }
        var isLoading by remember { mutableStateOf(true) }
        var selectedApp by remember { mutableStateOf<LogcatApp?>(null) }
        var logcat by remember { mutableStateOf<String?>(null) }
        var feedback by remember { mutableStateOf<Int?>(null) }

        LaunchedEffect(Unit) {
            apps = withContext(Dispatchers.IO) { findLogcatApps(context) }
            isLoading = false
        }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(selectedApp?.name ?: stringResource(R.string.title_logcat)) },
            text = {
                when {
                    logcat != null -> LogcatContent(
                        content = logcat.orEmpty(),
                        feedback = feedback,
                        onShare = {
                            val app = selectedApp
                            val content = logcat.orEmpty()
                            if (app != null) {
                                scope.launch {
                                    val uri = withContext(Dispatchers.IO) {
                                        runCatching { createLogcatFile(context, app, content) }.getOrNull()
                                    }
                                    feedback = if (uri != null && shareLogcat(context, uri)) {
                                        null
                                    } else {
                                        R.string.logcat_share_failed
                                    }
                                }
                            }
                        }
                    )

                    feedback != null -> Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(feedback ?: R.string.logcat_read_failed)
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
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(R.string.logcat_empty)
                    )

                    else -> AppList(apps) { app ->
                        selectedApp = app
                        scope.launch {
                            isLoading = true
                            feedback = null
                            val result = withContext(Dispatchers.IO) {
                                runCatching { readLogcat(context, app) }
                            }
                            result.onSuccess { logcat = it }
                                .onFailure { feedback = R.string.logcat_read_failed }
                            isLoading = false
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (logcat != null) {
                        selectedApp = null
                        logcat = null
                        feedback = null
                    } else if (feedback != null) {
                        feedback = null
                    } else {
                        onDismiss()
                    }
                }) {
                    val label = if (logcat != null || feedback != null) {
                        R.string.action_back
                    } else {
                        R.string.action_close
                    }
                    Text(stringResource(label))
                }
            }
        )
    }

    @Composable
    private fun AppList(apps: List<LogcatApp>, onRead: (LogcatApp) -> Unit) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
        ) {
            items(apps, key = { it.packageName }) { app ->
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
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
                        Button(onClick = { onRead(app) }) {
                            Text(stringResource(R.string.action_read))
                        }
                    },
                    supportingContent = { Text(app.versionName.ifBlank { "—" }) },
                    headlineContent = { Text(app.name) }
                )
            }
        }
    }

    @Composable
    private fun LogcatContent(
        content: String,
        feedback: Int?,
        onShare: () -> Unit
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = content,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .background(Color.Black, RoundedCornerShape(8.dp))
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                color = Color.White,
                fontFamily = FontFamily.Monospace
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(onClick = onShare) { Text(stringResource(R.string.action_share)) }
            }
            feedback?.let { Text(stringResource(it)) }
        }
    }

    private fun resolveLogcatAuthority(context: Context, packageName: String): String? =
        logcatAuthorityCache.getOrPut(packageName) {
            val authority = "$packageName.extension.provider.ProviderProxy"

            val provider = context.packageManager
                .resolveContentProvider(authority, PackageManager.GET_META_DATA)
                ?: return@getOrPut null
            authority.takeIf { provider.metaData?.getBoolean("com.kangrio.gstore.logcat") == true }
        }

    private fun findLogcatApps(context: Context): List<LogcatApp> {
        val packageManager = context.packageManager

        @Suppress("DEPRECATION")
        return packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
            .mapNotNull { packageInfo ->
                val applicationInfo = packageInfo.applicationInfo ?: return@mapNotNull null
                if (applicationInfo.metaData?.containsKey(ConstantsPatch.META_DATA_SPOOFED_CERTIFICATES) != true) {
                    return@mapNotNull null
                }

                val packageName = packageInfo.packageName
                val authority = resolveLogcatAuthority(context, packageName) ?: return@mapNotNull null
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

    private fun readLogcat(context: Context, app: LogcatApp): String {
        if (resolveLogcatAuthority(context, app.packageName) != app.logcatAuthority) {
            throw FileNotFoundException("No logcat provider for ${app.packageName}")
        }

        val source = "content://${app.logcatAuthority}/gstore/logcat/export".toUri()
        return context.contentResolver.openInputStream(source)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: throw FileNotFoundException("Could not open $source")
    }

    private fun createLogcatFile(context: Context, app: LogcatApp, content: String): Uri {
        val file = File(context.cacheDir, "${app.packageName}_${System.currentTimeMillis()}_logcat.txt")
        file.writeText(content)
        return FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileProvider", file)
    }

    private fun shareLogcat(context: Context, uri: Uri): Boolean = try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "Logcat", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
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