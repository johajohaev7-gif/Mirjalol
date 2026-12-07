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

/**
 * 3D avatar: foydalanuvchi .glb tanlagan bo'lsa o'shani, aks holda ilovadagi standart Mirjalol
 * modelini ko'rsatadi. 3D yuklanmasa (eski telefon, buzilgan fayl), 2D avatarga qaytadi.
 */
@Composable
fun AvatarView(state: AssistantState, file: File?, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val source = if (file != null) AvatarSource.UserFile(file) else AvatarSource.Bundled
    var failed by remember(source) { mutableStateOf(false) }
    if (failed) {
        AvatarOrb(state, modifier, size)
    } else {
        FilamentAvatar(source, state, onError = { failed = true }, modifier = modifier.size(size))
    }
}
