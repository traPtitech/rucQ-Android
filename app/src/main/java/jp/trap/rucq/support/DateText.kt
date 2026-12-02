package jp.trap.rucq.support

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object DateText {
    val jst: ZoneId = ZoneId.of("Asia/Tokyo")

    /** "yyyy-MM-dd" を JST の 0 時として読む。読めなければ遠い過去。 */
    fun jstDate(s: String): Instant {
        val parts = s.split("-").mapNotNull { it.toIntOrNull() }
        if (parts.size != 3) return Instant.MIN
        return runCatching { LocalDate.of(parts[0], parts[1], parts[2]).atStartOfDay(jst).toInstant() }.getOrDefault(Instant.MIN)
    }

    private fun z(d: Instant): ZonedDateTime = d.atZone(jst)

    fun timeNoPad(d: Instant): String = z(d).let { "${it.hour}:%02d".format(it.minute) }

    fun time(d: Instant): String = z(d).let { "%02d:%02d".format(it.hour, it.minute) }

    fun dayNoPad(d: Instant): String = z(d).let { "${it.monthValue}/%02d".format(it.dayOfMonth) }

    fun day(d: Instant): String = z(d).let { "%02d/%02d".format(it.monthValue, it.dayOfMonth) }

    fun monthDayNoPad(d: Instant): String = z(d).let { "${it.monthValue}/${it.dayOfMonth}" }

    fun weekday(d: Instant): String = listOf("日", "月", "火", "水", "木", "金", "土")[z(d).dayOfWeek.value % 7]

    fun historyStamp(d: Instant): String = z(d).let { "${it.monthValue}/${it.dayOfMonth} ${time(d)}" }

    fun displayDate(d: Instant, now: Instant = Instant.now()): String {
        val t = time(d)
        val day = z(d).toLocalDate()
        val today = z(now).toLocalDate()
        if (day == today) return "今日 $t"
        if (day == today.minusDays(1)) return "昨日 $t"
        if (day.year == today.year) return "${day(d)} $t"
        return "${day.year}/${day(d)} $t"
    }

    private val isoFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")

    fun isoJST(d: Instant): String = z(d).format(isoFormatter)

    fun startOfDayJST(d: Instant): Instant = z(d).toLocalDate().atStartOfDay(jst).toInstant()

    fun addDaysJST(d: Instant, days: Long): Instant = z(d).plusDays(days).toInstant()

    fun daysBetweenJST(a: Instant, b: Instant): Int =
        ChronoUnit.DAYS.between(z(a).toLocalDate(), z(b).toLocalDate()).toInt()
}
