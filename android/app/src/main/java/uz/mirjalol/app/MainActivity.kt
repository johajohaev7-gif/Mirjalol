package uz.mirjalol.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import uz.mirjalol.app.navigation.MirjalolApp
import uz.mirjalol.app.ui.theme.MirjalolTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        enableEdgeToEdge()
        AppRequests.handle(intent)
        // "Doim tinglash" yoqilgan bo'lsa (masalan, telefon qayta yoqilgandan keyin), ilova ochilganda qayta ishga tushadi.
        if (uz.mirjalol.app.voice.WakeService.isEnabled(this) &&
            androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) uz.mirjalol.app.voice.WakeService.start(this)
        setContent { MirjalolTheme { MirjalolApp() } }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        AppRequests.handle(intent)
    }
}
