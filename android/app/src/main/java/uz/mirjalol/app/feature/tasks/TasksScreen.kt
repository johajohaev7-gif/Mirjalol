package uz.mirjalol.app.feature.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.mirjalol.app.ui.components.ComingSoon
import uz.mirjalol.app.ui.components.GlassCard
import uz.mirjalol.app.ui.components.ScreenTitle
import uz.mirjalol.app.ui.theme.MColors

@Composable
fun TasksScreen() {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("Vazifalar", "Mirjalol bajarayotgan ishlar va bildirishnomalar")
        GlassCard {
            Text("Faol vazifalar yo'q", style = MaterialTheme.typography.titleMedium, color = MColors.Text)
            Text("AI miyasi ulangach, bo'lingan vazifalar va ularning holati shu yerda ko'rinadi.", style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
        }
        ComingSoon(2, "Vazifalar ro'yxati, tasdiq kutayotgan amallar va push-bildirishnomalar.")
    }
}
