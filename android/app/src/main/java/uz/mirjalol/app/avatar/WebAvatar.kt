package uz.mirjalol.app.avatar

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import uz.mirjalol.core.AssistantState
import java.io.File

/** Model manbai: ilova ichidagi avatarlar yoki foydalanuvchi tanlagan .glb fayl. */
sealed interface AvatarSource {
    /** Avaturn'da yaratilgan, foydalanuvchiga o'xshash realistik avatar (standart). */
    data object Personal : AvatarSource

    /** Koddan yasalgan futuristik avatar (assets/avatar/build_avatar.py). Lab harakati bor. */
    data object Futuristic : AvatarSource

    data class UserFile(val file: File, val stamp: Long = file.lastModified()) : AvatarSource
}

private const val HOST = "https://appassets.androidplatform.net"

private fun AvatarSource.url(): String = when (this) {
    AvatarSource.Personal -> "$HOST/assets/avatar/personal.glb"
    AvatarSource.Futuristic -> "$HOST/assets/avatar/mirjalol.glb"
    is AvatarSource.UserFile -> "$HOST/user/${file.name}?v=$stamp"
}

/**
 * 3D avatar WebView (three.js) orqali chiziladi. WebView'ning grafika qismi alohida jarayonda
 * ishlaydi: u yerda xato yoki xotira yetishmasligi bo'lsa ham ilova yopilmaydi, faqat 2D avatarga
 * o'tiladi ([onError]). Avvalgi native (Filament) usul ba'zi telefonlarda ilovani yopib yuborardi.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAvatar(
    source: AvatarSource,
    state: AssistantState,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnError by rememberUpdatedState(onError)
    key(source) {
        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                val main = Handler(Looper.getMainLooper())
                val loader = WebViewAssetLoader.Builder()
                    .addPathHandler("/assets/", AssetHandler(ctx))
                    .addPathHandler("/user/", UserFileHandler(File(ctx.filesDir, "avatar")))
                    .build()
                var loaded = false
                val errors = StringBuilder()
                fun fail(msg: String) {
                    if (loaded) return
                    loaded = true
                    val full = if (errors.isEmpty()) msg else "$msg | $errors"
                    AvatarDiagnostics.save(ctx, full)
                    currentOnError(full)
                }
                // 20 soniyada yuklanmasa, bo'sh joy o'rniga 2D avatar.
                val timeout = Runnable { fail("3D avatar 20 soniyada yuklanmadi") }
                main.postDelayed(timeout, 20_000)
                WebView(ctx).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    addJavascriptInterface(object {
                        @JavascriptInterface fun onLoaded() { main.post { loaded = true; AvatarDiagnostics.save(ctx, null) } }
                        @JavascriptInterface fun onError(msg: String) { main.post { fail(msg) } }
                    }, "MirjalolAvatar")
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                            if (m.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR && errors.length < 600) {
                                errors.append(m.message().take(200)).append("; ")
                            }
                            return true
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                            loader.shouldInterceptRequest(request.url)

                        // Faqat o'z sahifamiz: boshqa manzillarga o'tilmaydi.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            // true: ilova yopilmaydi. WebView endi ishlatilmaydi, 2D avatarga o'tamiz.
                            main.post { loaded = false; fail("3D chizish jarayoni to'xtadi") }
                            return true
                        }
                    }
                    val model = android.net.Uri.encode(source.url())
                    tag = timeout
                    loadUrl("$HOST/assets/avatar/web/avatar.html?model=$model&state=${state.name}")
                }
            },
            update = { wv -> wv.evaluateJavascript("window.setAvatarState&&setAvatarState('${state.name}')", null) },
            onRelease = { wv ->
                (wv.tag as? Runnable)?.let { wv.handler?.removeCallbacks(it); Handler(Looper.getMainLooper()).removeCallbacks(it) }
                wv.destroy()
            },
        )
    }
}

private fun mimeOf(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
    "html" -> "text/html"
    "js", "mjs" -> "text/javascript"
    "json" -> "application/json"
    "glb" -> "model/gltf-binary"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    "txt" -> "text/plain"
    else -> "application/octet-stream"
}

/** Ilova ichidagi fayllar, MIME turi aniq ko'rsatiladi (ES modullar uchun shart). */
private class AssetHandler(private val ctx: android.content.Context) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        if (path.contains("..")) return null
        return runCatching { WebResourceResponse(mimeOf(path), "utf-8", ctx.assets.open(path)) }.getOrNull()
    }
}

/** Foydalanuvchi tanlagan .glb (faqat ilovaning avatar papkasidan). */
private class UserFileHandler(private val dir: File) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val f = File(dir, path.substringBefore('?'))
        if (!f.canonicalPath.startsWith(dir.canonicalPath + File.separator) || !f.isFile) return null
        return WebResourceResponse(mimeOf(f.name), null, f.inputStream())
    }
}

/** Oxirgi 3D xatosi: Sozlamalarda ko'rsatiladi, foydalanuvchi nusxalab yuborishi mumkin. */
object AvatarDiagnostics {
    private fun prefs(ctx: android.content.Context) = ctx.getSharedPreferences("mirjalol_avatar_diag", android.content.Context.MODE_PRIVATE)
    fun save(ctx: android.content.Context, error: String?) {
        prefs(ctx).edit().apply { if (error == null) remove("error") else putString("error", error.take(1000)) }.apply()
    }
    fun read(ctx: android.content.Context): String? = prefs(ctx).getString("error", null)
}
