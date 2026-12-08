package uz.mirjalol.app.ondevice

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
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
    private val vision: Boolean = false,
) : AssistantEngine {
    /** Rasm tahlili ishga tushdimi (model va telefon qo'llasa). */
    var visionReady = false
        private set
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
        val e = engineLocked()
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

    private fun engineLocked(): Engine {
        engine?.let { return it }
        // Rasm uchun avval GPU, bo'lmasa CPU; ikkalasi ham ishlamasa faqat matn.
        val attempts = if (vision) listOf<Backend?>(Backend.GPU(), Backend.CPU(), null) else listOf(null)
        var last: Throwable? = null
        for (vb in attempts) {
            val cfg = if (vb == null) EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), cacheDir = ctx.cacheDir.path)
            else EngineConfig(modelPath = modelFile.absolutePath, backend = Backend.CPU(), visionBackend = vb, cacheDir = ctx.cacheDir.path)
            val e = runCatching { Engine(cfg).also { it.initialize() } }.onFailure { last = it }.getOrNull() ?: continue
            visionReady = vb != null
            engine = e
            return e
        }
        throw IllegalStateException("Modelni ishga tushirib bo'lmadi: ${last?.message}", last)
    }

    /**
     * Rasmni ko'rib javob beradi. Har rasm alohida qisqa suhbatda (asosiy suhbat konteksti rasmlar
     * bilan to'lib ketmasligi uchun).
     */
    suspend fun see(image: File, question: String, onPartial: (String) -> Unit): String = withContext(Dispatchers.Default) {
        lock.withLock {
            val e = engineLocked()
            if (!visionReady) error("Bu model yoki telefon rasmni ko'ra olmaydi")
            val system = "$SYSTEM_PROMPT\nSenga telefon kamerasidan olingan rasm beriladi: bu sening ko'zing. " +
                "Ko'rganingni o'zbek tilida qisqa va aniq ayt. Odamlar haqida faqat ko'rinib turgan narsani ayt, taxmin qilma."
            val conv = e.createConversation(ConversationConfig(systemInstruction = Contents.of(system)))
            try {
                val sb = StringBuilder()
                conv.sendMessageAsync(Contents.of(Content.ImageFile(image.absolutePath), Content.Text(question))).collect { chunk ->
                    sb.append(chunk.toString())
                    onPartial(sb.toString())
                }
                uzbek.fix(sb.toString().trim()).ifBlank { "(bo'sh javob)" }
            } finally {
                runCatching { conv.close() }
            }
        }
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
