package uz.mirjalol.app.feature.eye

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.mirjalol.app.feature.chat.ChatViewModel
import uz.mirjalol.app.ui.components.GlassCard
import uz.mirjalol.app.ui.theme.MColors
import java.io.File

/**
 * Mirjalolning "ko'zi": kamera faqat shu ekran ochiq va yoqilgan paytda ishlaydi. Kadr telefondagi
 * AI'ga beriladi, hech qayerga yuborilmaydi va saqlanmaydi (vaqtinchalik fayl darhol o'chiriladi).
 */
@Composable
fun EyeScreen(vm: ChatViewModel) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var on by remember { mutableStateOf(false) }
    var front by remember { mutableStateOf(true) }
    var watch by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf<String?>(null) }
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val listening by vm.voice.listening.collectAsStateWithLifecycle()
    val live = remember { LiveEye() }
    val seen by live.seen.collectAsStateWithLifecycle()
    val analysisExecutor = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { live.close(); analysisExecutor.shutdown() } }

    // "Mirjalol, nima ko'ryapsan?" kabi chaqiruvda kamera o'zi yonadi.
    val autoLook by uz.mirjalol.app.AppRequests.eyeAuto.collectAsStateWithLifecycle()
    LaunchedEffect(autoLook, granted) {
        if (autoLook && granted) {
            on = true; watch = true
            delay(2500)
            vm.voice.speak("Ko'ryapman: ${live.seen.value.summary()}.")
            uz.mirjalol.app.AppRequests.eyeAuto.value = false
        }
    }

    // Kamera faqat "on" bo'lganda bog'lanadi; ekrandan chiqilganda o'chadi.
    DisposableEffect(on, front, granted) {
        var provider: ProcessCameraProvider? = null
        if (on && granted) {
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build().also { it.setAnalyzer(analysisExecutor, live) }
                runCatching {
                    provider?.unbindAll()
                    provider?.bindToLifecycle(lifecycle, selector, preview, analysis)
                }.onFailure { answer = "Kamerani ochib bo'lmadi: ${it.message}" }
            }, ContextCompat.getMainExecutor(ctx))
        }
        onDispose { provider?.unbindAll() }
    }

    suspend fun look(question: String) {
        if (busy) return
        val bmp = previewView.bitmap ?: run { answer = "Kadr hali tayyor emas"; return }
        busy = true
        // Darhol tezkor ko'z natijasini aytamiz, batafsil javob keyin keladi.
        val quick = "Hozir ko'ryapman: ${live.seen.value.summary()}."
        answer = "$quick\nBatafsil qarayapman…"
        vm.speakIfEnabled(quick)
        val file = withContext(Dispatchers.IO) { saveScaled(bmp, File(ctx.cacheDir, "eye.jpg")) }
        try {
            val text = vm.see(file, question) { partial -> answer = "$quick\n\n$partial" }
            answer = "$quick\n\n$text"
            vm.speakIfEnabled(text)
        } finally {
            file.delete()
            busy = false
        }
    }

    // Jonli kuzatish: o'zgarish bo'lsa darhol aytadi (ko'pi bilan 4 soniyada bir marta).
    LaunchedEffect(watch, on) {
        if (!(watch && on)) return@LaunchedEffect
        var prev = LiveSeen()
        var lastSpoke = 0L
        var greeted = false
        live.seen.collect { now ->
            val t = System.currentTimeMillis()
            if (t - lastSpoke < 4000 || busy) return@collect
            val newLabels = now.labels.filter { it !in prev.labels }
            val say = when {
                now.faces > 0 && prev.faces == 0 -> if (greeted) "Yana ko'rindingiz." else "Sizni ko'ryapman.".also { greeted = true }
                now.faces == 0 && prev.faces > 0 -> "Ko'rinmay qoldingiz."
                now.smiling && !prev.smiling -> "Jilmaydingiz!"
                newLabels.isNotEmpty() && now.faces == prev.faces -> "${newLabels.first().replaceFirstChar { it.uppercase() }} ko'rinyapti."
                now.text.length > 3 && now.text != prev.text && prev.text.isBlank() -> "Yozuv ko'ryapman: ${now.text.take(60)}"
                else -> null
            }
            prev = now
            if (say != null) { lastSpoke = t; vm.voice.speak(say) }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ko'z (kamera)", style = MaterialTheme.typography.headlineSmall, color = MColors.Text)
        Text(
            "Mirjalol kamerangiz orqali ko'radi. Rasm telefondagi AI'da tahlil qilinadi, hech qayerga yuborilmaydi va saqlanmaydi.",
            style = MaterialTheme.typography.bodyMedium, color = MColors.TextDim,
        )
        if (!granted) {
            Button(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Kameraga ruxsat berish") }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = on, onCheckedChange = { on = it; if (!it) watch = false })
            Text(if (on) "  Kamera yoqilgan" else "  Kamera o'chiq", color = MColors.Text)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { front = !front }, enabled = on) { Text(if (front) "Orqa kamera" else "Old kamera") }
        }
        if (on) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(20.dp)),
            )
            GlassCard(Modifier.fillMaxWidth()) {
                Text("Hozir ko'ryapman (real vaqt)", style = MaterialTheme.typography.labelMedium, color = MColors.TextDim)
                Text(seen.summary(), color = MColors.Text, style = MaterialTheme.typography.bodyLarge)
                Text("%.0f kadr/soniya · internetsiz".format(seen.fps), style = MaterialTheme.typography.labelSmall, color = MColors.TextDim)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = { scope.launch { look("Nimani ko'ryapsan? Qisqa tasvirla.") } }) { Text("Nima ko'ryapsan?") }
                Button(enabled = !busy && !listening, onClick = {
                    vm.voice.listen { q -> scope.launch { look(q) } }
                }) { Text(if (listening) "Eshityapman…" else "Ovoz bilan so'rash") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = watch, onCheckedChange = { watch = it })
                Text("  Jonli kuzatish: o'zgarishni darhol aytadi", color = MColors.Text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        answer?.let {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(it, color = MColors.Text, style = MaterialTheme.typography.bodyLarge)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Kadrni 512 px gacha kichraytirib JPEG qiladi: AI tezroq ishlaydi. */
private fun saveScaled(src: Bitmap, out: File): File {
    val max = 512f
    val k = minOf(1f, max / maxOf(src.width, src.height))
    val bmp = if (k < 1f) Bitmap.createScaledBitmap(src, (src.width * k).toInt(), (src.height * k).toInt(), true) else src
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    return out
}
