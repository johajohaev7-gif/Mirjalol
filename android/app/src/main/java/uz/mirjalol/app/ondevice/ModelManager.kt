package uz.mirjalol.app.ondevice

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File

/** Model faylining holati. */
sealed interface ModelStatus {
    data object NotDownloaded : ModelStatus
    data class Downloading(val bytes: Long, val total: Long) : ModelStatus
    data object Ready : ModelStatus
    data class Failed(val reason: String) : ModelStatus
}

/**
 * Modelni Android DownloadManager orqali yuklab oladi: ilova yopilsa ham yuklash davom etadi,
 * bildirishnomada jarayon ko'rinadi. Fayl ilovaning o'z papkasida (boshqa ilovalar ko'rmaydi,
 * ilova o'chirilsa birga o'chadi).
 */
class ModelManager(private val ctx: Context) {
    private val dm = ctx.getSystemService(DownloadManager::class.java)
    private val prefs = ctx.getSharedPreferences("mirjalol_models", Context.MODE_PRIVATE)
    private val dir: File get() = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "models").apply { mkdirs() }

    fun file(m: LocalModel) = File(dir, m.fileName)

    fun freeBytes(): Long = runCatching { StatFs(dir.path).availableBytes }.getOrDefault(0L)

    fun isReady(m: LocalModel): Boolean {
        val f = file(m)
        return f.isFile && f.length() > m.approxBytes * 9 / 10 && downloadId(m) == null
    }

    private fun downloadId(m: LocalModel): Long? = prefs.getLong("dl_${m.id}", -1L).takeIf { it >= 0 }

    /** @return xato matni yoki null. */
    fun start(m: LocalModel, wifiOnly: Boolean): String? {
        if (downloadId(m) != null) return null
        val need = m.approxBytes + 300_000_000L
        if (freeBytes() < need) return "Telefonda joy yetmaydi: ${need / 1_000_000_000.0} GB kerak"
        file(m).delete()
        val req = DownloadManager.Request(Uri.parse(m.url))
            .setTitle("Mirjalol: ${m.title}")
            .setDescription("Telefonda ishlaydigan AI modeli")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(file(m)))
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)
        val id = dm.enqueue(req)
        prefs.edit().putLong("dl_${m.id}", id).apply()
        return null
    }

    fun cancelOrDelete(m: LocalModel) {
        downloadId(m)?.let { dm.remove(it) }
        prefs.edit().remove("dl_${m.id}").apply()
        file(m).delete()
    }

    fun status(m: LocalModel): ModelStatus {
        val id = downloadId(m) ?: return if (isReady(m)) ModelStatus.Ready else ModelStatus.NotDownloaded
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) {
                prefs.edit().remove("dl_${m.id}").apply()
                return if (isReady(m)) ModelStatus.Ready else ModelStatus.NotDownloaded
            }
            val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: m.approxBytes
            return when (st) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    prefs.edit().remove("dl_${m.id}").apply()
                    if (isReady(m)) ModelStatus.Ready else ModelStatus.Failed("Fayl to'liq yuklanmadi")
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    prefs.edit().remove("dl_${m.id}").apply()
                    ModelStatus.Failed(failReason(reason))
                }
                else -> ModelStatus.Downloading(done, total)
            }
        }
    }

    /** Har soniyada holatni beradi (Sozlamalar ekrani uchun). */
    fun watch(m: LocalModel): Flow<ModelStatus> = flow {
        while (true) {
            emit(status(m))
            delay(1000)
        }
    }.flowOn(Dispatchers.IO)

    private fun failReason(code: Int) = when (code) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Telefonda joy yetmadi"
        DownloadManager.ERROR_HTTP_DATA_ERROR, DownloadManager.ERROR_CANNOT_RESUME -> "Internet uzildi, qayta urinib ko'ring"
        in 400..599 -> "Server xatosi (HTTP $code)"
        else -> "Yuklab bo'lmadi (kod $code)"
    }
}
