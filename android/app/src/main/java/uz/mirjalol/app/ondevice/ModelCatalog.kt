package uz.mirjalol.app.ondevice

/**
 * Telefonda (internetsiz) ishlaydigan AI modellari. Ikkalasi ham Apache-2.0 litsenziyali,
 * Hugging Face'dagi litert-community'dan bir marta yuklab olinadi va telefonda qoladi.
 * Model APK ichiga qo'yilmaydi (juda katta).
 */
data class LocalModel(
    val id: String,
    val title: String,
    val fileName: String,
    val url: String,
    val approxBytes: Long,
    val note: String,
    /** Rasmni "ko'ra" oladimi (kamera funksiyasi uchun). */
    val vision: Boolean = false,
)

object ModelCatalog {
    val GEMMA_4_E2B = LocalModel(
        id = "gemma-4-e2b",
        title = "Gemma 4 E2B (tavsiya etiladi)",
        fileName = "gemma-4-E2B-it.litertlm",
        url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        approxBytes = 2_583_000_000L,
        note = "~2.6 GB. Ko'p tilli, o'zbekchani kichik modellardan yaxshiroq tushunadi, rasmni ham ko'radi. 8 GB RAM yetarli.",
        vision = true,
    )
    val QWEN3_06B = LocalModel(
        id = "qwen3-0.6b",
        title = "Qwen3 0.6B (kichik, tez)",
        fileName = "Qwen3-0.6B.litertlm",
        url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
        approxBytes = 614_000_000L,
        note = "~0.6 GB. Juda tez, lekin o'zbek tilida zaif va kamerani ko'rmaydi.",
    )
    val all = listOf(GEMMA_4_E2B, QWEN3_06B)
    fun byId(id: String?) = all.firstOrNull { it.id == id }
}
