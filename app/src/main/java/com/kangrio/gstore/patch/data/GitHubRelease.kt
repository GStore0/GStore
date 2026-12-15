/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tag_name: String = String(),
    @SerialName("name") val name: String = String(),
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("body") val body: String = String(),
    @SerialName("assets") val assets: List<Asset> = emptyList(),
    @SerialName("published_at") val published_at: String = String()
) {
    fun getPublishTimestamp(): Long = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(published_at)?.time ?: 0L
    }.getOrDefault(0L)
}

@Serializable
data class Asset(
    @SerialName("name") val name: String = String(),
    @SerialName("browser_download_url") val browser_download_url: String = String(),
    @SerialName("size") val size: Long = 0,
    @SerialName("digest") var digest: String = String()
) {
    val sha256: String
        get() = digest.removePrefix("sha256:")
}