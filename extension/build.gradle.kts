/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

plugins {
    alias(libs.plugins.android.application)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xno-param-assertions",
            "-Xno-call-assertions",
            "-Xno-receiver-assertions",
        )
    }
}

android {
    namespace = "com.kangrio.extension"
    compileSdk {
        version = release(37) {
            minorApiLevel = 0
        }
    }

    defaultConfig {
        minSdk {
            version = release(24)
        }
        targetSdk {
            version = release(37)
        }
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        ndkVersion = "28.2.13676358"

        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
                arguments += listOf(
                    "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,--strip-all",
                    "-DCMAKE_MODULE_LINKER_FLAGS=-Wl,--strip-all"
                )
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildTypes {
        debug {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

dependencies {
    // Webview
    implementation("io.github.jonanorman.android.webviewup:core:0.1.0") {
        exclude(group = "androidx.appcompat")
    }

    implementation("org.microg.gms:conscrypt-gmscore:2.5.2")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")

    compileOnly("androidx.appcompat:appcompat:1.6.1")
    compileOnly("androidx.annotation:annotation:1.9.1")
    compileOnly(project(":extension:stub"))
}

val prepareExtensionPatches = tasks.register<Sync>("prepareExtensionPatches") {
    dependsOn("assembleRelease")

    // temporary staging folder; Sync removes stale files
    into(layout.buildDirectory.dir("extension/patches"))

    from(layout.buildDirectory.file("intermediates/dex/release/minifyReleaseWithR8/classes.dex")) {
        into("assets/gstore")
        rename("classes.dex", "extension.dex")
    }
    from(layout.buildDirectory.dir("intermediates/merged_native_libs/release/mergeReleaseNativeLibs/out"))
}

val compressExtensionPatches = tasks.register<Zip>("compressExtensionPatches") {
    from(prepareExtensionPatches)
    archiveFileName.set("patches.zip")
    destinationDirectory.set(file("../app/src/main/assets"))
}

tasks.register("buildExtension") {
    dependsOn(compressExtensionPatches)
}

tasks.named<Delete>("clean") {
    delete("../app/src/main/assets/patches.zip")
}