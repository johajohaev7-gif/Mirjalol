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
        setContent { MirjalolTheme { MirjalolApp() } }
    }
}
