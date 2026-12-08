package uz.mirjalol.app.feature.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import uz.mirjalol.app.voice.VoiceController
import uz.mirjalol.core.AssistantState
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import uz.mirjalol.app.data.HttpAssistantApi
import uz.mirjalol.app.data.ServerConfig
import uz.mirjalol.app.data.ServerConfigStore
import uz.mirjalol.app.ondevice.LocalModel
import uz.mirjalol.app.ondevice.ModelCatalog
import uz.mirjalol.app.ondevice.ModelManager
import uz.mirjalol.app.ondevice.PhoneBrain
import uz.mirjalol.core.ApiException
import uz.mirjalol.core.AssistantEngine
import uz.mirjalol.core.ChatSession
import uz.mirjalol.core.ChatUiState
import uz.mirjalol.core.CloudAssistantEngine
import uz.mirjalol.core.FallbackAssistantEngine
import uz.mirjalol.core.OfflineCommandEngine

/** Bosh ekran, chat va sozlamalar bitta suhbat va bitta server sozlamasini ko'radi. */
class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ServerConfigStore(app)
    private val _config = MutableStateFlow(store.load())
    val config: StateFlow<ServerConfig> = _config.asStateFlow()

    // --- AI miyasi: telefonda (internetsiz) yoki kompyuterdagi server ---
    private val brainPrefs = app.getSharedPreferences("mirjalol_brain", android.content.Context.MODE_PRIVATE)
    val models = ModelManager(app)
    private val _brainMode = MutableStateFlow(brainPrefs.getString("mode", BRAIN_PHONE)!!)
    val brainMode: StateFlow<String> = _brainMode.asStateFlow()
    private val _model = MutableStateFlow(ModelCatalog.byId(brainPrefs.getString("model", null)) ?: ModelCatalog.GEMMA_4_E2B)
    val model: StateFlow<LocalModel> = _model.asStateFlow()
    private val phoneBrain = PhoneBrain(app, models) { _model.value }

    private val session = ChatSession(buildEngine(_config.value))
    val state: StateFlow<ChatUiState> = session.state

    /** Buyruqlar (ekranni boshqarish va telefon amallari), AI'siz bajariladi. */
    val commands = uz.mirjalol.app.screen.CommandRunner(app).apply {
        onLook = { uz.mirjalol.app.AppRequests.open(uz.mirjalol.app.navigation.Routes.EYE) }
    }
    val screen get() = commands.screen

    init {
        session.interceptor = { text, history, onPartial ->
            when (val out = commands.run(text)) {
                null -> null
                is uz.mirjalol.app.screen.CommandRunner.Outcome.Done -> out.text
                uz.mirjalol.app.screen.CommandRunner.Outcome.NeedsAiScreen -> {
                    val seen = screen.readScreen()
                    when {
                        !screen.enabled() -> screen.notEnabledText()
                        seen == null || seen.lines.isEmpty() -> "Hozircha boshqa ilova ekranini ko'rmadim. Avval kerakli ilovani ochib, keyin Mirjalol'ga qayting."
                        else -> session.engine.replyStreaming(
                            "Telefon ekranida (${seen.packageName}) quyidagi matnlar bor:\n${seen.asPrompt()}\n\nShu ekranda nima borligini o'zbekcha qisqa tushuntir.",
                            history, onPartial,
                        ).text
                    }
                }
            }
        }
    }

    // --- Ovoz (3-bosqich) ---
    val voice = VoiceController(app)
    private val _speakReplies = MutableStateFlow(brainPrefs.getBoolean("speak", true))
    /** Javoblarni ovoz chiqarib o'qish. */
    val speakReplies: StateFlow<Boolean> = _speakReplies.asStateFlow()
    fun setSpeakReplies(on: Boolean) {
        brainPrefs.edit().putBoolean("speak", on).apply()
        _speakReplies.value = on
        if (!on) voice.stopSpeaking()
    }

    /** Avatar holati: tinglayotgan/gapirayotgan ovoz holati suhbat holatidan ustun. */
    val avatarState: StateFlow<AssistantState> = combine(session.state, voice.listening, voice.speaking) { st, listening, speaking ->
        when {
            listening -> AssistantState.LISTENING
            speaking -> AssistantState.SPEAKING
            else -> st.assistantState
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AssistantState.IDLE)

    /** Kamera ("ko'z"): kadrni telefondagi AI'ga ko'rsatadi. */
    suspend fun see(image: java.io.File, question: String, onPartial: (String) -> Unit): String =
        phoneBrain.see(image, question, onPartial)

    fun speakIfEnabled(text: String) { if (_speakReplies.value) voice.speak(text) }

    /** Mikrofon tugmasi: eshitadi, matnni yuboradi, javobni (yoqilgan bo'lsa) o'qiydi. */
    fun talk() {
        if (voice.listening.value) { voice.stopListening(); return }
        voice.listen { text -> send(text, speak = true) }
    }

    private fun buildEngine(c: ServerConfig): AssistantEngine =
        if (_brainMode.value == BRAIN_PHONE) phoneBrain
        else FallbackAssistantEngine(
            cloud = if (c.isComplete) CloudAssistantEngine(HttpAssistantApi(c)) else null,
            offline = OfflineCommandEngine(),
        )

    fun setBrainMode(mode: String) {
        brainPrefs.edit().putString("mode", mode).apply()
        _brainMode.value = mode
        session.engine = buildEngine(_config.value)
        if (mode != BRAIN_PHONE) viewModelScope.launch { phoneBrain.close() } // xotirani bo'shatish
    }

    fun selectModel(m: LocalModel) {
        brainPrefs.edit().putString("model", m.id).apply()
        _model.value = m
    }

    override fun onCleared() {
        uz.mirjalol.app.voice.TalkService.stop(getApplication())
        voice.release()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { phoneBrain.close() }
    }

    private val avatarFile = java.io.File(app.filesDir, "avatar/avatar.glb")
    private val _avatar = MutableStateFlow(avatarFile.takeIf { it.exists() })
    /** Foydalanuvchi tanlagan 3D model (GLB). Telefon ichida saqlanadi, serverga yuborilmaydi. */
    val avatar: StateFlow<java.io.File?> = _avatar.asStateFlow()

    /** @return xato matni yoki null. */
    suspend fun importAvatar(uri: android.net.Uri): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching {
        val resolver = getApplication<Application>().contentResolver
        val tmp = java.io.File(avatarFile.parentFile, "import.tmp").apply { parentFile?.mkdirs() }
        resolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Fayl ochilmadi" }
            tmp.outputStream().use { input.copyTo(it) }
        }
        val magic = tmp.inputStream().use { ins -> ByteArray(4).also { ins.read(it) }.toString(Charsets.US_ASCII) }
        if (magic != "glTF") {
            tmp.delete()
            error("Bu .glb fayl emas")
        }
        avatarFile.delete()
        tmp.renameTo(avatarFile)
        _avatar.value = null
        _avatar.value = avatarFile
    }.exceptionOrNull()?.message }

    private val avatarPrefs = app.getSharedPreferences("mirjalol_avatar", android.content.Context.MODE_PRIVATE)
    private val _avatarStyle = MutableStateFlow(avatarPrefs.getString("style", uz.mirjalol.app.avatar.AVATAR_PERSONAL)!!)
    val avatarStyle: StateFlow<String> = _avatarStyle.asStateFlow()

    fun setAvatarStyle(style: String) {
        avatarPrefs.edit().putString("style", style).apply()
        _avatarStyle.value = style
    }

    fun removeAvatar() {
        avatarFile.delete()
        _avatar.value = null
    }

    // --- Suhbat rejimi: bir marta bosiladi, keyin mikrofonni qayta bosmasdan gaplashiladi ---
    enum class Talk { OFF, LISTENING, THINKING, SPEAKING }
    private val _talk = MutableStateFlow(Talk.OFF)
    val talkMode: StateFlow<Talk> = _talk.asStateFlow()
    private var talkJob: kotlinx.coroutines.Job? = null

    fun toggleConversation() { if (talkJob != null) stopConversation() else startConversation() }

    fun stopConversation() {
        talkJob?.cancel(); talkJob = null
        voice.stopListening(); voice.stopSpeaking()
        voice.muter.unmute()
        voice.holdBusy = false
        _talk.value = Talk.OFF
        uz.mirjalol.app.voice.TalkService.stop(getApplication())
    }

    /** Mirjalol gapirayotganda bosilsa: gapini to'xtatib, darhol sizni tinglaydi. */
    fun interrupt() { if (_talk.value == Talk.SPEAKING) { interrupted = true; voice.stopSpeaking() } }
    @Volatile private var interrupted = false
    private var lastDone: kotlinx.coroutines.CompletableDeferred<String>? = null

    private fun startConversation() {
        voice.holdBusy = true
        // Fonda ham davom etishi uchun (ilovadan chiqilsa yoki ekran o'chsa).
        uz.mirjalol.app.voice.TalkService.onStopRequested = { viewModelScope.launch { stopConversation() } }
        uz.mirjalol.app.voice.TalkService.start(getApplication())
        talkJob = viewModelScope.launch {
            var lastVoice = System.currentTimeMillis()
            var failures = 0
            try {
                voice.speak("Eshityapman.")
                waitSpeech()
                while (true) {
                    _talk.value = Talk.LISTENING
                    val heard = listenOnce()
                    if (heard == null) {
                        // Jim tursangiz ham kutaveradi; faqat 3 daqiqa umuman gapirilmasa tugatadi.
                        if (System.currentTimeMillis() - lastVoice > 3 * 60_000) { voice.speak("Uzoq jim turdingiz, suhbatni to'xtatdim."); waitSpeech(); break }
                        kotlinx.coroutines.delay(150)
                        continue
                    }
                    if (heard.startsWith("!")) {
                        // Vaqtinchalik xato (mikrofon band va h.k.): biroz kutib qayta urinadi.
                        if (++failures >= 5) { voice.speak(heard.drop(1)); waitSpeech(); break }
                        kotlinx.coroutines.delay(800)
                        continue
                    }
                    failures = 0
                    lastVoice = System.currentTimeMillis()
                    if (Regex("""^(?:to'?xtat|bas|tamom|xayr|rahmat,?\s*bo'?ldi)\b""", RegexOption.IGNORE_CASE).containsMatchIn(heard.trim())) {
                        voice.speak("Xo'p, xayr!"); waitSpeech(); break
                    }
                    _talk.value = Talk.THINKING
                    askAndSpeak(heard)
                }
            } finally {
                voice.muter.unmute()
                voice.holdBusy = false
                _talk.value = Talk.OFF
                talkJob = null
                uz.mirjalol.app.voice.TalkService.stop(getApplication())
            }
        }
    }

    /** Matn yoki null (jimlik). "!xato" — davom etib bo'lmaydigan xato. */
    private suspend fun listenOnce(): String? = kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        var done = false
        fun finish(v: String?) { if (!done) { done = true; cont.resume(v) } }
        voice.listen(onError = { e -> finish(if (e == "nomatch") null else "!$e") }, quiet = true) { finish(it) }
        cont.invokeOnCancellation { voice.stopListening() }
    }

    /** Javobni gap-gap o'qiydi: birinchi gap tayyor bo'lishi bilan gapira boshlaydi. */
    private suspend fun askAndSpeak(text: String) {
        // Oldingi javob (gapi bo'lingan bo'lsa ham) yozib bo'linishini kutamiz.
        lastDone?.await()
        interrupted = false
        val done = kotlinx.coroutines.CompletableDeferred<String>()
        lastDone = done
        val before = session.state.value.messages.size
        viewModelScope.launch { session.send(text) { done.complete(it) } }
        var spoken = 0
        fun flush(full: String, final: Boolean) {
            if (interrupted) return
            val cut = if (final) full.length else full.lastIndexOfAny(charArrayOf('.', '!', '?', '\n')) + 1
            if (cut > spoken) {
                val chunk = full.substring(spoken, cut).trim()
                spoken = cut
                if (chunk.isNotEmpty()) { _talk.value = Talk.SPEAKING; voice.speakAdd(chunk) }
            }
        }
        while (!done.isCompleted && !interrupted) {
            val msgs = session.state.value.messages
            val reply = msgs.drop(before).lastOrNull { it.author == uz.mirjalol.core.ChatMessage.Author.ASSISTANT }?.text
            if (reply != null) flush(reply, final = false)
            kotlinx.coroutines.delay(150)
        }
        if (interrupted) return
        val final = done.await()
        if (spoken > final.length) spoken = 0 // javob oxirida tuzatilgan bo'lsa
        flush(final, final = true)
        waitSpeech()
    }

    private suspend fun waitSpeech() {
        kotlinx.coroutines.delay(300)
        while (voice.ttsBusy()) kotlinx.coroutines.delay(150)
    }

    fun send(text: String, speak: Boolean = false) {
        viewModelScope.launch {
            session.send(text)
            if (speak && _speakReplies.value) {
                session.state.value.messages.lastOrNull { it.author == uz.mirjalol.core.ChatMessage.Author.ASSISTANT }
                    ?.let { voice.speak(it.text) }
            }
        }
    }

    fun clear() {
        (session.engine as? FallbackAssistantEngine)?.resetConversation()
        viewModelScope.launch { phoneBrain.resetConversation() }
        session.clear()
    }

    fun saveConfig(c: ServerConfig) {
        store.save(c)
        _config.value = store.load()
        session.engine = buildEngine(_config.value)
    }

    /** Serverdagi oynada ko'rsatilgan 6 xonali kod bilan ulanadi va tokenni shifrlab saqlaydi. */
    suspend fun pair(url: String, code: String): String = try {
        val base = ServerConfigStore.normalizeUrl(url)
        val token = HttpAssistantApi(ServerConfig(base, "")).pair(code, android.os.Build.MODEL ?: "Telefon")
        saveConfig(ServerConfig(base, token))
        HttpAssistantApi(ServerConfig(base, token)).health()
    } catch (e: ApiException) {
        "Xato: ${e.message}"
    }

    /** Sozlamalar ekranidagi "Tekshirish" tugmasi uchun. */
    suspend fun testConnection(c: ServerConfig): String = try {
        HttpAssistantApi(c.copy(baseUrl = ServerConfigStore.normalizeUrl(c.baseUrl))).health()
    } catch (e: ApiException) {
        "Xato: ${e.message}"
    }
}

const val BRAIN_PHONE = "phone"
const val BRAIN_SERVER = "server"
