package uz.mirjalol.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class OfflineCommandEngineTest {
    // 2026-12-07 dushanba
    private val engine = OfflineCommandEngine { LocalDateTime.of(2026, 12, 7, 21, 5) }

    @Test fun timeCommand() = assertEquals("Hozir soat 21:05.", engine.answer("Soat nechi?"))

    @Test fun dateCommand() = assertEquals("Bugun 07.12.2026, dushanba.", engine.answer("bugun sana qanday"))

    @Test fun greetingMentionsOfflineMode() = assertTrue(engine.answer("Salom").contains("offline"))

    @Test fun unknownQuestionIsHonest() {
        val a = engine.answer("Bitcoin narxi qancha bo'ladi?")
        assertTrue(a.contains("hozir ulanmagan"))
    }

    // Regressiya: "nechi" ichidagi "hi" salomlashish deb tushunilmasligi kerak.
    @Test fun substringDoesNotTriggerGreeting() = assertEquals("Hozir soat 21:05.", engine.answer("soat nechi"))

    @Test fun russianTime() = assertEquals("Hozir soat 21:05.", engine.answer("Сколько время?"))

    @Test fun blankInput() = assertEquals("Savol yoki buyruq yozing.", engine.answer("   "))

    @Test fun modulesListPlannedStages() {
        val a = engine.answer("modullar")
        assertTrue(a.contains("Trading (7-bosqich)"))
        assertTrue(a.contains("Matnli muloqot"))
    }
}
