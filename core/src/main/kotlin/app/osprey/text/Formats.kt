package app.osprey.text

import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val UNIT = 1024L
private const val SECONDS_IN_MINUTE = 60L
private const val SECONDS_IN_HOUR = 3600L
private const val DATE_PATTERN = "d MMM yyyy"
private const val DATE_TIME_PATTERN = "d MMM yyyy HH:mm"
private const val DATE_TIME_SECONDS_PATTERN = "d MMM yyyy HH:mm:ss"
private const val PART_SEPARATOR = " "

/**
 * Sizes, dates and durations written for one language. The language's own locale is always passed explicitly:
 * nothing here reads the machine's locale or time zone, so a test gives the same text on any computer.
 */
class Formats(private val texts: Texts) {

    private val locale = texts.language.locale
    private val date = DateTimeFormatter.ofPattern(DATE_PATTERN, locale)
    private val dateTime = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN, locale)
    private val dateTimeSeconds = DateTimeFormatter.ofPattern(DATE_TIME_SECONDS_PATTERN, locale)
    private val decimal = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
        roundingMode = RoundingMode.HALF_UP
    }

    /** A file size: whole bytes or kilobytes, then megabytes and gigabytes with one decimal. */
    fun size(bytes: Long): String = when {
        bytes < UNIT -> texts.get("size.bytes", bytes)
        bytes < UNIT * UNIT -> texts.get("size.kilobytes", bytes / UNIT)
        bytes < UNIT * UNIT * UNIT -> texts.get("size.megabytes", decimal.format(bytes.toDouble() / (UNIT * UNIT)))
        else -> texts.get("size.gigabytes", decimal.format(bytes.toDouble() / (UNIT * UNIT * UNIT)))
    }

    fun date(day: LocalDate): String = date.format(day)

    fun dateTime(moment: LocalDateTime): String = dateTime.format(moment)

    /** [moment] as it reads on the wall clock of [zone]. */
    fun dateTime(moment: Instant, zone: ZoneId): String = dateTime.format(moment.atZone(zone))

    /** [moment] as it reads on the wall clock of [zone], down to the second: when a run began. */
    fun dateTimeSeconds(moment: Instant, zone: ZoneId): String = dateTimeSeconds.format(moment.atZone(zone))

    /** How long something took: seconds, minutes with seconds, or hours with minutes. */
    fun duration(seconds: Long): String = when {
        seconds < 1 -> texts.get("duration.under")
        seconds < SECONDS_IN_MINUTE -> texts.get("duration.seconds", seconds)
        seconds < SECONDS_IN_HOUR ->
            parts("duration.minutes" to seconds / SECONDS_IN_MINUTE, "duration.seconds" to seconds % SECONDS_IN_MINUTE)
        else -> parts(
            "duration.hours" to seconds / SECONDS_IN_HOUR,
            "duration.minutes" to seconds % SECONDS_IN_HOUR / SECONDS_IN_MINUTE,
        )
    }

    private fun parts(vararg parts: Pair<String, Long>): String =
        parts.filter { it.second > 0 }.joinToString(PART_SEPARATOR) { texts.get(it.first, it.second) }
}
