package com.semsem.ai

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.semsem.ai.data.ActionRunner
import com.semsem.ai.data.AssistantAction
import com.semsem.ai.data.ChatApi
import com.semsem.ai.data.ChatMessage
import com.semsem.ai.data.ChatStore
import com.semsem.ai.data.Sender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        val messages: List<ChatMessage> = emptyList(),
        val input: String = "",
        val sending: Boolean = false,
        val listening: Boolean = false,
        val partial: String = "",
        val pendingAction: AssistantAction? = null,
        val voiceEnabled: Boolean = true,
        val offline: Boolean = false,
        val banner: String? = null,
        val lastUserText: String? = null
    )

    private val store = ChatStore(application)
    private val api = ChatApi()
    private val prefs = application.getSharedPreferences("semsem_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(UiState(voiceEnabled = prefs.getBoolean("voice_enabled", true)))
    val state = _state.asStateFlow()

    /** Texts the activity should read aloud. */
    val speech = MutableSharedFlow<String>(extraBufferCapacity = 4)

    init {
        _state.value = _state.value.copy(messages = store.load(), offline = !Permissions.isOnline(application))
    }

    fun refreshConnection() {
        _state.value = _state.value.copy(offline = !Permissions.isOnline(getApplication()))
    }

    fun onInputChange(text: String) {
        _state.value = _state.value.copy(input = text)
    }

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.sending) return
        dispatch(clean)
    }

    private fun dispatch(text: String) {
        val before = _state.value
        val userMessage = ChatMessage(sender = Sender.USER, text = text)
        _state.value = before.copy(
            messages = before.messages + userMessage,
            input = "",
            sending = true,
            banner = null,
            pendingAction = null,
            lastUserText = text,
            offline = !Permissions.isOnline(getApplication())
        )
        store.save(_state.value.messages)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { api.send(before.messages, text) }
            val current = _state.value
            when (result) {
                is ChatApi.Result.Ok -> {
                    val reply = ChatMessage(
                        sender = Sender.ASSISTANT,
                        text = result.reply,
                        action = result.action
                    )
                    _state.value = current.copy(
                        messages = current.messages + reply,
                        sending = false,
                        pendingAction = result.action,
                        offline = false
                    )
                    store.save(_state.value.messages)
                    if (_state.value.voiceEnabled) speech.tryEmit(result.reply)
                }

                is ChatApi.Result.Fail -> {
                    val error = ChatMessage(
                        sender = Sender.ASSISTANT,
                        text = result.message,
                        isError = true
                    )
                    _state.value = current.copy(
                        messages = current.messages + error,
                        sending = false,
                        offline = result.kind == ChatApi.Result.Kind.NETWORK
                    )
                    store.save(_state.value.messages)
                }
            }
        }
    }

    fun retryLast() {
        _state.value.lastUserText?.let { dispatch(it) }
    }

    fun confirmAction(context: Context) {
        val action = _state.value.pendingAction ?: return
        _state.value = _state.value.copy(pendingAction = null)
        val result = ActionRunner.run(context, action)
        val message = ChatMessage(sender = Sender.ASSISTANT, text = result)
        _state.value = _state.value.copy(messages = _state.value.messages + message)
        store.save(_state.value.messages)
        if (_state.value.voiceEnabled) speech.tryEmit(result)
    }

    fun dismissAction() {
        _state.value = _state.value.copy(pendingAction = null)
    }

    fun clearConversation() {
        store.clear()
        _state.value = _state.value.copy(messages = emptyList(), banner = null, lastUserText = null)
    }

    fun toggleVoice() {
        val next = !_state.value.voiceEnabled
        prefs.edit().putBoolean("voice_enabled", next).apply()
        _state.value = _state.value.copy(voiceEnabled = next)
    }

    fun speakAgain(text: String) {
        speech.tryEmit(text)
    }

    fun setListening(listening: Boolean) {
        _state.value = _state.value.copy(listening = listening, partial = if (listening) "" else _state.value.partial)
    }

    fun onPartial(text: String) {
        _state.value = _state.value.copy(partial = text)
    }

    fun onVoiceResult(text: String) {
        _state.value = _state.value.copy(listening = false, partial = "")
        dispatch(text)
    }

    fun onVoiceError(message: String) {
        _state.value = _state.value.copy(listening = false, partial = "", banner = message)
    }

    fun dismissBanner() {
        _state.value = _state.value.copy(banner = null)
    }
}
