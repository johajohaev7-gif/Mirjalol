package uz.mirjalol.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uz.mirjalol.core.ApiException
import uz.mirjalol.core.ApiReply
import uz.mirjalol.core.AssistantApi
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Mirjalol serveriga HTTP mijoz (qo'shimcha kutubxonasiz). */
class HttpAssistantApi(private val config: ServerConfig) : AssistantApi {

    override suspend fun chat(message: String, conversationId: Long?): ApiReply = withContext(Dispatchers.IO) {
        val body = JSONObject().put("message", message)
        if (conversationId != null) body.put("conversation_id", conversationId)
        val json = request("POST", "/v1/chat", body.toString(), readTimeoutMs = 300_000)
        ApiReply(json.getLong("conversation_id"), json.getString("reply"), json.optString("model"))
    }

    /** Javobni so'zma-so'z oladi (server NDJSON oqimi). Eski server bo'lsa oddiy [chat]ga o'tadi. */
    override suspend fun chatStream(message: String, conversationId: Long?, onDelta: (String) -> Unit): ApiReply =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("message", message)
            if (conversationId != null) body.put("conversation_id", conversationId)
            val conn = open("POST", "/v1/chat/stream", readTimeoutMs = 180_000)
            try {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                if (code == 404) return@withContext chat(message, conversationId)
                if (code !in 200..299) {
                    val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val detail = runCatching { JSONObject(text).optString("detail") }.getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                    throw ApiException(detail, code)
                }
                conn.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    for (line in lines) {
                        if (line.isBlank()) continue
                        val j = JSONObject(line)
                        when {
                            j.has("delta") -> onDelta(j.getString("delta"))
                            j.has("error") -> throw ApiException(j.getString("error"), j.optInt("status", 502))
                            j.optBoolean("done") -> return@withContext ApiReply(
                                j.getLong("conversation_id"), j.getString("reply"), j.optString("model"),
                            )
                        }
                    }
                }
                throw ApiException("Server javobi uzilib qoldi")
            } catch (e: IOException) {
                throw ApiException(networkReason(e))
            } finally {
                conn.disconnect()
            }
        }

    private fun open(method: String, path: String, readTimeoutMs: Int): HttpURLConnection {
        val conn = try {
            URL(config.baseUrl + path).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw ApiException("Server manzili noto'g'ri: ${config.baseUrl}", 0)
        }
        conn.requestMethod = method
        conn.connectTimeout = 8_000
        conn.readTimeout = readTimeoutMs
        if (config.token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${config.token}")
        conn.setRequestProperty("Accept", "application/json")
        return conn
    }

    /** 6 xonali ulanish kodi bilan qurilma tokenini olish (token qo'lda yozilmaydi). */
    suspend fun pair(code: String, deviceName: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().put("code", code.filter { it.isDigit() }).put("device_name", deviceName)
        request("POST", "/v1/pair", body.toString(), readTimeoutMs = 15_000).getString("token")
    }

    /** Ulanishni tekshirish: server ishlayaptimi va token to'g'rimi. */
    suspend fun health(): String = withContext(Dispatchers.IO) {
        val h = request("GET", "/health", null, readTimeoutMs = 10_000)
        val me = request("GET", "/v1/me", null, readTimeoutMs = 10_000)
        "Ulandi: server ${h.optString("version")}, provayder ${h.optString("provider")}, qurilma \"${me.optString("device")}\""
    }

    private fun request(method: String, path: String, body: String?, readTimeoutMs: Int): JSONObject {
        val conn = try {
            (URL(config.baseUrl + path).openConnection() as HttpURLConnection)
        } catch (e: Exception) {
            throw ApiException("Server manzili noto'g'ri: ${config.baseUrl}", 0)
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = 8_000
            conn.readTimeout = readTimeoutMs
            if (config.token.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer ${config.token}")
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(text).optString("detail") }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: "HTTP $code"
                throw ApiException(detail, code)
            }
            return JSONObject(text)
        } catch (e: IOException) {
            throw ApiException(networkReason(e))
        } finally {
            conn.disconnect()
        }
    }
}

private fun networkReason(e: IOException): String = when (e) {
    is java.net.SocketTimeoutException -> "server vaqtida javob bermadi; kompyuterdagi server oynasini tekshiring"
    is java.net.ConnectException -> "kompyuterdagi server o'chiq yoki telefon boshqa Wi-Fi'da"
    is java.net.UnknownHostException, is java.net.NoRouteToHostException -> "server manzili topilmadi; IP manzilni tekshiring"
    else -> e.javaClass.simpleName
}
