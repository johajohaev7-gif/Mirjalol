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
        val engine = current?.takeIf { it.first == m.id }?.second ?: run {
            current?.second?.close()
            OnDeviceEngine(ctx, models.file(m), uzbek).also { current = m.id to it }
        }
        return engine.replyStreaming(userText, history, onPartial)
    }

    suspend fun resetConversation() = current?.second?.resetConversation()

    suspend fun close() {
        current?.second?.close()
        current = null
    }
}
