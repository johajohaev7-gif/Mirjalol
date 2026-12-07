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
 * 3D avatar: telefondan .glb tanlangan bo'lsa o'shani, aks holda ilovadagi shaxsiy (Avaturn)
 * yoki futuristik modelni ko'rsatadi. 3D yuklanmasa (eski telefon, buzilgan fayl), 2D avatarga qaytadi.
 */
@Composable
fun AvatarView(state: AssistantState, file: File?, style: String, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val source = when {
        file != null -> AvatarSource.UserFile(file)
        style == AVATAR_FUTURISTIC -> AvatarSource.Futuristic
        else -> AvatarSource.Personal
    }
    // 3D xato bersa (WebView jarayoni to'xtasa, fayl buzuq bo'lsa) ilova yopilmaydi, 2D avatar ko'rinadi.
    var failed by remember(source) { mutableStateOf(false) }
    if (failed) {
        AvatarOrb(state, modifier, size)
    } else {
        WebAvatar(source, state, onError = { failed = true }, modifier = modifier.size(size))
    }
}

const val AVATAR_PERSONAL = "personal"
const val AVATAR_FUTURISTIC = "futuristic"
