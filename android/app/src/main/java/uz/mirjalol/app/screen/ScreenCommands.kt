package uz.mirjalol.app.screen

/** Ekran buyruqlari (sof Kotlin, testlanadi). */
sealed interface ScreenCommand {
    data class OpenApp(val name: String) : ScreenCommand
    data class TelegramSend(val contact: String, val message: String) : ScreenCommand
    data object ReadScreen : ScreenCommand
    data object Back : ScreenCommand
    data object Home : ScreenCommand
    data class Scroll(val down: Boolean) : ScreenCommand
    data class Tap(val label: String) : ScreenCommand
}

object ScreenCommandParser {
    private val telegram = Regex(
        """telegram\p{L}*\s+(?:(?:kirib|ochib|orqali)\s+)?(.+?)(?:ga|ka|qa)\s+(?:["“'«‘](.+?)["”'»’]|(.+?))\s*(?:deb\s+)?(?:(?:xabar|sms)\p{L}*\s+)?(?:yoz|yubor|jo'?nat|jo‘nat)\p{L}*\s*[.!]?$""",
        RegexOption.IGNORE_CASE,
    )
    private val open = Regex("""^(.+?)\s*(?:ni|ga)?\s+(?:och|ochib\s+ber|ishga\s+tushir|kir)\p{L}*\s*[.!]?$""", RegexOption.IGNORE_CASE)
    private val read = Regex("""ekran(?:da|im\p{L}*)?\s+(?:nima\s+bor|o'?qi|o‘qi|ko'?r)|ekranni\s+(?:o'?qi|o‘qi|ko'?r|tushuntir)""", RegexOption.IGNORE_CASE)

    private val back = Regex("""^(?:orqaga|ortga)(?:\s+(?:qayt|o't|qaytar)\p{L}*)?\s*[.!]?$""", RegexOption.IGNORE_CASE)
    private val home = Regex("""^bosh\s+ekran\p{L}*(?:\s+(?:qayt|o't|chiq)\p{L}*)?\s*[.!]?$""", RegexOption.IGNORE_CASE)
    private val scroll = Regex("""^(pastga|yuqoriga|tepaga)\s+(?:sur|aylantir|tushir|chiq|o't)\p{L}*\s*[.!]?$""", RegexOption.IGNORE_CASE)
    private val tap = Regex("""^(.+?)(?:\s+tugma\p{L}*)?(?:\s*(?:ni|ga))?\s+bos\p{L}*\s*[.!]?$""", RegexOption.IGNORE_CASE)

    fun parse(text: String): ScreenCommand? {
        val t = text.trim()
        if (back.matches(t)) return ScreenCommand.Back
        if (home.matches(t)) return ScreenCommand.Home
        scroll.find(t)?.let { return ScreenCommand.Scroll(down = it.groupValues[1].lowercase() == "pastga") }
        telegram.find(t)?.let { m ->
            val contact = m.groupValues[1].trim().removeSuffix("'").trim()
            val msg = (m.groupValues[2].ifBlank { m.groupValues[3] }).trim()
            if (contact.isNotBlank() && msg.isNotBlank() && contact.split(' ').size <= 3) return ScreenCommand.TelegramSend(contact, msg)
        }
        if (read.containsMatchIn(t)) return ScreenCommand.ReadScreen
        tap.find(t)?.let { m ->
            val label = m.groupValues[1].trim().trim('"', '“', '”', '«', '»')
            if (label.isNotBlank() && label.split(' ').size <= 4) return ScreenCommand.Tap(label)
        }
        open.find(t)?.let { m ->
            val name = m.groupValues[1].trim()
            if (name.split(' ').size <= 3 && !t.contains(" deb ", true)) return ScreenCommand.OpenApp(name)
        }
        return null
    }
}
