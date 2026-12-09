package uz.mirjalol.app.voice

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Nutqni aniqlash xizmati har tinglash boshida va oxirida "bip" chalib turadi. Suhbat va doim tinglash
 * rejimlarida bu qayta-qayta eshitilmasligi uchun shu qisqa lahzalarda tovushni vaqtincha o'chiradi.
 * Mirjalol gapirishidan oldin va rejim tugaganda tovush albatta qaytariladi.
 */
class BeepMuter(ctx: Context) {
    private val am = ctx.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    // Bip qaysi kanalda chalinishi telefonga bog'liq: hammasini qamrab olamiz.
    private val streams = intArrayOf(
        AudioManager.STREAM_MUSIC, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_RING, AudioManager.STREAM_ALARM, AudioManager.STREAM_DTMF, AudioManager.STREAM_ACCESSIBILITY,
    )
    private var muted = false
    private val restore = Runnable { unmute() }

    fun mute() {
        main.removeCallbacks(restore)
        if (muted) return
        muted = true
        streams.forEach { s -> runCatching { am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, 0) } }
    }

    /** [ms] dan keyin tovushni qaytaradi (bip chalinib bo'lishi uchun). */
    fun unmuteLater(ms: Long = 700) {
        main.removeCallbacks(restore)
        main.postDelayed(restore, ms)
    }

    fun unmute() {
        main.removeCallbacks(restore)
        if (!muted) return
        muted = false
        streams.forEach { s -> runCatching { am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, 0) } }
    }
}
