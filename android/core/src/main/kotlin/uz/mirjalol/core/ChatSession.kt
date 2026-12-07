package uz.mirjalol.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val assistantState: AssistantState = AssistantState.IDLE,
    /** Oxirgi javob manbai: UI "AI" yoki "offline" belgisini halol ko'rsatadi. */
    val lastReplySource: ReplySource? = null,
)

/**
 * Chat mantig'i: platformadan mustaqil, shuning uchun JVM'da test qilinadi.
 * Android ViewModel faqat shu sinfni o'rab turadi.
 */
class ChatSession(
    var engine: AssistantEngine,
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
        val (reply, source) = try {
            engine.reply(trimmed, _state.value.messages).let { it.text to it.source }
        } catch (e: Exception) {
            "Xatolik yuz berdi: ${e.message ?: "noma'lum"}. Qayta urinib ko'ring." to null
        }
        val botMsg = ChatMessage(nextId++, ChatMessage.Author.ASSISTANT, reply, now())
        // Ovoz (3-bosqich) qo'shilgunga qadar: javob ko'rsatilayotganda avatar qisqa "gapiradi".
        _state.update {
            it.copy(messages = it.messages + botMsg, assistantState = AssistantState.SPEAKING, lastReplySource = source ?: it.lastReplySource)
        }
        delay(speakingMillis(reply))
        _state.update { if (it.assistantState == AssistantState.SPEAKING) it.copy(assistantState = AssistantState.IDLE) else it }
    }

    fun clear() {
        _state.value = ChatUiState()
    }
}

/** Matn uzunligiga qarab avatarning "gapirish" vaqti: 0.8–6 soniya. */
fun speakingMillis(text: String): Long = (text.length * 45L).coerceIn(800L, 6000L)
