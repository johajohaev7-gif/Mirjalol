package uz.mirjalol.app.screen

/** Ekran buyruqlari (sof Kotlin, testlanadi). */
sealed interface ScreenCommand {
    data class OpenApp(val name: String) : ScreenCommand
    data class TelegramSend(val contact: String, val message: String) : ScreenCommand
    data object ReadScreen : ScreenCommand
}

object ScreenCommandParser {
    private val telegram = Regex(
        """telegram\p{L}*\s+(?:(?:kirib|ochib|orqali)\s+)?(.+?)(?:ga|ka|qa)\s+(?:["“'«‘](.+?)["”'»’]|(.+?))\s*(?:deb\s+)?(?:(?:xabar|sms)\p{L}*\s+)?(?:yoz|yubor|jo'?nat|jo‘nat)\p{L}*\s*[.!]?$""",
        RegexOption.IGNORE_CASE,
    )
    private val open = Regex("""^(.+?)\s*(?:ni|ga)?\s+(?:och|ochib\s+ber|ishga\s+tushir|kir)\p{L}*\s*[.!]?$""", RegexOption.IGNORE_CASE)
    private val read = Regex("""ekran(?:da|im\p{L}*)?\s+(?:nima\s+bor|o'?qi|o‘qi|ko'?r)|ekranni\s+(?:o'?qi|o‘qi|ko'?r|tushuntir)""", RegexOption.IGNORE_CASE)

    fun parse(text: String): ScreenCommand? {
        val t = text.trim()
        telegram.find(t)?.let { m ->
            val contact = m.groupValues[1].trim().removeSuffix("'").trim()
            val msg = (m.groupValues[2].ifBlank { m.groupValues[3] }).trim()
            if (contact.isNotBlank() && msg.isNotBlank() && contact.split(' ').size <= 3) return ScreenCommand.TelegramSend(contact, msg)
        }
        if (read.containsMatchIn(t)) return ScreenCommand.ReadScreen
        open.find(t)?.let { m ->
            val name = m.groupValues[1].trim()
            if (name.split(' ').size <= 3 && !t.contains(" deb ", true)) return ScreenCommand.OpenApp(name)
        }
        return null
    }
}
