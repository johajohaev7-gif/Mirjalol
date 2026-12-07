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
                    .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                    .addPathHandler("/user/", WebViewAssetLoader.InternalStoragePathHandler(ctx, File(ctx.filesDir, "avatar")))
                    .build()
                WebView(ctx).apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    addJavascriptInterface(object {
                        @JavascriptInterface fun onLoaded() = Unit
                        @JavascriptInterface fun onError(msg: String) { main.post { currentOnError(msg) } }
                    }, "MirjalolAvatar")
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                            loader.shouldInterceptRequest(request.url)

                        // Faqat o'z sahifamiz: boshqa manzillarga o'tilmaydi.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            // true: ilova yopilmaydi. WebView endi ishlatilmaydi, 2D avatarga o'tamiz.
                            main.post { currentOnError("3D chizish jarayoni to'xtadi") }
                            return true
                        }
                    }
                    val model = android.net.Uri.encode(source.url())
                    loadUrl("$HOST/assets/avatar/web/avatar.html?model=$model&state=${state.name}")
                }
            },
            update = { wv -> wv.evaluateJavascript("window.setAvatarState&&setAvatarState('${state.name}')", null) },
            onRelease = { wv -> wv.destroy() },
        )
    }
}
