package uz.mirjalol.core

import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatSessionTest {
    private class FakeEngine(val answer: String = "ok", val fail: Boolean = false) : AssistantEngine {
        override suspend fun reply(userText: String, history: List<ChatMessage>): AssistantReply {
            if (fail) error("tarmoq yo'q")
            return AssistantReply(answer, ReplySource.OFFLINE_RULES)
        }
    }

    @Test fun sendAddsUserAndAssistantMessages() = runTest {
        val s = ChatSession(FakeEngine("javob"), now = { 0L })
        s.send("  salom ")
        val m = s.state.value.messages
        assertEquals(2, m.size)
        assertEquals("salom", m[0].text)
        assertEquals(ChatMessage.Author.ASSISTANT, m[1].author)
        assertEquals("javob", m[1].text)
        assertEquals(AssistantState.IDLE, s.state.value.assistantState)
    }

    @Test fun avatarSpeaksThenReturnsToIdle() = runTest {
        val s = ChatSession(FakeEngine("javob"), now = { 0L })
        val job = launch { s.send("salom") }
        testScheduler.runCurrent()
        assertEquals(AssistantState.SPEAKING, s.state.value.assistantState)
        job.join()
        assertEquals(AssistantState.IDLE, s.state.value.assistantState)
    }

    @Test fun speakingTimeIsBounded() {
        assertEquals(800L, speakingMillis("ha"))
        assertEquals(6000L, speakingMillis("x".repeat(1000)))
    }

    @Test fun blankMessageIgnored() = runTest {
        val s = ChatSession(FakeEngine())
        s.send("   ")
        assertTrue(s.state.value.messages.isEmpty())
    }

    @Test fun engineErrorShownNotCrashed() = runTest {
        val s = ChatSession(FakeEngine(fail = true))
        s.send("x")
        assertTrue(s.state.value.messages.last().text.startsWith("Xatolik"))
        assertEquals(AssistantState.IDLE, s.state.value.assistantState)
    }

    @Test fun registryHasNoFakeReadyModules() {
        // Faqat telefonda sinalgan va ishlayotgani tasdiqlangan modul "tayyor" bo'la oladi.
        assertEquals(listOf("chat"), ModuleRegistry.all.filter { it.status == ModuleStatus.READY }.map { it.id })
    }

    private class StreamingEngine : AssistantEngine {
        val seen = mutableListOf<List<ChatMessage>>()
        lateinit var session: ChatSession
        override suspend fun reply(userText: String, history: List<ChatMessage>) = error("stream kerak")
        override suspend fun replyStreaming(userText: String, history: List<ChatMessage>, onPartial: (String) -> Unit): AssistantReply {
            onPartial("Sa"); seen += session.state.value.messages
            onPartial("Salom"); seen += session.state.value.messages
            return AssistantReply("Salom!", ReplySource.CLOUD_AI)
        }
    }

    @Test fun streamingUpdatesOneAssistantMessage() = runTest {
        val e = StreamingEngine()
        val s = ChatSession(e, now = { 0L }).also { e.session = it }
        s.send("hi")
        assertEquals(listOf("hi", "Sa"), e.seen[0].map { it.text })
        assertEquals(listOf("hi", "Salom"), e.seen[1].map { it.text })
        assertEquals(listOf("hi", "Salom!"), s.state.value.messages.map { it.text })
    }
}
