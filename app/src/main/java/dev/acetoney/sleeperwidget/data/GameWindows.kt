package dev.acetoney.sleeperwidget.data

import android.content.Context
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * When games can be on. NFL times are Eastern, so windows are worked out in Eastern time.
 * A game day's window runs 9:00 a.m. (early international games) to 1:00 a.m. the next day.
 */
object GameWindows {
    private val ET: ZoneId = ZoneId.of("America/New_York")
    private const val FILE = "game_dates.txt"

    fun saveGameDates(ctx: Context, dates: List<String>) {
        if (dates.isEmpty()) return
        runCatching { File(ctx.filesDir, FILE).writeText(dates.distinct().sorted().joinToString("\n")) }
    }

    fun isActive(ctx: Context, now: ZonedDateTime = ZonedDateTime.now(ET)): Boolean {
        val t = now.withZoneSameInstant(ET)
        val today = t.toLocalDate()
        val hour = t.hour
        val gameDays = loadGameDates(ctx)
        fun isGameDay(d: LocalDate) = gameDays?.contains(d.toString()) ?: fallbackGameDay(d)
        return (isGameDay(today) && hour >= 9) || (isGameDay(today.minusDays(1)) && hour < 1)
    }

    private fun loadGameDates(ctx: Context): Set<String>? = runCatching {
        val f = File(ctx.filesDir, FILE)
        if (!f.exists()) null else f.readLines().filter { it.isNotBlank() }.toSet()
    }.getOrNull()

    /** Used until the schedule has been downloaded once. */
    private fun fallbackGameDay(d: LocalDate): Boolean = when (d.dayOfWeek) {
        DayOfWeek.THURSDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY -> true
        DayOfWeek.SATURDAY -> d.month == Month.DECEMBER || d.month == Month.JANUARY
        else -> false
    }
}
