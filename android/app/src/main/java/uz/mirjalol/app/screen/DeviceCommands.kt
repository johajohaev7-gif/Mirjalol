package uz.mirjalol.app.screen

/** Telefonning o'z buyruqlari: AI'siz, darhol bajariladi (sof Kotlin, testlanadi). */
sealed interface DeviceCommand {
    data object Time : DeviceCommand
    data object Date : DeviceCommand
    data object Battery : DeviceCommand
    data class Torch(val on: Boolean) : DeviceCommand
    data class Volume(val change: Int) : DeviceCommand // +1 baland, -1 past, 0 o'chirish
    data class Timer(val seconds: Int) : DeviceCommand
    data class Alarm(val hour: Int, val minute: Int) : DeviceCommand
    data class YoutubeSearch(val query: String) : DeviceCommand
    data class WebSearch(val query: String) : DeviceCommand
    data class Media(val action: String) : DeviceCommand // play, pause, next, previous
    data object Screenshot : DeviceCommand
    data object Notifications : DeviceCommand
    data object Recents : DeviceCommand
    data object LockScreen : DeviceCommand
    data class Dial(val number: String) : DeviceCommand
    data class SettingsPage(val page: String) : DeviceCommand // wifi, bluetooth, internet, sound, display
    data object Help : DeviceCommand
    data object Look : DeviceCommand // kamerani ochib "nima ko'ryapsan"
}

object DeviceCommandParser {
    private fun r(p: String) = Regex(p, setOf(RegexOption.IGNORE_CASE))
    private const val A = "['‘’ʻ]?" // o'/g' apostrofi bo'lishi ham, bo'lmasligi ham mumkin

    private val time = r("""^(?:hozir\s+)?(?:soat\s+nech(?:a|anchi)|vaqt\s+nech(?:a|anchi)|soat\s+qancha|necha\s+bo${A}ldi)\b""")
    private val date = r("""(?:bugun\s+(?:nechanchi|qaysi\s+kun|sana)|sana\s+nech|bugun\s+nima\s+kun)""")
    private val battery = r("""(?:batareya|zaryad|quvvat)\p{L}*\s+(?:nech|qancha|qoldi)""")
    private val torchOn = r("""^(?:fonar|chiroq)\p{L}*\s+(?:yoq|yondir)\p{L}*""")
    private val torchOff = r("""^(?:fonar|chiroq)\p{L}*\s+o${A}chir\p{L}*""")
    private val volUp = r("""^ovoz\p{L}*\s+(?:baland|oshir|ko${A}tar|kuchaytir)\p{L}*""")
    private val volDown = r("""^ovoz\p{L}*\s+(?:past|pasaytir|kamaytir|sekin)\p{L}*""")
    private val volMute = r("""^ovoz\p{L}*\s+o${A}chir\p{L}*""")
    private val timer = r("""(\d+)\s*(daqiqa|minut|soniya|sekund|soat)\p{L}*\s+(?:\p{L}+\s+)?taymer""")
    private val timer2 = r("""taymer\p{L}*\s+(\d+)\s*(daqiqa|minut|soniya|sekund|soat)""")
    private val alarm = r("""(?:(ertalab|kechqurun|tushdan\s+keyin|kechasi)\s+)?(?:soat\s+)?(\d{1,2})(?:[:.](\d{2}))?\s*(?:ga|da)?\s+(?:budilnik|uyg${A}ot)""")
    private val youtube = r("""^(?:youtube|yutub|ютуб)[\p{L}'‘’]*\s+(.+?)\s*(?:ni|ni\s+)?\s+(?:qidir|top|ko${A}rsat|qo${A}y)\p{L}*$""")
    private val web = r("""^(?:google|gugl|internet)[\p{L}'‘’]*\s+(.+?)\s+(?:ni\s+)?(?:qidir|top)\p{L}*$""")
    private val web2 = r("""^(.+?)\s+(?:haqida\s+)?(?:internetdan|googledan)\s+(?:qidir|top)\p{L}*$""")
    private val pause = r("""^(?:musiqa|qo${A}shiq|video)\p{L}*\s+(?:to${A}xtat|pauza)\p{L}*|^pauza$""")
    private val play = r("""^(?:musiqa|qo${A}shiq|video)\p{L}*\s+(?:davom\s+ettir|qo${A}y|yoq)\p{L}*""")
    private val next = r("""^keyingi\s*(?:qo${A}shiq|musiqa|video)?\p{L}*$""")
    private val prev = r("""^oldingi\s*(?:qo${A}shiq|musiqa|video)?\p{L}*$""")
    private val shot = r("""^(?:skrinshot|ekran\s+rasm)\p{L}*\s*(?:ol|qil)?\p{L}*""")
    private val notif = r("""bildirishnoma\p{L}*\s+(?:och|ko${A}rsat)\p{L}*""")
    private val recents = r("""^(?:oxirgi|so${A}nggi)\s+ilovalar\p{L}*""")
    private val lock = r("""^(?:ekran|telefon)\p{L}*\s+qulfla\p{L}*""")
    private val dial = r("""^(\+?\d[\d\s-]{5,}\d)\s*(?:ga|raqam\p{L}*)?\s+qo${A}ng${A}iroq""")
    private val settings = r("""^(wi-?fi|vayfay|bluetooth|blutuz|internet|ovoz|ekran)\s+sozlama\p{L}*""")
    private val help = r("""^(?:nima(?:lar)?\s+qila\s+olasan|buyruqlar\p{L}*|yordam)\s*\??$""")
    private val look = r("""^(?:nima(?:ni)?\s+ko${A}ryapsan|atrofga\s+qara|kamerani\s+och|meni\s+ko${A}r)""")

    fun parse(text: String): DeviceCommand? {
        val t = text.trim().trimEnd('.', '!', '?').trim()
        if (help.containsMatchIn(t)) return DeviceCommand.Help
        if (time.containsMatchIn(t)) return DeviceCommand.Time
        if (date.containsMatchIn(t)) return DeviceCommand.Date
        if (battery.containsMatchIn(t)) return DeviceCommand.Battery
        if (torchOff.containsMatchIn(t)) return DeviceCommand.Torch(false)
        if (torchOn.containsMatchIn(t)) return DeviceCommand.Torch(true)
        if (volMute.containsMatchIn(t)) return DeviceCommand.Volume(0)
        if (volUp.containsMatchIn(t)) return DeviceCommand.Volume(1)
        if (volDown.containsMatchIn(t)) return DeviceCommand.Volume(-1)
        (timer.find(t) ?: timer2.find(t))?.let { m ->
            val n = m.groupValues[1].toInt()
            val unit = m.groupValues[2].lowercase()
            val secs = when { unit.startsWith("soat") -> n * 3600; unit.startsWith("daq") || unit.startsWith("min") -> n * 60; else -> n }
            if (secs in 1..86_400) return DeviceCommand.Timer(secs)
        }
        alarm.find(t)?.let { m ->
            var h = m.groupValues[2].toInt()
            val min = m.groupValues[3].ifBlank { "0" }.toInt()
            val part = m.groupValues[1].lowercase()
            if ((part.startsWith("kech") || part.startsWith("tush")) && h in 1..11) h += 12
            if (h in 0..23 && min in 0..59) return DeviceCommand.Alarm(h, min)
        }
        youtube.find(t)?.let { return DeviceCommand.YoutubeSearch(it.groupValues[1].removeSuffix(" ni").trim()) }
        (web.find(t) ?: web2.find(t))?.let { return DeviceCommand.WebSearch(it.groupValues[1].removeSuffix(" ni").trim()) }
        if (pause.containsMatchIn(t)) return DeviceCommand.Media("pause")
        if (play.containsMatchIn(t)) return DeviceCommand.Media("play")
        if (next.matches(t)) return DeviceCommand.Media("next")
        if (prev.matches(t)) return DeviceCommand.Media("previous")
        if (shot.containsMatchIn(t)) return DeviceCommand.Screenshot
        if (notif.containsMatchIn(t)) return DeviceCommand.Notifications
        if (recents.containsMatchIn(t)) return DeviceCommand.Recents
        if (lock.containsMatchIn(t)) return DeviceCommand.LockScreen
        dial.find(t)?.let { return DeviceCommand.Dial(it.groupValues[1].filter { c -> c.isDigit() || c == '+' }) }
        settings.find(t)?.let { m ->
            val p = m.groupValues[1].lowercase()
            return DeviceCommand.SettingsPage(
                when {
                    p.startsWith("wi") || p.startsWith("vay") -> "wifi"
                    p.startsWith("blu") -> "bluetooth"
                    p == "internet" -> "internet"
                    p == "ovoz" -> "sound"
                    else -> "display"
                },
            )
        }
        if (look.containsMatchIn(t)) return DeviceCommand.Look
        return null
    }

    const val HELP_TEXT = """Men bajara oladigan buyruqlar:
• "YouTube ni och", "Telegramda Ali ga salom deb yoz"
• "orqaga", "bosh ekranga qayt", "pastga sur", "Obuna bo'lish ni bos"
• "Ekranda nima bor?", "Nima ko'ryapsan?"
• "Soat necha?", "Bugun nechanchi?", "Batareya necha foiz?"
• "Fonarni yoq / o'chir", "Ovozni baland qil / pasaytir"
• "5 daqiqaga taymer", "Ertalab 7 ga budilnik"
• "YouTube'da Uzbek musiqa ni qidir", "Google'da ob-havo ni qidir"
• "Musiqani to'xtat", "Keyingi qo'shiq"
• "Skrinshot ol", "Bildirishnomalarni och", "Ekranni qulfla"
• "+998901234567 ga qo'ng'iroq", "Wi-Fi sozlamalari"
Ilovadan tashqarida: "Mirjalol, ..." deb boshlang (Sozlamalarda "Doim tinglash" yoqilgan bo'lsa)."""
}
