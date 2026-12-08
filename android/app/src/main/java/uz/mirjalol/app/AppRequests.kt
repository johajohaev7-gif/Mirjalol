package uz.mirjalol.app

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow

/** Ilovaga tashqaridan (fondagi tinglash xizmatidan) kelgan so'rovlar: qaysi sahifani ochish va nima so'rash. */
object AppRequests {
    data class Req(val route: String, val ask: String? = null, val id: Long = System.nanoTime())

    val pending = MutableStateFlow<Req?>(null)
    /** Ko'z sahifasi ochilganda kamerani o'zi yoqsin. */
    val eyeAuto = MutableStateFlow(false)

    const val EXTRA_ROUTE = "mirjalol.route"
    const val EXTRA_ASK = "mirjalol.ask"

    fun open(route: String, ask: String? = null) {
        if (route == uz.mirjalol.app.navigation.Routes.EYE) eyeAuto.value = true
        pending.value = Req(route, ask)
    }

    fun handle(intent: Intent?) {
        val route = intent?.getStringExtra(EXTRA_ROUTE) ?: return
        open(route, intent.getStringExtra(EXTRA_ASK))
        intent.removeExtra(EXTRA_ROUTE)
    }
}
