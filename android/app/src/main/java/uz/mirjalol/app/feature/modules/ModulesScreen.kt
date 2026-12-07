package uz.mirjalol.app.feature.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.mirjalol.app.ui.components.GlassCard
import uz.mirjalol.app.ui.components.ScreenTitle
import uz.mirjalol.app.ui.components.StatusChip
import uz.mirjalol.app.ui.theme.MColors
import uz.mirjalol.core.ModuleRegistry

@Composable
fun ModulesScreen() {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 300.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            ScreenTitle("Modullar", "Har bir modulning haqiqiy holati va qaysi bosqichda qo'shilishi")
        }
        items(ModuleRegistry.all, key = { it.id }) { m ->
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.title, style = MaterialTheme.typography.titleMedium, color = MColors.Text, modifier = Modifier.weight(1f))
                    StatusChip(m.status)
                }
                Spacer(Modifier.height(6.dp))
                Text(m.description, style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim)
                Spacer(Modifier.height(6.dp))
                Text("${m.stage}-bosqich", style = MaterialTheme.typography.labelSmall, color = MColors.VioletSoft)
            }
        }
    }
}
