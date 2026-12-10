/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.playstore

import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kangrio.gstore.compose.navigation.Destination
import com.kangrio.gstore.patch.compose.ui.playstore.webview.PlayWebView

@Composable
fun PlayStoreScreen(
    webView: WebView,
    onNavigateTo: (Destination) -> Unit
) {
    var currentUrl by remember(webView) {
        mutableStateOf(webView.url.orEmpty())
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PlayWebView(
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
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    color = MaterialTheme.colorScheme.background.copy(
                        alpha = 0.8f
                    ),
                    shape = MaterialTheme.shapes.extraSmall
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    webView.loadUrl("https://play.google.com")
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Home",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }

            Text(
                style = TextStyle(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onBackground,
                text = currentUrl,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}