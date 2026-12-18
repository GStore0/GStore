/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.playstore.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.kangrio.gstore.BuildConfig
import com.norman.webviewup.lib.UpgradeCallback
import com.norman.webviewup.lib.WebViewUpgrade
import com.norman.webviewup.lib.source.UpgradePackageSource
import com.norman.webviewup.lib.source.UpgradeSource
import javax.inject.Inject
import javax.inject.Singleton

private val INSTALL_HOOK = """
    (function() {
        if (window.__gstoreInstallHook) return;
        window.__gstoreInstallHook = true;
        
        document.addEventListener('click', function(event) {
            var target = event.target;
            if (!target || !target.closest) return;
            var button = target.closest('button');
            if (!button) return;

            var meta = button.querySelector('meta[itemprop="url"]');
            if (!meta || !meta.content) return;

            var uri;

            try {
                uri = new URL(meta.content, window.location.href);
            } catch (e) {
                return;
            }

            if (uri.hostname !== 'play.google.com' ||
                uri.pathname !== '/store/apps/details') {
                return;
            }

            var packageName = uri.searchParams.get('id');
            if (!packageName) return;

            event.preventDefault();
            event.stopPropagation();
            event.stopImmediatePropagation();

            if (window.GStoreBridge &&
                typeof window.GStoreBridge.onInstall === 'function') {
                window.GStoreBridge.onInstall(packageName);
            }
        }, true);
    })();
""".trimIndent()

private class PlayInstallBridge(
    private val callback: (String) -> Unit
) {
    @JavascriptInterface
    fun onInstall(packageName: String) {
        if (!packageName.matches(
                Regex("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+")
            )
        ) return

        android.os.Handler(
            android.os.Looper.getMainLooper()
        ).post {
            callback(packageName)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlayWebView(
    webView: WebView,
    onUrlChanged: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    url: String = "https://play.google.com",
    onInstall: (String) -> Unit = {}
) {
    var canGoBack by remember { mutableStateOf(webView.canGoBack()) }
    var loading by remember { mutableStateOf(false) }
    val onInstallState by rememberUpdatedState(onInstall)
    val onUrlChangedState by rememberUpdatedState(onUrlChanged)

    DisposableEffect(webView) {
        webView.apply {
            addJavascriptInterface(
                PlayInstallBridge { pkg ->
                    onInstallState(pkg)
                },
                "GStoreBridge"
            )


            webViewClient = object : WebViewClient() {
                override fun doUpdateVisitedHistory(
                    view: WebView,
                    url: String,
                    isReload: Boolean
                ) {
                    if (!isReload && handle(url)) {
                        view.post {
                            view.goBack()
                            canGoBack = view.canGoBack()
                        }
                        return
                    }

                    onUrlChangedState(url)
                    canGoBack = view.canGoBack()
                }

                override fun onPageStarted(
                    v: WebView,
                    u: String,
                    f: Bitmap?
                ) {
                    loading = true
                }

                override fun onPageFinished(v: WebView, u: String) {
                    loading = false
                    canGoBack = v.canGoBack()
                    v.evaluateJavascript(INSTALL_HOOK, null)
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    onUrlChangedState(url)
                    return handle(url)
                }

                private fun handle(url: String): Boolean {
                    val uri = url.toUri()
                    val host = uri.host ?: return false

                    val path = uri.path
                    val isPlay = host == "play.google.com"
                    val isAppDetails = isPlay && path?.startsWith("/store/apps/details") == true

                    return when (uri.scheme) {
                        "http", "https" -> {
                            if (!isAppDetails) return false
                            uri.getQueryParameter("id")?.let(onInstallState)
                            true
                        }

                        "intent" -> {
                            runCatching {
                                if (isAppDetails) {
                                    uri.getQueryParameter("id")?.let(onInstallState)
                                } else {
                                    context.startActivity(Intent.parseUri(url, 0))
                                }
                            }.isSuccess
                        }

                        else -> false
                    }
                }
            }

            if (this.url == null) {
                loadUrl(url)
            }
        }

        onDispose {
            // Do not destroy the WebView.
            // It belongs to PlayWebViewHolder.
        }
    }

    BackHandler(enabled = canGoBack) {
        webView.goBack()
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { webView }
        )

        if (loading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            )
        }
    }
}

@Singleton
class PlayWebViewHolder @Inject constructor() {
    companion object {
        const val MIN_SUPPORTED_WEBVIEW_VERSION = 110
        const val RECOMMEND_WEBVIEW_PACKAGE_NAME = "com.google.android.webview"
    }

    private var _webView: WebView? = null
    private var upgraded = false

    private val webViewPackages = listOf(
        "com.google.android.webview",
        "com.google.android.webview.beta",
        "com.google.android.webview.dev",
    )

    fun isWebViewSupported(): Boolean = runCatching {
        val upgraded = WebViewUpgrade.getUpgradeWebViewVersion()
        return if (upgraded != null) {
            upgraded.substringBefore(".", "0").toInt() >= MIN_SUPPORTED_WEBVIEW_VERSION
        } else {
            val systemWebView = WebViewUpgrade.getSystemWebViewPackageVersion() ?: "0"
            systemWebView.substringBefore(".", "0").toInt() >= MIN_SUPPORTED_WEBVIEW_VERSION
        }
    }.getOrDefault(false)

    private fun ensureUpgradedWebView(context: Context) {
        if (upgraded) return
        upgraded = true

        val appContext = context.applicationContext
        val sources: MutableList<UpgradeSource> = webViewPackages
            .filter { isPackageInstalled(appContext, it) }
            .map { UpgradePackageSource(appContext, it) }
            .toMutableList()

        var nextSource: UpgradeSource = sources.removeFirstOrNull() ?: return
        WebViewUpgrade.addUpgradeCallback(object : UpgradeCallback {
            override fun onUpgradeProcess(percent: Float) {
            }

            override fun onUpgradeComplete() {
                WebViewUpgrade.removeUpgradeCallback(this)
            }

            override fun onUpgradeError(throwable: Throwable?) {
                nextSource = sources.removeFirstOrNull() ?: run {
                    WebViewUpgrade.removeUpgradeCallback(this)
                    return
                }

                WebViewUpgrade.upgrade(nextSource)
            }
        })

        WebViewUpgrade.upgrade(nextSource)
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean =
        runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)

    fun destroy() {
        _webView?.destroy()
        _webView = null
    }

    fun getWebView(context: Context): WebView {
        if (_webView != null) return _webView!!
        ensureUpgradedWebView(context)

        _webView = WebView(context).apply {
            WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                setSupportMultipleWindows(false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
            }

            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, true)
            }
        }

        return _webView!!
    }
}