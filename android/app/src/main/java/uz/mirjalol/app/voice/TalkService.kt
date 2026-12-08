package uz.mirjalol.app.voice

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import uz.mirjalol.app.MainActivity
import uz.mirjalol.app.R

/**
 * Suhbat rejimi fonda ham davom etishi uchun: ilovadan chiqsangiz yoki ekran o'chsa ham
 * mikrofon va ovoz ishlashda davom etadi. Android talabi bilan tepada bildirishnoma turadi,
 * undagi "Tugatish" suhbatni to'xtatadi.
 */
class TalkService : Service() {
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            onStopRequested?.invoke()
            stopSelf()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Suhbat rejimi", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 2, Intent(this, TalkService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Mirjalol bilan suhbat")
            .setContentText("Gapiravering, men tinglayapman")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Tugatish", stop)
            .build()
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, n, if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        } catch (e: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        // Ekran o'chganda ham protsessor uxlab qolmasin (suhbat tugashi bilan qo'yib yuboriladi, ko'pi bilan 1 soat).
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mirjalol:talk").apply { acquire(60 * 60 * 1000L) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "mirjalol_talk"
        private const val NOTIF_ID = 43
        private const val ACTION_STOP = "uz.mirjalol.app.STOP_TALK"
        /** Bildirishnomadagi "Tugatish" bosilganda. */
        @Volatile var onStopRequested: (() -> Unit)? = null

        fun start(ctx: Context) { runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, TalkService::class.java)) } }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, TalkService::class.java)) }
    }
}
