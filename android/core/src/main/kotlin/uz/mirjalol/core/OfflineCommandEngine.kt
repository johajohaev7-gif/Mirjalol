package uz.mirjalol.core

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Internet va AI talab qilmaydigan oddiy buyruqlar. Bu haqiqiy AI emas: tanimagan
 * savolga AI miyasi hali ulanmaganini ochiq aytadi.
 */
class OfflineCommandEngine(
    private val clock: () -> LocalDateTime = { LocalDateTime.now(ZoneId.systemDefault()) },
) : AssistantEngine {

    override suspend fun reply(userText: String, history: List<ChatMessage>): AssistantReply =
        AssistantReply(answer(userText), ReplySource.OFFLINE_RULES)

    fun answer(userText: String): String {
        val q = normalize(userText)
        val words = q.split(Regex("[^\\p{L}\\p{N}']+")).filter { it.isNotEmpty() }
        val now = clock()
        return when {
            q.isBlank() -> "Savol yoki buyruq yozing."
            words.hasExact("salom", "assalomu", "hello", "hi", "привет") ->
                "Assalomu alaykum! Men Mirjalol 2.0. Hozir offline rejimdaman: vaqt, sana, modullar va yordam buyruqlarini bajara olaman."
            words.hasPrefix("soat", "vaqt", "time", "время") ->
                "Hozir soat ${now.format(DateTimeFormatter.ofPattern("HH:mm"))}."
            words.hasPrefix("sana", "bugun", "date", "дата") ->
                "Bugun ${now.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))}, ${weekdayUz(now.dayOfWeek.value)}."
            words.hasPrefix("modul", "imkoniyat") || q.contains("nima qila") -> modulesSummary()
            words.hasPrefix("yordam", "help", "buyruq", "помощь") ->
                "Offline buyruqlar: \"soat nechi\", \"bugun sana\", \"modullar\", \"yordam\". To'liq AI suhbat uchun Sozlamalarda server manzili va tokenini kiriting."
            else ->
                "Bu savolga javob berish uchun AI miyasi kerak, u esa hozir ulanmagan. Sozlamalarda serverni ulang yoki \"yordam\" deb yozib, offline buyruqlarni ko'ring."
        }
    }

    private fun modulesSummary(): String {
        val ready = ModuleRegistry.all.filter { it.status != ModuleStatus.PLANNED }
        val planned = ModuleRegistry.all.filter { it.status == ModuleStatus.PLANNED }
        return buildString {
            append("Qisman ishlaydi: ")
            append(ready.joinToString { it.title })
            append(". Rejada: ")
            append(planned.joinToString { "${it.title} (${it.stage}-bosqich)" })
            append('.')
        }
    }

    private fun normalize(s: String) = s.lowercase().replace('‘', '\'').replace('’', '\'').trim()

    /** So'z boshi bo'yicha moslik: "soati" -> "soat", lekin "nechi" ichidagi "hi" emas. */
    private fun List<String>.hasPrefix(vararg keys: String) = any { w -> keys.any { w.startsWith(it) } }

    private fun List<String>.hasExact(vararg keys: String) = any { it in keys }

    private fun weekdayUz(isoDay: Int) = listOf(
        "dushanba", "seshanba", "chorshanba", "payshanba", "juma", "shanba", "yakshanba",
    )[isoDay - 1]
}
