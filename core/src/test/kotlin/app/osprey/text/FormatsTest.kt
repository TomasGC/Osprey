package app.osprey.text

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatsTest {

    private val english = Formats(Texts.load(Language.ENGLISH))
    private val french = Formats(Texts.load(Language.FRENCH))

    @Test
    fun `bytes and kilobytes are whole numbers`() {
        assertEquals("0 B", english.size(0))
        assertEquals("1023 B", english.size(1023))
        assertEquals("1 KB", english.size(1024))
        assertEquals("1023 KB", english.size(1023L * 1024 + 1023))
    }

    @Test
    fun `megabytes and gigabytes have one decimal`() {
        assertEquals("1.0 MB", english.size(1024L * 1024))
        assertEquals("1.5 MB", english.size(1536L * 1024))
        assertEquals("2.0 GB", english.size(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun `French writes its own units and decimal comma`() {
        assertEquals("1023 o", french.size(1023))
        assertEquals("1 Ko", french.size(1024))
        assertEquals("1,4 Mo", french.size(1_468_006))
        assertEquals("2,0 Go", french.size(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun `a date has the day first and the month abbreviated in the language`() {
        val date = LocalDateTime.of(2019, 4, 12, 10, 15)
        assertEquals("12 Apr 2019 10:15", english.dateTime(date))
        assertEquals("12 avr. 2019 10:15", french.dateTime(date))
    }

    @Test
    fun `a date alone has no time`() {
        val date = LocalDateTime.of(2019, 4, 12, 10, 15)
        assertEquals("12 Apr 2019", english.date(date.toLocalDate()))
        assertEquals("12 avr. 2019", french.date(date.toLocalDate()))
    }

    @Test
    fun `an instant is shown in the zone it is given, not the machine's`() {
        val at = Instant.parse("2019-04-12T23:30:00Z")
        assertEquals("12 Apr 2019 23:30", english.dateTime(at, ZoneId.of("UTC")))
        assertEquals("13 avr. 2019 01:30", french.dateTime(at, ZoneId.of("Europe/Paris")))
    }

    @Test
    fun `a moment with seconds uses the language and the zone it is given, on a 24-hour clock`() {
        val at = Instant.parse("2019-04-12T13:05:09Z")
        assertEquals("12 Apr 2019 13:05:09", english.dateTimeSeconds(at, ZoneId.of("UTC")))
        assertEquals("12 avr. 2019 15:05:09", french.dateTimeSeconds(at, ZoneId.of("Europe/Paris")))
    }

    @Test
    fun `a duration under a second says so`() {
        assertEquals("under 1 s", english.duration(0))
        assertEquals("moins d'1 s", french.duration(0))
    }

    @Test
    fun `a duration shows seconds, then minutes with seconds, then hours with minutes`() {
        assertEquals("59 s", english.duration(59))
        assertEquals("1 min 5 s", english.duration(65))
        assertEquals("2 min", english.duration(120))
        assertEquals("1 h 1 min", english.duration(3660))
        assertEquals("2 h", english.duration(7200))
    }
}
