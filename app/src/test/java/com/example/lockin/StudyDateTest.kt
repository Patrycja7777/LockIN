package com.example.lockin

import com.example.lockin.data.StudyDate
import com.example.lockin.data.studyDeadlineLabel
import java.time.LocalDate
import java.util.TimeZone
import org.junit.Assert.*
import org.junit.Test

class StudyDateTest {
    @Test fun epochDaysAndMondayFirstWeekdaysMatchTheGregorianCalendar() {
        val dates = listOf(
            LocalDate.of(1969, 12, 31), LocalDate.of(1970, 1, 1),
            LocalDate.of(2000, 2, 29), LocalDate.of(2024, 2, 29),
            LocalDate.of(2026, 11, 1), LocalDate.of(2027, 2, 28), LocalDate.of(2100, 3, 1),
        )
        for (reference in dates) {
            val date = StudyDate(reference.year, reference.monthValue, reference.dayOfMonth)
            assertEquals(reference.toEpochDay(), date.epochDay)
            assertEquals(date, StudyDate.fromEpochDay(date.epochDay))
            assertEquals(reference.lengthOfMonth(), date.daysInMonth)
            assertEquals(reference.withDayOfMonth(1).dayOfWeek.value - 1, date.firstWeekday)
        }
    }

    @Test fun monthNavigationClampsTheDayAndSupportsLeapYearsAndYearBoundaries() {
        assertEquals(StudyDate(2027, 2, 28), StudyDate(2027, 1, 31).plusMonths(1))
        assertEquals(StudyDate(2028, 2, 29), StudyDate(2028, 1, 31).plusMonths(1))
        assertEquals(StudyDate(2027, 2, 28), StudyDate(2027, 3, 31).plusMonths(-1))
        assertEquals(StudyDate(2027, 1, 31), StudyDate(2026, 12, 31).plusMonths(1))
        assertEquals(StudyDate(2024, 3, 1), StudyDate(2024, 2, 28).plusDays(2))
    }

    @Test fun storedDatesDoNotShiftAcrossTimeZonesOrDaylightSavingChanges() {
        val original = TimeZone.getDefault()
        try {
            val dates = listOf(StudyDate(2026, 3, 29), StudyDate(2026, 10, 25), StudyDate(2027, 1, 1))
            val epochs = dates.map { it.epochDay }
            for (zone in listOf("Europe/Warsaw", "America/Los_Angeles", "Pacific/Kiritimati", "UTC")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                assertEquals(epochs, dates.map { it.epochDay })
                assertEquals(dates, epochs.map { StudyDate.fromEpochDay(it) })
            }
        } finally { TimeZone.setDefault(original) }
    }

    @Test fun overdueAndCompletedLabelsUseWholeCalendarDays() {
        val today = StudyDate(2026, 11, 25).epochDay
        assertEquals("Termin dzisiaj", studyDeadlineLabel(today, false, today))
        assertEquals("Termin jutro", studyDeadlineLabel(today + 1, false, today))
        assertEquals("Do terminu: 5 dni", studyDeadlineLabel(today + 5, false, today))
        assertEquals("Termin minął wczoraj", studyDeadlineLabel(today - 1, false, today))
        assertEquals("Po terminie: 5 dni", studyDeadlineLabel(today - 5, false, today))
        assertEquals("Kurs ukończony", studyDeadlineLabel(today - 5, true, today))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAnInvalidDayInsteadOfMovingItToAnotherMonth() {
        StudyDate(2027, 2, 29)
    }
}
