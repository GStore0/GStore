/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension.hook;

import com.kangrio.extension.LogUtils;
import com.kangrio.extension.Utils;
import com.kangrio.extension.data.AppInfo;

import java.util.List;

public class TamperBypass {
    private static final String TAG = "TamperBypass";
    private static final List<String> WHITE_LIST_PACKAGES_NAME = List.of(
            "com.netflix.mediaclient"
    );

    public static void init() {
        try {
            AppInfo appInfo = Utils.getAppInfo();
            String packageName = appInfo.packageName();
            if (!WHITE_LIST_PACKAGES_NAME.contains(packageName)) {
                LogUtils.d(TAG, "Not in white list package: " + packageName);
                return;
            }

            System.loadLibrary("tamper_bypass");
        } catch (Throwable e) {
            LogUtils.w(TAG, "init: " + e.getMessage());
        }
    }
}