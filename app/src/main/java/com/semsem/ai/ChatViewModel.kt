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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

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
    private val queue = ArrayDeque<String>()

    private val _state = MutableStateFlow(UiState(voiceEnabled = prefs.getBoolean("voice_enabled", true)))
    val state = _state.asStateFlow()

    /** Texts the activity should read aloud. */
    val speech = MutableSharedFlow<String>(extraBufferCapacity = 4)

    init {
        _state.value = _state.value.copy(
            messages = store.load(),
            offline = !Permissions.isOnline(application)
        )
    }

    fun refreshConnection() {
        _state.value = _state.value.copy(offline = !Permissions.isOnline(getApplication()))
    }

    fun onInputChange(text: String) {
        _state.value = _state.value.copy(input = text.take(MAX_INPUT))
    }

    fun send(text: String) {
        val clean = text.trim().take(MAX_INPUT)
        if (clean.isEmpty()) return
        if (_state.value.sending) {
            if (queue.size < 3) queue.addLast(clean)
            _state.value = _state.value.copy(input = "")
            return
        }
        dispatch(clean, appendUser = true)
    }

    fun retryLast() {
        val current = _state.value
        if (current.sending) return
        val text = current.lastUserText ?: return
        val trimmed = current.messages.dropLastWhile { it.isError }
        _state.value = current.copy(messages = trimmed)
        dispatch(text, appendUser = false)
    }

    private fun dispatch(text: String, appendUser: Boolean) {
        if (!Permissions.isOnline(getApplication())) {
            _state.value = _state.value.copy(
                offline = true,
                banner = "مفيش إنترنت دلوقتي. جرّب لما النت يرجع."
            )
            return
        }

        val before = _state.value
        val history = before.messages
        val userMessage = ChatMessage(sender = Sender.USER, text = text)
        val replyId = UUID.randomUUID().toString()
        val placeholder = ChatMessage(
            id = replyId,
            sender = Sender.ASSISTANT,
            text = "",
            streaming = true
        )
        val messages = if (appendUser) history + userMessage + placeholder else history + placeholder

        _state.value = before.copy(
            messages = messages,
            input = "",
            sending = true,
            banner = null,
            pendingAction = null,
            lastUserText = text,
            offline = false
        )

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                api.stream(history, text) { delta ->
                    _state.update { st ->
                        st.copy(messages = st.messages.map { m ->
                            if (m.id == replyId) m.copy(text = m.text + delta) else m
                        })
                    }
                }
            }
            finish(replyId, result)
        }
    }

    private fun finish(replyId: String, result: ChatApi.StreamResult) {
        var speakText: String? = null
        var nextAction: AssistantAction? = null

        when (result) {
            is ChatApi.StreamResult.Ok -> {
                val text = result.text
                if (text.isBlank()) {
                    _state.update { st -> st.copy(messages = st.messages.map { m ->
                        if (m.id == replyId) m.copy(text = "وصل رد فاضي. جرّب تاني.", isError = true, streaming = false) else m
                    }) }
                } else {
                    _state.update { st -> st.copy(messages = st.messages.map { m ->
                        if (m.id == replyId) m.copy(text = text, streaming = false, action = result.action) else m
                    }) }
                    nextAction = result.action
                    if (_state.value.voiceEnabled) speakText = text
                }
            }

            is ChatApi.StreamResult.Failure -> {
                val partial = result.partial.trim()
                _state.update { st -> st.copy(messages = st.messages.map { m ->
                    if (m.id != replyId) m
                    else if (partial.isBlank()) m.copy(text = result.message, isError = true, streaming = false)
                    else m.copy(text = partial, streaming = false)
                }) }
                if (partial.isNotBlank()) {
                    _state.update { it.copy(banner = result.message) }
                }
            }
        }

        _state.update { st ->
            st.copy(
                sending = false,
                pendingAction = nextAction,
                offline = when (result) {
                    is ChatApi.StreamResult.Failure -> result.kind == ChatApi.FailKind.NETWORK
                    else -> false
                }
            )
        }
        store.save(_state.value.messages)

        speakText?.let { speech.tryEmit(it) }

        val next = queue.removeFirstOrNull()
        if (next != null) dispatch(next, appendUser = true)
    }

    fun confirmAction(context: Context) {
        val action = _state.value.pendingAction ?: return
        _state.value = _state.value.copy(pendingAction = null)
        val result = ActionRunner.run(context, action)
        val message = ChatMessage(sender = Sender.ASSISTANT, text = result)
        var banner = _state.value.banner
        if (ActionRunner.needsUserSend(action) && !prefs.getBoolean("explained_send", false)) {
            prefs.edit().putBoolean("explained_send", true).apply()
            banner = "أندرويد مش بيسمح للتطبيق يدوس إرسال جوه واتساب أو ماسنجر. سمسم بيجهز الرسالة ويفتح الشات، والإرسال بضغطتك."
        }
        _state.value = _state.value.copy(messages = _state.value.messages + message, banner = banner)
        store.save(_state.value.messages)
        if (_state.value.voiceEnabled) speech.tryEmit(result)
    }

    fun dismissAction() {
        _state.value = _state.value.copy(pendingAction = null)
    }

    fun clearConversation() {
        queue.clear()
        store.clear()
        _state.value = _state.value.copy(
            messages = emptyList(),
            banner = null,
            lastUserText = null,
            pendingAction = null
        )
    }

    fun toggleVoice() {
        val next = !_state.value.voiceEnabled
        prefs.edit().putBoolean("voice_enabled", next).apply()
        _state.value = _state.value.copy(voiceEnabled = next)
    }

    fun speakAgain(text: String) {
        if (text.isBlank()) return
        speech.tryEmit(text)
    }

    fun setListening(listening: Boolean) {
        _state.value = _state.value.copy(
            listening = listening,
            partial = if (listening) "" else _state.value.partial
        )
    }

    fun onPartial(text: String) {
        _state.value = _state.value.copy(partial = text.take(200))
    }

    fun onVoiceResult(text: String) {
        _state.value = _state.value.copy(listening = false, partial = "")
        if (text.isBlank()) {
            _state.value = _state.value.copy(banner = "مسمعتش حاجة. جرّب تاني.")
            return
        }
        send(text)
    }

    fun onVoiceError(message: String) {
        _state.value = _state.value.copy(listening = false, partial = "", banner = message)
    }

    fun dismissBanner() {
        _state.value = _state.value.copy(banner = null)
    }

    companion object {
        const val MAX_INPUT = 1000
    }
}
