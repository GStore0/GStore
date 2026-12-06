package com.kangrio.extension;

import android.app.Application;
import android.content.Context;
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
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final ExecutorService executor = Executors.newFixedThreadPool(1);

    public static void init() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                HiddenApiBypass.addHiddenApiExemptions("L");
            }
            PackageManagerProxy.init();
            NetflixDontKill.init();

            executor.execute(() -> {
                long endTime = SystemClock.elapsedRealtime() + 5000;
                Application application;
                while ((application = Utils.getApplication()) == null) {
                    if (SystemClock.elapsedRealtime() > endTime) {
                        return;
                    }

                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                final Application app = application;
                mainHandler.post(() -> registerPackageReceiver(app));
                executor.close();
            });
        } catch (Throwable ignore) {
        }
    }

    private static void registerPackageReceiver(Context context) {
        try {
            LogUtils.i(TAG, "registerPackageReceiver");
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(new PackageReceiver(), PackageReceiver.INTENT_FILTER, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(new PackageReceiver(), PackageReceiver.INTENT_FILTER);
            }
            LogUtils.i(TAG, "registerPackageReceiver success");
        } catch (Throwable e) {
            LogUtils.w(TAG, "registerReceiver: ", e);
        }
    }
}
