package uz.mirjalol.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object MColors {
    val Black = Color(0xFF07070F)
    val Navy = Color(0xFF0B1030)
    val NavySurface = Color(0xFF121838)
    val Card = Color(0xFF161C40)
    val Violet = Color(0xFF7C4DFF)
    val VioletSoft = Color(0xFFB39DFF)
    val Cyan = Color(0xFF4FC3F7)
    val Text = Color(0xFFE8EAF6)
    val TextDim = Color(0xFF9AA0C3)
    val Good = Color(0xFF4CD6A0)
    val Warn = Color(0xFFFFC26B)
    val Outline = Color(0xFF2A3166)

    val Background = Brush.verticalGradient(listOf(Black, Navy, Black))
    val Accent = Brush.linearGradient(listOf(Violet, Cyan))
}

private val scheme = darkColorScheme(
    primary = MColors.Violet,
    onPrimary = Color.White,
    secondary = MColors.Cyan,
    background = MColors.Black,
    onBackground = MColors.Text,
    surface = MColors.NavySurface,
    onSurface = MColors.Text,
    surfaceVariant = MColors.Card,
    onSurfaceVariant = MColors.TextDim,
    outline = MColors.Outline,
)

private val typography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
)

@Composable
fun MirjalolTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
