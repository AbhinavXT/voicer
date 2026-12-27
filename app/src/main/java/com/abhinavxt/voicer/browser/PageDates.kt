package com.abhinavxt.voicer.browser

import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt.Type
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.time.temporal.IsoFields
import java.util.Locale

/** Dates and times the way HTML forms write them. */
internal object PageDates {
    private val WEEK = Regex("""(\d{4})-W(\d{2})""")

    /** The first day of what [value] says; null if it says nothing. [type] is one of Gecko's. */
    fun date(value: String?, type: Int): LocalDate? = value?.takeIf { it.isNotBlank() }?.let {
        runCatching {
            when (type) {
                Type.MONTH -> YearMonth.parse(it).atDay(1)
                Type.WEEK -> {
                    val (year, week) = WEEK.matchEntire(it)!!.destructured
                    // The fourth of January is always in the first week.
                    LocalDate.of(year.toInt(), 1, 4).with(ChronoField.DAY_OF_WEEK, 1).plusWeeks(week.toLong() - 1)
                }
                else -> LocalDate.parse(it.substringBefore('T'))
            }
        }.getOrNull()
    }

    fun time(value: String?): LocalTime? = value?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

    fun format(date: LocalDate, type: Int): String = when (type) {
        Type.MONTH -> YearMonth.from(date).toString()
        Type.WEEK -> String.format(
            Locale.ROOT, "%04d-W%02d", date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
        )
        else -> date.toString()
    }

    fun format(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
}
