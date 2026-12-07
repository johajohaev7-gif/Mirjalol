package uz.mirjalol.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ilova nega yopilganini yozib qo'yadi, foydalanuvchi uni Sozlamalardan nusxalab yubora oladi.
 * - Kotlin xatolari: ushlanmagan istisno stack trace'i.
 * - Native (C++) yoki tizim yopishi: Android 11+ ApplicationExitInfo.
 * Hech narsa internetga yuborilmaydi.
 */
object CrashLog {
    private fun file(ctx: Context) = File(ctx.filesDir, "last_crash.txt")
    private fun stamp(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                file(app).writeText(
                    "Vaqt: ${stamp(System.currentTimeMillis())}\nVersiya: ${BuildConfig.VERSION_NAME}\n" +
                        "Qurilma: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
                        "Oqim: ${thread.name}\n\n${e.stackTraceToString().take(8000)}",
                )
            }
            previous?.uncaughtException(thread, e)
        }
        recordSystemExit(app)
    }

    /** Oldingi ishga tushirish tizim yoki native xato bilan tugagan bo'lsa, sababini yozadi. */
    private fun recordSystemExit(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            val am = ctx.getSystemService(ActivityManager::class.java) ?: return
            val info = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 1).firstOrNull() ?: return
            val prefs = ctx.getSharedPreferences("mirjalol_crash", Context.MODE_PRIVATE)
            if (info.timestamp <= prefs.getLong("seen", 0L)) return
            prefs.edit().putLong("seen", info.timestamp).apply()
            val reason = when (info.reason) {
                ApplicationExitInfo.REASON_CRASH -> "Kotlin/Java xatosi"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native (grafika/C++) xatosi"
                ApplicationExitInfo.REASON_ANR -> "Ilova javob bermay qoldi (ANR)"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "Xotira yetmadi"
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Resurslarni haddan ortiq ishlatdi"
                else -> return // oddiy yopish, yangilash va h.k. xato emas
            }
            val trace = runCatching {
                info.traceInputStream?.bufferedReader()?.use { it.readText() }?.take(6000)
            }.getOrNull().orEmpty()
            val old = file(ctx).takeIf { it.exists() }?.readText().orEmpty()
            file(ctx).writeText(
                "Vaqt: ${stamp(info.timestamp)}\nVersiya: ${BuildConfig.VERSION_NAME}\n" +
                    "Qurilma: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" +
                    "Sabab: $reason\nTavsif: ${info.description.orEmpty()}\nXotira (PSS): ${info.pss / 1024} MB\n" +
                    (if (trace.isNotBlank()) "\n$trace\n" else "") +
                    (if (old.isNotBlank() && info.reason == ApplicationExitInfo.REASON_CRASH) "\n--- Kotlin ---\n$old" else ""),
            )
        }
    }

    fun read(ctx: Context): String? = file(ctx).takeIf { it.exists() }?.readText()
    fun clear(ctx: Context) { file(ctx).delete() }
}
