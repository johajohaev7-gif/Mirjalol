package uz.mirjalol.app.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.mirjalol.app.ui.components.AvatarOrb
import uz.mirjalol.app.ui.theme.MColors
import uz.mirjalol.core.AssistantState
import uz.mirjalol.core.ChatMessage
import uz.mirjalol.core.ReplySource

@Composable
fun ChatScreen(vm: ChatViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val avatarState by vm.avatarState.collectAsStateWithLifecycle()
            AvatarOrb(avatarState, size = 48.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Mirjalol", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
                val config by vm.config.collectAsStateWithLifecycle()
                val brain by vm.brainMode.collectAsStateWithLifecycle()
                Text(
                    when {
                        state.assistantState == AssistantState.THINKING -> "o'ylayapti…"
                        avatarState == AssistantState.LISTENING -> "eshityapman…"
                        brain == BRAIN_PHONE && state.lastReplySource == ReplySource.OFFLINE_RULES -> "Model yuklanmagan · offline"
                        brain == BRAIN_PHONE -> "AI · telefonda, internetsiz"
                        !config.isComplete -> "Offline rejim · server ulanmagan"
                        state.lastReplySource == ReplySource.OFFLINE_RULES -> "Server javob bermadi · offline"
                        else -> "AI · server orqali"
                    },
                    style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
                )
            }
            IconButton(onClick = vm::clear) { Icon(Icons.Filled.DeleteSweep, "Suhbatni tozalash", tint = MColors.TextDim) }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.messages.isEmpty()) {
                item {
                    Text(
                        "Savol yozing. Server ulangan bo'lsa AI javob beradi; aks holda offline buyruqlar ishlaydi: \"soat nechi\", \"bugun sana\", \"modullar\", \"yordam\".",
                        color = MColors.TextDim, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(state.messages, key = { it.id }) { MessageBubble(it) }
        }

        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Xabar yozing…") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MColors.Violet, unfocusedBorderColor = MColors.Outline,
                    focusedContainerColor = MColors.NavySurface, unfocusedContainerColor = MColors.NavySurface,
                ),
            )
            Spacer(Modifier.width(8.dp))
            if (input.isBlank()) {
                val talk by vm.talkMode.collectAsStateWithLifecycle()
                if (talk == ChatViewModel.Talk.OFF) {
                    uz.mirjalol.app.feature.home.MicButton(vm, big = false)
                    Spacer(Modifier.width(6.dp))
                }
                uz.mirjalol.app.feature.home.VoiceModeButton(vm, big = false)
            } else IconButton(
                onClick = { vm.send(input); input = "" },
                enabled = input.isNotBlank() && state.assistantState != AssistantState.THINKING,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(MColors.Accent),
            ) { Icon(Icons.AutoMirrored.Filled.Send, "Yuborish", tint = MColors.Text) }
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMessage) {
    val mine = m.author == ChatMessage.Author.USER
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Text(
            m.text,
            color = MColors.Text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                .background(if (mine) MColors.Violet.copy(alpha = 0.85f) else MColors.Card)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
