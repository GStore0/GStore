/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch

import android.content.Intent
import com.kangrio.gstore.patch.compose.ui.main.GMainScreen

object GComposeActivity {
    fun handleExternalFileIntent(intent: Intent?) {
        if (intent == null) return
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                (intent.getParcelableExtra(Intent.EXTRA_STREAM) as? android.net.Uri)
                    ?: intent.clipData?.getItemAt(0)?.uri
            }
            else -> null
        } ?: return
        val extension = (uri.lastPathSegment ?: return).substringAfterLast('.', "").lowercase()
        if (extension in setOf("apk", "apks", "apkm", "xapk")) {
            GMainScreen.onExternalFileSelected(uri)
        }
    }
}
