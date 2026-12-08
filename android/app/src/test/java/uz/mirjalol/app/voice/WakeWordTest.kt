package uz.mirjalol.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WakeWordTest {
    @Test fun extracts() {
        assertEquals("fonarni yoq", WakeWord.extract("Mirjalol, fonarni yoq"))
        assertEquals("soat necha", WakeWord.extract("hey mirjalol soat necha"))
        assertEquals("", WakeWord.extract("Mirjalol"))
        assertNull(WakeWord.extract("salom qalaysan"))
    }
}
