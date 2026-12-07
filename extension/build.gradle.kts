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
    implementation("org.microg.gms:conscrypt-gmscore:2.5.2")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
    compileOnly("androidx.annotation:annotation:1.9.1")
    compileOnly(project(":extension:stub"))
}

abstract class BuildExtensionTask : DefaultTask() {

    @get:Inject
    abstract val fs: FileSystemOperations

    @TaskAction
    fun run() {
        fs.delete {
            delete("../app/src/main/assets/patches")
        }
        fs.copy {
            from("src/main/assets/patches")
            into("../app/src/main/assets/patches")
        }
        fs.copy {
            from("build/intermediates/dex/release/minifyReleaseWithR8/classes.dex")
            into("../app/src/main/assets/patches/dex")
        }
        fs.copy {
            from("build/intermediates/merged_native_libs/release/mergeReleaseNativeLibs/out")
            into("../app/src/main/assets/patches")
        }
    }
}

tasks.register<BuildExtensionTask>("buildExtension") {
    dependsOn("assembleRelease")
}

tasks.named<Delete>("clean") {
    delete("../app/src/main/assets/patches")
}