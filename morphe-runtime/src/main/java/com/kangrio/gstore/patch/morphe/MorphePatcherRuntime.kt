/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.morphe

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import app.morphe.patcher.Patcher
import app.morphe.patcher.PatcherConfig
import app.morphe.patcher.PatcherProgress
import app.morphe.patcher.PatcherTask
import app.morphe.patcher.apk.ApkMerger
import app.morphe.patcher.apk.ApkUtils.applyTo
import app.morphe.patcher.patch.Patch
import app.morphe.patcher.patch.PatchLoader
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.loadPatchesFromDex
import com.kangrio.morphe.BuildConfig
import kotlinx.coroutines.runBlocking
import org.w3c.dom.Element
import java.io.File

@Keep
class MorphePatcherRuntime(
    val context: Context,
    val packageName: String,
    val bundleFile: File,
    val currentVersion: String
) {
    private val patcherDir = File(context.cacheDir, "morphe").apply { mkdirs() }
    private val packageDir = File(patcherDir, packageName).apply { mkdirs() }
    private val workDir = File(packageDir, "patch_${System.currentTimeMillis()}").apply { mkdirs() }
    private val baseApkFile = File(packageDir, "original.apk").apply { delete() }
    private val filterOut = listOf("MicroG", "GmsCore", "Custom branding")

    fun moveTo(from: File, destination: File): File {
        from.renameTo(destination)
        return destination
    }

    fun patch(apksDir: File, outputFile: File, onProgress: (String) -> Unit): Map<Boolean, File> {

        var result = mapOf<Boolean, File>()
        runBlocking {
            result = applyPatch(apksDir, outputFile, onProgress)
        }

        return result
    }

    fun morpheVersionPatch(patchVersion: String): Patch {
        return app.morphe.patcher.patch.patch(default = true, name = "Morphe version") {
            execute {
                document("AndroidManifest.xml").use { document ->
                    val applicationNode = document
                        .getElementsByTagName("application")
                        .item(0) as Element

                    applicationNode.appendChild(
                        document.createElement("meta-data").apply {
                            setAttribute("android:name", "morphe_version")
                            setAttribute("android:value", patchVersion)
                        }

                    )
                }
            }
        }
    }

    fun applyPatch(apksDir: File, outputFile: File, onProgress: (String) -> Unit): Map<Boolean, File> {
        try {
            packageDir.deleteRecursively()

            onProgress("Merging APKs...")
            ApkMerger().merge(apksDir, baseApkFile)

            onProgress("Downloading patches...")
            val patches = getLatestPatchDex() ?: return mapOf(false to moveTo(baseApkFile, outputFile))

            onProgress("Checking for patches...")
            val selectedPatches = selectPatches(
                patches = patches,
                packageName = packageName,
                versionName = null,
            )

            if (selectedPatches.isEmpty()) {
                return mapOf(false to moveTo(baseApkFile, outputFile))
            }

            return runCatching {
                applyPatches(
                    patches = selectedPatches,
                    workDir = workDir,
                    outputFile = outputFile,
                    onProgress
                )

                mapOf(true to outputFile)
            }.onFailure {
                it.printStackTrace()
                moveTo(baseApkFile, outputFile)
            }.getOrDefault(mapOf(false to outputFile))
        } finally {
            packageDir.deleteRecursively()
        }
    }

    private fun getLatestPatchDex(): PatchLoader.Dex? {
        val patchBundle = bundleFile
        val patchesDex = try {
            patchBundle.setReadOnly()
            loadPatchesFromDex(setOf(patchBundle), patchBundle.parentFile)
        } catch (e: Throwable) {
            e.printStackTrace()
            return null
        } finally {
            patchBundle.setWritable(true)
        }
        return patchesDex
    }

    private fun selectPatches(
        patches: Set<Patch>,
        packageName: String,
        versionName: String?
    ): Set<Patch> {
        return patches
            .asSequence()
            .filter { patch ->
                patch.compatibility?.any { compatibility ->
                    compatibility.packageName == packageName &&
                            compatibility.targets.any { target ->
                                if (versionName == null) true else target.version == versionName
                            }
                } ?: false
            }
            .filterNot { patch ->
                filterOut.any { name ->
                    patch.name?.contains(name, ignoreCase = true) == true
                }
            }
            .toSet()
    }

    private fun applyPatches(
        patches: Set<Patch>,
        workDir: File,
        outputFile: File,
        onProgress: (String) -> Unit
    ) {
        onProgress("Preparing...")
        workDir.mkdirs()
        outputFile.delete()

        val startTime = System.currentTimeMillis()

        var currentTask: PatcherTask? = null

        val progress = PatcherProgress { task, done, total ->
            if (currentTask != task) {
                currentTask = task
                when (task) {
                    PatcherTask.DECODING_DEX -> onProgress("Decoding DEX...")
                    PatcherTask.COMPILING_DEX -> onProgress("Compiling DEX...")
                    PatcherTask.EXTRACTING_RESOURCES -> onProgress("Extracting resources...")
                    PatcherTask.DECODING_RESOURCES -> onProgress("Decoding resources...")
                    PatcherTask.COMPILING_RESOURCES -> onProgress("Compiling resources...")
                    PatcherTask.WRITING_APK -> onProgress("Writing APK...")
                    else -> Unit
                }
            }
        }

        val result = Patcher(
            PatcherConfig(
                apkFile = baseApkFile,
                temporaryFilesPath = workDir,
                targetPatcherVersion = BuildConfig.MORPHE_PATCHER_VERSION_NAME,
                progress = progress
            )
        ).use { patcher ->
            patcher += patches + morpheVersionPatch(currentVersion)

            runBlocking {
                patcher().collect { result ->
                    if (result.exception != null) {
                        Log.i(TAG, "Applying: \"${result.patch}\" failed:\n${result.exception}")
                        onProgress("Applying: ${result.patch} failed, ${result.exception?.message}")
                    } else {
                        Log.i(TAG, "Applying: \"${result.patch}\" succeeded")
                        onProgress("Applying: ${result.patch} succeeded")
                    }
                }
            }
            onProgress("Repacking...")
            patcher.get()
        }

        result.applyTo(outputFile)

        Log.d(
            TAG,
            "Patch finished: ${result.dexFiles}, ${result.resources}, ${System.currentTimeMillis() - startTime}ms"
        )
    }

    companion object {
        private const val TAG = "MorphePatcher"
    }
}
