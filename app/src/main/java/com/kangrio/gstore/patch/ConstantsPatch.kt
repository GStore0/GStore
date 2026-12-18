/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch

object ConstantsPatch {
    const val GITHUB_API_URL = "https://api.github.com/repositories"
    const val GITHUB_SELF_REPO_ID = "1228674301"
    const val GITHUB_API_REPO_URL = "${GITHUB_API_URL}/${GITHUB_SELF_REPO_ID}"
    const val GITHUB_APPS_REPO_ID = "1301975707"
    const val UPDATE_APPS_URL = "${GITHUB_API_URL}/${GITHUB_APPS_REPO_ID}/releases/latest"

    const val PATCH_APP_COMPONENT_FACTORY_CLASS = "com.kangrio.extension.SpoofAppComponentFactory"
    const val META_DATA_SPOOFED_CERTIFICATES = "org.microg.gms.spoofed_certificates"
    const val META_DATA_PATCH_VERSION_CODE = "com.kangrio.extension.patch_version_code"
    const val META_DATA_ENABLE_CRASH_REPORT = "com.kangrio.extensions.enable_crash_report"

    const val MORPHE_PATCHES_TAGS_URL = "https://raw.githubusercontent.com/MorpheApp/morphe-patches/refs/tags"
    const val MORPHE_PATCHES_RELEASE_URL = "https://api.github.com/repos/MorpheApp/morphe-patches/releases"
    const val APK_MIRROR_BASE_URL = "https://www.apkmirror.com/apk"

    // Prefs
    const val USE_MORPHE_PATCH_IF_AVAILABLE = "use_morphe_patch_if_available"
    const val PREFERENCE_MORPHE_LATEST_PATCH_VERSION = "PREFERENCE_MORPHE_LATEST_PATCH_VERSION"
    const val PREFERENCE_MORPHE_PATCH_VERSION = "PREFERENCE_MORPHE_PATCH_VERSION"
    const val PREFERENCE_UPDATES_FORCE = "PREFERENCE_UPDATES_FORCE"
    const val PREFERENCE_IGNORE_UPDATE_WEBVIEW = "PREFERENCE_IGNORE_UPDATE_WEBVIEW"
    const val PREFERENCE_INSTALL_OPTIONS = "PREFERENCE_INSTALL_OPTIONS"
    const val PREFERENCE_ENABLE_PLAY_TAB = "PREFERENCE_ENABLE_PLAY_TAB"
}