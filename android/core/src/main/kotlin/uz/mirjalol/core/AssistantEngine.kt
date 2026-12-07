package uz.mirjalol.core

/**
 * AI miyasiga yagona kirish nuqtasi.
 *
 * 1-bosqichda faqat [OfflineCommandEngine] mavjud (qoidalar asosida, internet talab qilmaydi).
 * 2-bosqichda serverdagi LLM bilan ishlaydigan `CloudAssistantEngine` qo'shiladi; UI o'zgarmaydi.
 */
interface AssistantEngine {
    suspend fun reply(userText: String, history: List<ChatMessage>): AssistantReply
}
