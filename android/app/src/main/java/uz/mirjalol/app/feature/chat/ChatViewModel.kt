package uz.mirjalol.app.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import uz.mirjalol.core.ChatSession
import uz.mirjalol.core.ChatUiState
import uz.mirjalol.core.OfflineCommandEngine

/** Bosh ekran va chat bitta suhbatni ko'radi (Activity darajasidagi ViewModel). */
class ChatViewModel : ViewModel() {
    // 2-bosqichda: server sozlangan bo'lsa CloudAssistantEngine, aks holda offline.
    private val session = ChatSession(OfflineCommandEngine())
    val state: StateFlow<ChatUiState> = session.state

    fun send(text: String) {
        viewModelScope.launch { session.send(text) }
    }

    fun clear() = session.clear()
}
