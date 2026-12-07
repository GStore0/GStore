/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Build;

import java.util.List;

public class PackageReceiver extends BroadcastReceiver {
    private static final String TAG = "PackageReceiver";
    private static final List<String> PACKAGE_ACTIONS = List.of(
            Intent.ACTION_PACKAGE_ADDED,
            Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_PACKAGE_FULLY_REMOVED,
            Intent.ACTION_PACKAGE_REPLACED
    );
    private static final IntentFilter INTENT_FILTER = new IntentFilter();

    static {
        for (String action : PACKAGE_ACTIONS) {
            INTENT_FILTER.addAction(action);
        }
        INTENT_FILTER.addDataScheme("package");
    }

    public static void registerPackageReceiver(Context context) {
        try {
            LogUtils.i(TAG, "registerPackageReceiver");
            if (Build.VERSION.SDK_INT >= 33) {
                context.registerReceiver(new PackageReceiver(), INTENT_FILTER, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(new PackageReceiver(), INTENT_FILTER);
            }
            LogUtils.i(TAG, "registerPackageReceiver success");
        } catch (Throwable e) {
            LogUtils.w(TAG, "registerReceiver: " + e.getMessage());
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        LogUtils.i(TAG, "onReceive: " + action);
        if (action == null) return;

        if (PACKAGE_ACTIONS.contains(action)) {
            Uri data = intent.getData();
            if (data == null) return;

            String packageName = data.getSchemeSpecificPart();
            if (packageName == null) return;

            Utils.clearSpoofCache(packageName);
        }
    }
}
