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
import uz.mirjalol.app.BuildConfig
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
fun SettingsScreen() {
    val prefs = LocalContext.current.getSharedPreferences("mirjalol_settings", Context.MODE_PRIVATE)
    var lang by remember { mutableStateOf(prefs.getString("language", "auto") ?: "auto") }
    var open by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Sozlamalar", "Profil, til va ulanish")

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Profil", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
            Text("Hisob tizimi server bilan 2-bosqichda qo'shiladi. Hozir ma'lumotlar faqat shu qurilmada.", style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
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

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Server", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
            Text(
                if (BuildConfig.SERVER_URL.isBlank()) "Ulanmagan · offline rejim" else BuildConfig.SERVER_URL,
                style = MaterialTheme.typography.bodyMedium, color = MColors.Warn,
            )
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Text("Xavfsizlik", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
            Text("Moliyaviy amallar, xaridlar, real savdo va fayl o'chirish har doim alohida tasdiq talab qiladi.", style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
        }

        Text("Versiya ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
    }
}
