/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension;

import android.app.AppComponentFactory;
import android.app.Application;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.kangrio.extension.activity.ActivityLifecycleCallbacks;
import com.kangrio.extension.hook.TamperBypass;
import com.kangrio.extension.webview.WebViewUpgrader;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EntryPoint {
    private static final String TAG = "EntryPoint";
    private static Handler mainHandler;
    private static ExecutorService executor;
    private static boolean isApplicationOnCreateCalled = false;
    private static boolean isAfterApplicationCreatedCalled = false;
    private static boolean isBeforeApplicationCreated = false;
    private static boolean isAfterAppComponentFactoryCreated = false;
    private static boolean isBeforeAppComponentFactoryCreated = false;

    private static synchronized void initialize() {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }

        if (executor == null) {
            executor = Executors.newSingleThreadExecutor();
        }
    }

    public static void execute(Runnable task) {
        initialize();
        executor.execute(task);
    }

    public static void post(Runnable task) {
        initialize();
        mainHandler.post(task);
    }

    public static void beforeAppComponentFactoryCreated() {
        if (isBeforeAppComponentFactoryCreated) return;

        LogUtils.i(TAG, "beforeAppComponentFactoryCreated");
        isBeforeAppComponentFactoryCreated = true;

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                HiddenApiBypass.addHiddenApiExemptions("L");
            }
            TamperBypass.init();
        } catch (Throwable ignore) {
        }
    }

    public static void afterAppComponentFactoryCreated(AppComponentFactory appComponentFactory) {
        if (isAfterAppComponentFactoryCreated) return;

        LogUtils.i(TAG, "afterAppComponentFactoryCreated: " + appComponentFactory);
        isAfterAppComponentFactoryCreated = true;

        try {
        } catch (Throwable ignore) {
        }
    }

    public static void beforeApplicationCreated() {
        if (isBeforeApplicationCreated) return;

        LogUtils.i(TAG, "beforeApplicationCreated");
        isBeforeApplicationCreated = true;

        try {
            PackageManagerProxy.init();
        } catch (Throwable ignore) {
        }
    }

    public static void afterApplicationCreated(Application application) {
        if (isAfterApplicationCreatedCalled || application == null) return;

        LogUtils.i(TAG, "afterApplicationCreated: " + application);
        isAfterApplicationCreatedCalled = true;

        try {
            application.registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks());
        } catch (Throwable ignore) {
        }
    }

    public static void applicationOnCreate(Application application) {
        if (isApplicationOnCreateCalled || application == null) return;

        LogUtils.i(TAG, "applicationOnCreate: " + application);
        isApplicationOnCreateCalled = true;

        try {
            PackageReceiver.registerPackageReceiver(application);
            WebViewUpgrader.upgrade(application);
        } catch (Throwable ignore) {
        }
    }
}
