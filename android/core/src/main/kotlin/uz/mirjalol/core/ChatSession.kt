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
    /**
     * Ixtiyoriy: telefon buyruqlari (masalan "Telegram'da ... ga yoz") shu yerda ushlanadi.
     * null qaytarsa, matn odatdagidek AI'ga boradi.
     */
    var interceptor: (suspend (text: String, history: List<ChatMessage>, onPartial: (String) -> Unit) -> String?)? = null

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()
    private var nextId = 1L

    /** [onReply] yakuniy javob tayyor bo'lishi bilan chaqiriladi (avatar animatsiyasini kutmasdan). */
    suspend fun send(text: String, onReply: ((String) -> Unit)? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || busy) { onReply?.invoke(""); return }
        busy = true
        try { exchange(trimmed, onReply) } finally { busy = false }
    }

    private var busy = false

    private suspend fun exchange(trimmed: String, onReply: ((String) -> Unit)? = null) {
        val userMsg = ChatMessage(nextId++, ChatMessage.Author.USER, trimmed, now())
        _state.update { it.copy(messages = it.messages + userMsg, assistantState = AssistantState.THINKING) }
        val history = _state.value.messages
        val botId = nextId++
        // Javob so'zma-so'z kelsa, bitta xabar yangilanib boradi; avatar shu paytda "gapiradi".
        val onPartial: (String) -> Unit = { partial ->
            _state.update { st ->
                val msg = ChatMessage(botId, ChatMessage.Author.ASSISTANT, partial, now())
                val msgs = if (st.messages.any { it.id == botId }) st.messages.map { if (it.id == botId) msg else it } else st.messages + msg
                st.copy(messages = msgs, assistantState = AssistantState.SPEAKING)
            }
        }
        val (reply, source) = try {
            interceptor?.invoke(trimmed, history, onPartial)?.let { it to null }
                ?: engine.replyStreaming(trimmed, history, onPartial).let { it.text to it.source }
        } catch (e: Exception) {
            "Xatolik yuz berdi: ${e.message ?: "noma'lum"}. Qayta urinib ko'ring." to null
        }
        val botMsg = ChatMessage(botId, ChatMessage.Author.ASSISTANT, reply, now())
        // Ovoz (3-bosqich) qo'shilgunga qadar: javob ko'rsatilayotganda avatar qisqa "gapiradi".
        _state.update { st ->
            val msgs = if (st.messages.any { it.id == botId }) st.messages.map { if (it.id == botId) botMsg else it } else st.messages + botMsg
            st.copy(messages = msgs, assistantState = AssistantState.SPEAKING, lastReplySource = source ?: st.lastReplySource)
        }
        onReply?.invoke(reply)
        busy = false // gapirish animatsiyasi paytida yangi savol yozish mumkin
        delay(speakingMillis(reply))
        _state.update { if (it.assistantState == AssistantState.SPEAKING) it.copy(assistantState = AssistantState.IDLE) else it }
    }

    fun clear() {
        _state.value = ChatUiState()
    }
}

/** Matn uzunligiga qarab avatarning "gapirish" vaqti: 0.8–6 soniya. */
fun speakingMillis(text: String): Long = (text.length * 45L).coerceIn(800L, 6000L)
