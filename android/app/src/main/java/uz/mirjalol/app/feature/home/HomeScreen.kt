package uz.mirjalol.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.mirjalol.app.feature.chat.ChatViewModel
import uz.mirjalol.app.navigation.Routes
import uz.mirjalol.app.avatar.AvatarView
import uz.mirjalol.app.ui.components.GlassCard
import uz.mirjalol.app.ui.theme.MColors
import uz.mirjalol.core.ChatMessage

@Composable
fun HomeScreen(chatVm: ChatViewModel, onNavigate: (String) -> Unit) {
    val state by chatVm.state.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    var voiceHint by rememberSaveable { mutableStateOf(false) }
    val lastReply = state.messages.lastOrNull { it.author == ChatMessage.Author.ASSISTANT }?.text

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("MIRJALOL 2.0", style = MaterialTheme.typography.labelSmall, color = MColors.VioletSoft)
        Spacer(Modifier.height(8.dp))
        val avatarFile by chatVm.avatar.collectAsStateWithLifecycle()
        val avatarStyle by chatVm.avatarStyle.collectAsStateWithLifecycle()
        AvatarView(state.assistantState, avatarFile, avatarStyle, size = 300.dp)
        Text(
            lastReply ?: "Salom! Men shaxsiy yordamchingizman. Nima qilamiz?",
            style = MaterialTheme.typography.bodyLarge, color = MColors.Text, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 520.dp),
        )
        Spacer(Modifier.height(20.dp))

        // Ovoz tugmasi: 3-bosqichgacha ishlamaydi va buni ochiq aytadi.
        FilledIconButton(
            onClick = { voiceHint = !voiceHint },
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MColors.Violet),
        ) { Icon(Icons.Filled.Mic, "Ovozli muloqot", Modifier.size(32.dp)) }
        if (voiceHint) {
            Spacer(Modifier.height(8.dp))
            Text("Ovozli muloqot 3-bosqichda qo'shiladi.", color = MColors.Warn, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth().widthIn(max = 600.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f),
                placeholder = { Text("Mirjalolga yozing…") }, singleLine = true, shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MColors.Violet, unfocusedBorderColor = MColors.Outline,
                    focusedContainerColor = MColors.NavySurface, unfocusedContainerColor = MColors.NavySurface,
                ),
            )
            IconButton(
                onClick = { chatVm.send(input); input = ""; onNavigate(Routes.CHAT) },
                enabled = input.isNotBlank(),
                modifier = Modifier.padding(start = 8.dp).clip(CircleShape).background(MColors.Accent),
            ) { Icon(Icons.AutoMirrored.Filled.Send, "Yuborish", tint = MColors.Text) }
        }
        Spacer(Modifier.height(24.dp))

        val tiles = listOf(
            Tile("Vazifalar", "Holat va bildirishnomalar", Icons.Filled.NotificationsActive, Routes.TASKS),
            Tile("Moliya", "Dashboard", Icons.Filled.AccountBalanceWallet, Routes.FINANCE),
            Tile("Modullar", "Barcha imkoniyatlar", Icons.Filled.Apps, Routes.MODULES),
            Tile("Sozlamalar", "Profil, til", Icons.Filled.Settings, Routes.SETTINGS),
        )
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().widthIn(max = 600.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { t -> TileCard(t, Modifier.weight(1f)) { onNavigate(t.route) } }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private data class Tile(val title: String, val subtitle: String, val icon: ImageVector, val route: String)

@Composable
private fun TileCard(t: Tile, modifier: Modifier, onClick: () -> Unit) {
    GlassCard(modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)) {
        Icon(t.icon, null, tint = MColors.Cyan)
        Spacer(Modifier.height(10.dp))
        Text(t.title, style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Text(t.subtitle, style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
    }
}
