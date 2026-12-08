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
import uz.mirjalol.app.feature.chat.BRAIN_PHONE
import uz.mirjalol.app.feature.chat.BRAIN_SERVER
import uz.mirjalol.app.ondevice.LocalModel
import uz.mirjalol.app.ondevice.ModelCatalog
import uz.mirjalol.app.ondevice.ModelStatus
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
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

        val brain by vm.brainMode.collectAsStateWithLifecycle()

        BrainCard(vm)
        VoiceCard(vm)
        WakeCard()
        ScreenControlCard()

        if (brain == BRAIN_SERVER) ServerCard(vm)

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

@Composable
private fun BrainCard(vm: ChatViewModel) {
    val mode by vm.brainMode.collectAsStateWithLifecycle()
    val selected by vm.model.collectAsStateWithLifecycle()
    GlassCard(Modifier.fillMaxWidth()) {
        Text("AI miyasi", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = mode == BRAIN_PHONE, onClick = { vm.setBrainMode(BRAIN_PHONE) }, label = { Text("Telefonda (internetsiz)") })
            FilterChip(selected = mode == BRAIN_SERVER, onClick = { vm.setBrainMode(BRAIN_SERVER) }, label = { Text("Kompyuter serveri") })
        }
        if (mode != BRAIN_PHONE) {
            Text("Javoblarni kompyuterdagi server beradi (pastdagi sozlamalar).", style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
            return@GlassCard
        }
        Text(
            "AI to'liq telefoningizda ishlaydi: internet va kompyuter kerak emas. Model bir marta yuklab olinadi.",
            style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim,
        )
        Spacer(Modifier.height(8.dp))
        for (m in ModelCatalog.all) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = m.id == selected.id, onClick = { vm.selectModel(m) })
                Column {
                    Text(m.title, style = MaterialTheme.typography.bodyMedium, color = MColors.Text)
                    Text(m.note, style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        ModelDownloadRow(vm, selected)
    }
}

@Composable
private fun ModelDownloadRow(vm: ChatViewModel, m: LocalModel) {
    val status by remember(m.id) { vm.models.watch(m) }.collectAsStateWithLifecycle(initialValue = vm.models.status(m))
    var wifiOnly by remember { mutableStateOf(true) }
    var error by remember(m.id) { mutableStateOf<String?>(null) }
    fun gb(b: Long) = "%.2f GB".format(b / 1_000_000_000.0)
    when (val st = status) {
        ModelStatus.Ready -> {
            Text("✓ Model tayyor. Chatda yozing: javobni telefon o'zi beradi.", style = MaterialTheme.typography.bodyMedium, color = MColors.Good)
            TextButton(onClick = { vm.models.cancelOrDelete(m) }) { Text("Modelni o'chirish (${gb(m.approxBytes)} bo'shaydi)") }
        }
        is ModelStatus.Downloading -> {
            val p = if (st.total > 0) st.bytes.toFloat() / st.total else 0f
            LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
            Text("Yuklanmoqda: ${gb(st.bytes)} / ${gb(st.total)} (${(p * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
            Text("Ilovani yopsangiz ham yuklash davom etadi.", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
            TextButton(onClick = { vm.models.cancelOrDelete(m) }) { Text("Bekor qilish") }
        }
        else -> {
            if (st is ModelStatus.Failed) Text("Xato: ${st.reason}", style = MaterialTheme.typography.bodyMedium, color = MColors.Warn)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
                Text("Faqat Wi-Fi orqali", style = MaterialTheme.typography.bodyMedium, color = MColors.Text)
            }
            Button(onClick = { error = vm.models.start(m, wifiOnly) }) { Text("Yuklab olish (${gb(m.approxBytes)})") }
            Text("Telefonda bo'sh joy: ${gb(vm.models.freeBytes())}", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
        }
    }
    error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MColors.Warn) }
}

@Composable
private fun VoiceCard(vm: ChatViewModel) {
    val speak by vm.speakReplies.collectAsStateWithLifecycle()
    val info by vm.voice.ttsInfo.collectAsStateWithLifecycle()
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Ovoz", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = speak, onCheckedChange = { vm.setSpeakReplies(it) })
            Text("Mikrofon orqali so'ralganda javobni ovoz chiqarib o'qish", style = MaterialTheme.typography.bodyMedium, color = MColors.Text)
        }
        Text("Ovoz: $info", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
        Text(
            if (vm.voice.recognitionAvailable()) "Nutqni aniqlash: telefon xizmati (o'zbekcha uchun odatda internet kerak)."
            else "Nutqni aniqlash xizmati topilmadi: Google ilovasini o'rnating yoki yangilang.",
            style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
        )
        TextButton(onClick = { vm.voice.speak("Salom! Men Mirjalolman. Ovozim shunday eshitiladi.") }) { Text("Ovozni sinash") }
    }
}

@Composable
private fun ScreenControlCard() {
    val ctx = LocalContext.current
    val on by uz.mirjalol.app.screen.MirjalolAccessibilityService.running.collectAsStateWithLifecycle()
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Ekranni boshqarish", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Text(
            if (on) "Yoqilgan. Masalan: \"Telegramda Ali ga salom deb yoz\", \"YouTube ni och\", \"Ekranda nima bor?\""
            else "Yoqilmagan. \"Yoqish\" ni bosing → O'rnatilgan ilovalar → Mirjalol → yoqing.",
            style = MaterialTheme.typography.bodyMedium, color = if (on) MColors.Text else MColors.Warn,
        )
        Text(
            "Agar Android \"Cheklangan sozlama\" desa: Sozlamalar → Ilovalar → Mirjalol → ⋮ (yuqori o'ng) → \"Cheklangan sozlamalarga ruxsat berish\", keyin qayta urining.",
            style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
        )
        Text(
            "Xabar har doim siz \"Yuborish\" ni bosgandan keyingina jo'natiladi. Ekran matni telefondan chiqmaydi.",
            style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
        )
        TextButton(onClick = {
            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text(if (on) "Sozlamalarni ochish" else "Yoqish") }
    }
}

@Composable
private fun WakeCard() {
    val ctx = LocalContext.current
    val running by uz.mirjalol.app.voice.WakeService.running.collectAsStateWithLifecycle()
    val heard by uz.mirjalol.app.voice.WakeService.lastHeard.collectAsStateWithLifecycle()
    val perms = buildList {
        add(android.Manifest.permission.RECORD_AUDIO)
        if (android.os.Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[android.Manifest.permission.RECORD_AUDIO] == true) uz.mirjalol.app.voice.WakeService.start(ctx)
    }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Doim tinglash (\"Mirjalol\")", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Switch(checked = running, onCheckedChange = { on ->
                if (on) ask.launch(perms) else uz.mirjalol.app.voice.WakeService.stop(ctx)
            })
            Text(if (running) "  Yoqilgan" else "  O'chiq", color = MColors.Text)
        }
        Text(
            "Ilova yopiq bo'lsa ham \"Mirjalol, fonarni yoq\" yoki \"Mirjalol, nima ko'ryapsan?\" deng. Faqat \"Mirjalol\" desangiz, \"Labbay?\" deb keyingi gapingizni kutadi.",
            style = MaterialTheme.typography.bodyMedium, color = MColors.Text,
        )
        Text(
            "Tepada doimiy bildirishnoma turadi (Android talabi). O'zbekcha nutqni aniqlash uchun internet kerak, batareya ko'proq sarflanadi. \"Mirjalol\" so'zisiz gaplar e'tiborsiz qoldiriladi va saqlanmaydi. Telefon qayta yoqilgandan keyin Mirjalol'ni bir marta oching.",
            style = MaterialTheme.typography.labelSmall, color = MColors.TextDim,
        )
        if (heard.isNotBlank()) Text("Oxirgi eshitilgan: \"$heard\"", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
        TextButton(onClick = {
            runCatching {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }) { Text("Batareya cheklovini o'chirish (Mirjalol → Cheklovsiz)") }
    }
}
