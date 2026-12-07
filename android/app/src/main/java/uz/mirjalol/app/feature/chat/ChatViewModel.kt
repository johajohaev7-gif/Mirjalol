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
import uz.mirjalol.core.ApiException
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

    private val session = ChatSession(buildEngine(_config.value))
    val state: StateFlow<ChatUiState> = session.state

    private fun buildEngine(c: ServerConfig) = FallbackAssistantEngine(
        cloud = if (c.isComplete) CloudAssistantEngine(HttpAssistantApi(c)) else null,
        offline = OfflineCommandEngine(),
    )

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

    fun removeAvatar() {
        avatarFile.delete()
        _avatar.value = null
    }

    fun send(text: String) {
        viewModelScope.launch { session.send(text) }
    }

    fun clear() {
        (session.engine as? FallbackAssistantEngine)?.resetConversation()
        session.clear()
    }

    fun saveConfig(c: ServerConfig) {
        store.save(c)
        _config.value = store.load()
        session.engine = buildEngine(_config.value)
    }

    /** Sozlamalar ekranidagi "Tekshirish" tugmasi uchun. */
    suspend fun testConnection(c: ServerConfig): String = try {
        HttpAssistantApi(c.copy(baseUrl = ServerConfigStore.normalizeUrl(c.baseUrl))).health()
    } catch (e: ApiException) {
        "Xato: ${e.message}"
    }
}
