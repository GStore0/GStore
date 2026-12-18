package com.kangrio.gstore.patch.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class StepStatus { PENDING, RUNNING, DONE, FAILED }

data class PatchStep(
    val label: String,
    val status: StepStatus = StepStatus.PENDING
)

data class State(
    val packageName: String = "",
    val isVisible: Boolean = false,
    val currentMessage: String = "",
    val isComplete: Boolean = false,
    val isError: Boolean = false,
    val errorMessage: String? = null,
    val steps: List<PatchStep> = emptyList(),
)

class PatchProgressState {
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun start(pkg: String, stepLabels: List<String>) {
        _state.value = State(
            packageName = pkg,
            isVisible = true,
            currentMessage = "Starting...",
            steps = stepLabels.map { PatchStep(it) },
        )
    }

    fun beginStep(index: Int, message: String? = null) {
        _state.update { s ->
            val step = s.steps.getOrNull(index) ?: return@update s
            s.copy(
                steps = s.steps.withStatus(index, StepStatus.RUNNING),
                currentMessage = message ?: step.label,
            )
        }
    }

    fun updateStep(index: Int, message: String) {
        _state.update { s ->
            if (index !in s.steps.indices) s else s.copy(currentMessage = message)
        }
    }

    fun completeStep(index: Int) {
        _state.update { s -> s.copy(steps = s.steps.withStatus(index, StepStatus.DONE)) }
    }

    fun failStep(index: Int, error: String) {
        _state.update { s ->
            s.copy(
                steps = s.steps.withStatus(index, StepStatus.FAILED),
                isError = true,
                errorMessage = error,
            )
        }
    }

    fun finish() {
        _state.update { it.copy(isComplete = true, currentMessage = "Done") }
    }

    fun dismiss() {
        _state.update { it.copy(isVisible = false) }
    }

    private fun List<PatchStep>.withStatus(index: Int, status: StepStatus): List<PatchStep> =
        if (index !in indices) this
        else toMutableList().also { it[index] = it[index].copy(status = status) }
}