-dontoptimize
-keepattributes *
-keep class android.** { *; }
-keep class com.kangrio.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class org.conscrypt.** { *; }
-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl


# WebViewUpgrade
-keep class com.norman.webviewup.lib.reflect.** {*; }
-keep @com.norman.webviewup.lib.reflect.annotation.ClassName class * {*;}
-keep @com.norman.webviewup.lib.reflect.annotation.ClassType class * {*;}
-keepclasseswithmembernames class * {
    @com.norman.webviewup.lib.reflect.annotation.Constructor.* <methods>;
    @com.norman.webviewup.lib.reflect.annotation.Field.* <methods>;
    @com.norman.webviewup.lib.reflect.annotation.Method.* <methods>;
    @com.norman.webviewup.lib.reflect.annotation.ParameterName.* <methods>;
    @com.norman.webviewup.lib.reflect.annotation.ParameterType.* <methods>;
}

-repackageclasses 'com.kangrio'