/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension;

import android.annotation.TargetApi;
import android.app.ActivityThread;
import android.app.Application;
import android.content.pm.PackageInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.util.ArrayMap;
import android.util.Base64;

import com.kangrio.extension.data.AppInfo;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public class Utils {
    private static String TAG = "Utils";

    private static List<String> KNOWN_GOOGLE_PACKAGES = Arrays.asList(
            "com.google.android.gms",
            "com.android.vending",
            "com.google.android.gsf"
    );

    public static String fakeGoogleSignatureData =
            "MIIEQzCCAyugAwIBAgIJAMLgh0ZkSjCNMA0GCSqGSIb3DQEBBAUAMHQxCzAJBgNVBAYTAlVTMRMw\n" +
                    "EQYDVQQIEwpDYWxpZm9ybmlhMRYwFAYDVQQHEw1Nb3VudGFpbiBWaWV3MRQwEgYDVQQKEwtHb29n\n" +
                    "bGUgSW5jLjEQMA4GA1UECxMHQW5kcm9pZDEQMA4GA1UEAxMHQW5kcm9pZDAeFw0wODA4MjEyMzEz\n" +
                    "MzRaFw0zNjAxMDcyMzEzMzRaMHQxCzAJBgNVBAYTAlVTMRMwEQYDVQQIEwpDYWxpZm9ybmlhMRYw\n" +
                    "FAYDVQQHEw1Nb3VudGFpbiBWaWV3MRQwEgYDVQQKEwtHb29nbGUgSW5jLjEQMA4GA1UECxMHQW5k\n" +
                    "cm9pZDEQMA4GA1UEAxMHQW5kcm9pZDCCASAwDQYJKoZIhvcNAQEBBQADggENADCCAQgCggEBAKtW\n" +
                    "LgDYO6IIrgqWbxJOKdoR8qtW0I9Y4sypEwPpt1TTcvZApxsdyxMJZ2JORland2qSGT2y5b+3JKke\n" +
                    "dxiLDmpHpDsz2WCbdxgxRczfey5YZnTJ4VZbH0xqWVW/8lGmPav5xVwnIiJS6HXk+BVKZF+JcWjA\n" +
                    "sb/GEuq/eFdpuzSqeYTcfi6idkyugwfYwXFU1+5fZKUaRKYCwkkFQVfcAs1fXA5V+++FGfvjJ/Cx\n" +
                    "URaSxaBvGdGDhfXE28LWuT9ozCl5xw4Yq5OGazvV24mZVSoOO0yZ31j7kYvtwYK6NeADwbSxDdJE\n" +
                    "qO4k//0zOHKrUiGYXtqw/A0LFFtqoZKFjnkCAQOjgdkwgdYwHQYDVR0OBBYEFMd9jMIhF1Ylmn/T\n" +
                    "gt9r45jk14alMIGmBgNVHSMEgZ4wgZuAFMd9jMIhF1Ylmn/Tgt9r45jk14aloXikdjB0MQswCQYD\n" +
                    "VQQGEwJVUzETMBEGA1UECBMKQ2FsaWZvcm5pYTEWMBQGA1UEBxMNTW91bnRhaW4gVmlldzEUMBIG\n" +
                    "A1UEChMLR29vZ2xlIEluYy4xEDAOBgNVBAsTB0FuZHJvaWQxEDAOBgNVBAMTB0FuZHJvaWSCCQDC\n" +
                    "4IdGZEowjTAMBgNVHRMEBTADAQH/MA0GCSqGSIb3DQEBBAUAA4IBAQBt0lLO74UwLDYKqs6Tm8/y\n" +
                    "zKkEu116FmH4rkaymUIE0P9KaMftGlMexFlaYjzmB2OxZyl6euNXEsQH8gjwyxCUKRJNexBiGcCE\n" +
                    "yj6z+a1fuHHvkiaai+KL8W1EyNmgjmyy8AW7P+LLlkR+ho5zEHatRbM/YAnqGcFh5iZBqpknHf1S\n" +
                    "KMXFh4dd239FJ1jWYfbMDMy3NS5CTMQ2XFI1MvcyUTdZPErjQfTbQe3aDQsQcafEQPD+nqActifK\n" +
                    "Z0Np0IS9L9kR/wbNvyz6ENwPiTrjV2KRkEjH78ZMcUQXg0L3BYHJ3lc69Vs5Ddf9uUGGMYldX3Wf\n" +
                    "MBEmh/9iFBDAaTCK\n";
    private static final ArrayMap<String, Signature> mSignatureCache = new ArrayMap<>();
    private static final ArrayMap<String, SigningInfo> mSigningInfoCache = new ArrayMap<>();

    private static Application application = null;
    private static AppInfo appInfo = null;

    public static Application getApplication() {
        if (application != null) return application;

        try {
            Class<?> clazz = Class.forName("android.app.ActivityThread");
            Method currentApplication = clazz.getMethod("currentApplication");
            currentApplication.setAccessible(true);
            application = (Application) currentApplication.invoke(null);
        } catch (Throwable e) {
            LogUtils.e(TAG, "getApplication", e);
        }

        return application;
    }

    public static void clearSpoofCache(String packageName) {
        LogUtils.d(TAG, "Clear spoof cache: " + packageName);
        synchronized (mSignatureCache) {
            mSignatureCache.remove(packageName);
        }
        synchronized (mSigningInfoCache) {
            mSigningInfoCache.remove(packageName);
        }
    }

    public static Signature spoofSignature(PackageInfo packageInfo, String signatureData) {
        Signature cache = mSignatureCache.get(packageInfo.packageName);
        if (cache != null) {
            LogUtils.d(TAG, "[CACHE] Spoofed signature: " + packageInfo.packageName + " " + sigToShar1(cache));
            return cache;
        }

        if (KNOWN_GOOGLE_PACKAGES.contains(packageInfo.packageName)) {
            signatureData = fakeGoogleSignatureData;
        }

        byte[] signatureByte = Base64.decode(signatureData, Base64.DEFAULT);
        Signature signature = new Signature(signatureByte);

        LogUtils.d(TAG, "Spoofed signature: " + packageInfo.packageName + " " + sigToShar1(signature));
        synchronized (mSignatureCache) {
            mSignatureCache.put(packageInfo.packageName, signature);
        }
        return signature;
    }

    @TargetApi(android.os.Build.VERSION_CODES.P)
    public static SigningInfo spoofSigningInfo(PackageInfo packageInfo, String signatureData) {
        SigningInfo cache = mSigningInfoCache.get(packageInfo.packageName);
        if (cache != null) {
            return cache;
        }

        SigningInfo signingInfo = packageInfo.signingInfo;
        Signature[] signaturesArray = signingInfo.getApkContentsSigners();
        if (signaturesArray != null && signaturesArray.length > 0) {
            signaturesArray[0] = spoofSignature(packageInfo, signatureData);
        }
        synchronized (mSigningInfoCache) {
            mSigningInfoCache.put(packageInfo.packageName, signingInfo);
        }
        return signingInfo;
    }

    public static String sigToShar1(Signature sig) {
        // to shar1 string
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(sig.toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return "";
        }
    }

    public static boolean isApplicationProcess() {
        if (getApplication() == null) return false;

        return Objects.equals(getApplication().getPackageName(), ActivityThread.currentProcessName());
    }

    public static boolean isZygoteProcess() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/cmdline"))) {
            String line = r.readLine();
            if (line == null) return false;
            int nul = line.indexOf('\0');
            String name = nul >= 0 ? line.substring(0, nul) : line;
            return name.equals("zygote")
                    || name.equals("zygote64")
                    || name.endsWith("_zygote");
        } catch (IOException e) {
            return false;
        }
    }

    public static Field getField(Class<?> cls, String fieldName) {
        Class<?> currentClass = cls;
        while (currentClass != null) {
            try {
                Field field = currentClass.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException e) {
                currentClass = currentClass.getSuperclass();
            }
        }
        return null;
    }

    public static Object getFieldValue(Class<?> cls, String fieldName, Object instance) {
        try {
            Field field = getField(cls, fieldName);
            if (field == null) {
                return null;
            }

            return field.get(instance);
        } catch (Throwable e) {
            return null;
        }
    }

    public static AppInfo getAppInfo() {
        if (appInfo != null) return appInfo;

        try {
            ClassLoader classLoader = Utils.class.getClassLoader();
            try (InputStream inputStream = classLoader.getResourceAsStream("assets/gstore/app_info.json")) {
                if (inputStream == null) {
                    LogUtils.e(TAG, "app_info.json not found");
                    return null;
                }

                StringBuilder stringBuilder = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        stringBuilder.append(line);
                    }
                }

                JSONObject jsonObject = new JSONObject(stringBuilder.toString());
                String appName = jsonObject.optString("appName", null);
                String packageName = jsonObject.optString("packageName", null);
                String appComponentFactoryClass = jsonObject.optString("appComponentFactoryClass", null);
                String versionName = jsonObject.optString("versionName", null);
                long versionCode = jsonObject.optLong("versionCode", -1);
                appInfo = new AppInfo(appName, packageName, appComponentFactoryClass, versionName, versionCode);
            }
        } catch (Throwable e) {
            LogUtils.e(TAG, "getPackageName: " + e);
        }

        return appInfo;
    }

    public static void runCatchingAll(Runnable... tasks) {
        if (tasks == null) return;

        for (Runnable task : tasks) {
            runCatching(task);
        }
    }

    public static void runCatching(Runnable task) {
        try {
            task.run();
        } catch (Throwable e) {
            LogUtils.e(TAG, "runCatching: ", e);
        }
    }

    public static String originalObjectToString(Object object) {
        String toString = "null";
        try {
            toString = object.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(object));
        } catch (Throwable e) {
            LogUtils.e(TAG, "originalObjectToString: " + e.getMessage());
        }
        return toString;
    }
}
