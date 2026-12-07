/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch

import android.content.Context
import android.util.Log
import com.kangrio.Constants
import com.kangrio.extensions.TAG
import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.Artwork
import com.aurora.gplayapi.model.CertificateSet
import com.kangrio.gstore.patch.apps.update.MicroGUpdate
import com.kangrio.gstore.util.CertUtil
import com.kangrio.gstore.util.PackageUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object UpdateWorkerPatch {
    suspend fun getMicroGUpdate(context: Context, isForce: Boolean = false): List<App>? {
        return withContext(Dispatchers.IO) {
            val updates = mutableListOf<App>()
            try {
                val microGBundle = listOf(
                    Constants.PACKAGE_NAME_GMS,
                    Constants.PACKAGE_NAME_PLAY_STORE
                ).filter {
                    CertUtilPatch.isSignedByAuroraStore(context, it)
                }

                if (microGBundle.isEmpty()) return@withContext null

                val microGLatestRelease = MicroGUpdate.getLatestRelease()
                microGBundle.forEach { pkg ->
                    val externalApk =
                        MicroGUpdate.getUpdate(pkg, microGLatestRelease) ?: return@forEach
                    val isCanUpdate = PackageUtil.isUpdatable(
                        context,
                        externalApk.packageName,
                        externalApk.versionCode,
                        isForce
                    )

                    if (isCanUpdate) {
                        updates.add(
                            App(
                                packageName = externalApk.packageName,
                                versionCode = externalApk.versionCode,
                                versionName = externalApk.versionName,
                                changes = microGLatestRelease.body,
                                size = externalApk.fileList.first().size,
                                updatedOn = microGLatestRelease.published_at,
                                displayName = externalApk.displayName,
                                developerName = externalApk.developerName,
                                iconArtwork = Artwork(url = externalApk.iconURL),
                                fileList = externalApk.fileList,
                                isFree = true,
                                isInstalled = true,
                                certificateSetList = CertUtil.getEncodedCertificateHashes(
                                    context,
                                    externalApk.packageName
                                ).map {
                                    CertificateSet(certificateHash = it, sha256 = String())
                                }.toMutableList()
                            )
                        )
                    }
                }
                if (updates.isNotEmpty()) {
                    return@withContext updates
                }

            } catch (exception: Exception) {
                Log.e(TAG, "Failed to check microg-updates", exception)
                return@withContext null
            }

            Log.i(TAG, "No MicroG-updates found!")
            return@withContext null
        }
    }
}