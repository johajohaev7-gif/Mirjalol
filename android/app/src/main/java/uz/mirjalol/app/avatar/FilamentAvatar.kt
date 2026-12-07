package uz.mirjalol.app.avatar

import android.view.Choreographer
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.filament.Engine
import com.google.android.filament.View
import com.google.android.filament.android.UiHelper
import com.google.android.filament.utils.Manipulator
import com.google.android.filament.utils.ModelViewer
import com.google.android.filament.utils.Utils
import uz.mirjalol.core.AssistantState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Model manbai: ilova ichidagi standart avatar yoki foydalanuvchi tanlagan .glb fayl. */
sealed interface AvatarSource {
    fun read(ctx: android.content.Context): ByteArray

    data object Bundled : AvatarSource {
        override fun read(ctx: android.content.Context) = ctx.assets.open("avatar/mirjalol.glb").use { it.readBytes() }
    }

    data class UserFile(val file: java.io.File, val stamp: Long = file.lastModified()) : AvatarSource {
        override fun read(ctx: android.content.Context) = file.readBytes()
    }
}

/**
 * 3D avatar (GLB) ni Filament bilan chizadi.
 *
 * Avaturn kabi xizmatlar modelga ARKit blendshape'larini (jawOpen, eyeBlinkLeft, ...) qo'shadi.
 * Biz ularni holatga qarab boshqaramiz: kutishda ko'z qisish, o'ylashda ko'zni biroz qisish,
 * gapirishda jag' harakati. Haqiqiy nutq bilan aniq lab sinxroni 3-bosqichdagi ovoz bilan qo'shiladi.
 */
@Composable
fun FilamentAvatar(
    source: AvatarSource,
    state: AssistantState,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentState by rememberUpdatedState(state)
    val currentOnError by rememberUpdatedState(onError)

    key(source) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    tv.isOpaque = false
                    val controller = runCatching { AvatarController(tv, source.read(ctx)) { currentState } }
                        .onFailure { currentOnError(it.message ?: it.javaClass.simpleName) }
                        .getOrNull()
                    tv.tag = controller
                    controller?.start()
                }
            },
            onRelease = { tv -> (tv.tag as? AvatarController)?.stop() },
        )
    }
}

private class AvatarController(
    textureView: TextureView,
    bytes: ByteArray,
    private val state: () -> AssistantState,
) : Choreographer.FrameCallback {

    private val engine = Engine.create()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply { isOpaque = false }

    // Kamera qo'zg'almas; modelning o'zi kadrga joylanadi (frameModel).
    private val manipulator = Manipulator.Builder()
        .targetPosition(0f, 0f, 0f)
        .orbitHomePosition(0f, 0f, CAMERA_DISTANCE)
        .viewport(1, 1)
        .build(Manipulator.Mode.ORBIT)

    private val viewer = ModelViewer(textureView, engine, uiHelper, manipulator)
    private val morphs = mutableListOf<MorphTarget>()
    private val choreographer = Choreographer.getInstance()
    private var startNanos = 0L
    private var running = false

    init {
        viewer.view.blendMode = View.BlendMode.TRANSLUCENT
        viewer.scene.skybox = null
        viewer.renderer.clearOptions = viewer.renderer.clearOptions.apply {
            clear = true
            clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        }
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }
        viewer.loadModelGlb(buffer)
        frameModel()
        collectMorphTargets()
    }

    /**
     * Bust (bosh + yelka, < 1 m) bo'lsa butunlay ko'rsatadi; to'liq tanali odam modeli
     * (masalan, Avaturn) bo'lsa faqat bosh va yelkalarni kadrga oladi.
     */
    private fun frameModel() {
        val asset = viewer.asset ?: return
        val box = asset.boundingBox
        val h = box.halfExtentY * 2f
        if (h <= 0f) return
        val fullBody = h > 1.0f
        val shownHeight = if (fullBody) h * 0.30f else h
        val focusY = if (fullBody) box.centerY + box.halfExtentY - h * 0.15f else box.centerY
        val s = VIEW_HEIGHT / shownHeight
        val m = floatArrayOf(
            s, 0f, 0f, 0f,
            0f, s, 0f, 0f,
            0f, 0f, s, 0f,
            -s * box.centerX, -s * focusY, -s * box.centerZ, 1f,
        )
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(asset.root), m)
    }

    private fun collectMorphTargets() {
        val asset = viewer.asset ?: error("GLB fayl o'qilmadi")
        val rm = engine.renderableManager
        for (entity in asset.renderableEntities) {
            val names = asset.getMorphTargetNames(entity) ?: continue
            if (names.isEmpty()) continue
            val idx = names.withIndex().associate { (i, n) -> n.lowercase() to i }
            morphs += MorphTarget(rm.getInstance(entity), names.size, idx)
        }
    }

    fun start() {
        running = true
        choreographer.postFrameCallback(this)
    }

    fun stop() {
        if (!running) return
        running = false
        choreographer.removeFrameCallback(this)
        viewer.destroyModel()
        viewer.destroy()
        engine.destroy()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (startNanos == 0L) startNanos = frameTimeNanos
        val t = (frameTimeNanos - startNanos) / 1e9f
        applyExpression(t, state())
        viewer.render(frameTimeNanos)
        choreographer.postFrameCallback(this)
    }

    private fun applyExpression(t: Float, s: AssistantState) {
        // Har ~4 soniyada 0.15 s ko'z qisish.
        val blinkPhase = t % 4f
        val blink = if (blinkPhase < 0.15f) sin(blinkPhase / 0.15f * PI).toFloat() else 0f
        val jaw = when (s) {
            AssistantState.SPEAKING -> 0.08f + 0.35f * abs(sin(t * 11f) * sin(t * 3.7f + 1f))
            else -> 0f
        }
        val squint = if (s == AssistantState.THINKING) 0.35f else 0f
        val brow = if (s == AssistantState.LISTENING) 0.4f else 0f
        val smile = if (s == AssistantState.IDLE) 0.12f else 0f

        val rm = engine.renderableManager
        for (m in morphs) {
            val w = FloatArray(m.count)
            m.set(w, "eyeblinkleft", blink)
            m.set(w, "eyeblinkright", blink)
            m.set(w, "jawopen", jaw)
            m.set(w, "mouthopen", jaw)
            m.set(w, "viseme_aa", jaw)
            m.set(w, "eyesquintleft", squint)
            m.set(w, "eyesquintright", squint)
            m.set(w, "browinnerup", brow)
            m.set(w, "mouthsmileleft", smile)
            m.set(w, "mouthsmileright", smile)
            rm.setMorphWeights(m.instance, w, 0)
        }
    }

    private class MorphTarget(val instance: Int, val count: Int, val index: Map<String, Int>) {
        fun set(w: FloatArray, name: String, value: Float) {
            index[name]?.let { w[it] = value }
        }
    }

    companion object {
        private const val CAMERA_DISTANCE = 2.2f
        private const val VIEW_HEIGHT = 1.55f

        init {
            Utils.init()
        }
    }
}
