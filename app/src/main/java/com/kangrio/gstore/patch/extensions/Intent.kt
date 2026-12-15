/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.extensions

import android.content.Intent
import androidx.core.net.toUri

fun Intent.getSearchQuery(): String? = when (action) {
    Intent.ACTION_VIEW -> {
        val data = data ?: return null
        if (data.lastPathSegment != "search") return null

        data.getQueryParameter("q")?.let { return it }
    }

    Intent.ACTION_SEND -> runCatching {
        val text = getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val data = text.toUri()
        if (data.lastPathSegment != "search") return@runCatching null

        data.getQueryParameter("q") ?: return null
    }.getOrNull()

    else -> null
}