package uz.mirjalol.app.feature.chat

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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

    fun send(text: String) {
        viewModelScope.launch { session.send(text) }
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
