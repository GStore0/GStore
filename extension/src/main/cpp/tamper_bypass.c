/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

#include <jni.h>
#include <bits/stdatomic.h>
#include <android/log.h>
#include <dlfcn.h>
#include <errno.h>
#include <sys/syscall.h>
#include "And64InlineHook.hpp"

#define TAG "extension::native::TamperBypass"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static atomic_int g_hooks_installed = 0;

// Original function pointers
static int (*orig_kill)(pid_t, int);

static int (*orig_killpg)(pid_t, int);

static int (*orig_raise)(int);

static int (*orig_pthread_kill)(pthread_t, int);

typedef long (*syscall_fn)(
        long number,
        long arg0,
        long arg1,
        long arg2,
        long arg3,
        long arg4,
        long arg5
);

static syscall_fn orig_syscall = NULL;

// ==========================================
// Kill interceptors
// ==========================================

static int hook_kill(pid_t pid, int sig) {
    LOGI("Blocked kill(pid=%d, sig=%d)", pid, sig);
    errno = EPERM;
    return -1;
}

static int hook_killpg(pid_t pgrp, int sig) {
    LOGI("Blocked killpg(pgrp=%d, sig=%d)", pgrp, sig);
    errno = EPERM;
    return -1;
}

static int hook_raise(int sig) {
    LOGI("Blocked raise(sig=%d)", sig);
    errno = EPERM;
    return -1;
}

static int hook_pthread_kill(pthread_t thread, int sig) {
    LOGI("Blocked pthread_kill(thread=%lu, sig=%d)", (unsigned long) thread, sig);
    return EPERM;
}

static long hook_syscall(
        long number,
        long arg0,
        long arg1,
        long arg2,
        long arg3,
        long arg4,
        long arg5
) {
    switch (number) {
        case SYS_kill:
        case SYS_tkill:
        case SYS_tgkill:
            LOGI("Blocked syscall: %ld", number);
            errno = EPERM;
            return -1;

        default:
            break;
    }

    // Forward all six arguments.
    // This allows futex and other syscalls to work.
    return orig_syscall(number, arg0, arg1, arg2, arg3, arg4, arg5);
}

// ==========================================
// Hook helper
// ==========================================

static void install_hook(
        const char *name,
        void *replacement,
        void **original
) {
    void *target = dlsym(RTLD_DEFAULT, name);

    if (!target) {
        LOGE("Symbol not found: %s", name);
        return;
    }

    A64HookFunction(target, replacement, original);
    LOGI("Hooked %s @ %p", name, target);
}

// ==========================================
// JNI
// ==========================================

static void install_all_hooks(void) {
    if (atomic_exchange(&g_hooks_installed, 1))
        return;

    LOGI("Installing main process hooks");

    // Install kill hooks
    install_hook("kill",
                 (void *) hook_kill,
                 (void **) &orig_kill
    );

    install_hook("killpg",
                 (void *) hook_killpg,
                 (void **) &orig_killpg
    );

    install_hook("raise",
                 (void *) hook_raise,
                 (void **) &orig_raise
    );

    install_hook("pthread_kill",
                 (void *) hook_pthread_kill,
                 (void **) &orig_pthread_kill
    );

    install_hook(
            "syscall",
            (void *) hook_syscall,
            (void **) &orig_syscall
    );

    LOGI("All hooks installed");
}

JNIEXPORT jint JNICALL JNI_OnLoad(
        JavaVM *vm,
        void *reserved
) {
    install_all_hooks();
    return JNI_VERSION_1_6;
}