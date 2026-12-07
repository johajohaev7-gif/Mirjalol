package uz.mirjalol.app.feature.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.mirjalol.app.ui.components.ComingSoon
import uz.mirjalol.app.ui.components.GlassCard
import uz.mirjalol.app.ui.components.ScreenTitle
import uz.mirjalol.app.ui.theme.MColors

/** Moliya dashboardi maketi. Ma'lumot yo'q joyda soxta raqam emas, "—" ko'rsatiladi. */
@Composable
fun FinanceScreen() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Moliya", "Daromad, xarajat, budjet va trading")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Daromad (oy)", Modifier.weight(1f))
            Stat("Xarajat (oy)", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Stat("Budjet qoldig'i", Modifier.weight(1f))
            Stat("Demo trading P/L", Modifier.weight(1f))
        }
        ComingSoon(7, "Xarajat/daromad kiritish, oylik budjet, diagrammalar, hisobot eksporti va demo trading shu yerda bo'ladi.")
    }
}

@Composable
private fun Stat(label: String, modifier: Modifier) {
    GlassCard(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
        Text("—", style = MaterialTheme.typography.headlineMedium, color = MColors.Text)
    }
}
