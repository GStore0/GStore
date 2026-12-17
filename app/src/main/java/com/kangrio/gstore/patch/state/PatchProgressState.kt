/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.state

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.kangrio.extensions.runOnUiThread

enum class StepStatus { PENDING, RUNNING, DONE, FAILED }

data class PatchStep(
    val label: String,
    val status: StepStatus = StepStatus.PENDING
)

class PatchProgressState {
    var isVisible by mutableStateOf(false)
        private set
    var currentMessage by mutableStateOf("")
        private set
    var isComplete by mutableStateOf(false)
        private set
    var isError by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var packageName by mutableStateOf("")

    val steps = mutableStateListOf<PatchStep>()

    fun start(pkg: String, stepLabels: List<String>) = runOnUiThread {
        packageName = pkg
        steps.clear()
        steps.addAll(stepLabels.map { PatchStep(it) })
        currentMessage = "Starting..."
        isComplete = false
        isError = false
        errorMessage = null
        isVisible = true
    }

    fun beginStep(index: Int, message: String = steps[index].label) = runOnUiThread {
        if (index !in steps.indices) return@runOnUiThread
        steps[index] = steps[index].copy(status = StepStatus.RUNNING)
        currentMessage = message
    }

    fun updateStep(index: Int, message: String) = runOnUiThread {
        if (index !in steps.indices) return@runOnUiThread
        currentMessage = message
    }

    fun completeStep(index: Int) = runOnUiThread {
        if (index !in steps.indices) return@runOnUiThread
        steps[index] = steps[index].copy(status = StepStatus.DONE)
    }

    fun failStep(index: Int, error: String) = runOnUiThread {
        if (index in steps.indices) {
            steps[index] = steps[index].copy(status = StepStatus.FAILED)
        }
        isError = true
        errorMessage = error
    }

    fun finish() = runOnUiThread {
        isComplete = true
        currentMessage = "Done"
    }

    fun dismiss() = runOnUiThread {
        isVisible = false
    }
}