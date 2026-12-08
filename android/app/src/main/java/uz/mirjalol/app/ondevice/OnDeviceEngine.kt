package uz.mirjalol.app.ondevice

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uz.mirjalol.core.AssistantEngine
import uz.mirjalol.core.AssistantReply
import uz.mirjalol.core.ChatMessage
import uz.mirjalol.core.ReplySource
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Telefonning o'zida ishlaydigan AI (Google LiteRT-LM). Internet ham, kompyuter ham kerak emas.
 * Model bir marta yuklanadi (bir necha soniya), keyin suhbat tarixini o'zi eslab boradi.
 */
class OnDeviceEngine(
    private val ctx: Context,
    private val modelFile: File,
    private val uzbek: UzbekPack,
) : AssistantEngine {
    private val lock = Mutex()
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    override suspend fun reply(userText: String, history: List<ChatMessage>): AssistantReply =
        replyStreaming(userText, history) {}

    override suspend fun replyStreaming(userText: String, history: List<ChatMessage>, onPartial: (String) -> Unit): AssistantReply =
        withContext(Dispatchers.Default) {
            lock.withLock {
                val conv = conversationLocked()
                val sb = StringBuilder()
                conv.sendMessageAsync(userText).collect { chunk ->
                    sb.append(chunk.toString())
                    onPartial(sb.toString())
                }
                val text = uzbek.fix(sb.toString().substringAfter("</think>").trim())
                AssistantReply(text.ifBlank { "(bo'sh javob)" }, ReplySource.ON_DEVICE)
            }
        }

    private fun conversationLocked(): Conversation {
        conversation?.let { return it }
        val e = engine ?: Engine(
            EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), cacheDir = ctx.cacheDir.path),
        ).also { it.initialize(); engine = it }
        val now = SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.US).format(Date())
        val system = buildString {
            append(SYSTEM_PROMPT)
            append("\nHozirgi sana va vaqt: ").append(now).append('.')
            if (uzbek.rules.isNotBlank()) append("\n\n").append(uzbek.rules)
        }
        val initial = uzbek.examples.flatMap { (q, a) -> listOf(Message.user(q), Message.model(a)) }
        return e.createConversation(
            ConversationConfig(systemInstruction = Contents.of(system), initialMessages = initial),
        ).also { conversation = it }
    }

    /** Yangi suhbat (tarix tozalanadi), model xotirada qoladi. */
    suspend fun resetConversation() = lock.withLock {
        runCatching { conversation?.close() }
        conversation = null
    }

    suspend fun close() = lock.withLock {
        runCatching { conversation?.close() }
        runCatching { engine?.close() }
        conversation = null
        engine = null
    }

    companion object {
        const val SYSTEM_PROMPT = """Sening isming Mirjalol. Sen foydalanuvchining shaxsiy AI yordamchisisan va to'liq uning telefonida, internetsiz ishlaysan.
Foydalanuvchi qaysi tilda yozsa, o'sha tilda javob ber (ko'pincha o'zbek tilida, lotin yozuvida).
O'zing haqingda doim "men" deb gapir. Qisqa, aniq va foydali javob ber.
Bilmagan narsangni bilmasligingni ayt. Internetdan yangi ma'lumot ola olmaysan.
To'lov, savdo, xabar yuborish yoki qurilmani boshqarish kabi amallarni bajara olmaysan; bajardim deb aytma.
Javob telefon ekranida o'qiladi: jadval va ortiqcha formatlashdan qoch."""
    }
}
