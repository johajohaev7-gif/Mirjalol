package uz.mirjalol.core

/** Chatdagi bitta xabar. */
data class ChatMessage(
    val id: Long,
    val author: Author,
    val text: String,
    val timestampMillis: Long,
) {
    enum class Author { USER, ASSISTANT, SYSTEM }
}

/** Yordamchining vizual holati: avatar va UI shunga qarab o'zgaradi. */
enum class AssistantState { IDLE, LISTENING, THINKING, SPEAKING }

/** Javob qayerdan kelgani. UI foydalanuvchiga halol ko'rsatadi. */
enum class ReplySource { OFFLINE_RULES, CLOUD_AI, ON_DEVICE }

data class AssistantReply(
    val text: String,
    val source: ReplySource,
)
