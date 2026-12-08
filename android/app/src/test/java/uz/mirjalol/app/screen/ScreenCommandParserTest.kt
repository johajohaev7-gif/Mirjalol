package uz.mirjalol.app.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenCommandParserTest {
    private fun p(t: String) = ScreenCommandParser.parse(t)

    @Test fun telegramSend() {
        assertEquals(ScreenCommand.TelegramSend("Ali", "salom"), p("Telegramga kirib Ali ga salom deb yoz"))
        assertEquals(ScreenCommand.TelegramSend("Sardor", "qayerdasan"), p("Telegramda Sardorga qayerdasan deb yoz"))
        assertEquals(ScreenCommand.TelegramSend("onam", "uyga ketyapman"), p("Telegram orqali onamga \"uyga ketyapman\" deb jo'nat"))
        assertEquals(ScreenCommand.TelegramSend("Akmal aka", "ertaga uchrashamiz"), p("telegramda Akmal akaga ertaga uchrashamiz deb xabar yubor"))
    }

    @Test fun openApp() {
        assertEquals(ScreenCommand.OpenApp("Telegram"), p("Telegramni och"))
        assertEquals(ScreenCommand.OpenApp("YouTube"), p("YouTube ni och"))
    }

    @Test fun readScreen() {
        assertEquals(ScreenCommand.ReadScreen, p("ekranda nima bor"))
        assertEquals(ScreenCommand.ReadScreen, p("Ekranni o'qi"))
    }

    @Test fun navigation() {
        assertEquals(ScreenCommand.Back, p("orqaga"))
        assertEquals(ScreenCommand.Back, p("Orqaga qayt"))
        assertEquals(ScreenCommand.Home, p("bosh ekranga qayt"))
        assertEquals(ScreenCommand.Scroll(down = true), p("pastga sur"))
        assertEquals(ScreenCommand.Scroll(down = false), p("yuqoriga aylantir"))
        assertEquals(ScreenCommand.Tap("Yuborish"), p("Yuborish tugmasini bos"))
        assertEquals(ScreenCommand.Tap("Obuna bo'lish"), p("Obuna bo'lish ni bos"))
    }

    @Test fun normalChatIsNotACommand() {
        assertNull(p("bugun havo qanday"))
        assertNull(p("salom, qalaysan?"))
    }
}
