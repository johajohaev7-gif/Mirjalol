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
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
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

private fun AvatarSource.read(ctx: android.content.Context): ByteArray = when (this) {
    AvatarSource.Personal -> ctx.assets.open("avatar/personal.glb").use { it.readBytes() }
    AvatarSource.Futuristic -> ctx.assets.open("avatar/mirjalol.glb").use { it.readBytes() }
    is AvatarSource.UserFile -> file.readBytes()
}

/**
 * 3D avatar (GLB) ni Filament bilan chizadi.
 *
 * Avaturn kabi xizmatlar modelga ARKit blendshape'larini (jawOpen, eyeBlinkLeft, ...) qo'shadi.
 * Biz ularni holatga qarab boshqaramiz: kutishda ko'z qisish, o'ylashda ko'zni biroz qisish,
 * gapirishda jag' harakati. Haqiqiy nutq bilan aniq lab sinxroni 3-bosqichdagi ovoz bilan qo'shiladi.
 */
@Composable
fun NativeAvatar(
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
                    NativeAvatarGuard.started(ctx)
                    val controller = runCatching { AvatarController(tv, source.read(ctx)) { currentState } }
                        .onFailure { currentOnError(it.message ?: it.javaClass.simpleName) }
                        .getOrNull()
                    tv.tag = controller
                    controller?.start()
                }
            },
            onRelease = { tv ->
                (tv.tag as? AvatarController)?.stop()
                NativeAvatarGuard.stopped(tv.context)
            },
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
    private var headEntity = 0
    private var spine2Entity = 0
    /** Tana va bosh suyaklarining asl (kameraga to'g'ri qaragan) lokal transformlari. */
    private val uprightRest = LinkedHashMap<Int, FloatArray>()

    private var fillLight = 0
    private var ambient: IndirectLight? = null

    /**
     * GLB baytlari. gltfio teksturalarni fon oqimlarida shu xotiradan o'qiydi, shuning uchun
     * bufer controller yashaguncha tirik turishi shart (aks holda GC uni yig'ib, ilova yopiladi).
     */
    private val glbBuffer: ByteBuffer = ByteBuffer.allocateDirect(bytes.size)
        .order(ByteOrder.nativeOrder()).put(bytes).also { it.rewind() }

    init {
        viewer.view.blendMode = View.BlendMode.TRANSLUCENT
        viewer.scene.skybox = null
        viewer.renderer.clearOptions = viewer.renderer.clearOptions.apply {
            clear = true
            clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0)
        }
        viewer.loadModelGlb(glbBuffer)
        viewer.autoPlayAnimations = false
        viewer.cameraFocalLength = FOCAL_LENGTH_MM
        setupLighting()
        captureUprightPose()
        applySkeleton(0f, AssistantState.IDLE)
        frameModel()
        collectMorphTargets()
    }

    /**
     * Modeldagi animatsiya (masalan, Avaturn'ning "Idle") qo'llar va tanaga jon beradi, lekin u
     * gavdani ~30° yon tomonga buradi. Shuning uchun tana va bosh suyaklari asl (to'g'ri)
     * holatiga qaytariladi va avatar doim kameraga to'g'ri qaraydi. Ustidan yengil, o'zimizning
     * harakat: nafas olish, gapirganda bosh qimirlashi, tinglaganda biroz egilish.
     */
    private fun applySkeleton(t: Float, s: AssistantState) {
        val animator = viewer.animator ?: return
        if (animator.animationCount > 0) {
            val dur = animator.getAnimationDuration(0).coerceAtLeast(0.01f)
            animator.applyAnimation(0, t % dur)
        }
        val tm = engine.transformManager
        for ((entity, rest) in uprightRest) tm.setTransform(tm.getInstance(entity), rest)

        spine2Entity.takeIf { it != 0 }?.let { e ->
            val rest = uprightRest[e] ?: return@let
            tm.setTransform(tm.getInstance(e), rotateX(rest, 0.012f * sin(t * 1.6f)))
        }
        if (headEntity != 0) {
            val rest = uprightRest[headEntity] ?: return
            val pitch = when (s) {
                AssistantState.SPEAKING -> 0.045f * sin(t * 5.5f) * sin(t * 1.7f)
                AssistantState.LISTENING -> 0.06f
                else -> 0.01f * sin(t * 0.9f)
            }
            val yaw = 0.025f * sin(t * 0.45f)
            tm.setTransform(tm.getInstance(headEntity), rotateY(rotateX(rest, pitch), yaw))
        }
        animator.updateBoneMatrices()
    }

    private fun rotateY(m: FloatArray, a: Float): FloatArray {
        val c = kotlin.math.cos(a); val sn = sin(a)
        val out = m.copyOf()
        // m * Ry(a): 1- va 3-ustunlar o'zgaradi (column-major).
        for (r in 0 until 4) {
            val x = m[r]; val z = m[8 + r]
            out[r] = x * c - z * sn
            out[8 + r] = x * sn + z * c
        }
        return out
    }

    private fun rotateX(m: FloatArray, a: Float): FloatArray {
        val c = kotlin.math.cos(a); val sn = sin(a)
        val out = m.copyOf()
        // m * Rx(a): faqat 2- va 3-ustunlar o'zgaradi (column-major).
        for (r in 0 until 4) {
            val y = m[4 + r]; val z = m[8 + r]
            out[4 + r] = y * c + z * sn
            out[8 + r] = -y * sn + z * c
        }
        return out
    }

    /**
     * ModelViewer'ning yagona yorug'ligi tepadan pastga tushadi va yuz qorong'i qoladi.
     * Uch nuqtali yorug'lik: old-yuqoridan asosiy, chapdan yumshoq to'ldiruvchi, va
     * hamma tomondan teng atrof yorug'ligi (IBL sferik garmonika, faylsiz).
     */
    private fun setupLighting() {
        val lm = engine.lightManager
        lm.getInstance(viewer.light).takeIf { it != 0 }?.let { key ->
            lm.setDirection(key, -0.35f, -0.45f, -1f)
            lm.setIntensity(key, 90_000f)
        }
        fillLight = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.85f, 0.88f, 1f)
            .intensity(35_000f)
            .direction(0.7f, -0.15f, -0.8f)
            .castShadows(false)
            .build(engine, fillLight)
        viewer.scene.addEntity(fillLight)
        ambient = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(0.75f, 0.78f, 0.95f))
            .intensity(28_000f)
            .build(engine)
        viewer.scene.indirectLight = ambient
    }

    private fun captureUprightPose() {
        val asset = viewer.asset ?: return
        val tm = engine.transformManager
        fun find(name: String) = asset.getEntitiesByName(name).firstOrNull() ?: 0
        for (name in listOf("Hips", "Spine", "Spine1", "Spine2", "Neck", "Head")) {
            val e = find(name)
            if (e == 0) continue
            val m = FloatArray(16)
            tm.getTransform(tm.getInstance(e), m)
            uprightRest[e] = m
        }
        headEntity = find("Head")
        spine2Entity = find("Spine2")
    }

    /**
     * Bust (bosh + yelka, < 1 m) bo'lsa butunlay ko'rsatadi; to'liq tanali odam modeli
     * (masalan, Avaturn) bo'lsa faqat bosh va yelkalarni kadrga oladi.
     */
    private fun frameModel() {
        val asset = viewer.asset ?: return
        val box = asset.boundingBox
        val c = box.center
        val he = box.halfExtent
        val h = he[1] * 2f
        if (h <= 0f) return
        val tm = engine.transformManager
        var cx = c[0]; var cy = c[1]; var cz = c[2]
        var shownHeight = h
        if (h > 1.0f) {
            // To'liq tanali odam: bosh va yelkalar. Bosh bo'g'imi (ensa) aniq nuqta beradi.
            val headWorld = FloatArray(16)
            if (headEntity != 0) {
                tm.getWorldTransform(tm.getInstance(headEntity), headWorld)
                cx = headWorld[12]; cy = headWorld[13] - 0.05f; cz = headWorld[14]
                shownHeight = 0.66f
            } else {
                cy = c[1] + he[1] - h * 0.14f
                shownHeight = h * 0.3f
            }
        }
        val s = VIEW_HEIGHT / shownHeight
        val m = floatArrayOf(
            s, 0f, 0f, 0f,
            0f, s, 0f, 0f,
            0f, 0f, s, 0f,
            -s * cx, -s * cy, -s * cz, 1f,
        )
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
        viewer.scene.indirectLight = null
        ambient?.let { engine.destroyIndirectLight(it) }
        if (fillLight != 0) {
            viewer.scene.removeEntity(fillLight)
            engine.destroyEntity(fillLight)
            EntityManager.get().destroy(fillLight)
        }
        viewer.destroy()
        engine.destroy()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (startNanos == 0L) startNanos = frameTimeNanos
        val t = (frameTimeNanos - startNanos) / 1e9f
        val st = state()
        applySkeleton(t, st)
        applyExpression(t, st)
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
        // 50 mm obyektiv (35 mm kadr, 24 mm balandlik): vertikal ko'rish burchagi ~27°,
        // shuning uchun yuz "pastdan" ko'ringandek buzilmaydi. VIEW_HEIGHT = 2·d·tan(fov/2)·0.95.
        private const val FOCAL_LENGTH_MM = 50f
        private const val VIEW_HEIGHT = 2f * CAMERA_DISTANCE * (12f / FOCAL_LENGTH_MM) * 0.95f

        init {
            Utils.init()
        }
    }
}

/**
 * Native (Filament) chizish xatosi ilovani yopadi va uni Kotlin'da ushlab bo'lmaydi. Shuning uchun:
 * chizish boshlanganda belgi qo'yiladi; keyingi ishga tushishda Android "native xato bilan yopildi"
 * desa va belgi turgan bo'lsa, native avatar o'chiriladi va 2D ko'rsatiladi.
 */
object NativeAvatarGuard {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("mirjalol_native_avatar", android.content.Context.MODE_PRIVATE)
    fun started(ctx: android.content.Context) = prefs(ctx).edit().putBoolean("active", true).commit()
    fun stopped(ctx: android.content.Context) = prefs(ctx).edit().putBoolean("active", false).apply()
    fun disabled(ctx: android.content.Context) = prefs(ctx).getBoolean("disabled", false)
    fun reset(ctx: android.content.Context) = prefs(ctx).edit().clear().apply()

    /** CrashLog chaqiradi: oldingi jarayon native xato bilan yopilgan bo'lsa. */
    fun onNativeCrash(ctx: android.content.Context) {
        val p = prefs(ctx)
        if (p.getBoolean("active", false)) p.edit().putBoolean("disabled", true).putBoolean("active", false).commit()
    }
}
