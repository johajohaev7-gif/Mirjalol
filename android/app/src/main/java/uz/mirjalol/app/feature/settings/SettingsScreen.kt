package uz.mirjalol.app.feature.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.mirjalol.app.BuildConfig
import uz.mirjalol.app.avatar.AVATAR_FUTURISTIC
import uz.mirjalol.app.avatar.AVATAR_PERSONAL
import uz.mirjalol.app.data.ServerConfig
import uz.mirjalol.app.feature.chat.ChatViewModel
import uz.mirjalol.app.ui.components.GlassCard
import uz.mirjalol.app.ui.components.ScreenTitle
import uz.mirjalol.app.ui.theme.MColors

/** Ovozli yordamchi uchun tanlanadigan tillar (3-bosqichda STT/TTS shu tanlovdan foydalanadi). */
val supportedLanguages = listOf(
    "auto" to "Avtomatik aniqlash", "uz" to "O'zbek", "ru" to "Русский", "en" to "English",
    "ar" to "العربية", "tr" to "Türkçe", "de" to "Deutsch", "fr" to "Français", "it" to "Italiano",
    "es" to "Español", "zh" to "中文", "ja" to "日本語", "ko" to "한국어",
)

@Composable
fun SettingsScreen(vm: ChatViewModel) {
    val prefs = LocalContext.current.getSharedPreferences("mirjalol_settings", Context.MODE_PRIVATE)
    var lang by remember { mutableStateOf(prefs.getString("language", "auto") ?: "auto") }
    var open by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Sozlamalar", "Profil, til va ulanish")

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Profil", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
            Text("Hozircha har bir qurilma o'z tokeni bilan ulanadi. Yagona hisob va sinxronizatsiya 11-bosqichda.", style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Muloqot tili", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
                    Text(supportedLanguages.first { it.first == lang }.second, style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
                }
                TextButton(onClick = { open = true }) { Text("O'zgartirish") }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    supportedLanguages.forEach { (code, name) ->
                        DropdownMenuItem(text = { Text(name) }, onClick = {
                            lang = code; open = false
                            prefs.edit().putString("language", code).apply()
                        })
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Ro'yxat 3-bosqichda 30 tilgacha kengaytiriladi.", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
        }

        ServerCard(vm)

        AvatarCard(vm)
        CrashCard()

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Xavfsizlik", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
            Text("Moliyaviy amallar, xaridlar, real savdo va fayl o'chirish har doim alohida tasdiq talab qiladi.", style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
        }

        Text("Versiya ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
    }
}

@Composable
private fun ServerCard(vm: ChatViewModel) {
    val saved by vm.config.collectAsStateWithLifecycle()
    var url by remember(saved) { mutableStateOf(saved.baseUrl) }
    var token by remember(saved) { mutableStateOf(saved.token) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    GlassCard(Modifier.fillMaxWidth()) {
        Text("AI server", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Text(
            if (saved.isComplete) "Saqlangan: ${saved.baseUrl}" else "Ulanmagan · offline rejim",
            style = MaterialTheme.typography.bodyMedium,
            color = if (saved.isComplete) MColors.Good else MColors.Warn,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = url, onValueChange = { url = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Server manzili") }, placeholder = { Text("http://192.168.1.10:8000") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Spacer(Modifier.height(8.dp))
        var code by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = code, onValueChange = { v -> code = v.filter { it.isDigit() }.take(6) }, singleLine = true,
                modifier = Modifier.weight(1f), label = { Text("Ulanish kodi (6 raqam)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            )
            Button(enabled = !busy && code.length == 6 && url.isNotBlank(), onClick = {
                busy = true
                status = "Ulanmoqda…"
                scope.launch { status = vm.pair(url, code); code = ""; busy = false }
            }) { Text("Ulash") }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = token, onValueChange = { token = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Yoki qurilma tokeni (mj_...)") }, visualTransformation = PasswordVisualTransformation(),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.saveConfig(ServerConfig(url, token)); status = "Saqlandi" }) { Text("Saqlash") }
            TextButton(enabled = !busy && url.isNotBlank(), onClick = {
                busy = true
                status = "Tekshirilmoqda…"
                scope.launch { status = vm.testConnection(ServerConfig(url, token)); busy = false }
            }) { Text("Tekshirish") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim) }
        Spacer(Modifier.height(4.dp))
        Text(
            "Ulanish kodi kompyuterdagi server oynasida chiqadi (10 daqiqa amal qiladi). Token telefonda shifrlangan holda saqlanadi.",
            style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
        )
    }
}

@Composable
private fun AvatarCard(vm: ChatViewModel) {
    val file by vm.avatar.collectAsStateWithLifecycle()
    val style by vm.avatarStyle.collectAsStateWithLifecycle()
    var status by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            status = "Yuklanmoqda…"
            scope.launch { status = vm.importAvatar(uri)?.let { "Xato: $it" } ?: "Avatar o'rnatildi. Bosh ekranni oching." }
        }
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val avatarError = remember { uz.mirjalol.app.avatar.AvatarDiagnostics.read(ctx) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("3D avatar", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        avatarError?.let {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            Text("Oxirgi 3D xatosi: $it", style = MaterialTheme.typography.labelSmall, color = MColors.Warn)
            TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(it)) }) { Text("Xatoni nusxalash") }
        }
        Text(
            when {
                file != null -> "Telefondan tanlangan model (${file!!.length() / 1024 / 1024} MB)"
                style == AVATAR_FUTURISTIC -> "Futuristik avatar (lab harakati bilan)"
                else -> "Shaxsiy realistik avatar"
            },
            style = MaterialTheme.typography.bodyMedium, color = if (file != null) MColors.Good else MColors.TextDim,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { vm.setAvatarStyle(AVATAR_PERSONAL) }, enabled = style != AVATAR_PERSONAL) { Text("Shaxsiy") }
            TextButton(onClick = { vm.setAvatarStyle(AVATAR_FUTURISTIC) }, enabled = style != AVATAR_FUTURISTIC) { Text("Futuristik") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text(".glb faylni tanlash") }
            if (file != null) TextButton(onClick = { vm.removeAvatar(); status = "Tanlangan fayl olib tashlandi" }) { Text("Faylni olib tashlash") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim) }
        Text(
            "Xohlasangiz, o'zingizning .glb modelingizni (masalan, Avaturn'dan) tanlang. Fayl faqat shu telefonda saqlanadi.",
            style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
        )
    }
}

@Composable
private fun CrashCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var log by remember { mutableStateOf(uz.mirjalol.app.CrashLog.read(ctx)) }
    val text = log ?: return
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Oxirgi yopilish sababi", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Text(text.lineSequence().take(6).joinToString("\n"), style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(text)); copied = true }) {
                Text(if (copied) "Nusxalandi" else "Nusxa olish")
            }
            TextButton(onClick = { uz.mirjalol.app.CrashLog.clear(ctx); log = null }) { Text("Tozalash") }
        }
    }
}
