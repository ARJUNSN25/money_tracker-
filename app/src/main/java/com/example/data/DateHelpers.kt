package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * API 24-safe local calendar date helpers using epoch days so spending totals
 * stay tied to the user's local calendar day and month without requiring desugaring.
 */
object DateHelpers {
    private const val MILLIS_PER_DAY = 86_400_000L

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return calendarFieldsToEpochDay(
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH),
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun calendarFieldsToEpochDay(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, monthZeroBased, dayOfMonth, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return utc.timeInMillis / MILLIS_PER_DAY
    }

    fun epochDayToUtcMillis(epochDay: Long): Long = epochDay * MILLIS_PER_DAY

    fun utcMillisToEpochDay(utcMillis: Long): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return calendarFieldsToEpochDay(
            year = utc.get(Calendar.YEAR),
            monthZeroBased = utc.get(Calendar.MONTH),
            dayOfMonth = utc.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun epochDayToYearMonth(epochDay: Long): Int {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        return utc.get(Calendar.YEAR) * 12 + utc.get(Calendar.MONTH)
    }

    fun monthKeyFromYearMonth(yearMonth: Int): String {
        val year = yearMonth / 12
        val monthOneBased = (yearMonth % 12) + 1
        return "${year.toString().padStart(4, '0')}-${monthOneBased.toString().padStart(2, '0')}"
    }

    fun monthKeyFromEpochDay(epochDay: Long): String =
        monthKeyFromYearMonth(epochDayToYearMonth(epochDay))

    fun dayOfMonthFromEpochDay(epochDay: Long): Int {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * MILLIS_PER_DAY
        }
        return utc.get(Calendar.DAY_OF_MONTH)
    }

    fun monthStartEpochDay(yearMonth: Int): Long {
        val year = yearMonth / 12
        val monthZeroBased = yearMonth % 12
        return calendarFieldsToEpochDay(year, monthZeroBased, 1)
    }

    fun monthEndEpochDay(yearMonth: Int): Long {
        val year = yearMonth / 12
        val monthZeroBased = yearMonth % 12
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, monthZeroBased, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val lastDay = utc.getActualMaximum(Calendar.DAY_OF_MONTH)
        return calendarFieldsToEpochDay(year, monthZeroBased, lastDay)
    }

    fun formatEpochDay(epochDay: Long, today: Long = todayEpochDay()): String {
        return when (epochDay) {
            today -> "Today"
            today - 1L -> "Yesterday"
            else -> {
                val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                formatter.format(Date(epochDayToUtcMillis(epochDay)))
            }
        }
    }

    fun formatIsoDate(epochDay: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(epochDayToUtcMillis(epochDay)))
    }

    fun formatMonthLabel(epochDay: Long = todayEpochDay()): String {
        val formatter = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(epochDayToUtcMillis(epochDay)))
    }
}
