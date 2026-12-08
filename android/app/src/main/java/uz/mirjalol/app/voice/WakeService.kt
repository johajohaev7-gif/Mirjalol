package uz.mirjalol.app.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import uz.mirjalol.app.AppRequests
import uz.mirjalol.app.MainActivity
import uz.mirjalol.app.R
import uz.mirjalol.app.navigation.Routes
import uz.mirjalol.app.screen.CommandRunner

/**
 * "Doim tinglash": ilova yopiq bo'lsa ham "Mirjalol, ..." ni eshitadi.
 * Android talabi bilan tepada doimiy bildirishnoma turadi; undagi "To'xtatish" bilan o'chiriladi.
 * Nutq telefonning nutqni aniqlash xizmati orqali matnga aylanadi (o'zbekcha uchun odatda internet kerak).
 * "Mirjalol" so'zi bo'lmagan gaplar e'tiborsiz qoldiriladi va hech qayerda saqlanmaydi.
 */
/** Uyg'otish so'zi (sof Kotlin, testlanadi). */
object WakeWord {
    private val WAKE = Regex("""(?:^|\s)(?:hey\s+|ey\s+)?(?:mir\s?jal[oa]l+|mirzhalol|мир\s?жалол)\p{L}*[,.!?]?\s*""", RegexOption.IGNORE_CASE)

    /** "Mirjalol, fonarni yoq" → "fonarni yoq"; faqat "Mirjalol" → ""; uyg'otish so'zi yo'q → null. */
    fun extract(text: String): String? {
        val m = WAKE.find(text) ?: return null
        return text.substring(m.range.last + 1).trim().trimStart(',', '.', ' ')
    }
}

class WakeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: SpeechRecognizer? = null
    private lateinit var voice: VoiceController
    private lateinit var runner: CommandRunner
    private var awaitingUntil = 0L
    private var loop: Job? = null
    private var errors = 0
    private lateinit var muter: BeepMuter

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        voice = VoiceController(this, reportBusy = false)
        muter = BeepMuter(this)
        runner = CommandRunner(this).apply { onLook = { openApp(Routes.EYE, null) } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, notification("\"Mirjalol\" deyishingizni kutyapman"),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        } catch (e: Exception) {
            // Android fonda mikrofon xizmatini boshlashga ruxsat bermadi: ilova ochilganda qayta yoqiladi.
            stopSelf()
            return START_NOT_STICKY
        }
        running.value = true
        if (loop == null) loop = scope.launch { listenLoop() }
        return START_STICKY
    }

    override fun onDestroy() {
        running.value = false
        loop?.cancel(); loop = null
        recognizer?.destroy(); recognizer = null
        voice.release()
        muter.unmute()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun listenLoop() {
        while (true) {
            // Ilova ichidagi mikrofon yoki ovoz ishlayotgan bo'lsa, xalaqit bermaymiz.
            combine(appBusy, voice.speaking) { a, b -> a || b }.first { !it }
            val text = listenOnce()
            if (text == null) {
                delay(if (errors > 3) 5000L else 400L)
                continue
            }
            errors = 0
            handle(text)
        }
    }

    private suspend fun listenOnce(): String? = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status("Nutqni aniqlash xizmati topilmadi")
            errors = 10
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        var done = false
        var watcher: Job? = null
        fun finish(v: String?) { if (!done) { done = true; watcher?.cancel(); muter.unmuteLater(); cont.resume(v) } }
        // Ilova ichida mikrofon bosilsa, darhol bo'shatamiz.
        watcher = scope.launch { appBusy.first { it }; runCatching { recognizer?.cancel() }; finish(null) }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { muter.unmuteLater() }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { muter.mute() }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onResults(results: Bundle?) {
                finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            }
            override fun onError(error: Int) {
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Unit
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> {
                        errors++; status("Internet yo'q: o'zbekcha nutq uchun internet kerak")
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { errors = 10; status("Mikrofonga ruxsat yo'q") }
                    else -> {
                        errors++
                        recognizer?.destroy(); recognizer = null
                    }
                }
                finish(null)
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        cont.invokeOnCancellation { runCatching { r.cancel() } }
        muter.mute()
        runCatching { r.startListening(intent) }.onFailure { finish(null) }
    }

    private suspend fun handle(heard: String) {
        val now = System.currentTimeMillis()
        val cmd = extractCommand(heard) ?: if (now < awaitingUntil) heard.trim() else return
        awaitingUntil = 0
        lastHeard.value = heard
        if (cmd.isBlank()) {
            awaitingUntil = now + 8000
            status("Eshityapman…")
            speakAndWait("Labbay?")
            return
        }
        status("Bajaryapman: $cmd")
        when (val out = runner.run(cmd)) {
            is CommandRunner.Outcome.Done -> {
                if (out.text.length > 300) openApp(Routes.CHAT, cmd) else speakAndWait(out.text)
            }
            CommandRunner.Outcome.NeedsAiScreen, null -> {
                // AI javobi kerak: Mirjalol oynasi ochiladi va javobni ovoz chiqarib aytadi.
                openApp(Routes.CHAT, cmd)
            }
        }
        status("\"Mirjalol\" deyishingizni kutyapman")
    }

    /** O'z ovozini o'zi eshitib qolmasligi uchun gapirib bo'lishini kutadi. */
    private suspend fun speakAndWait(text: String) {
        muter.unmute()
        voice.speak(text)
        delay(500)
        voice.speaking.first { !it }
        delay(300)
    }

    private fun openApp(route: String, ask: String?) {
        if (route == Routes.EYE) AppRequests.eyeAuto.value = true
        val i = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra(AppRequests.EXTRA_ROUTE, route)
        ask?.let { i.putExtra(AppRequests.EXTRA_ASK, it) }
        runCatching { startActivity(i) }
    }

    private fun status(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Doim tinglash", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, WakeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle("Mirjalol tinglayapti")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "To'xtatish", stop)
            .build()
    }

    companion object {
        private const val CHANNEL = "mirjalol_listen"
        private const val NOTIF_ID = 42
        private const val ACTION_STOP = "uz.mirjalol.app.STOP_LISTEN"
        private const val PREFS = "mirjalol_wake"

        val running = MutableStateFlow(false)
        /** Ilova ichida mikrofon yoki ovoz ishlayapti: fondagi tinglash kutib turadi. */
        val appBusy = MutableStateFlow(false)
        val lastHeard = MutableStateFlow("")

        fun extractCommand(text: String): String? = WakeWord.extract(text)

        fun isEnabled(ctx: Context) = ctx.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("on", false)
        fun setEnabled(ctx: Context, on: Boolean) = ctx.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("on", on).apply()

        fun start(ctx: Context) {
            setEnabled(ctx, true)
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, WakeService::class.java)) }
        }

        fun stop(ctx: Context) {
            setEnabled(ctx, false)
            ctx.stopService(Intent(ctx, WakeService::class.java))
        }
    }
}
