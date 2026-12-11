/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package android.app;

import android.content.pm.IPackageManager;

public class ActivityThread {
    public static IPackageManager getPackageManager() {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Application currentApplication() {
        throw new UnsupportedOperationException("Stub!");
    }

    public static String currentPackageName() {
        throw new UnsupportedOperationException("Stub!");
    }
    public static String currentProcessName() {
        throw new UnsupportedOperationException("Stub!");
    }
}
