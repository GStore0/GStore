/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension;

import android.app.ActivityThread;
import android.app.AppComponentFactory;
import android.app.Application;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.kangrio.extension.netflix.NetflixDontKill;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EntryPoint {
    private static final String TAG = "EntryPoint";
    private static Handler mainHandler;
    private static ExecutorService executor;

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
        LogUtils.i(TAG, "beforeAppComponentFactoryCreated");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                HiddenApiBypass.addHiddenApiExemptions("L");
            }
        } catch (Throwable ignore) {
        }
    }

    public static void afterAppComponentFactoryCreated(AppComponentFactory appComponentFactory) {
        LogUtils.i(TAG, "afterAppComponentFactoryCreated: " + appComponentFactory);
        try {
        } catch (Throwable ignore) {
        }
    }

    public static void beforeApplicationCreated() {
        LogUtils.i(TAG, "beforeApplicationCreated");
        try {
            PackageManagerProxy.init();
            NetflixDontKill.init();
        } catch (Throwable ignore) {
        }
    }

    public static void afterApplicationCreated(Application application) {
        LogUtils.i(TAG, "afterApplicationCreated: " + application);
        try {
            execute(() -> {
                long endTime = SystemClock.elapsedRealtime() + 5000;
                while (SystemClock.elapsedRealtime() < endTime) {
                    Application app;
                    try {
                        app = (Application) application.getApplicationContext();
                    } catch (Throwable ignored) {
                        app = ActivityThread.currentApplication();
                    }

                    final Application finalApp = app;
                    if (finalApp != null) {
                        post(() -> applicationOnCreate(finalApp));
                        return;
                    }

                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }

                LogUtils.w(TAG, "afterApplicationCreated: Timed out waiting for Application");
            });
        } catch (Throwable ignore) {
        }
    }

    public static void applicationOnCreate(Application application) {
        LogUtils.i(TAG, "applicationOnCreate: " + application);
        try {
            PackageReceiver.registerPackageReceiver(application);
        } catch (Throwable ignore) {
        }
    }
}
