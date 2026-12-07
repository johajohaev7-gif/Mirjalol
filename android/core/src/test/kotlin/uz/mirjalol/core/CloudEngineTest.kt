package uz.mirjalol.core

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class CloudEngineTest {
    private class FakeApi(var fail: ApiException? = null) : AssistantApi {
        val seenIds = mutableListOf<Long?>()
        override suspend fun chat(message: String, conversationId: Long?): ApiReply {
            seenIds += conversationId
            fail?.let { throw it }
            return ApiReply(42, "AI: $message", "claude-opus-5-5")
        }
    }

    private val offline = OfflineCommandEngine { LocalDateTime.of(2026, 12, 7, 9, 30) }

    @Test fun cloudKeepsConversationId() = runTest {
        val api = FakeApi()
        val e = CloudAssistantEngine(api)
        e.reply("a", emptyList())
        e.reply("b", emptyList())
        assertEquals(listOf(null, 42L), api.seenIds)
        e.resetConversation()
        e.reply("c", emptyList())
        assertNull(api.seenIds.last())
    }

    @Test fun usesCloudWhenAvailable() = runTest {
        val r = FallbackAssistantEngine(CloudAssistantEngine(FakeApi()), offline).reply("salom", emptyList())
        assertEquals("AI: salom", r.text)
        assertEquals(ReplySource.CLOUD_AI, r.source)
    }

    @Test fun fallsBackToOfflineWhenNoNetwork() = runTest {
        val e = FallbackAssistantEngine(CloudAssistantEngine(FakeApi(ApiException("timeout"))), offline)
        val r = e.reply("soat nechi", emptyList())
        assertEquals(ReplySource.OFFLINE_RULES, r.source)
        assertTrue(r.text.contains("09:30"))
    }

    @Test fun serverErrorIsShownNotHidden() = runTest {
        val e = FallbackAssistantEngine(CloudAssistantEngine(FakeApi(ApiException("Token noto'g'ri", 401))), offline)
        val r = e.reply("salom", emptyList())
        assertTrue(r.text.startsWith("Server xatosi"))
    }

    @Test fun noServerConfiguredMeansOffline() = runTest {
        val r = FallbackAssistantEngine(null, offline).reply("soat", emptyList())
        assertEquals(ReplySource.OFFLINE_RULES, r.source)
    }

    @Test fun cloudStreamsAccumulatedText() = runTest {
        val api = object : AssistantApi {
            override suspend fun chat(message: String, conversationId: Long?) = error("stream kerak")
            override suspend fun chatStream(message: String, conversationId: Long?, onDelta: (String) -> Unit): ApiReply {
                onDelta("Sa"); onDelta("lom")
                return ApiReply(7, "Salom", "m")
            }
        }
        val parts = mutableListOf<String>()
        val r = FallbackAssistantEngine(CloudAssistantEngine(api), offline).replyStreaming("x", emptyList()) { parts += it }
        assertEquals(listOf("Sa", "Salom"), parts)
        assertEquals("Salom", r.text)
    }
}
