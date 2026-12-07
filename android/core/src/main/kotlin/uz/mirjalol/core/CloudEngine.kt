package uz.mirjalol.core

/** Serverdagi AI miyasiga transport. Android'da HTTP, testlarda soxta implementatsiya. */
interface AssistantApi {
    /** @return serverning javobi; tarmoq yoki server xatosida [ApiException] tashlaydi. */
    suspend fun chat(message: String, conversationId: Long?): ApiReply

    /** Oqim: har bir yangi matn bo'lagi [onDelta] ga keladi. Standart: oddiy [chat]. */
    suspend fun chatStream(message: String, conversationId: Long?, onDelta: (String) -> Unit): ApiReply =
        chat(message, conversationId)
}

data class ApiReply(val conversationId: Long, val reply: String, val model: String)

class ApiException(
    message: String,
    /** HTTP status; tarmoqqa ulanib bo'lmasa null. */
    val status: Int? = null,
) : Exception(message) {
    /** Tarmoq yo'q yoki server o'chiq: offline rejimga o'tish mantiqiy. */
    val isConnectivity: Boolean get() = status == null
}

/** Server orqali haqiqiy AI. Suhbat raqamini eslab qoladi, shunda server kontekstni saqlaydi. */
class CloudAssistantEngine(private val api: AssistantApi) : AssistantEngine {
    private var conversationId: Long? = null

    override suspend fun reply(userText: String, history: List<ChatMessage>): AssistantReply {
        val r = api.chat(userText, conversationId)
        conversationId = r.conversationId
        return AssistantReply(r.reply, ReplySource.CLOUD_AI)
    }

    override suspend fun replyStreaming(userText: String, history: List<ChatMessage>, onPartial: (String) -> Unit): AssistantReply {
        val sb = StringBuilder()
        val r = api.chatStream(userText, conversationId) { d -> sb.append(d); onPartial(sb.toString()) }
        conversationId = r.conversationId
        return AssistantReply(r.reply, ReplySource.CLOUD_AI)
    }

    fun resetConversation() {
        conversationId = null
    }
}

/**
 * Avval server, ulanib bo'lmasa offline buyruqlar. Server xato qaytarsa (masalan, token
 * noto'g'ri), xato yashirilmaydi: foydalanuvchiga aniq aytiladi.
 */
class FallbackAssistantEngine(
    private val cloud: CloudAssistantEngine?,
    private val offline: OfflineCommandEngine,
) : AssistantEngine {
    override suspend fun reply(userText: String, history: List<ChatMessage>): AssistantReply =
        replyStreaming(userText, history) {}

    override suspend fun replyStreaming(userText: String, history: List<ChatMessage>, onPartial: (String) -> Unit): AssistantReply {
        if (cloud == null) return offline.reply(userText, history)
        return try {
            cloud.replyStreaming(userText, history, onPartial)
        } catch (e: ApiException) {
            if (e.isConnectivity) {
                val local = offline.answer(userText)
                AssistantReply("Serverga ulanib bo'lmadi (${e.message}). Offline javob: $local", ReplySource.OFFLINE_RULES)
            } else {
                AssistantReply("Server xatosi: ${e.message}", ReplySource.CLOUD_AI)
            }
        }
    }

    fun resetConversation() = cloud?.resetConversation()
}
