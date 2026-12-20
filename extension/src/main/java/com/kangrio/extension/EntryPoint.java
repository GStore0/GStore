/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension;

import static com.kangrio.extension.Utils.originalObjectToString;
import static com.kangrio.extension.Utils.runCatchingAll;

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
    private static boolean isBeforeAppComponentFactoryCreatedCalled = false;
    private static boolean isAfterAppComponentFactoryCreatedCalled = false;
    private static boolean isBeforeApplicationCreatedCalled = false;
    private static boolean isAfterApplicationCreatedCalled = false;
    private static boolean isApplicationOnCreateCalled = false;

    private static synchronized void initialize() {
        if (mainHandler == null) {
            mainHandler = new Handler(Looper.getMainLooper());
        }

        if (executor == null) {
            executor = Executors.newSingleThreadExecutor();
        }
    }

    public synchronized void execute(Runnable task) {
        initialize();
        executor.execute(task);
    }

    public synchronized void post(Runnable task) {
        initialize();
        mainHandler.post(task);
    }

    public static synchronized void beforeAppComponentFactoryCreated() {
        if (isBeforeAppComponentFactoryCreatedCalled || Utils.isZygoteProcess()) return;

        runCatchingAll(
                () -> LogUtils.i(TAG, "beforeAppComponentFactoryCreated"),
                () -> TamperBypass.init()
        );

        isBeforeAppComponentFactoryCreatedCalled = true;
    }

    public static synchronized void afterAppComponentFactoryCreated(AppComponentFactory appComponentFactory) {
        if (isAfterAppComponentFactoryCreatedCalled || Utils.isZygoteProcess()) return;

        runCatchingAll(
                () -> LogUtils.i(TAG, "afterAppComponentFactoryCreated: " + originalObjectToString(appComponentFactory))
        );

        isAfterAppComponentFactoryCreatedCalled = true;
    }

    public static synchronized void beforeApplicationCreated() {
        if (isBeforeApplicationCreatedCalled) return;

        runCatchingAll(
                () -> LogUtils.i(TAG, "beforeApplicationCreated"),
                () -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        HiddenApiBypass.addHiddenApiExemptions("L");
                    }
                },
                () -> PackageManagerProxy.init()
        );

        isBeforeApplicationCreatedCalled = true;
    }

    public static synchronized void afterApplicationCreated(Application application) {
        if (isAfterApplicationCreatedCalled || application == null) return;

        runCatchingAll(
                () -> LogUtils.i(TAG, "afterApplicationCreated: " + originalObjectToString(application)),
                () -> application.registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks())
        );

        isAfterApplicationCreatedCalled = true;
    }

    /**
     * Called when the application is first created.
     * This is where should init app,
     * before {@link android.app.Activity} created
     * before {@link android.app.Service} created
     * before {@link android.content.ContentProvider} created
     * before {@link android.content.BroadcastReceiver} created
     */
    public static synchronized void applicationOnCreate() {
        Application application = Utils.getApplication();
        if (isApplicationOnCreateCalled || application == null) return;

        runCatchingAll(
                () -> LogUtils.i(TAG, "applicationOnCreate: " + originalObjectToString(application)),
                () -> PackageReceiver.registerPackageReceiver(application),
                () -> WebViewUpgrader.upgrade(application)
        );

        isApplicationOnCreateCalled = true;
    }
}
