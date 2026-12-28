package com.qusay.netiscontroller.ui.screens.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.operations.DiagnosticLine
import com.qusay.netiscontroller.data.operations.DiagnosticMode
import com.qusay.netiscontroller.data.operations.OperationExecutor
import com.qusay.netiscontroller.data.operations.OperationFailure
import com.qusay.netiscontroller.data.operations.OperationRequest
import com.qusay.netiscontroller.data.operations.OperationResult
import com.qusay.netiscontroller.data.operations.RouterToolsGateway
import com.qusay.netiscontroller.data.operations.validDiagnosticTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class ToolsMessage { Complete, Stopped, RebootVerified, Unverified, Busy, Disabled }

internal data class RouterToolsState(
    val canWrite: Boolean,
    val busy: Boolean = false,
    val diagnosticActive: Boolean = false,
    val polls: Int = 0,
    val rebootSeconds: Int? = null,
    val lines: List<DiagnosticLine> = emptyList(),
    val message: ToolsMessage? = null,
)

@HiltViewModel
internal class RouterToolsViewModel @Inject constructor(
    private val gateway: RouterToolsGateway,
    private val executor: OperationExecutor,
) : ViewModel() {
    private val _state = MutableStateFlow(RouterToolsState(gateway.canWrite))
    val state = _state.asStateFlow()

    private var diagnostics: Pair<String, DiagnosticMode>? = null
    private var pollJob: Job? = null

    fun start(input: String, mode: DiagnosticMode) {
        val target = validDiagnosticTarget(input) ?: return
        if (!gateway.canWrite || _state.value.busy || diagnostics != null) return
        _state.update { it.copy(busy = true, polls = 0, lines = emptyList(), message = null) }
        viewModelScope.launch {
            val result = executor.run(OperationRequest.diagnostic(target, mode.wireValue, start = true))
            if (result is OperationResult.Success || result == OperationResult.Failure(OperationFailure.VerificationFailed)) {
                diagnostics = target to mode
                _state.update { it.copy(busy = false, diagnosticActive = true, message = result.failureMessage()) }
                if (result is OperationResult.Success) monitor(stopping = false)
            } else {
                _state.update { it.copy(busy = false, message = result.failureMessage()) }
            }
        }
    }

    fun stop() {
        val (target, mode) = diagnostics ?: return
        if (!gateway.canWrite || _state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        pollJob?.cancel()
        viewModelScope.launch {
            val result = executor.run(OperationRequest.diagnostic(target, mode.wireValue, start = false))
            _state.update { it.copy(busy = false, message = result.failureMessage()) }
            // Avoid another automatic write, even when stop lost its reply.
            if (result is OperationResult.Success) monitor(stopping = true)
        }
    }

    fun reboot() {
        if (!gateway.canWrite || _state.value.busy || diagnostics != null) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val result = executor.run(OperationRequest.reboot()) { seconds ->
                _state.update { it.copy(rebootSeconds = seconds) }
            }
            _state.update {
                it.copy(busy = false, rebootSeconds = null, message = result.failureMessage() ?: ToolsMessage.RebootVerified)
            }
        }
    }

    fun clear() {
        if (diagnostics == null) _state.update { it.copy(lines = emptyList(), polls = 0) }
    }

    private fun monitor(stopping: Boolean) {
        pollJob = viewModelScope.launch {
            var sawOutput = false
            var verifiedIdle = false
            gateway.observeDiagnostic(maxPolls = if (stopping) 15 else 180, awaitIdle = stopping).collect { sample ->
                if (!sample?.lines.isNullOrEmpty()) sawOutput = true
                if (sample?.idle == true && (sawOutput || stopping)) verifiedIdle = true
                _state.update {
                    it.copy(polls = it.polls + 1, lines = sample?.lines?.takeIf { lines -> lines.isNotEmpty() } ?: it.lines)
                }
            }
            if (verifiedIdle) diagnostics = null
            _state.update {
                it.copy(
                    diagnosticActive = !verifiedIdle,
                    message = when {
                        !verifiedIdle -> ToolsMessage.Unverified
                        stopping -> ToolsMessage.Stopped
                        else -> ToolsMessage.Complete
                    },
                )
            }
        }
    }

    private fun OperationResult.failureMessage(): ToolsMessage? = when ((this as? OperationResult.Failure)?.failure) {
        null -> null
        OperationFailure.Busy -> ToolsMessage.Busy
        OperationFailure.NotEnabled -> ToolsMessage.Disabled
        else -> ToolsMessage.Unverified
    }
}
