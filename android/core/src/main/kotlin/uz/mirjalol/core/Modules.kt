package uz.mirjalol.core

/** Modul holati. Tayyor bo'lmagan modul hech qachon tayyor deb ko'rsatilmaydi. */
enum class ModuleStatus { READY, PARTIAL, PLANNED }

data class AssistantModule(
    val id: String,
    val title: String,
    val description: String,
    val stage: Int,
    val status: ModuleStatus,
)

object ModuleRegistry {
    val all: List<AssistantModule> = listOf(
        AssistantModule("chat", "Matnli muloqot", "Telefondagi AI (internetsiz) yoki kompyuter serveri bilan suhbat", 2, ModuleStatus.READY),
        AssistantModule("voice", "Ovozli yordamchi", "Mikrofon bilan gapirish va javobni ovoz chiqarib o'qish (telefon xizmatlari)", 3, ModuleStatus.PARTIAL),
        AssistantModule("avatar", "3D avatar", "Animatsiyali avatar, lab sinxroni", 4, ModuleStatus.PLANNED),
        AssistantModule("offline", "Offline rejim", "Mahalliy baza, oddiy buyruqlar, sinxron navbati", 5, ModuleStatus.PARTIAL),
        AssistantModule("vision", "Ko'z (kamera)", "Kamera orqali ko'rish: telefondagi AI rasmni tasvirlaydi va savolga javob beradi", 6, ModuleStatus.PARTIAL),
        AssistantModule("screen", "Ekranni boshqarish", "Ilovalarni ochish, ekranni o'qish, Telegram'da xabar yozish (yuborishdan oldin tasdiq so'raydi)", 6, ModuleStatus.PARTIAL),
        AssistantModule("finance", "Moliya", "Daromad, xarajat, budjet, hisobotlar", 7, ModuleStatus.PLANNED),
        AssistantModule("trading", "Trading", "Bozor tahlili, backtest, demo savdo", 7, ModuleStatus.PLANNED),
        AssistantModule("shop", "Shopify va Marketplace", "Mahsulot, buyurtma, ombor, statistika", 8, ModuleStatus.PLANNED),
        AssistantModule("freelance", "Freelance", "Buyurtmalar, mijozlar, takliflar, vaqt hisobi", 8, ModuleStatus.PLANNED),
        AssistantModule("video", "Video montaj", "Kesish, birlashtirish, subtitr, ssenariy", 9, ModuleStatus.PLANNED),
        AssistantModule("gamedev", "O'yin yaratish", "Unity va Godot bilan prototiplar", 9, ModuleStatus.PLANNED),
        AssistantModule("windows", "Windows boshqaruvi", "Dasturlar, fayllar, skriptlar", 10, ModuleStatus.PLANNED),
    )

    fun byId(id: String): AssistantModule? = all.firstOrNull { it.id == id }
}
