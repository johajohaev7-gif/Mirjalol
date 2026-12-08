package uz.mirjalol.app.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class UzbekForTurkishVoiceTest {
    @Test fun convertsUzbekLettersForTurkishVoice() {
        assertEquals("Şahar çiroyli, ğoya yahşi, kitob o'kidim".replace("o'", "o"),
            UzbekForTurkishVoice.convert("Shahar chiroyli, g'oya yaxshi, kitob o'qidim"))
        assertEquals("Cavob koşildi", UzbekForTurkishVoice.convert("Javob qo‘shildi"))
    }
}
