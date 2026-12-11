/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extension

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AppComponentFactory
import android.app.Application
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.Intent
import android.content.pm.ApplicationInfo
import java.lang.reflect.Method
import java.lang.reflect.Modifier

@SuppressLint("NewApi")
class SpoofAppComponentFactory : AppComponentFactory() {
    private val TAG = "SpoofAppComponentFactory"
    private var coreComponentFactory: Class<*>? = null
    private var coreComponentFactoryInstance: AppComponentFactory? = null
    private var checkCompatWrapper: Method? = null

    init {
        try {
            EntryPoint.beforeAppComponentFactoryCreated()
            val appComponentFactoryClass = Utils.getAppInfo().appComponentFactoryClass?.takeIf { it.isNotEmpty() }
            coreComponentFactory = Class.forName(appComponentFactoryClass ?: "androidx.core.app.CoreComponentFactory")

            checkCompatWrapper = coreComponentFactory?.declaredMethods?.firstOrNull { m ->
                Modifier.isStatic(m.modifiers) &&       // static
                        m.parameterCount == 1 &&                       // 1 param
                        m.parameterTypes[0] == Any::class.java &&      // param = Object
                        m.returnType == Any::class.java                // return = Object (due to type erasure)
            }?.apply {
                isAccessible = true
            }

            coreComponentFactoryInstance = coreComponentFactory?.newInstance() as? AppComponentFactory
            EntryPoint.afterAppComponentFactoryCreated(coreComponentFactoryInstance)
        } catch (_: Throwable) {
        }
    }

    override fun instantiateActivity(
        cl: ClassLoader,
        className: String,
        intent: Intent?
    ): Activity {
        return if (coreComponentFactoryInstance != null) {
            coreComponentFactoryInstance!!.instantiateActivity(cl, className, intent)
        } else {
            checkCompatWrapper(super.instantiateActivity(cl, className, intent))
        }
    }

    override fun instantiateApplication(cl: ClassLoader, className: String): Application {
        EntryPoint.beforeApplicationCreated()

        return if (coreComponentFactoryInstance != null) {
            coreComponentFactoryInstance!!.instantiateApplication(cl, className)
        } else {
            checkCompatWrapper(super.instantiateApplication(cl, className))
        }.also {
            EntryPoint.afterApplicationCreated(it)
        }
    }

    override fun instantiateClassLoader(cl: ClassLoader, aInfo: ApplicationInfo): ClassLoader {
        return if (coreComponentFactoryInstance != null) {
            coreComponentFactoryInstance!!.instantiateClassLoader(cl, aInfo)
        } else {
            checkCompatWrapper(super.instantiateClassLoader(cl, aInfo))
        }
    }

    override fun instantiateProvider(cl: ClassLoader, className: String): ContentProvider {
        EntryPoint.applicationOnCreate(Utils.getApplication())
        return if (coreComponentFactoryInstance != null) {
            coreComponentFactoryInstance!!.instantiateProvider(cl, className)
        } else {
            checkCompatWrapper(super.instantiateProvider(cl, className))
        }
    }

    override fun instantiateReceiver(
        cl: ClassLoader,
        className: String,
        intent: Intent?
    ): BroadcastReceiver {
        return if (coreComponentFactoryInstance != null) {
            coreComponentFactoryInstance!!.instantiateReceiver(cl, className, intent)
        } else {
            checkCompatWrapper(super.instantiateReceiver(cl, className, intent))
        }
    }

    override fun instantiateService(cl: ClassLoader, className: String, intent: Intent?): Service {
        return if (coreComponentFactoryInstance != null) {
            coreComponentFactoryInstance!!.instantiateService(cl, className, intent)
        } else {
            checkCompatWrapper(super.instantiateService(cl, className, intent))
        }
    }

    fun <T> checkCompatWrapper(obj: T): T {
        checkCompatWrapper ?: return obj
        var obj: T = obj
        try {
            obj = checkCompatWrapper?.invoke(null, obj) as T ?: obj

            return obj
        } catch (e: Throwable) {
            LogUtils.w(TAG, $$"CoreComponentFactory$CompatWrapped is not being used", e)
        }
        return obj
    }
}