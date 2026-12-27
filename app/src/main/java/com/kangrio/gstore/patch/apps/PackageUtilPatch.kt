/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.apps

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import com.kangrio.gstore.BuildConfig
import com.kangrio.gstore.data.installer.AppInstaller
import com.kangrio.gstore.data.model.Installer
import com.kangrio.gstore.patch.ConstantsPatch
import com.kangrio.gstore.patch.morphe.MorpheApp
import com.kangrio.gstore.patch.morphe.MorpheUtils
import com.kangrio.gstore.util.PackageUtil
import com.kangrio.gstore.patch.data.installer.AdbInstaller

object PackageUtilPatch {
    fun canRequestPackageInstalls(context: Context): Boolean {
        val currentInstaller = AppInstaller.getCurrentInstaller(context)
        return when (currentInstaller) {
            Installer.ROOT -> AppInstaller.hasRootAccess()
            Installer.AM -> AppInstaller.hasAppManager(context)
            Installer.SHIZUKU -> AppInstaller.hasShizukuOrSui(context) && AppInstaller.hasShizukuPerm(context)
            Installer.MICROG -> PackageUtil.hasMicroGCompanion(context)
            Installer.ADB -> AdbInstaller.connectable()
            else -> false
        }
    }

    fun getPatchVersionCode(context: Context, packageName: String): Int {
        try {
            val packageInfo = PackageUtil.getPackageInfo(context, packageName, PackageManager.GET_META_DATA)
            return packageInfo.applicationInfo?.metaData?.getInt(ConstantsPatch.META_DATA_PATCH_VERSION_CODE, Int.MAX_VALUE) ?: Int.MAX_VALUE
        } catch (_: Throwable) {
            return Int.MAX_VALUE
        }
    }

    fun isHasNewerPatch(context: Context, packageName: String): Boolean {
        return BuildConfig.PATCH_VERSION_CODE > getPatchVersionCode(context, packageName)
    }

    fun isUpdatable(context: Context, packageName: String, versionCode: Long, isForce: Boolean = false): Boolean {
        if (isForce) return true

        return try {
            // prebuild apk patched with morphe-patches
            if (packageName in MorpheApp.apps.keys && isMorphePatch(context, packageName)) {
                val currentVersion = morpheVersion(context, packageName)
                return MorpheUtils.isLatestPatchAvailable(context, currentVersion)
            }

            // original apps
            try {
                if (isHasNewerPatch(context, packageName)) {
                    return true
                }

                val packageInfo = PackageUtil.getPackageInfo(context, packageName)
                return versionCode > PackageInfoCompat.getLongVersionCode(packageInfo)
            } catch (_: PackageManager.NameNotFoundException) {
                return false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun morpheVersion(context: Context, packageName: String): String {
        try {
            val packageInfo = PackageUtil.getPackageInfo(context, packageName, PackageManager.GET_META_DATA)
            return packageInfo.applicationInfo?.metaData?.getString("morphe_version", ) ?: ""
        } catch (_: Throwable) {
            return ""
        }
    }

    fun isMorphePatch(context: Context, packageName: String): Boolean {
        return try {
            val packageInfo = PackageUtil.getPackageInfo(context, packageName, PackageManager.GET_META_DATA)
            packageInfo.applicationInfo?.metaData?.containsKey("morphe_version") == true
        } catch (_: Throwable) {
            false
        }
    }
}