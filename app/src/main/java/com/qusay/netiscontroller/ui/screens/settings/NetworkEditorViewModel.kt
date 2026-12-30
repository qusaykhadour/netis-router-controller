package com.qusay.netiscontroller.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.qusay.netiscontroller.data.operations.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class EditorState(val baseline: NetworkSnapshot? = null, val busy: Boolean = false, val result: NetworkResult? = null)

@HiltViewModel
internal class NetworkEditorViewModel @Inject constructor(private val store: NetworkEditorStore) : ViewModel() {
    private val current = MutableStateFlow(EditorState())
    val state = current.asStateFlow()
    val canWrite get() = store.canWrite
    val canBlock get() = store.canBlock

    fun refresh() = run(null)
    fun apply(before: NetworkSnapshot, plan: NetworkPlan) = run { store.save(before, plan) }
    fun block(before: NetworkSnapshot, row: Binding, deny: Boolean) = run { store.block(before, row, deny) }

    private fun run(action: (suspend () -> NetworkResult)?) {
        val previous = current.value
        if (previous.busy || !current.compareAndSet(previous, previous.copy(busy = true, result = null))) return
        viewModelScope.launch {
            try {
                val result = action?.invoke()
                val snapshot = when (result) {
                    null, NetworkResult.VERIFIED, NetworkResult.STALE, NetworkResult.UNVERIFIED -> store.read()
                    NetworkResult.RECONNECT -> null
                    else -> previous.baseline
                }
                current.value = EditorState(snapshot, result = result)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { current.value = EditorState(result = NetworkResult.UNVERIFIED) }
        }
    }
}
