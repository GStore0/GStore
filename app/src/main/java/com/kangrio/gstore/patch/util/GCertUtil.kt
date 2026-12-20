/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.util

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.kangrio.gstore.util.PackageUtil
import java.io.File

object GCertUtil {
    fun getApkSignaturesArchive(context: Context, apkFile: File): List<Signature> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val packageInfo = PackageUtil.getPackageArchiveInfo(
                context,
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            )

            packageInfo?.signingInfo?.apkContentsSigners
                ?.takeIf {
                    it.isNotEmpty()
                }
                ?.let {
                    return it.toList()
                }
        }

        val legacyInfo = PackageUtil.getPackageArchiveInfo(
            context,
            apkFile.absolutePath,
            PackageManager.GET_SIGNATURES
        ) ?: return emptyList()

        return legacyInfo.signatures.orEmpty().toList()
    }
}