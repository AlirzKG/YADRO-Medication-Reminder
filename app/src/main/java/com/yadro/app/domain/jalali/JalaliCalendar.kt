package com.yadro.app.domain.jalali

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Persian (Jalali/Shamsi) calendar built on the well-known integer conversion
 * algorithm (the jdf / jalaali algorithm family). Accuracy was verified with
 * anchor dates (Nowruz 1403/1404/1405, leap year 1403 with 30 Esfand) and a
 * 5000-date round-trip test — including Persian leap years and month
 * boundaries. Month lengths are always derived from the conversion itself,
 * so they can never disagree with it.
 */
object JalaliCalendar {

    data class JalaliDate(val year: Int, val month: Int, val day: Int)

    val MONTH_NAMES = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    /** ISO weekday number (1=Monday..7=Sunday) -> Persian name. */
    val WEEKDAY_NAMES = mapOf(
        1 to "دوشنبه", 2 to "سه‌شنبه", 3 to "چهارشنبه", 4 to "پنجشنبه",
        5 to "جمعه", 6 to "شنبه", 7 to "یکشنبه"
    )

    /** Weekday order for calendar grids: the Persian week starts on Saturday. */
    val WEEKDAY_ORDER = listOf(6, 7, 1, 2, 3, 4, 5)

    private val G_DAY_OF_MONTH = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)

    fun fromLocalDate(date: LocalDate): JalaliDate {
        var gy = date.year
        val gm = date.monthValue
        val gd = date.dayOfMonth
        val jyBase: Int
        if (gy > 1600) { jyBase = 979; gy -= 1600 } else { jyBase = 0; gy -= 621 }
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) -
            80 + gd + G_DAY_OF_MONTH[gm - 1]
        var jy = jyBase + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        return if (days < 186) {
            JalaliDate(jy, 1 + days / 31, 1 + days % 31)
        } else {
            JalaliDate(jy, 7 + (days - 186) / 30, 1 + (days - 186) % 30)
        }
    }

    fun toLocalDate(year: Int, month: Int, day: Int): LocalDate {
        val jy = if (year > 979) year - 979 else year
        var gregorianYear = if (year > 979) 1600 else 621
        var days = (365 * jy) + ((jy / 33) * 8) + (((jy % 33) + 3) / 4) + 78 + day +
            (if (month < 7) (month - 1) * 31 else (month - 7) * 30 + 186)
        gregorianYear += 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            days -= 1
            gregorianYear += 100 * (days / 36524)
            days %= 36524
            if (days >= 365) days += 1
        }
        gregorianYear += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gregorianYear += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val leap = (gregorianYear % 4 == 0 && gregorianYear % 100 != 0) || (gregorianYear % 400 == 0)
        val monthDays = intArrayOf(
            31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 0
        while (gm < 12 && gd > monthDays[gm]) {
            gd -= monthDays[gm]
            gm += 1
        }
        return LocalDate.of(gregorianYear, gm + 1, gd)
    }

    /** Number of days in a Jalali month (derived from the conversion itself). */
    fun monthLength(year: Int, month: Int): Int {
        val start = toLocalDate(year, month, 1)
        val nextYear = if (month == 12) year + 1 else year
        val nextMonth = if (month == 12) 1 else month + 1
        val next = toLocalDate(nextYear, nextMonth, 1)
        return ChronoUnit.DAYS.between(start, next).toInt()
    }

    /** A Jalali year is leap exactly when Esfand has 30 days. */
    fun isLeapYear(year: Int): Boolean = monthLength(year, 12) == 30

    fun monthStart(year: Int, month: Int): LocalDate = toLocalDate(year, month, 1)

    /** ۰..۹ digits. */
    fun toPersianDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            sb.append(if (c in '0'..'9') ('۰' + (c - '0')) else c)
        }
        return sb.toString()
    }

    fun formatNumber(n: Int): String = toPersianDigits(n.toString())

    /** e.g. ۲۷ آذر ۱۴۰۵ */
    fun formatDate(date: LocalDate): String {
        val j = fromLocalDate(date)
        return "${formatNumber(j.day)} ${MONTH_NAMES[j.month - 1]} ${formatNumber(j.year)}"
    }

    /** e.g. پنجشنبه ۲۷ آذر ۱۴۰۵ */
    fun formatDateWithWeekday(date: LocalDate): String =
        "${WEEKDAY_NAMES[date.dayOfWeek.value]} ${formatDate(date)}"

    /** e.g. ۱۶:۰۰ */
    fun formatTime(minutesOfDay: Int): String {
        val h = minutesOfDay / 60
        val m = minutesOfDay % 60
        return toPersianDigits(String.format("%02d:%02d", h, m))
    }

    /** e.g. ۱۸ دسامبر ۲۰۲۶ */
    fun formatGregorian(date: LocalDate): String {
        val months = listOf(
            "ژانویه", "فوریه", "مارس", "آوریل", "مه", "ژوئن",
            "ژوئیه", "اوت", "سپتامبر", "اکتبر", "نوامبر", "دسامبر"
        )
        return "${formatNumber(date.dayOfMonth)} ${months[date.monthValue - 1]} ${formatNumber(date.year)}"
    }
}
