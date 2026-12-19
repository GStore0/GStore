/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.compose.ui.main

import android.content.pm.PackageManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.net.toUri
import androidx.core.graphics.drawable.toBitmap
import com.aurora.gplayapi.model.AppFile
import com.kangrio.extensions.generateX509Certificate
import com.kangrio.gstore.data.room.suite.ExternalApk
import com.kangrio.gstore.util.PathUtil
import com.kangrio.gstore.util.PackageUtil
import com.kangrio.gstore.patch.extensions.keepReadPermission
import com.reandroid.apk.ApkModule
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

object ExternalApkHandler {
    private const val EXTERNAL_FILE_PATCH_DIR = "ExternalFilePatch"

    enum class PreparationState(val step: Int) {
        EXTRACTING_APKS(1),
        READING_METADATA(2),
        LOADING_ICON(3),
        READING_SIGNING(4)
    }

    data class PreparedApkFile(
        val apkFiles: List<File>,
        val externalApk: ExternalApk,
        val icon: Bitmap?,
        val signingDetails: List<String>
    )

    fun prepare(
        context: Context,
        uri: Uri,
        onProgress: (PreparationState, String) -> Unit
    ): PreparedApkFile {
        context.keepReadPermission(uri)
        onProgress(PreparationState.EXTRACTING_APKS, "")
        val apkFiles = extractToDownload(context, uri) {
            onProgress(PreparationState.EXTRACTING_APKS, it)
        }
        onProgress(PreparationState.READING_METADATA, "")
        val externalApk = getExternalApk(context, apkFiles)
        onProgress(PreparationState.LOADING_ICON, "")
        val baseApk = apkFiles.first { file ->
            ApkModule.loadApkFile(file).use(::isBaseModule)
        }
        val icon = PackageUtil.getPackageArchiveInfo(context, baseApk.absolutePath)?.applicationInfo?.apply {
            sourceDir = baseApk.absolutePath
            publicSourceDir = baseApk.absolutePath
        }?.loadIcon(context.packageManager)?.toBitmap()
        onProgress(PreparationState.READING_SIGNING, "")
        return PreparedApkFile(apkFiles, externalApk, icon, getSigningDetails(context, baseApk))
    }

    fun getExternalApk(context: Context, apksFile: List<File>): ExternalApk {
        val base = apksFile.first { file ->
            ApkModule.loadApkFile(file).use { apkModule ->
                isBaseModule(apkModule)
            }
        }

        val packageInfo = PackageUtil.getPackageArchiveInfo(context, base.absolutePath)
            ?: throw IllegalStateException("Unable to get package info for ${base.absolutePath}")

        val appInfo = packageInfo.applicationInfo?.apply {
            sourceDir = base.absolutePath
            publicSourceDir = base.absolutePath
        }

        val versionCode: Long = if (Build.VERSION.SDK_INT >= 28) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }

        val displayName = appInfo?.loadLabel(context.packageManager)?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: packageInfo.packageName

        return ApkModule.loadApkFile(base).use {
            ExternalApk(
                packageName = packageInfo.packageName,
                versionCode = versionCode,
                versionName = packageInfo.versionName ?: "",
                displayName = displayName,
                iconURL = "",
                developerName = "",
                fileList = apksFile.map { file ->
                    AppFile(
                        name = file.name,
                        url = file.absolutePath.toUri().toString(),
                        size = file.length(),
                        type = if (file.absolutePath == base.absolutePath) {
                            AppFile.Type.BASE
                        } else {
                            AppFile.Type.SPLIT
                        }
                    )
                }
            )
        }
    }

    fun getSigningDetails(context: Context, apkFile: File): List<String> {
        return try {
            val flags = if (Build.VERSION.SDK_INT >= 28) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val packageInfo = PackageUtil.getPackageArchiveInfo(context, apkFile.absolutePath, flags)
                ?: return emptyList()
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                packageInfo.signingInfo?.apkContentsSigners.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures.orEmpty()
            }

            signatures.mapNotNull { signature ->
                runCatching {
                    val certificate = signature.generateX509Certificate()
                    val fingerprint = MessageDigest.getInstance("SHA-256")
                        .digest(certificate.encoded)
                        .joinToString(":") { byte -> "%02X".format(byte) }
                    "${certificate.subjectX500Principal.name}\nSHA-256: $fingerprint"
                }.getOrNull()
            }
        } catch (e: Exception) {
            Log.w("onFileSelected", "Unable to read APK signing details", e)
            emptyList()
        }
    }

    fun isBaseModule(apkModule: ApkModule): Boolean {
        return apkModule.hasAndroidManifest()
                && !apkModule.getAndroidManifest().isSplit()
    }

    private fun copyUriToFile(
        context: Context,
        uri: Uri,
        destination: File,
        onProgress: (Int) -> Unit
    ) {
        val totalBytes = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else -1L
            } ?: -1L

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open input stream for $uri")

        val bufferSize = when {
            totalBytes < 1 * 1024 * 1024 -> 8 * 1024
            totalBytes < 10 * 1024 * 1024 -> 64 * 1024
            totalBytes < 100 * 1024 * 1024 -> 256 * 1024
            else -> 1024 * 1024
        }

        input.buffered().use { src ->
            destination.outputStream().buffered().use { out ->
                val buffer = ByteArray(bufferSize)
                var copiedBytes = 0L
                var lastPercent = -1

                while (true) {
                    val bytes = src.read(buffer)
                    if (bytes == -1) break

                    out.write(buffer, 0, bytes)
                    copiedBytes += bytes

                    if (totalBytes > 0) {
                        val percent = (copiedBytes * 100 / totalBytes).toInt()

                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                }
            }
        }
    }

    private fun getBufferSize(size: Long): Int = when {
        size < 0 -> 64 * 1024
        size < 1L * 1024 * 1024 -> 8 * 1024
        size < 10L * 1024 * 1024 -> 64 * 1024
        size < 100L * 1024 * 1024 -> 256 * 1024
        else -> 1024 * 1024
    }

    fun extractToDownload(context: Context, uri: Uri, onEach: (String) -> Unit): List<File> {
        val outDir = File(context.cacheDir, EXTERNAL_FILE_PATCH_DIR)
            .apply { deleteRecursively(); mkdirs() }
        val tempZip = File.createTempFile("archive_", ".zip", context.cacheDir)

        try {
            copyUriToFile(context, uri, tempZip) { percent ->
                onEach("Reading archive ($percent%)")
            }

            ZipFile(tempZip).use { zip ->
                if (zip.getEntry("AndroidManifest.xml") != null) {
                    val apkFile = File(outDir, "base.apk")
                    if (!tempZip.renameTo(apkFile)) {
                        val buffer = getBufferSize(tempZip.length())
                        tempZip.copyTo(apkFile, overwrite = true, buffer)
                    }
                    return moveToDownloadDir(context, listOf(apkFile))
                }

                val apkFiles = mutableListOf<File>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name
                    val isRootApk = !entry.isDirectory && !name.contains('/') &&
                        !name.contains('\\') && name.endsWith(".apk", ignoreCase = true)
                    if (isRootApk) {
                        val outFile = File(outDir, name)
                        val bufferSize = getBufferSize(entry.size)

                        zip.getInputStream(entry).use { src ->
                            outFile.outputStream().use { out ->
                                src.copyTo(out, bufferSize)
                            }
                        }

                        apkFiles += outFile
                        onEach("Extracting $name")
                    }
                }

                if (apkFiles.isEmpty()) throw IllegalStateException("No root .apk entries found in archive")
                return moveToDownloadDir(context, apkFiles)
            }
        } finally {
            tempZip.delete()
        }
    }

    private fun moveToDownloadDir(context: Context, apkFiles: List<File>): List<File> {
        val externalApk = getExternalApk(context, apkFiles)
        val appDownloadDir = PathUtil.getAppDownloadDir(
            context,
            externalApk.packageName,
            externalApk.versionCode
        ).apply { deleteRecursively(); mkdirs() }
        return apkFiles.map { file ->
            val out = File(appDownloadDir, file.name)
            file.renameTo(out)
            out
        }
    }
}
