package uz.mirjalol.app.avatar

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.mirjalol.app.ui.components.AvatarOrb
import uz.mirjalol.core.AssistantState
import java.io.File

/** 3D model tanlangan bo'lsa uni, aks holda (yoki yuklashda xato bo'lsa) 2D avatarni ko'rsatadi. */
@Composable
fun AvatarView(state: AssistantState, file: File?, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    var failed by remember(file) { mutableStateOf(false) }
    if (file == null || failed) {
        AvatarOrb(state, modifier, size)
    } else {
        FilamentAvatar(file, state, onError = { failed = true }, modifier = modifier.size(size))
    }
}
