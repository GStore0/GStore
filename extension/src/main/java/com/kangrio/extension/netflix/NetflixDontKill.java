package com.kangrio.extension.netflix;

import com.kangrio.extension.LogUtils;
import com.kangrio.extension.Utils;

public class NetflixDontKill {
    private static final String TAG = "NetflixDontKill";
    private static final String NETFLIX_PACKAGE_NAME = "com.netflix.mediaclient";

    public static void init() {
        String packageName = Utils.getPackageName();
        if (!NETFLIX_PACKAGE_NAME.equals(packageName)) {
            LogUtils.d(TAG, "Not Netflix package: " + packageName);
            return;
        }

        try {
            System.loadLibrary("netflix_dont_kill");
        } catch (Throwable e) {
            LogUtils.w(TAG, "init: " + e.getMessage());
        }
    }
}