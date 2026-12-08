package uz.mirjalol.app.ondevice

import android.content.Context
import uz.mirjalol.core.AssistantEngine
import uz.mirjalol.core.AssistantReply
import uz.mirjalol.core.ChatMessage
import uz.mirjalol.core.OfflineCommandEngine
import uz.mirjalol.core.ReplySource

/**
 * "Telefonda" rejimi: tanlangan model yuklangan bo'lsa telefondagi AI javob beradi, aks holda
 * oddiy offline buyruqlar va modelni qanday yuklashni aytadi. Model almashtirilsa eski
 * dvigatel yopiladi (xotira bo'shaydi).
 */
class PhoneBrain(
    private val ctx: Context,
    private val models: ModelManager,
    private val selected: () -> LocalModel,
) : AssistantEngine {
    private val offline = OfflineCommandEngine()
    private val uzbek by lazy { UzbekPack.load(ctx) }
    private var current: Pair<String, OnDeviceEngine>? = null

    override suspend fun reply(userText: String, history: List<ChatMessage>) = replyStreaming(userText, history) {}

    override suspend fun replyStreaming(userText: String, history: List<ChatMessage>, onPartial: (String) -> Unit): AssistantReply {
        val m = selected()
        if (!models.isReady(m)) {
            return AssistantReply(
                "Telefondagi AI modeli hali yuklanmagan (Sozlamalar → AI miyasi). Hozircha oddiy javob: ${offline.answer(userText)}",
                ReplySource.OFFLINE_RULES,
            )
        }
        return engineFor(m).replyStreaming(userText, history, onPartial)
    }

    private suspend fun engineFor(m: LocalModel): OnDeviceEngine =
        current?.takeIf { it.first == m.id }?.second ?: run {
            current?.second?.close()
            OnDeviceEngine(ctx, models.file(m), uzbek, vision = m.vision).also { current = m.id to it }
        }

    /** Kamera: rasmni ko'rib javob. Xato bo'lsa foydalanuvchiga tushunarli matn qaytaradi. */
    suspend fun see(image: java.io.File, question: String, onPartial: (String) -> Unit): String {
        val m = selected()
        if (!m.vision) return "Tanlangan model (${m.title}) rasmni ko'ra olmaydi. Sozlamalarda Gemma 4 E2B ni tanlang."
        if (!models.isReady(m)) return "Avval Sozlamalar → AI miyasi bo'limida modelni yuklab oling."
        return runCatching { engineFor(m).see(image, question, onPartial) }
            .getOrElse { "Rasmni tahlil qilib bo'lmadi: ${it.message}" }
    }

    suspend fun resetConversation() = current?.second?.resetConversation()

    suspend fun close() {
        current?.second?.close()
        current = null
    }
}
