package uz.mirjalol.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import uz.mirjalol.app.ui.theme.MColors
import uz.mirjalol.core.ModuleStatus

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(MColors.Card.copy(alpha = 0.72f))
            .border(1.dp, MColors.Outline, RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun StatusChip(status: ModuleStatus) {
    val (label, color) = when (status) {
        ModuleStatus.READY -> "Tayyor" to MColors.Good
        ModuleStatus.PARTIAL -> "Qisman" to MColors.Warn
        ModuleStatus.PLANNED -> "Tez orada" to MColors.TextDim
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) { Text(label, color = color, style = MaterialTheme.typography.labelSmall) }
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MColors.Text)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
        }
    }
}

/** Hali qurilmagan bo'lim uchun halol bo'sh holat: soxta raqamlar ko'rsatilmaydi. */
@Composable
fun ComingSoon(stage: Int, what: String, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth()) {
        Text("Tez orada · $stage-bosqich", color = MColors.VioletSoft, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(6.dp))
        Text(what, color = MColors.Text, style = MaterialTheme.typography.bodyMedium)
    }
}

