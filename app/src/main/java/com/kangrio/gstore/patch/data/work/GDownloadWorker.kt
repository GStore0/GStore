/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.data.work

import android.content.Context
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.patch.ConstantsPatch
import com.kangrio.gstore.patch.util.Patcher
import com.kangrio.gstore.util.PathUtil
import com.kangrio.gstore.util.Preferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object GDownloadWorker {
    val SHOULD_PATCH_LIST = listOf(
        "com.google.android.gms",
        "com.android.vending",
        "com.google.android.gsf"
    )

    private fun isShouldPatch(context: Context, packageName: String): Boolean {
        if (packageName in SHOULD_PATCH_LIST) return true

        val installOption = Preferences.getStringSet(context, ConstantsPatch.PREFERENCE_INSTALL_OPTIONS)
            .firstOrNull { it.substringBefore(':') == packageName }

        return installOption != null && installOption
            .substringAfter(':')
            .toBooleanStrictOrNull() == true
    }

    suspend fun startPatch(context: Context, download: Download) {
        if (!isShouldPatch(context, download.packageName)) return

        withContext(Dispatchers.IO) {
            if (download.packageName == context.packageName) return@withContext

            val apksFile: List<File> = PathUtil.getAppDownloadDir(context, download.packageName, download.versionCode).listFiles()!!.toList()
            Patcher(context, apksFile).use { patcher ->
                patcher.startWithReplace()
            }
        }
    }
}