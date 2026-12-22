package com.aura.ai.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.agent.CancelBus
import com.aura.ai.agent.ConfirmationRequest
import com.aura.ai.agent.TaskRunState
import com.aura.ai.di.ServiceLocator
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Live view of the agent's Observe → Plan → Act → Verify execution. */
class TaskViewModel : ViewModel() {

    val current: StateFlow<TaskRunState?> = ServiceLocator.agentEngine.current
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val history: StateFlow<List<TaskRunState>> = ServiceLocator.agentEngine.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val confirmation: StateFlow<ConfirmationRequest?> = ServiceLocator.confirmationManager.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _isPaused = MutableStateFlow(CancelBus.isPaused)
    val isPaused: StateFlow<Boolean> = _isPaused

    init {
        viewModelScope.launch {
            while (true) {
                _isPaused.value = CancelBus.isPaused
                delay(400)
            }
        }
    }

    fun submit(instruction: String) =
        ServiceLocator.agentEngine.submit(instruction, source = "text")

    fun pause() = ServiceLocator.agentEngine.pause()

    fun resume() = ServiceLocator.agentEngine.resume()

    fun stop() {
        ServiceLocator.agentEngine.cancel("task monitor")
        ServiceLocator.voiceManager.stopSpeaking()
        ServiceLocator.voiceManager.stopListening()
    }

    fun respondConfirmation(id: String, accepted: Boolean) =
        ServiceLocator.confirmationManager.respond(id, accepted)

    companion object {
        fun factory() = viewModelFactory {
            initializer { TaskViewModel() }
        }
    }
}
