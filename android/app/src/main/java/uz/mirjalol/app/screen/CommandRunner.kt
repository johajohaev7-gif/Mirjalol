package uz.mirjalol.app.screen

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Buyruqlarni AI'siz bajaradi. Ilova ichida ham, fonda ("Mirjalol, ...") ham shu ishlatiladi.
 * Natija: foydalanuvchiga aytiladigan matn yoki null (buyruq emas, AI'ga yuboriladi).
 */
class CommandRunner(private val ctx: Context) {
    val screen = ScreenAgent(ctx)

    /** Kamerani ochish so'ralganda chaqiriladi (ilova buni Ko'z sahifasiga yo'naltiradi). */
    var onLook: (() -> Unit)? = null

    sealed interface Outcome {
        data class Done(val text: String) : Outcome
        /** "Ekranda nima bor?": AI kerak. */
        data object NeedsAiScreen : Outcome
    }

    suspend fun run(text: String): Outcome? {
        DeviceCommandParser.parse(text)?.let { return Outcome.Done(device(it)) }
        return when (val c = ScreenCommandParser.parse(text) ?: return null) {
            is ScreenCommand.OpenApp -> Outcome.Done(screen.openApp(c.name))
            is ScreenCommand.TelegramSend -> Outcome.Done(screen.telegramSend(c.contact, c.message))
            ScreenCommand.ReadScreen -> Outcome.NeedsAiScreen
            ScreenCommand.Back -> Outcome.Done(screen.back())
            ScreenCommand.Home -> Outcome.Done(screen.home())
            is ScreenCommand.Scroll -> Outcome.Done(screen.scroll(c.down))
            is ScreenCommand.Tap -> Outcome.Done(screen.tap(c.label))
        }
    }

    private fun device(c: DeviceCommand): String = when (c) {
        DeviceCommand.Help -> DeviceCommandParser.HELP_TEXT
        DeviceCommand.Time -> "Soat " + SimpleDateFormat("HH:mm", Locale.US).format(System.currentTimeMillis())
        DeviceCommand.Date -> {
            val cal = Calendar.getInstance()
            val days = listOf("yakshanba", "dushanba", "seshanba", "chorshanba", "payshanba", "juma", "shanba")
            val months = listOf("yanvar", "fevral", "mart", "aprel", "may", "iyun", "iyul", "avgust", "sentabr", "oktabr", "noyabr", "dekabr")
            "Bugun ${cal.get(Calendar.DAY_OF_MONTH)}-${months[cal.get(Calendar.MONTH)]}, ${days[cal.get(Calendar.DAY_OF_WEEK) - 1]}."
        }
        DeviceCommand.Battery -> {
            val bm = ctx.getSystemService(BatteryManager::class.java)
            val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            "Batareya $pct%" + if (bm.isCharging) ", quvvatlanmoqda." else "."
        }
        is DeviceCommand.Torch -> torch(c.on)
        is DeviceCommand.Volume -> {
            val am = ctx.getSystemService(AudioManager::class.java)
            val dir = when (c.change) { 1 -> AudioManager.ADJUST_RAISE; -1 -> AudioManager.ADJUST_LOWER; else -> AudioManager.ADJUST_MUTE }
            repeat(if (c.change == 0) 1 else 2) { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI) }
            when (c.change) { 1 -> "Ovozni balandlatdim."; -1 -> "Ovozni pasaytirdim."; else -> "Ovozni o'chirdim." }
        }
        is DeviceCommand.Timer -> start(
            Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, c.seconds)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Mirjalol").putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            "Taymer qo'yildi: ${duration(c.seconds)}.", "Telefonda soat ilovasi topilmadi.",
        )
        is DeviceCommand.Alarm -> start(
            Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, c.hour).putExtra(AlarmClock.EXTRA_MINUTES, c.minute)
                .putExtra(AlarmClock.EXTRA_MESSAGE, "Mirjalol").putExtra(AlarmClock.EXTRA_SKIP_UI, true),
            "Budilnik qo'yildi: %02d:%02d.".format(c.hour, c.minute), "Telefonda soat ilovasi topilmadi.",
        )
        is DeviceCommand.YoutubeSearch -> start(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(c.query))),
            "YouTube'da qidiryapman: ${c.query}", "YouTube ochilmadi.",
        )
        is DeviceCommand.WebSearch -> start(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(c.query))),
            "Internetda qidiryapman: ${c.query}", "Brauzer ochilmadi.",
        )
        is DeviceCommand.Media -> {
            val code = when (c.action) {
                "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE; "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                "next" -> KeyEvent.KEYCODE_MEDIA_NEXT; else -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            }
            val am = ctx.getSystemService(AudioManager::class.java)
            val now = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0))
            am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0))
            when (c.action) { "pause" -> "To'xtatdim."; "play" -> "Davom ettiryapman."; "next" -> "Keyingisi."; else -> "Oldingisi." }
        }
        DeviceCommand.Screenshot -> global(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, "Skrinshot olindi.")
        DeviceCommand.Notifications -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "Bildirishnomalar ochildi.")
        DeviceCommand.Recents -> global(AccessibilityService.GLOBAL_ACTION_RECENTS, "Oxirgi ilovalar.")
        DeviceCommand.LockScreen -> global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, "Ekran qulflandi.")
        is DeviceCommand.Dial -> start(
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.number)),
            "Raqam terildi: ${c.number}. Qo'ng'iroq uchun yashil tugmani o'zingiz bosing.", "Telefon ilovasi topilmadi.",
        )
        is DeviceCommand.SettingsPage -> start(
            Intent(
                when (c.page) {
                    "wifi" -> Settings.ACTION_WIFI_SETTINGS
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    "internet" -> Settings.ACTION_WIRELESS_SETTINGS
                    "sound" -> Settings.ACTION_SOUND_SETTINGS
                    else -> Settings.ACTION_DISPLAY_SETTINGS
                },
            ),
            "Sozlamalar ochildi.", "Sozlamalarni ochib bo'lmadi.",
        )
        DeviceCommand.Look -> { onLook?.invoke(); "Kamerani ochyapman." }
    }

    private fun start(intent: Intent, ok: String, fail: String): String = try {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ok
    } catch (_: ActivityNotFoundException) { fail } catch (_: SecurityException) { fail }

    private fun global(action: Int, ok: String): String {
        val s = MirjalolAccessibilityService.instance ?: return screen.notEnabledText()
        return if (s.performGlobalAction(action)) ok else "Bu telefonda bajarib bo'lmadi."
    }

    private fun torch(on: Boolean): String = try {
        val cm = ctx.getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            ?: return "Telefonda fonar topilmadi."
        cm.setTorchMode(id, on)
        if (on) "Fonar yoqildi." else "Fonar o'chirildi."
    } catch (e: Exception) { "Fonarni boshqarib bo'lmadi: kamera band bo'lishi mumkin." }

    private fun duration(s: Int) = when {
        s % 3600 == 0 -> "${s / 3600} soat"
        s % 60 == 0 -> "${s / 60} daqiqa"
        else -> "$s soniya"
    }
}
