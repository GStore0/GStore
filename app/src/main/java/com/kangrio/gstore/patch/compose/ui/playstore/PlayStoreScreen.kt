/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.playstore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.navigation.Destination
import com.kangrio.gstore.patch.ConstantsPatch.PREFERENCE_IGNORE_UPDATE_WEBVIEW
import com.kangrio.gstore.patch.compose.ui.playstore.webview.PlayWebView
import com.kangrio.gstore.patch.compose.ui.playstore.webview.PlayWebViewHolder
import com.kangrio.gstore.util.Preferences

@Composable
fun PlayStoreScreen(
    playWebViewHolder: PlayWebViewHolder,
    onNavigateTo: (Destination) -> Unit
) {
    val context = LocalContext.current
    val webView = remember { playWebViewHolder.getWebView(context) }
    var currentUrl by remember(webView) {
        mutableStateOf(webView.url.orEmpty())
    }
    val ignoreUpgradeWebViews by remember {
        mutableStateOf(Preferences.getBoolean(context, PREFERENCE_IGNORE_UPDATE_WEBVIEW, false))
    }

    val isWebViewSupported = remember {
        playWebViewHolder.isWebViewSupported()
    }

    var showUnsupportedDialog by rememberSaveable {
        mutableStateOf(!isWebViewSupported)
    }

    if (showUnsupportedDialog && !ignoreUpgradeWebViews) {
        AlertDialog(
            onDismissRequest = {
                showUnsupportedDialog = false
            },
            title = {
                Text(text = stringResource(R.string.webview_update_required))
            },
            text = {
                Text(
                    text = stringResource(R.string.webview_update_message, PlayWebViewHolder.MIN_SUPPORTED_WEBVIEW_VERSION)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onNavigateTo(Destination.AppDetails(PlayWebViewHolder.RECOMMEND_WEBVIEW_PACKAGE_NAME))
                }) {
                    Text(text = stringResource(R.string.action_update))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showUnsupportedDialog = false
                    Preferences.putBoolean(context, PREFERENCE_IGNORE_UPDATE_WEBVIEW, true)
                }) {
                    Text(text = stringResource(R.string.action_ignore))
                }
            }
        )
    }
    Column(modifier = Modifier.fillMaxSize()) {
        PlayWebView(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            webView = webView,
            onUrlChanged = { url ->
                currentUrl = url
            },
            onInstall = { pkg ->
                onNavigateTo(Destination.AppDetails(pkg))
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.background
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            IconButton(
                modifier = Modifier.size(36.dp),
                onClick = {
                    webView.loadUrl("https://play.google.com")
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = stringResource(R.string.action_home),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            Text(
                style = TextStyle(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onBackground,
                text = currentUrl,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
        }
    }
}