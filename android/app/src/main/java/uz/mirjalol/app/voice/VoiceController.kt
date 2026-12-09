package uz.mirjalol.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Ovoz: nutqni matnga (Android SpeechRecognizer) va matnni nutqqa (Android TextToSpeech).
 * Ikkalasi ham telefondagi tizim xizmatlari: qaysi tillar ishlashi telefonga bog'liq.
 * O'zbek ovozi (TTS) ko'p telefonlarda yo'q: unda turkcha ovoz o'zbekcha matnni o'qiydi
 * (talaffuzi o'xshash, lekin mukammal emas) va bu Sozlamalarda ochiq ko'rsatiladi.
 */
class VoiceController(private val ctx: Context, private val reportBusy: Boolean = true) {
    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening.asStateFlow()
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()
    private val _partial = MutableStateFlow("")
    val partial: StateFlow<String> = _partial.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _ttsInfo = MutableStateFlow("Ovoz tayyorlanmoqda…")
    /** Qaysi ovoz ishlatilayotgani (Sozlamalar uchun). */
    val ttsInfo: StateFlow<String> = _ttsInfo.asStateFlow()

    private var recognizer: SpeechRecognizer? = null
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private fun setListening(v: Boolean) { _listening.value = v; updateBusy() }
    private fun setSpeaking(v: Boolean) { _speaking.value = v; updateBusy() }
    /** Fondagi "Doim tinglash" bilan mikrofon talashmasligi uchun. */
    private fun updateBusy() { if (reportBusy) WakeService.appBusy.value = holdBusy || _listening.value || _speaking.value }

    /** Suhbat rejimida mikrofon butun suhbat davomida Mirjalol ilovasida qoladi. */
    var holdBusy = false
        set(v) { field = v; updateBusy() }

    /** Navbatga qo'shib o'qiydi (javob gap-gap tayyor bo'lganda). */
    fun speakAdd(text: String) {
        muter.unmute()
        val t = tts ?: return
        if (!ttsReady || text.isBlank()) return
        val spoken = if (uzbekVoice) text else UzbekForTurkishVoice.convert(text)
        t.speak(spoken.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_ADD, null, "mirjalol-${System.nanoTime()}")
    }

    fun ttsBusy(): Boolean = tts?.isSpeaking == true
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var uzbekVoice = false

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) {
                _ttsInfo.value = "Telefonda matnni o'qish (TTS) xizmati topilmadi"
                return@TextToSpeech
            }
            val t = tts ?: return@TextToSpeech
            uzbekVoice = t.setLanguage(Locale("uz", "UZ")) >= TextToSpeech.LANG_AVAILABLE
            if (!uzbekVoice) {
                val tr = t.setLanguage(Locale("tr", "TR")) >= TextToSpeech.LANG_AVAILABLE
                if (!tr) t.setLanguage(Locale.getDefault())
                _ttsInfo.value = if (tr) "O'zbek ovozi yo'q: turkcha ovoz o'qiydi (taxminiy talaffuz)"
                else "O'zbek va turk ovozi yo'q: telefonning standart ovozi o'qiydi"
            } else {
                _ttsInfo.value = "O'zbek ovozi"
            }
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { setSpeaking(true) }
                override fun onDone(id: String?) { setSpeaking(false) }
                @Deprecated("API 21")
                override fun onError(id: String?) { setSpeaking(false) }
                override fun onError(id: String?, code: Int) { setSpeaking(false) }
            })
            ttsReady = true
        }
    }

    fun recognitionAvailable() = SpeechRecognizer.isRecognitionAvailable(ctx)

    /** Asosiy oqimda chaqiriladi. [onResult] yakuniy matn bilan bir marta chaqiriladi. */
    val muter = BeepMuter(ctx)

    /**
     * [quiet]: "bip" ovozlarini o'chirib tinglash (suhbat rejimi uchun). Tovush tinglash davomida o'chiq turadi
     * va Mirjalol gapirishidan oldin ([speak]/[speakAdd]) yoki suhbat tugaganda qaytariladi.
     */
    fun listen(onError: (String) -> Unit = {}, quiet: Boolean = false, onResult: (String) -> Unit) {
        stopSpeaking()
        _error.value = null
        if (!recognitionAvailable()) {
            _error.value = "Telefonda nutqni aniqlash xizmati yo'q (Google ilovasini o'rnating yoki yangilang)"
            onError(_error.value!!)
            return
        }
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { setListening(true); _partial.value = ""; }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { setListening(false); if (quiet) muter.mute() }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { _partial.value = it }
            }
            override fun onResults(results: Bundle?) {
                setListening(false)
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                _partial.value = ""
                if (text.isNotBlank()) onResult(text) else { _error.value = "Hech narsa eshitilmadi"; onError("nomatch") }
            }
            override fun onError(error: Int) {
                setListening(false)
                _error.value = errorText(error)
                onError(if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_CLIENT) "nomatch" else errorText(error))
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Gapingiz orasidagi qisqa to'xtalishlarda kesib qo'ymasin.
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        if (quiet) muter.mute()
        setListening(true)
        // Fondagi tinglash mikrofonni bo'shatishi uchun biroz kutamiz.
        if (WakeService.running.value) main.postDelayed({ runCatching { r.startListening(intent) } }, 400)
        else r.startListening(intent)
    }

    fun stopListening() {
        recognizer?.stopListening()
        setListening(false)
    }

    fun speak(text: String) {
        muter.unmute()
        val t = tts ?: return
        if (!ttsReady || text.isBlank()) return
        val spoken = if (uzbekVoice) text else UzbekForTurkishVoice.convert(text)
        t.speak(spoken.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "mirjalol-${System.nanoTime()}")
    }

    fun stopSpeaking() {
        tts?.stop()
        setSpeaking(false)
    }

    fun release() {
        muter.unmute()
        recognizer?.destroy(); recognizer = null
        tts?.shutdown(); tts = null
    }

    private fun errorText(code: Int) = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Tushunolmadim, yana bir bor ayting"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            "O'zbekcha nutqni aniqlash uchun internet kerak (telefon xizmati shunday ishlaydi)"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofonga ruxsat berilmagan"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mikrofon band, birozdan keyin urinib ko'ring"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            "Telefoningizdagi nutq xizmati o'zbek tilini qo'llamaydi"
        else -> "Nutqni aniqlashda xato (kod $code)"
    }
}

/**
 * O'zbek lotin yozuvini turkcha ovoz to'g'riroq o'qishi uchun moslashtiradi (faqat ovoz uchun,
 * ekrandagi matn o'zgarmaydi). Masalan: "sh" → "ş", "ch" → "ç", "j" → "c", "q" → "k", "x" → "h".
 */
object UzbekForTurkishVoice {
    private val rules = listOf(
        "o‘" to "o", "o'" to "o", "oʻ" to "o", "O‘" to "O", "O'" to "O", "Oʻ" to "O",
        "g‘" to "ğ", "g'" to "ğ", "gʻ" to "ğ", "G‘" to "Ğ", "G'" to "Ğ", "Gʻ" to "Ğ",
        "sh" to "ş", "Sh" to "Ş", "SH" to "Ş", "ch" to "ç", "Ch" to "Ç", "CH" to "Ç",
        "j" to "c", "J" to "C", "q" to "k", "Q" to "K", "x" to "h", "X" to "H", "ʼ" to "", "’" to "",
    )
    fun convert(text: String): String = rules.fold(text) { acc, (a, b) -> acc.replace(a, b) }
}
