package com.example.lockin.data

import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/** A calendar date stored as an epoch day, independent of time zones and daylight saving. */
data class StudyDate(val year: Int, val month: Int, val day: Int) {
    init {
        require(year in 1..9999 && month in 1..12) { "Nieprawidłowa data." }
        require(day in 1..utcCalendar(year, month, 1).getActualMaximum(Calendar.DAY_OF_MONTH)) { "Nieprawidłowy dzień miesiąca." }
    }

    val epochDay: Long get() = utcCalendar(year, month, day).timeInMillis / MILLIS_PER_DAY
    val daysInMonth: Int get() = utcCalendar(year, month, 1).getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstWeekday: Int get() = (utcCalendar(year, month, 1).get(Calendar.DAY_OF_WEEK) + 5) % 7
    val monthTitle: String get() = "${monthNames[month - 1]} $year"

    fun formatted(): String = String.format(Locale.ROOT, "%02d.%02d.%04d", day, month, year)
    fun firstOfMonth(): StudyDate = copy(day = 1)
    fun plusDays(days: Int): StudyDate = fromEpochDay(epochDay + days)

    fun plusMonths(months: Int): StudyDate {
        val calendar = utcCalendar(year, month, 1).apply { add(Calendar.MONTH, months) }
        require(calendar.get(Calendar.ERA) == GregorianCalendar.AD) { "Nieprawidłowy rok." }
        return StudyDate(
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1,
            minOf(day, calendar.getActualMaximum(Calendar.DAY_OF_MONTH)),
        )
    }

    companion object {
        const val MILLIS_PER_DAY = 86_400_000L
        private val monthNames = listOf(
            "Styczeń", "Luty", "Marzec", "Kwiecień", "Maj", "Czerwiec",
            "Lipiec", "Sierpień", "Wrzesień", "Październik", "Listopad", "Grudzień",
        )

        fun today(): StudyDate {
            val local = Calendar.getInstance()
            return StudyDate(local.get(Calendar.YEAR), local.get(Calendar.MONTH) + 1, local.get(Calendar.DAY_OF_MONTH))
        }

        fun fromEpochDay(epochDay: Long): StudyDate {
            val calendar = utcCalendar(1970, 1, 1).apply {
                timeInMillis = Math.multiplyExact(epochDay, MILLIS_PER_DAY)
            }
            require(calendar.get(Calendar.ERA) == GregorianCalendar.AD) { "Nieprawidłowy rok." }
            return StudyDate(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH))
        }

        private fun utcCalendar(year: Int, month: Int, day: Int): GregorianCalendar =
            GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT).apply {
                gregorianChange = Date(Long.MIN_VALUE)
                isLenient = false
                clear()
                set(year, month - 1, day, 0, 0, 0)
            }
    }
}

fun studyDeadlineLabel(deadline: Long, completed: Boolean, today: Long = StudyDate.today().epochDay): String {
    if (completed) return "Kurs ukończony"
    val remaining = deadline - today
    return when {
        remaining == 0L -> "Termin dzisiaj"
        remaining == 1L -> "Termin jutro"
        remaining > 1L -> "Do terminu: $remaining dni"
        remaining == -1L -> "Termin minął wczoraj"
        else -> "Po terminie: ${-remaining} dni"
    }
}
