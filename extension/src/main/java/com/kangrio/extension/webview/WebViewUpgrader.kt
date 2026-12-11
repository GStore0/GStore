/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension.webview

import android.content.Context
import com.kangrio.extension.LogUtils
import com.kangrio.extension.Utils
import com.norman.webviewup.lib.UpgradeCallback
import com.norman.webviewup.lib.WebViewUpgrade
import com.norman.webviewup.lib.source.UpgradePackageSource

object WebViewUpgrader {
    private const val TAG = "WebViewUpgrader"

    private var upgraded = false
    private val webViewPackages = listOf(
        "com.android.chrome",
        "com.android.chrome.beta",
        "com.android.chrome.dev",
        "com.google.android.webview",
        "com.google.android.webview.beta",
        "com.google.android.webview.dev",
    )

    private fun shouldUpgrade(context: Context): Boolean {
        if (!Utils.isApplicationProcess()) return false
        if (upgraded) return false
        return !webViewPackages.contains(context.packageName)
    }

    @JvmStatic
    fun upgrade(context: Context) {
        if (!shouldUpgrade(context)) return
        LogUtils.i(TAG, "upgrading WebView")

        upgraded = true
        val appContext = context.applicationContext
        val sources: MutableList<UpgradePackageSource> = webViewPackages
            .filter { isPackageInstalled(appContext, it) }
            .map { UpgradePackageSource(appContext, it) }
            .toMutableList()

        var nextSource: UpgradePackageSource = sources.removeFirstOrNull() ?: return
        WebViewUpgrade.addUpgradeCallback(object : UpgradeCallback {
            override fun onUpgradeProcess(percent: Float) {
            }

            override fun onUpgradeComplete() {
                WebViewUpgrade.removeUpgradeCallback(this)
                LogUtils.i(TAG, "WebView upgrade complete: ${nextSource.packageName}, version: ${nextSource.packageInfo.versionName}")
            }

            override fun onUpgradeError(throwable: Throwable?) {
                nextSource = sources.removeFirstOrNull() ?: run {
                    WebViewUpgrade.removeUpgradeCallback(this)
                    LogUtils.e(TAG, "Failed to upgrade WebView", throwable)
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
}