/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension.data;

public record AppInfo(
        String name,
        String packageName,
        String appComponentFactoryClass,
        String versionName,
        long versionCode
) {
}
