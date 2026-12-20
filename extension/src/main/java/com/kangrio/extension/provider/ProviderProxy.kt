/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import com.kangrio.extension.EntryPoint
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.TimeUnit

class ProviderProxy : ContentProvider() {
    companion object {
        private const val LOGCAT_PATH = "/gstore/logcat/export"
        private const val LOGCAT_MIME_TYPE = "text/plain"
        private const val LOGCAT_FILE_PREFIX = "gstore-logcat-export-"
        private const val GSTORE_PACKAGE_PREFIX = "com.kangrio.gstore"
    }

    init {
        EntryPoint.applicationOnCreate()
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String?>?): Int {
        return 0
    }

    override fun getType(uri: Uri): String? {
        return if (uri.path == LOGCAT_PATH) LOGCAT_MIME_TYPE else null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        return null
    }

    override fun onCreate(): Boolean {
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String?>?,
        selection: String?,
        selectionArgs: Array<out String?>?,
        sortOrder: String?
    ): Cursor? {
        return null
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String?>?): Int {
        return 0
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri.path != LOGCAT_PATH) {
            throw FileNotFoundException("Unsupported provider path: ${uri.path}")
        }

        if (mode != "r") {
            throw FileNotFoundException("Logcat export is read-only")
        }

        checkGStoreCaller()

        val cacheDir = context?.cacheDir ?: throw FileNotFoundException("Provider context is unavailable")
        pruneOldLogcatExports(cacheDir)

        val exportFile = File.createTempFile(LOGCAT_FILE_PREFIX, ".txt", cacheDir)
        try {
            val process = ProcessBuilder("logcat", "-d", "-v", "threadtime")
                .redirectErrorStream(true)
                .redirectOutput(exportFile)
                .start()
            process.waitFor()
            if (process.exitValue() != 0) {
                throw IOException("logcat exited with status ${process.exitValue()}")
            }

            return ParcelFileDescriptor.open(exportFile, ParcelFileDescriptor.MODE_READ_ONLY)
        } catch (exception: Exception) {
            exportFile.delete()
            throw FileNotFoundException("Could not collect logcat: ${exception.message}").apply {
                initCause(exception)
            }
        }
    }

    private fun checkGStoreCaller() {
        val callingUid = Binder.getCallingUid()
        val callingPackages = context?.packageManager?.getPackagesForUid(callingUid).orEmpty()
        if (callingPackages.none(::isGStorePackage)) {
            throw SecurityException("Only GStore can export this app's logcat")
        }
    }

    private fun isGStorePackage(packageName: String): Boolean {
        return packageName.startsWith(GSTORE_PACKAGE_PREFIX)
    }

    private fun pruneOldLogcatExports(cacheDir: File) {
        val expiryTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
        cacheDir.listFiles { file -> file.name.startsWith(LOGCAT_FILE_PREFIX) }
            ?.filter { it.lastModified() < expiryTime }
            ?.forEach { it.delete() }
    }
}