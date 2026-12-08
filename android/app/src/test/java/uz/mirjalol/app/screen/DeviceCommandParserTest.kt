package uz.mirjalol.app.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceCommandParserTest {
    private fun p(t: String) = DeviceCommandParser.parse(t)

    @Test fun basics() {
        assertEquals(DeviceCommand.Time, p("Soat necha?"))
        assertEquals(DeviceCommand.Date, p("bugun nechanchi"))
        assertEquals(DeviceCommand.Battery, p("batareya necha foiz"))
        assertEquals(DeviceCommand.Torch(true), p("fonarni yoq"))
        assertEquals(DeviceCommand.Torch(false), p("Fonarni o'chir"))
        assertEquals(DeviceCommand.Volume(1), p("ovozni baland qil"))
        assertEquals(DeviceCommand.Volume(-1), p("ovozni pasaytir"))
        assertEquals(DeviceCommand.Volume(0), p("ovozni o'chir"))
        assertEquals(DeviceCommand.Help, p("nima qila olasan?"))
        assertEquals(DeviceCommand.Look, p("nima ko'ryapsan"))
    }

    @Test fun timersAndAlarms() {
        assertEquals(DeviceCommand.Timer(300), p("5 daqiqaga taymer qo'y"))
        assertEquals(DeviceCommand.Timer(30), p("taymer 30 soniya"))
        assertEquals(DeviceCommand.Alarm(7, 0), p("ertalab 7 ga budilnik qo'y"))
        assertEquals(DeviceCommand.Alarm(19, 30), p("kechqurun 7:30 ga budilnik"))
    }

    @Test fun searchAndMedia() {
        assertEquals(DeviceCommand.YoutubeSearch("o'zbek musiqa"), p("YouTube'da o'zbek musiqa ni qidir"))
        assertEquals(DeviceCommand.WebSearch("ob-havo"), p("Google'da ob-havo ni qidir"))
        assertEquals(DeviceCommand.Media("pause"), p("musiqani to'xtat"))
        assertEquals(DeviceCommand.Media("next"), p("keyingi qo'shiq"))
        assertEquals(DeviceCommand.Screenshot, p("skrinshot ol"))
        assertEquals(DeviceCommand.Dial("+998901234567"), p("+998 90 123 45 67 ga qo'ng'iroq qil"))
        assertEquals(DeviceCommand.SettingsPage("wifi"), p("wifi sozlamalari"))
    }

    @Test fun chatIsNotACommand() {
        assertNull(p("menga she'r yozib ber"))
        assertNull(p("salom qalaysan"))
    }
}
