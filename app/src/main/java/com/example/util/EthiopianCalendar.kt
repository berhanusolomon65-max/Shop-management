package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.floor

data class EthDate(
    val year: Int,
    val month: Int, // 1..13
    val day: Int    // 1..30 (or 1..5/6 for month 13)
) : Comparable<EthDate> {
    override fun compareTo(other: EthDate): Int {
        return compareValuesBy(this, other, { it.year }, { it.month }, { it.day })
    }

    fun toKey(): String = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
}

object EthiopianCalendar {
    // JDN offset for Ethiopian epoch (Meskerem 1, 1 EC = Aug 29, 8 CE Julian = JDN 1724221 -> epoch = 1723856)
    private const val ETHIOPIC_EPOCH = 1723856L

    private val monthNamesEn = listOf(
        "Meskerem", "Tikimt", "Hidar", "Tahsas",
        "Tir", "Yekatit", "Megabit", "Miazia",
        "Ginbot", "Sene", "Hamle", "Nehase", "Pagume"
    )

    private val monthNamesAm = listOf(
        "መስከረም", "ጥቅምት", "ኅዳር", "ታኅሣሥ",
        "ጥር", "የካቲት", "መጋቢት", "ሚያዝያ",
        "ግንቦት", "ሰኔ", "ሐምሌ", "ነሐሴ", "ጳጉሜ"
    )

    fun monthName(month: Int, isAmharic: Boolean): String {
        val idx = (month - 1).coerceIn(0, 12)
        return if (isAmharic) monthNamesAm[idx] else monthNamesEn[idx]
    }

    fun isLeapYear(ethYear: Int): Boolean = (ethYear % 4) == 3

    fun daysInMonth(ethYear: Int, ethMonth: Int): Int {
        return if (ethMonth in 1..12) 30 else if (isLeapYear(ethYear)) 6 else 5
    }

    private fun gregorianToJdn(year: Int, month: Int, day: Int): Long {
        val a = (14 - month) / 12
        val y = year + 4800 - a
        val m = month + 12 * a - 3
        return day + (153L * m + 2) / 5 + 365L * y + y / 4 - y / 100 + y / 400 - 32045
    }

    private fun jdnToGregorian(jdn: Long): Triple<Int, Int, Int> {
        val a = jdn + 32044
        val b = (4 * a + 3) / 146097
        val c = a - (146097 * b) / 4
        val d = (4 * c + 3) / 1461
        val e = c - (1461 * d) / 4
        val m = (5 * e + 2) / 153
        val day = (e - (153 * m + 2) / 5 + 1).toInt()
        val month = (m + 3 - 12 * (m / 10)).toInt()
        val year = (100 * b + d - 4800 + (m / 10)).toInt()
        return Triple(year, month, day)
    }

    private fun jdnToEthiopic(jdn: Long): EthDate {
        val r = (jdn - ETHIOPIC_EPOCH) % 1461
        val n = (r % 365) + 365 * (r / 1460)
        val year = (4 * ((jdn - ETHIOPIC_EPOCH) / 1461) + r / 365 - r / 1460).toInt()
        val month = (n / 30 + 1).toInt()
        val day = (n % 30 + 1).toInt()
        return EthDate(year, month, day)
    }

    private fun ethiopicToJdn(year: Int, month: Int, day: Int): Long {
        return (ETHIOPIC_EPOCH + 365) +
            365L * (year - 1) +
            floor(year / 4.0).toLong() +
            30L * month +
            day - 31
    }

    fun fromMillis(epochMillis: Long): EthDate {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val gYear = cal.get(Calendar.YEAR)
        val gMonth = cal.get(Calendar.MONTH) + 1
        val gDay = cal.get(Calendar.DAY_OF_MONTH)
        val jdn = gregorianToJdn(gYear, gMonth, gDay)
        return jdnToEthiopic(jdn)
    }

    fun today(): EthDate = fromMillis(System.currentTimeMillis())

    fun startOfDayMillis(ethDate: EthDate): Long {
        val jdn = ethiopicToJdn(ethDate.year, ethDate.month, ethDate.day)
        val (gYear, gMonth, gDay) = jdnToGregorian(jdn)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, gYear)
            set(Calendar.MONTH, gMonth - 1)
            set(Calendar.DAY_OF_MONTH, gDay)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(ethDate: EthDate): Long {
        val jdn = ethiopicToJdn(ethDate.year, ethDate.month, ethDate.day)
        val (gYear, gMonth, gDay) = jdnToGregorian(jdn)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, gYear)
            set(Calendar.MONTH, gMonth - 1)
            set(Calendar.DAY_OF_MONTH, gDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun startOfCurrentMonthMillis(): Long {
        val t = today()
        return startOfDayMillis(EthDate(t.year, t.month, 1))
    }

    fun startOfCurrentYearMillis(): Long {
        val t = today()
        return startOfDayMillis(EthDate(t.year, 1, 1))
    }

    fun shiftDays(ethDate: EthDate, deltaDays: Int): EthDate {
        val jdn = ethiopicToJdn(ethDate.year, ethDate.month, ethDate.day)
        return jdnToEthiopic(jdn + deltaDays)
    }

    fun formatDate(ethDate: EthDate, isAmharic: Boolean): String {
        val mName = monthName(ethDate.month, isAmharic)
        return if (isAmharic) {
            "$mName ${ethDate.day}፣ ${ethDate.year} ዓ.ም"
        } else {
            "$mName ${ethDate.day}, ${ethDate.year} EC"
        }
    }

    fun formatDateShort(ethDate: EthDate, isAmharic: Boolean): String {
        val mName = monthName(ethDate.month, isAmharic)
        return if (isAmharic) "$mName ${ethDate.day}" else "$mName ${ethDate.day}, ${ethDate.year}"
    }

    fun formatDate(epochMillis: Long, isAmharic: Boolean): String {
        if (epochMillis <= 0L) return "-"
        return formatDate(fromMillis(epochMillis), isAmharic)
    }

    fun formatDateShort(epochMillis: Long, isAmharic: Boolean): String {
        if (epochMillis <= 0L) return "-"
        return formatDateShort(fromMillis(epochMillis), isAmharic)
    }

    fun formatTime(epochMillis: Long): String {
        if (epochMillis <= 0L) return "-"
        val sdf = SimpleDateFormat("HH:mm", Locale.US)
        return sdf.format(Date(epochMillis))
    }

    fun formatTimeWithSeconds(epochMillis: Long): String {
        if (epochMillis <= 0L) return "-"
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        return sdf.format(Date(epochMillis))
    }

    fun formatDateTime(epochMillis: Long, isAmharic: Boolean): String {
        if (epochMillis <= 0L) return "-"
        return "${formatDate(epochMillis, isAmharic)} • ${formatTime(epochMillis)}"
    }

    fun formatDateTimeWithSeconds(epochMillis: Long, isAmharic: Boolean): String {
        if (epochMillis <= 0L) return "-"
        return "${formatDate(epochMillis, isAmharic)} • ${formatTimeWithSeconds(epochMillis)}"
    }
}
