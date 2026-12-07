/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension.netflix;

import com.kangrio.extension.LogUtils;
import com.kangrio.extension.Utils;
import com.kangrio.extension.data.AppInfo;

public class NetflixDontKill {
    private static final String TAG = "NetflixDontKill";
    private static final String NETFLIX_PACKAGE_NAME = "com.netflix.mediaclient";

    public static void init() {
        try {
            AppInfo appInfo = Utils.getAppInfo();
            String packageName = appInfo.packageName();
            if (!NETFLIX_PACKAGE_NAME.equals(packageName)) {
                LogUtils.d(TAG, "Not Netflix package: " + packageName);
                return;
            }

            System.loadLibrary("netflix_dont_kill");
        } catch (Throwable e) {
            LogUtils.w(TAG, "init: " + e.getMessage());
        }
    }
}