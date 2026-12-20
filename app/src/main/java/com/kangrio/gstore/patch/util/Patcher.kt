/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.util

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Base64
import com.kangrio.extensions.toast
import com.kangrio.gstore.BuildConfig
import com.kangrio.gstore.R
import com.kangrio.gstore.patch.ConstantsPatch
import com.kangrio.gstore.patch.morphe.MorpheApp
import com.kangrio.gstore.patch.morphe.MorphePatcherBridge
import com.kangrio.gstore.patch.state.PatchProgressState
import com.kangrio.gstore.util.Preferences
import com.reandroid.apk.ApkModule
import com.reandroid.app.AndroidManifest
import com.reandroid.archive.ByteInputSource
import com.reandroid.arsc.chunk.TableBlock
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock
import com.reandroid.arsc.chunk.xml.ResXmlAttribute
import com.reandroid.arsc.chunk.xml.ResXmlElement
import com.reandroid.arsc.coder.ValueCoder
import com.reandroid.arsc.value.DataType
import com.reandroid.arsc.value.Entry
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.math.abs

/**
 * Avoid modifying the DEX to reduce patching time.
 */
class Patcher(val context: Context, val apkFiles: List<File>) : Closeable {
    private val progressMessages = apkFiles.flatMap {
        listOf(
            "Patching ${it.nameWithoutExtension}",
            "Signing ${it.nameWithoutExtension}"
        )
    }
    var signOnly: Boolean = false

    private val isMorpheApp: Boolean
        get() = packageName in MorpheApp.apps.keys && Preferences.getBoolean(context, ConstantsPatch.USE_MORPHE_PATCH_IF_AVAILABLE, true)

    private val patchDirectory: File
        get() = File(requireApkParent(), "patch").apply { mkdirs() }

    private val morpheDirectory: File
        get() = File(requireApkParent(), "morphe").apply { mkdirs() }

    val packageName: String by lazy {
        runCatching {
            apkFiles.firstNotNullOf { file ->
                if (!file.exists()) return@firstNotNullOf null
                ApkModule.loadApkFile(file).use { apkModule ->
                    apkModule.packageName.takeIf { it.isNotEmpty() }
                }
            }
        }.getOrDefault("")
    }

    val versionCode: Long by lazy {
        runCatching {
            apkFiles.firstNotNullOf { file ->
                if (!file.exists()) return@firstNotNullOf null
                ApkModule.loadApkFile(file).use {
                    it.versionCode.toLong()
                }
            }
        }.getOrDefault(0L)
    }

    fun start(): List<File> {
        if (packageName in MorpheApp.apps.keys && !Preferences.getBoolean(context, ConstantsPatch.USE_MORPHE_PATCH_IF_AVAILABLE, true)) {
            context.toast("This app support moprhe patches but not enable, please enable it in settings")
        }

        val outputDirectory = if (isMorpheApp) morpheDirectory else patchDirectory
        outputDirectory.mkdirs()

        getCachedOutputs(outputDirectory)?.let { return it }

        progressState.start(packageName, progressMessages)
        val signedApks = mutableListOf<File>()

        try {
            apkFiles.forEachIndexed { index, originalApk ->
                val patchedApk = patchSingle(index, originalApk)
                val signedApk = File(patchDirectory, originalApk.name)

                signApk(index, patchedApk, signedApk)
                signedApks += signedApk
                patchedApk.delete()
            }
        } catch (e: Exception) {
            progressState.finish()
            throw e
        }

        progressState.finish()
        val tmpFiles = toTmpFiles(signedApks)
        patchDirectory.deleteRecursively()

        if (!isMorpheApp) return tmpFiles

        return applyMorphePatches(tmpFiles)
    }

    fun toTmpFiles(files: List<File>): List<File> {
        val dir = File(context.cacheDir, "tmp_${System.currentTimeMillis()}").apply { mkdirs() }
        val tmpFiles = files.map {
            val tmp = File(dir, it.name).apply { createNewFile() }
            it.renameTo(tmp)
            tmp
        }
        return tmpFiles
    }

    fun startWithReplace() {
        val patchedApks = start()
        apkFiles.forEach { file ->
            val index = patchedApks.map { it.name }.indexOf(file.name)
            patchedApks[index].renameTo(file)
        }
        patchedApks.firstOrNull()?.parentFile?.deleteRecursively()
    }

    fun applyMorphePatch(apkFiles: List<File>, onProgress: (String) -> Unit = {}): Map<Boolean, File> {
        val baseFile = apkFiles.first { file ->
            ApkModule.loadApkFile(file).use {
                isBaseModule(it)
            }
        }
        val outputFile = File(morpheDirectory, baseFile.name)
        return MorphePatcherBridge.patch(context, packageName, apkFiles.first().parentFile, outputFile, onProgress)
    }

    private fun applyMorphePatches(signedApks: List<File>): List<File> {
        val messages = listOf("Applying Morphe patches...", "Signing patched APK...")
        progressState.start(packageName, messages)

        try {
            progressState.beginStep(0, messages[0])
            morpheDirectory.deleteRecursively()
            val morpheFiles = signedApks.map {
                val out = File(morpheDirectory, it.name).apply { createNewFile() }
                it.renameTo(out)
                out
            }
            signedApks.firstOrNull()?.parentFile?.deleteRecursively()

            val patchedApk = applyMorphePatch(morpheFiles) {
                progressState.updateStep(0, it)
            }
            val success = patchedApk.keys.first()
            if (success) {
                progressState.completeStep(0)
            } else {
                progressState.failStep(0, "Applying Morphe patches failed")
            }

            progressState.beginStep(1, messages[1])
            val patchedApkFile = patchedApk.values.first()
            val outputFile = File(morpheDirectory, patchedApkFile.name)
            try {
                ApkSignerHelper.signApk(context, patchedApkFile, outputFile)
            } catch (e: Exception) {
                progressState.failStep(1, e.message ?: "Failed to sign $packageName")
                throw e
            }
            check(outputFile.isFile && outputFile.length() > 0L) {
                "Signing did not produce an output APK: ${outputFile.absolutePath}"
            }
            val dummies = createDummy(outputFile.parentFile!!)

            val outFiles = listOf(outputFile) + dummies
            val tmpFiles = toTmpFiles(outFiles)
            morpheDirectory.deleteRecursively()

            progressState.completeStep(1)
            return tmpFiles
        } finally {
            progressState.finish()
        }
    }

    private fun createDummy(outputDirectory: File): List<File> {
        val splits = outputDirectory.listFiles()!!.filter { file ->
            ApkModule.loadApkFile(file).use {
                !isBaseModule(it)
            }
        }

        return splits.map { split ->
            val outputFile = File(outputDirectory, split.name)
            val apkModule = ApkModule()
            val tableBlock = TableBlock()
            val manifest = AndroidManifestBlock()
            apkModule.tableBlock = tableBlock
            apkModule.setManifest(manifest)

            tableBlock.newPackage(0x7f, packageName)
            manifest.packageName = packageName
            manifest.versionCode = versionCode.toInt()
            manifest.setSplitTypes("")
            manifest.setSplit(outputFile.nameWithoutExtension, true)

            manifest.setApplicationHasCode(false)

            apkModule.writeApk(outputFile)
            ApkSignerHelper.signApk(context, outputFile, outputFile)
            apkModule.destroy()
            outputFile
        }
    }

    private fun getCachedOutputs(directory: File): List<File>? {
        val files = directory.listFiles()
            ?.filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?: return null

        if (files.isEmpty()) return null

        if (files.size != apkFiles.size) return null
        return files.takeIf { it.all { file -> file.length() > 0L } }
    }

    private fun requireApkParent(): File {
        return requireNotNull(apkFiles.firstOrNull()?.absoluteFile?.parentFile) {
            "Could not determine APK parent directory"
        }
    }

    fun isBaseModule(apkModule: ApkModule): Boolean {
        return apkModule.hasAndroidManifest()
                && !apkModule.getAndroidManifest().isSplit()
    }

    fun patchSingle(fileIndex: Int, originalApk: File): File {
        val patchStepIndex = fileIndex * 2
        progressState.beginStep(patchStepIndex, progressMessages[patchStepIndex])

        val apkModule = ApkModule.loadApkFile(originalApk)
        if (!isBaseModule(apkModule) || signOnly) {
            apkModule.destroy()
            progressState.completeStep(patchStepIndex)
            return originalApk
        }

        val patchedApk = File.createTempFile("patched_${System.currentTimeMillis()}", ".apk")

        try {
            addAppInfo(apkModule)
            addNativeLibsToApk(apkModule)
            patchAndroidManifest(apkModule, getSignatureBase64(apkModule))
            addPatchedDexToApk(apkModule)
            replaceMicroGProfiles(apkModule)
            addEntryProvider(apkModule)

            apkModule.writeApk(patchedApk)
            apkModule.destroy()
        } catch (e: Exception) {
            progressState.failStep(patchStepIndex, e.message ?: "Failed on ${originalApk.name}")
        } finally {
            apkModule.destroy()
        }

        progressState.completeStep(patchStepIndex)
        return patchedApk
    }

    fun addEntryProvider(apkModule: ApkModule) {
        val application: ResXmlElement = apkModule.androidManifest.applicationElement
        val packageName = apkModule.packageName

        val firstProviderIndex = application.elements.asSequence().indexOfFirst {
            it.name == AndroidManifest.TAG_provider
        }

        val provider = application.newElementAt(abs(firstProviderIndex), AndroidManifest.TAG_provider).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "com.kangrio.extension.provider.ProviderProxy"
            getOrCreateAndroidAttribute(AndroidManifest.NAME_authorities, android.R.attr.authorities).valueAsString = "$packageName.extension.provider.ProviderProxy"
            getOrCreateAndroidAttribute(AndroidManifest.NAME_exported, android.R.attr.exported).valueAsBoolean = true
            getOrCreateAndroidAttribute("initOrder", android.R.attr.initOrder).setDataAsHex(Int.MAX_VALUE)
        }
        provider.newElement(AndroidManifest.TAG_meta_data).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "com.kangrio.gstore.logcat"
            getOrCreateAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).valueAsBoolean = true
        }
    }

    fun signApk(
        fileIndex: Int,
        apkFile: File,
        outputFile: File
    ): File {
        val patchStepIndex = fileIndex * 2 + 1
        progressState.beginStep(patchStepIndex, progressMessages[patchStepIndex])
        try {
            ApkSignerHelper.signApk(context, apkFile, outputFile)
        } catch (e: Exception) {
            progressState.failStep(patchStepIndex, e.message ?: "Failed on ${apkFile.name}")
        }
        progressState.completeStep(patchStepIndex)
        return outputFile
    }

    private fun getSignatureBase64(apkModule: ApkModule): String {
        for (signature in apkModule.apkSignatureBlock) {
            if (signature.id.name() in listOf("v1", "V2", "V3", "V31")) {
                val base64Signature = Base64.encodeToString(
                    signature.certificates.next().certificateBytes,
                    Base64.DEFAULT
                )
                return base64Signature
            }
        }
        return ""
    }

    fun addMetaData(apkModule: ApkModule, name: String, value: Any, valueType: DataType = ValueType.STRING) {
        val application: ResXmlElement = apkModule.androidManifest.applicationElement

        application.newElement(AndroidManifest.TAG_meta_data).apply {
            createAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = name
            when (valueType) {
                ValueType.BOOLEAN -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).valueAsBoolean = value as Boolean
                ValueType.DEC -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).setValueAsDecimal(value as Int)
                ValueType.HEX -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).setValueAsDecimal(value as Int)
                ValueType.FLOAT -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).valueAsFloat = value as Float
                ValueType.STRING -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).valueAsString = value.toString()
                ValueType.REFERENCE -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).valueAsResourceId = value as Int
                else -> createAndroidAttribute(AndroidManifest.NAME_value, android.R.attr.value).valueAsString = value.toString()
            }
        }
    }

    fun addPermission(apkModule: ApkModule, name: String) {
        val manifest = apkModule.androidManifest.manifestElement
        val permissionExist =
            manifest.getElements(AndroidManifest.TAG_uses_permission)?.asSequence()?.any {
                it.getOrCreateAndroidAttribute(
                    AndroidManifest.NAME_name,
                    android.R.attr.name
                ).valueAsString == name
            } == true
        if (permissionExist) return

        val position = manifest.lastIndexOf(AndroidManifest.TAG_uses_permission) + 1
        manifest.newElementAt(position, AndroidManifest.TAG_uses_permission).apply {
            createAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = name
        }
    }

    private fun patchAndroidManifest(apkModule: ApkModule, signatureData: String) {
        /**
         * Fix missing GMS when package is installed.
         * See: https://github.com/kangrio/AuroraStore-BYD/issues/18.
         */
        addPermission(apkModule, "android.permission.QUERY_ALL_PACKAGES")

        val application: ResXmlElement = apkModule.androidManifest.applicationElement

        application.getOrCreateAndroidAttribute(
            "appComponentFactory", if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) android.R.attr.appComponentFactory else 0
        ).valueAsString = ConstantsPatch.PATCH_APP_COMPONENT_FACTORY_CLASS
        addMetaData(apkModule, ConstantsPatch.META_DATA_SPOOFED_CERTIFICATES, signatureData)
        addMetaData(apkModule, ConstantsPatch.META_DATA_PATCH_VERSION_CODE, BuildConfig.PATCH_VERSION_CODE, ValueType.DEC)
//        addReceiver(apkModule)

        // source https://github.com/microg/GmsCore/blob/master/play-services-core/src/huawei/AndroidManifest.xml
        if (isMicroG(apkModule)) {
            applyMicroGSettings(apkModule)
            exportAskPackageOverrideActivity(apkModule)
            addAccountManagerActivity(apkModule)
        }
    }

    fun addReceiver(apkModule: ApkModule) {
        val application: ResXmlElement = apkModule.androidManifest.applicationElement

        val packageActions = listOf(
            Intent.ACTION_PACKAGE_ADDED,
            Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_PACKAGE_FULLY_REMOVED,
            Intent.ACTION_PACKAGE_REPLACED
        )

        val receiver = application.newElement(AndroidManifest.TAG_receiver).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "com.kangrio.extension.Receiver"
            getOrCreateAndroidAttribute(AndroidManifest.NAME_exported, android.R.attr.exported).valueAsBoolean = true
        }

        val intentFilter = receiver.newElement(AndroidManifest.TAG_intent_filter)
        packageActions.forEach { action ->
            intentFilter.newElement(AndroidManifest.TAG_action).apply {
                getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = action
            }
        }

        intentFilter.newElement(AndroidManifest.TAG_data).apply {
            getOrCreateAndroidAttribute("scheme", android.R.attr.scheme).valueAsString = "package"
        }
    }

    fun addAccountManagerActivity(apkModule: ApkModule) {
        val application = apkModule.androidManifest.applicationElement

        val activity = application.newElement(AndroidManifest.TAG_activity).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "com.kangrio.extension.AccountManagerActivity"
            getOrCreateAndroidAttribute(AndroidManifest.NAME_exported, android.R.attr.exported).valueAsBoolean = true
        }

        val intentFilter = activity.newElement(AndroidManifest.TAG_intent_filter).apply {
            getOrCreateAndroidAttribute("priority", android.R.attr.priority).setValueAsDecimal(1000)
        }
        intentFilter.newElement(AndroidManifest.TAG_action).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "android.settings.ACCOUNT_SETTINGS"
        }
        intentFilter.newElement(AndroidManifest.TAG_action).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "android.settings.SYNC_SETTINGS"
        }

        intentFilter.newElement(AndroidManifest.TAG_category).apply {
            getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString = "android.intent.category.DEFAULT"
        }
    }

    fun exportAskPackageOverrideActivity(apkModule: ApkModule) {
        val application: ResXmlElement = apkModule.androidManifest.applicationElement
        val askPackageOverrideActivity = application.elements.asSequence().firstOrNull { element ->
            element.getOrCreateAndroidAttribute(AndroidManifest.NAME_name, android.R.attr.name).valueAsString == "org.microg.gms.auth.AskPackageOverrideActivity"
        }
        askPackageOverrideActivity?.let {
            it.getOrCreateAndroidAttribute(AndroidManifest.NAME_exported, android.R.attr.exported).valueAsBoolean = true
        }
    }

    fun applyMicroGSettings(apkModule: ApkModule) {
        addMicroGSettings(apkModule, "device_profile", "bullhead_27", ValueType.STRING)

        addMicroGSettings(apkModule, "checkin_enable_service", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "gcm_enable_mcs_service", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "auth_manager_visible", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "auth_include_android_id", false, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "auth_strip_device_name", true, ValueType.BOOLEAN)
//        addMicroGSettings(apkModule, "auth_two_step_verification", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "auth_allow_find_devices", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "droidguard_enabled", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "safetynet_enabled", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_billing", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_licensing_purchase_free_apps", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_licensing", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_asset_delivery", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_device_sync", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_split_install", false, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "game_allow_create_player", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "allow_upload_game_played", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "vending_apps_install", true, ValueType.BOOLEAN)

        /**  location settings
         * Row: 0
         * location_wifi_mls=1,
         * location_wifi_moving=0,
         * location_wifi_learning=1,
         * location_wifi_caching=1,
         * location_cell_mls=1,
         * location_cell_learning=1,
         * location_cell_caching=1,
         * location_geocoder_nominatim=1,
         * location_ichnaea_endpoint=NULL,
         * location_online_source=positon,
         * location_ichnaea_contribute=0
         */
        addMicroGSettings(apkModule, "location_wifi_mls", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_wifi_moving", false, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_wifi_learning", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_wifi_caching", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_cell_mls", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_cell_learning", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_cell_caching", true, ValueType.BOOLEAN)
        addMicroGSettings(apkModule, "location_geocoder_nominatim", true, ValueType.BOOLEAN)
//            addMicroGSettings(apkModule, "location_ichnaea_endpoint", "", ValueType.STRING)
        addMicroGSettings(apkModule, "location_online_source", "position", ValueType.STRING)
        addMicroGSettings(apkModule, "location_ichnaea_contribute", false, ValueType.BOOLEAN)
    }

    fun addMicroGSettings(apkModule: ApkModule, name: String, value: Any, valueType: DataType) {
        addMetaData(apkModule, "$MICROG_SETTINGS_PROVIDER_AUTHORITY.$name", value, valueType)
    }

    fun addPatchedDexToApk(apkModule: ApkModule) {
        val entryName = "assets/gstore/extension.dex"

        val dexBytes = ZipInputStream(context.assets.open("patches.zip").buffered()).use { zip ->
            generateSequence { zip.nextEntry }
                .firstOrNull { it.name == entryName }
                ?: error("$entryName not found in patches.zip")

            zip.readBytes()
        }
        val extensionClassesDex = ByteInputSource(dexBytes, entryName)
        apkModule.add(extensionClassesDex)

        val classesDexName = "classes${
            apkModule.listDexFiles()
                .filter { it.name.startsWith("classes") && !it.name.contains("/") }.size + 1
        }.dex"
        val classesDex = ByteInputSource(dexBytes, classesDexName)
        apkModule.add(classesDex)
    }

    fun addNativeLibsToApk(apkModule: ApkModule) {
        val targetAbis = apkModule.zipEntryMap.listInputSources()
            .map { it.alias }
            .filter { it.startsWith("lib/") }
            .map { it.split("/")[1] }
            .toSet()

        ZipInputStream(context.assets.open("patches.zip").buffered()).use { zip ->
            generateSequence { zip.nextEntry }
                .filter { !it.isDirectory && it.name.startsWith("lib/") && it.name.endsWith(".so") }
                .filter { targetAbis.isEmpty() || it.name.split("/")[1] in targetAbis }
                .forEach { entry ->
                    apkModule.add(ByteInputSource(zip.readBytes(), entry.name))
                }
        }

        // extract native libs
        val application = apkModule.androidManifest.applicationElement
        application.getOrCreateAndroidAttribute(AndroidManifest.NAME_extractNativeLibs, android.R.attr.extractNativeLibs).apply {
            valueAsBoolean = true
        }
    }

    fun isMicroG(apkModule: ApkModule): Boolean {
        return apkModule.packageName == MICROG_PACKAGE_NAME
    }

    fun replaceMicroGProfiles(apkModule: ApkModule) {
        if (apkModule.packageName != MICROG_PACKAGE_NAME) return

        val profileXmlBytes = context.resources
            .openRawResource(R.raw.profile_pixel_xl_10)
            .use { it.readBytes() }
        val profileXml = ByteInputSource(profileXmlBytes, "res/xml/profile_pixel_xl_10.xml")
        apkModule.add(profileXml)

        val tableBlock = apkModule.tableBlock
        val packageBlock = tableBlock.getPackageBlockById(0x7f)
        val xmlType = packageBlock.getOrCreateTypeBlock("", "xml")
        val entry = xmlType.getOrCreateEntry("profile_bullhead_27")
        entry.valueAsString = "res/xml/profile_pixel_xl_10.xml"
    }

    fun generateAppInfo(apkModule: ApkModule): String {
        val manifest = apkModule.androidManifest
        val application = manifest.applicationElement

        val appName = getAppName(apkModule)
        val packageName = manifest.packageName ?: ""
        val versionName = manifest.versionName ?: ""
        val versionCode = manifest.versionCode ?: -1

        val appComponentFactoryClass = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attributeAppComponentFactory = application.searchAttributeByResourceId(android.R.attr.appComponentFactory)
            attributeAppComponentFactory?.dataAsString ?: ""
        } else {
            ""
        }

        val json = JSONObject()
        json.put("appName", appName)
        json.put("packageName", packageName)
        json.put("appComponentFactoryClass", appComponentFactoryClass)
        json.put("versionName", versionName)
        json.put("versionCode", versionCode)
        return json.toString()
    }

    fun getAppName(apkModule: ApkModule): String = runCatching {
        val manifest = apkModule.androidManifest
        val application = manifest.applicationElement

        val attributeLabel = application.searchAttributeByResourceId(android.R.attr.label)
        if (attributeLabel.dataType == DataType.STRING) {
            return attributeLabel.dataAsString
        }
        val resourceId = attributeLabel.data

        val tableBlock = apkModule.tableBlock
        val entryList = tableBlock.resolveReference(resourceId)

        getValueAsString(entryList.first()) ?: apkModule.packageName
    }.getOrDefault(apkModule.packageName)

    private fun getValueAsString(entry: Entry): String? {
        val resValue = entry.getResValue() ?: return null
        val valueType = resValue.dataType
        if (valueType == DataType.STRING) {
            return resValue.getDataAsString()
        }

        val decoded = ValueCoder.decode(valueType, resValue.getData())
        return decoded
    }

    fun addAppInfo(apkModule: ApkModule) {
        val appInfoJson = generateAppInfo(apkModule)
        val jsonFile = ByteInputSource(appInfoJson.toByteArray(), "assets/gstore/app_info.json")
        apkModule.add(jsonFile)
    }

    override fun close() {
        patchDirectory.deleteRecursively()
        morpheDirectory.deleteRecursively()
    }

    companion object {
        private const val MICROG_PACKAGE_NAME = "com.google.android.gms"
        private const val MICROG_SETTINGS_PROVIDER_AUTHORITY = "org.microg.gms.settings"

        val progressState = PatchProgressState()
    }
}

fun AndroidManifestBlock.setSplitTypes(type: String) {
    val manifest = this.manifestElement
    if (manifest != null) {
        val attribute: ResXmlAttribute = manifest.getOrCreateAttribute(AndroidManifest.NAME_splitTypes, 0)
        attribute.valueAsString = type
    }
}

fun AndroidManifestBlock.setApplicationHasCode(hasCode: Boolean) {
    val applicationElement = this.getOrCreateApplicationElement()
    val hasCodeAttribute = applicationElement.getOrCreateAndroidAttribute("hasCode", android.R.attr.hasCode)
    hasCodeAttribute.valueAsBoolean = hasCode
}

var ResXmlAttribute.valueAsBoolean: Boolean
    get() = this.dataAsBoolean
    set(value) {
        this.setValueAsBoolean(value)
    }

fun ResXmlAttribute.setValueAsDecimal(value: Int) {
    this.setDataAsDecimal(value)
}

var ResXmlAttribute.valueAsFloat: Float
    get() = this.dataAsFloat
    set(value) {
        this.setDataAsFloat(value)
    }

var ResXmlAttribute.valueAsResourceId: Int
    get() = this.dataAsResourceId
    set(value) {
        this.setDataAsResourceId(value)
    }

var ResXmlAttribute.valueAsString: String
    get() = this.dataAsString
    set(value) {
        this.dataAsString = value
    }

var Entry.valueAsString: String
    get() = this.dataAsString
    set(value) {
        this.dataAsString = value
    }

object ValueType {
    val BOOLEAN = DataType.BOOLEAN
    val DEC = DataType.DEC
    val HEX = DataType.HEX
    val FLOAT = DataType.FLOAT
    val STRING = DataType.STRING
    val REFERENCE = DataType.REFERENCE
}