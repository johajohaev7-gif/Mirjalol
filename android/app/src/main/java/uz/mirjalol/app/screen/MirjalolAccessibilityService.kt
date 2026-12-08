package uz.mirjalol.app.screen

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Ekranni ko'rish va boshqarish. Faqat foydalanuvchi Android Sozlamalari → Maxsus imkoniyatlar
 * bo'limida o'zi yoqqanda ishlaydi va istalgan payt o'chiriladi.
 * - Boshqa ilovalar ekranidagi matnni o'qiydi (telefon ichida, hech qayerga yuborilmaydi).
 * - Bosish, matn yozish, orqaga qaytish.
 * - Xabar yuborishdan oldin ekranda "Yuborish / Bekor qilish" so'raladi: tasdiqsiz yuborilmaydi.
 */
class MirjalolAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var overlay: LinearLayout? = null
    private var lastRead = 0L

    override fun onServiceConnected() {
        instance = this
        running.value = true
    }

    override fun onDestroy() {
        removeOverlay()
        if (instance === this) { instance = null; running.value = false }
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return
        val now = System.currentTimeMillis()
        val stateChanged = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        // Matn o'zgarishlari juda tez-tez keladi: soniyasiga ko'pi bilan bir marta o'qiymiz.
        if (stateChanged || (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && now - lastRead > 1000)) {
            lastRead = now
            // Mirjalol ochilganda ham "oxirgi ko'rilgan ekran" ni bilish uchun.
            rootInActiveWindow?.let { root -> if (root.packageName?.toString() == pkg) lastScreen = ScreenText.from(root, pkg) }
        }
    }

    fun root(): AccessibilityNodeInfo? = rootInActiveWindow

    fun currentPackage(): String? = rootInActiveWindow?.packageName?.toString()

    /** Ekranning hozirgi matni (Mirjalol o'zi bo'lmasa). */
    fun readScreen(): ScreenText? = rootInActiveWindow?.let { r ->
        val pkg = r.packageName?.toString().orEmpty()
        if (pkg == packageName) lastScreen else ScreenText.from(r, pkg).also { lastScreen = it }
    }

    fun back() = performGlobalAction(GLOBAL_ACTION_BACK)

    /** Tasdiq oynasi: foydalanuvchi "Yuborish" ni bossa [onYes], aks holda [onNo]. */
    fun confirm(question: String, onYes: () -> Unit, onNo: () -> Unit) = main.post {
        removeOverlay()
        var answered = false
        fun answer(yes: Boolean) {
            if (answered) return
            answered = true
            removeOverlay()
            if (yes) onYes() else onNo()
        }
        // 60 soniyada javob bo'lmasa, yuborilmaydi.
        main.postDelayed({ answer(false) }, 60_000)
        val wm = getSystemService(WindowManager::class.java)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xEE121838.toInt())
            setPadding(40, 32, 40, 32)
            addView(TextView(context).apply { text = question; setTextColor(0xFFE8EAF6.toInt()); textSize = 17f })
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(Button(context).apply { text = "Yuborish"; setOnClickListener { answer(true) } })
            row.addView(Button(context).apply { text = "Bekor qilish"; setOnClickListener { answer(false) } })
            addView(row)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP }
        runCatching { wm.addView(box, lp); overlay = box }.onFailure { answer(false) }
    }

    private fun removeOverlay() {
        overlay?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) } }
        overlay = null
    }

    companion object {
        @Volatile var instance: MirjalolAccessibilityService? = null
            private set
        /** Sozlamalarda "yoqilgan/yoqilmagan" ni ko'rsatish uchun. */
        val running = kotlinx.coroutines.flow.MutableStateFlow(false)
        @Volatile var lastScreen: ScreenText? = null
            private set
    }
}

/** Ekrandagi ko'rinadigan matnlar (AI'ga beriladigan qisqa ko'rinish). */
data class ScreenText(val packageName: String, val lines: List<String>) {
    fun asPrompt(max: Int = 2500): String = buildString {
        append("Ilova: ").append(packageName).append('\n')
        for (l in lines) { if (length + l.length > max) break; append("- ").append(l).append('\n') }
    }

    companion object {
        fun from(root: AccessibilityNodeInfo, pkg: String): ScreenText {
            val out = mutableListOf<String>()
            fun walk(n: AccessibilityNodeInfo?, depth: Int) {
                if (n == null || depth > 40 || out.size > 200) return
                val t = (n.text ?: n.contentDescription)?.toString()?.trim()
                if (!t.isNullOrEmpty() && n.isVisibleToUser && out.lastOrNull() != t) out += t.take(300)
                for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
            }
            walk(root, 0)
            return ScreenText(pkg, out)
        }
    }
}
