package uz.mirjalol.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import uz.mirjalol.app.ui.theme.MColors
import uz.mirjalol.core.AssistantState

/**
 * 2D animatsiyali avatar o'rinbosari. Holatlarga (kutish, tinglash, o'ylash, gapirish)
 * javob beradi. 4-bosqichda shu joyga Filament asosidagi 3D glTF avatar qo'yiladi;
 * interfeys (AssistantState) o'zgarmaydi.
 */
@Composable
fun AvatarOrb(state: AssistantState, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    val t = rememberInfiniteTransition(label = "avatar")
    val breathe by t.animateFloat(
        0.94f, 1.04f,
        infiniteRepeatable(tween(if (state == AssistantState.SPEAKING) 380 else 2400), RepeatMode.Reverse),
        label = "breathe",
    )
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (state == AssistantState.THINKING) 1400 else 9000, easing = LinearEasing)), label = "spin")
    val ripple by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "ripple")

    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = "Mirjalol avatari, holat: ${state.name.lowercase()}" },
    ) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension / 2 * 0.62f * breathe

        // Tashqi nur
        drawCircle(
            Brush.radialGradient(listOf(MColors.Violet.copy(alpha = 0.35f), Color.Transparent), c, r * 1.6f),
            radius = r * 1.6f, center = c,
        )
        // Tinglash: tarqaluvchi halqalar
        if (state == AssistantState.LISTENING) {
            for (i in 0..1) {
                val p = (ripple + i * 0.5f) % 1f
                drawCircle(MColors.Cyan.copy(alpha = 1f - p), radius = r * (1f + p * 0.55f), center = c, style = Stroke(2.dp.toPx()))
            }
        }
        // Aylanuvchi orbital yoylar
        rotate(spin, c) {
            drawArc(
                Brush.sweepGradient(listOf(Color.Transparent, MColors.Cyan, MColors.Violet, Color.Transparent), c),
                startAngle = 0f, sweepAngle = 260f, useCenter = false,
                topLeft = Offset(c.x - r * 1.22f, c.y - r * 1.22f),
                size = androidx.compose.ui.geometry.Size(r * 2.44f, r * 2.44f),
                style = Stroke(3.dp.toPx()),
            )
        }
        rotate(-spin * 0.6f, c) {
            drawArc(
                MColors.VioletSoft.copy(alpha = 0.5f), startAngle = 40f, sweepAngle = 120f, useCenter = false,
                topLeft = Offset(c.x - r * 1.36f, c.y - r * 1.36f),
                size = androidx.compose.ui.geometry.Size(r * 2.72f, r * 2.72f),
                style = Stroke(1.5.dp.toPx()),
            )
        }
        // Yadro
        drawCircle(
            Brush.radialGradient(listOf(MColors.VioletSoft, MColors.Violet, MColors.Navy), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 1.3f),
            radius = r, center = c,
        )
        // "Ko'zlar" — futuristik vizor
        val eyeY = c.y - r * 0.08f
        val eyeH = if (state == AssistantState.THINKING) r * 0.05f else r * 0.12f
        listOf(-1f, 1f).forEach { s ->
            drawRoundRect(
                MColors.Cyan,
                topLeft = Offset(c.x + s * r * 0.32f - r * 0.12f, eyeY - eyeH / 2),
                size = androidx.compose.ui.geometry.Size(r * 0.24f, eyeH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(eyeH, eyeH),
            )
        }
        // Gapirish: "og'iz" chizig'i ritm bilan
        val mouthW = if (state == AssistantState.SPEAKING) r * 0.5f * breathe else r * 0.3f
        drawLine(MColors.Cyan.copy(alpha = 0.8f), Offset(c.x - mouthW / 2, c.y + r * 0.35f), Offset(c.x + mouthW / 2, c.y + r * 0.35f), strokeWidth = 3.dp.toPx())
    }
}
