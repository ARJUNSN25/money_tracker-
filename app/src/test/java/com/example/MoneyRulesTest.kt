package com.example

import com.example.data.DateHelpers
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.MoneyRules
import com.example.data.PaymentMethod
import com.example.data.SupportedCurrency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyRulesTest {

    @Test
    fun parseAmountToMinor_handlesValidAndInvalidInputs() {
        assertEquals(15050L, MoneyRules.parseAmountToMinor("150.50"))
        assertEquals(125000L, MoneyRules.parseAmountToMinor("1,250"))
        assertEquals(99L, MoneyRules.parseAmountToMinor("0.99"))
        assertEquals(29L, MoneyRules.parseAmountToMinor("0.29"))
        assertEquals(114L, MoneyRules.parseAmountToMinor("1.14"))
        assertNull(MoneyRules.parseAmountToMinor(""))
        assertNull(MoneyRules.parseAmountToMinor("0"))
        assertNull(MoneyRules.parseAmountToMinor("-12"))
        assertNull(MoneyRules.parseAmountToMinor("1e5"))
        assertNull(MoneyRules.parseAmountToMinor("12.345"))
        assertNull(MoneyRules.parseAmountToMinor("abc"))
        assertEquals(true, MoneyRules.isAmountTooLarge("1000000000.00"))
        assertEquals(false, MoneyRules.isAmountTooLarge("150.50"))
        assertEquals(true, MoneyRules.SAFE_ID_REGEX.matches("abc_123-XYZ"))
        assertEquals(false, MoneyRules.SAFE_ID_REGEX.matches("../other/doc"))
        assertEquals(false, MoneyRules.SAFE_ID_REGEX.matches("bad id"))
    }

    @Test
    fun formatMoney_respectsCurrencySymbolAndDecimals() {
        assertEquals("₹250", MoneyRules.formatMoney(25000L, SupportedCurrency.INR))
        assertEquals("₹120.50", MoneyRules.formatMoney(12050L, SupportedCurrency.INR))
        assertEquals("$1,250.75", MoneyRules.formatMoney(125075L, SupportedCurrency.USD))
    }

    @Test
    fun calculateTotals_separatesTodayMonthAndPreviousMonth() {
        val today = DateHelpers.calendarFieldsToEpochDay(2026, 11, 28) // Dec 28, 2026
        val earlierThisMonth = DateHelpers.calendarFieldsToEpochDay(2026, 11, 5) // Dec 5, 2026
        val lastMonth = DateHelpers.calendarFieldsToEpochDay(2026, 10, 30) // Nov 30, 2026

        val expenses = listOf(
            Expense(id = "1", amountMinor = 10000L, dateEpochDay = today),
            Expense(id = "2", amountMinor = 5050L, dateEpochDay = today),
            Expense(id = "3", amountMinor = 30000L, dateEpochDay = earlierThisMonth),
            Expense(id = "4", amountMinor = 99900L, dateEpochDay = lastMonth),
        )

        val totals = MoneyRules.calculateTotals(expenses, today)
        assertEquals(15050L, totals.todayTotalMinor)
        assertEquals(2, totals.todayCount)
        assertEquals(45050L, totals.monthTotalMinor)
        assertEquals(3, totals.monthCount)
    }

    @Test
    fun enums_fallbackSafelyOnUnknownValues() {
        assertEquals(ExpenseCategory.OTHER, ExpenseCategory.fromRaw("UNKNOWN_CAT"))
        assertEquals(PaymentMethod.CASH, PaymentMethod.fromRaw("UNKNOWN_PAY"))
        assertEquals(SupportedCurrency.INR, SupportedCurrency.fromCode("ZZZ"))
    }

    @Test
    fun dateHelpers_computeMonthKeyAndBoundaries() {
        val dec28 = DateHelpers.calendarFieldsToEpochDay(2026, 11, 28)
        val ym = DateHelpers.epochDayToYearMonth(dec28)
        assertEquals("2026-12", DateHelpers.monthKeyFromEpochDay(dec28))
        assertEquals(28, DateHelpers.dayOfMonthFromEpochDay(dec28))
        assertEquals(DateHelpers.calendarFieldsToEpochDay(2026, 11, 1), DateHelpers.monthStartEpochDay(ym))
        assertEquals(DateHelpers.calendarFieldsToEpochDay(2026, 11, 31), DateHelpers.monthEndEpochDay(ym))

        val febLeap = DateHelpers.epochDayToYearMonth(DateHelpers.calendarFieldsToEpochDay(2028, 1, 10))
        assertEquals("2028-02", DateHelpers.monthKeyFromYearMonth(febLeap))
        assertEquals(DateHelpers.calendarFieldsToEpochDay(2028, 1, 29), DateHelpers.monthEndEpochDay(febLeap))
    }

    @Test
    fun totalsFromSummary_readsTodayAndMonthAndIgnoresStaleMonth() {
        val dec28 = DateHelpers.calendarFieldsToEpochDay(2026, 11, 28)
        val decYm = DateHelpers.epochDayToYearMonth(dec28).toLong()
        val summary = com.example.data.MonthlySummary(
            id = "2026-12",
            userId = "u1",
            yearMonth = decYm,
            totalMinor = 75000L,
            expenseCount = 4L,
            dailyTotals = mapOf("5" to 50000L, "28" to 25000L),
        )

        val current = MoneyRules.totalsFromSummary(summary, dec28)
        assertEquals(25000L, current.todayTotalMinor)
        assertEquals(75000L, current.monthTotalMinor)
        assertEquals(4, current.monthCount)

        val jan1 = DateHelpers.calendarFieldsToEpochDay(2027, 0, 1)
        val stale = MoneyRules.totalsFromSummary(summary, jan1)
        assertEquals(0L, stale.todayTotalMinor)
        assertEquals(0L, stale.monthTotalMinor)
    }
}
