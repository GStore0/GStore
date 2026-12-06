package com.kangrio.extension.data;

public record AppInfo(
        String name,
        String packageName,
        String appComponentFactoryClass,
        String versionName,
        long versionCode
) {
}
