package com.example

import com.example.util.EthDate
import com.example.util.EthiopianCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class EthiopianCalendarTest {

    @Test
    fun `converts known Gregorian date to Ethiopian Calendar accurately`() {
        // Sep 11, 2024 is Meskerem 1, 2017 EC (non-leap year)
        val cal = Calendar.getInstance().apply {
            set(2024, Calendar.SEPTEMBER, 11, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val ec = EthiopianCalendar.fromMillis(cal.timeInMillis)
        assertEquals(EthDate(2017, 1, 1), ec)
    }

    @Test
    fun `round-trips Ethiopian date start and end of day`() {
        val target = EthDate(2019, 3, 20)
        val start = EthiopianCalendar.startOfDayMillis(target)
        val end = EthiopianCalendar.endOfDayMillis(target)
        assertTrue(end > start)
        assertEquals(target, EthiopianCalendar.fromMillis(start))
        assertEquals(target, EthiopianCalendar.fromMillis(end))
    }

    @Test
    fun `shifts days across Pagume and Meskerem boundaries accurately`() {
        // 2018 EC is not a leap year (2018 % 4 == 2), so Pagume has 5 days
        val pagume5 = EthDate(2018, 13, 5)
        val nextDay = EthiopianCalendar.shiftDays(pagume5, 1)
        assertEquals(EthDate(2019, 1, 1), nextDay)
        assertEquals(pagume5, EthiopianCalendar.shiftDays(nextDay, -1))
    }
}
