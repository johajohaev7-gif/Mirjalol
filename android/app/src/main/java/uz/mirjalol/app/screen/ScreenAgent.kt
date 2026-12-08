package uz.mirjalol.app.screen

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Ekran buyruqlarini bajaradi. Har qadamda nima bo'lganini halol qaytaradi. */
class ScreenAgent(private val ctx: Context) {
    private val service get() = MirjalolAccessibilityService.instance

    fun enabled() = service != null

    fun notEnabledText() =
        "Ekranni boshqarish yoqilmagan. Sozlamalar → Ekranni boshqarish → \"Yoqish\" ni bosing va Mirjalol'ga ruxsat bering."

    /** Ilovani nomi bo'yicha ochadi (masalan "Telegram", "YouTube"). */
    fun openApp(name: String): String {
        val pm = ctx.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launcher, 0)
        val q = name.lowercase().trim()
        val names = listOf(q) + ALIASES[q].orEmpty()
        val hit = names.firstNotNullOfOrNull { n -> apps.firstOrNull { it.loadLabel(pm).toString().lowercase() == n } }
            ?: names.firstNotNullOfOrNull { n -> apps.firstOrNull { it.loadLabel(pm).toString().lowercase().contains(n) } }
            ?: return "\"$name\" ilovasi telefonda topilmadi."
        val intent = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return "\"$name\" ni ochib bo'lmadi."
        ctx.startActivity(intent)
        return "${hit.loadLabel(pm)} ochildi."
    }

    /**
     * Telegram: kontaktni qidiradi, chatni ochadi, xabarni yozadi va yuborishdan oldin tasdiq so'raydi.
     * Telegram interfeysi o'zgarsa yoki boshqa tilda bo'lsa, qaysi qadamda to'xtaganini aytadi.
     */
    suspend fun telegramSend(contact: String, message: String): String {
        val s = service ?: return notEnabledText()
        val pkg = TELEGRAM_PACKAGES.firstOrNull { ctx.packageManager.getLaunchIntentForPackage(it) != null }
            ?: return "Telegram telefonda topilmadi."
        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        if (!waitFor { s.currentPackage() == pkg }) return "Telegram ochilmadi."
        delay(1200)

        // Chat ichida qolgan bo'lsa, asosiy ro'yxatga qaytamiz.
        repeat(3) { if (findSearch(s.root()) == null) { s.back(); delay(700) } }
        val search = findSearch(s.root()) ?: return "Telegram'da qidiruv tugmasi topilmadi (interfeys boshqacha)."
        clickNode(search); delay(900)
        val field = waitNode { findEditable(s.root()) } ?: return "Qidiruv maydoni topilmadi."
        setText(field, contact); delay(1800)

        var result = waitNode { findResult(s.root(), contact) }
        var searchText = contact
        val first = contact.substringBefore(' ')
        if (result == null && first != contact) {
            // "Akmal aka" topilmasa, "Akmal" bilan qayta qidiramiz.
            setText(field, first); searchText = first; delay(1800)
            result = waitNode { findResult(s.root(), first) }
        }
        if (result == null) return "Telegram'da \"$contact\" topilmadi."
        clickNode(result); delay(1500)
        // Qidiruv maydoniga emas, chatning xabar maydoniga yozish uchun.
        val input = waitNode { findEditable(s.root(), exclude = searchText) }
            ?: return "Xabar yozish maydoni topilmadi."
        setText(input, message); delay(500)

        val yes = suspendCancellableCoroutine { cont ->
            s.confirm("$contact ga yuboraymi?\n«$message»", onYes = { cont.resume(true) }, onNo = { cont.resume(false) })
        }
        if (!yes) return "Yuborilmadi: xabar Telegram'da yozilgan holda qoldi."
        delay(300)
        val send = findByDesc(s.root(), SEND_LABELS) ?: return "Yuborish tugmasi topilmadi: xabar yozib qo'yildi, o'zingiz yuboring."
        clickNode(send)
        return "$contact ga yuborildi: «$message»"
    }

    fun readScreen(): ScreenText? = service?.readScreen()

    fun home(): String {
        val s = service ?: return notEnabledText()
        return if (s.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)) "Bosh ekranga qaytdim." else "Bosh ekranga qaytib bo'lmadi."
    }

    suspend fun back(): String {
        val s = service ?: return notEnabledText()
        toLastApp(s)
        return if (s.back()) "Orqaga qaytdim." else "Orqaga qaytib bo'lmadi."
    }

    suspend fun scroll(down: Boolean): String {
        val s = service ?: return notEnabledText()
        toLastApp(s)
        val node = all(s.root()).firstOrNull { it.isScrollable && it.isVisibleToUser }
            ?: return "Bu ekranda suriladigan joy topilmadi."
        val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        return if (node.performAction(action)) (if (down) "Pastga surdim." else "Yuqoriga surdim.") else "Surib bo'lmadi: ekran oxiriga yetgan bo'lishi mumkin."
    }

    suspend fun tap(label: String): String {
        val s = service ?: return notEnabledText()
        toLastApp(s)
        val q = label.lowercase()
        val nodes = all(s.root()).filter { it.isVisibleToUser }
        val hit = nodes.firstOrNull { n -> listOf(n.text, n.contentDescription).any { it?.toString()?.lowercase() == q } }
            ?: nodes.firstOrNull { n -> listOf(n.text, n.contentDescription).any { it?.toString()?.lowercase()?.contains(q) == true } }
            ?: return "Ekranda \"$label\" topilmadi."
        val name = (hit.text ?: hit.contentDescription)?.toString() ?: label
        if (RISKY_WORDS.any { name.lowercase().contains(it) } || s.currentPackage() in BLOCKED_PACKAGES) {
            return "\"$name\" ni bosmayman: bu to'lov yoki xarid bo'lishi mumkin. O'zingiz bosing."
        }
        return if (clickNode(hit)) "\"$name\" bosildi." else "\"$name\" ni bosib bo'lmadi."
    }

    /** Buyruq Mirjalol ichida aytilgan bo'lsa, avval oxirgi ochilgan ilovaga qaytamiz. */
    private suspend fun toLastApp(s: MirjalolAccessibilityService) {
        if (s.currentPackage() != ctx.packageName) return
        val pkg = MirjalolAccessibilityService.lastScreen?.packageName ?: return
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
        ctx.startActivity(intent)
        waitFor(4000) { s.currentPackage() == pkg }
        delay(600)
    }

    // --- yordamchilar ---
    private suspend fun waitFor(timeoutMs: Long = 6000, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (cond()) return true; delay(250) }
        return false
    }

    private suspend fun waitNode(timeoutMs: Long = 5000, find: () -> AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { find()?.let { return it }; delay(300) }
        return null
    }

    private fun all(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> {
        val out = mutableListOf<AccessibilityNodeInfo>()
        fun walk(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null || d > 50) return
            out += n
            for (i in 0 until n.childCount) walk(n.getChild(i), d + 1)
        }
        walk(root, 0)
        return out
    }

    private fun findByDesc(root: AccessibilityNodeInfo?, labels: List<String>) = all(root).firstOrNull { n ->
        val d = n.contentDescription?.toString()?.lowercase() ?: return@firstOrNull false
        n.isVisibleToUser && labels.any { d == it || d.startsWith(it) }
    }

    private fun findSearch(root: AccessibilityNodeInfo?) = findByDesc(root, SEARCH_LABELS)

    private fun findEditable(root: AccessibilityNodeInfo?, exclude: String? = null) =
        all(root).firstOrNull { it.isEditable && it.isVisibleToUser && (exclude == null || it.text?.toString() != exclude) }

    private fun findResult(root: AccessibilityNodeInfo?, contact: String): AccessibilityNodeInfo? {
        val q = contact.lowercase()
        return all(root).firstOrNull { n ->
            !n.isEditable && n.isVisibleToUser &&
                ((n.text ?: n.contentDescription)?.toString()?.lowercase()?.contains(q) == true)
        }
    }

    private fun clickNode(n: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = n
        while (cur != null) {
            if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            cur = cur.parent
        }
        return false
    }

    private fun setText(n: AccessibilityNodeInfo, text: String): Boolean {
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    companion object {
        val TELEGRAM_PACKAGES = listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram")
        val SEARCH_LABELS = listOf("search", "qidiruv", "qidirish", "поиск", "izlash")
        val ALIASES = mapOf(
            "kalkulyator" to listOf("calculator", "калькулятор"),
            "kamera" to listOf("camera", "камера"),
            "soat" to listOf("clock", "часы"),
            "sozlamalar" to listOf("settings", "настройки"),
            "galereya" to listOf("gallery", "photos", "галерея"),
            "rasmlar" to listOf("gallery", "photos"),
            "kontaktlar" to listOf("contacts", "контакты"),
            "xabarlar" to listOf("messages", "сообщения"),
            "telefon" to listOf("phone", "телефон"),
            "xarita" to listOf("maps", "карты"),
            "brauzer" to listOf("chrome", "browser"),
            "yutub" to listOf("youtube"),
            "telegram" to listOf("telegram"),
        )
        /** Bu so'zli tugmalarni Mirjalol bosmaydi (xavfsizlik: qizil daraja). */
        val RISKY_WORDS = listOf("to'lov", "to‘lov", "to'lash", "sotib ol", "xarid", "buy", "pay", "оплат", "купить", "o'tkazma", "перевод", "transfer")
        val BLOCKED_PACKAGES = setOf("uz.dida.payme", "uz.click.evo", "uz.kapitalbank.android", "uz.paynet.app", "com.google.android.apps.walletnfcrel")
        val SEND_LABELS = listOf("send", "yuborish", "jo'natish", "отправить")
    }
}
