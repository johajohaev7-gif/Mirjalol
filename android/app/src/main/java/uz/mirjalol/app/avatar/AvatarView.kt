package uz.mirjalol.app.avatar

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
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
    val ctx = LocalContext.current
    val guard = remember { AvatarCrashGuard(ctx) }
    // Oldingi ishga tushirishda 3D avatar ilovani yopib yuborgan bo'lsa, qayta urinmaymiz.
    var failed by remember(source) { mutableStateOf(guard.crashedLastTime(source.key)) }
    if (failed) {
        AvatarOrb(state, modifier, size)
    } else {
        DisposableEffect(source) {
            guard.begin(source.key)
            val ok = Runnable { guard.succeeded(source.key) }
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            h.postDelayed(ok, 15_000)
            onDispose { h.removeCallbacks(ok); guard.succeeded(source.key) }
        }
        FilamentAvatar(source, state, onError = { failed = true }, modifier = modifier.size(size))
    }
}

const val AVATAR_PERSONAL = "personal"
const val AVATAR_FUTURISTIC = "futuristic"

private val AvatarSource.key: String
    get() = when (this) {
        is AvatarSource.UserFile -> "file:${file.length()}:$stamp"
        AvatarSource.Personal -> "personal"
        AvatarSource.Futuristic -> "futuristic"
    }

/**
 * 3D chizish native kodda bo'lgani uchun uning xatosi ilovani to'g'ridan-to'g'ri yopadi va
 * Kotlin'da ushlab bo'lmaydi. Shuning uchun: yuklashdan oldin belgi qo'yamiz, 15 s barqaror
 * ishlasa olib tashlaymiz. Keyingi ochilishda belgi qolgan bo'lsa, shu model ilovani yopgan
 * degani: 2D avatar ko'rsatiladi (Sozlamalarda qayta urinish mumkin).
 */
class AvatarCrashGuard(ctx: android.content.Context) {
    private val prefs = ctx.getSharedPreferences("mirjalol_avatar_guard", android.content.Context.MODE_PRIVATE)

    init {
        // Yangi versiya o'rnatilganda (ehtimol xato tuzatilgan) 3D avatar yana sinab ko'riladi.
        val v = uz.mirjalol.app.BuildConfig.VERSION_CODE
        if (prefs.getInt("version", -1) != v) prefs.edit().clear().putInt("version", v).commit()
    }
    fun crashedLastTime(key: String) = prefs.getString("crashed", null) == key ||
        (prefs.getString("loading", null) == key).also { if (it) prefs.edit().putString("crashed", key).remove("loading").commit() }
    fun begin(key: String) { prefs.edit().putString("loading", key).commit() }
    fun succeeded(key: String) { if (prefs.getString("loading", null) == key) prefs.edit().remove("loading").apply() }
    fun reset() { prefs.edit().clear().commit() }
    fun hasCrash() = prefs.getString("crashed", null) != null
}
