package uz.mirjalol.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val assistantState: AssistantState = AssistantState.IDLE,
)

/**
 * Chat mantig'i: platformadan mustaqil, shuning uchun JVM'da test qilinadi.
 * Android ViewModel faqat shu sinfni o'rab turadi.
 */
class ChatSession(
    private val engine: AssistantEngine,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()
    private var nextId = 1L

    suspend fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _state.value.assistantState == AssistantState.THINKING) return
        val userMsg = ChatMessage(nextId++, ChatMessage.Author.USER, trimmed, now())
        _state.update { it.copy(messages = it.messages + userMsg, assistantState = AssistantState.THINKING) }
        val reply = try {
            engine.reply(trimmed, _state.value.messages).text
        } catch (e: Exception) {
            "Xatolik yuz berdi: ${e.message ?: "noma'lum"}. Qayta urinib ko'ring."
        }
        val botMsg = ChatMessage(nextId++, ChatMessage.Author.ASSISTANT, reply, now())
        _state.update { it.copy(messages = it.messages + botMsg, assistantState = AssistantState.IDLE) }
    }

    fun clear() {
        _state.value = ChatUiState()
    }
}
