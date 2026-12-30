package com.example

import com.example.data.CsvExporter
import com.example.data.DateHelpers
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.PaymentMethod
import com.example.data.SupportedCurrency
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvExporterTest {

    @Test
    fun defaultFileName_usesIsoDate() {
        val day = DateHelpers.calendarFieldsToEpochDay(2026, 11, 30)
        assertEquals("money_track_expenses_2026-12-30.csv", CsvExporter.defaultFileName(day))
    }

    @Test
    fun toCsv_formatsRowsWithPlainAmountsAndEscaping() {
        val day = DateHelpers.calendarFieldsToEpochDay(2026, 11, 30)
        val expenses = listOf(
            Expense(
                id = "1",
                title = "Lunch, \"Special\" Thali",
                amountMinor = 25050L,
                category = ExpenseCategory.FOOD.name,
                paymentMethod = PaymentMethod.PHONEPE.name,
                dateEpochDay = day,
                note = "Line 1\nLine 2",
                receiptAttached = true,
            ),
            Expense(
                id = "2",
                title = "Bus pass",
                amountMinor = 10000L,
                category = ExpenseCategory.TRANSPORT.name,
                paymentMethod = PaymentMethod.CASH.name,
                dateEpochDay = day - 1L,
                note = "",
                receiptAttached = false,
            ),
        )

        val expected = buildString {
            append("Date,Title,Category,Amount,Currency,Payment Method,Note,Receipt Referenced\r\n")
            append("2026-12-30,\"Lunch, \"\"Special\"\" Thali\",Food,250.50,INR,PhonePe,\"Line 1\nLine 2\",Yes\r\n")
            append("2026-12-29,Bus pass,Transport,100.00,INR,Cash,,No\r\n")
        }

        assertEquals(expected, CsvExporter.toCsv(expenses, SupportedCurrency.INR))
    }

    @Test
    fun escapeField_neutralizesFormulaInjectionPrefixes() {
        assertEquals("'=SUM(A1:A5)", CsvExporter.escapeField("=SUM(A1:A5)"))
        assertEquals("'+cmd", CsvExporter.escapeField("+cmd"))
        assertEquals("'-100", CsvExporter.escapeField("-100"))
        assertEquals("'@handle", CsvExporter.escapeField("@handle"))
        assertEquals("'  =SUM(A1:A5)", CsvExporter.escapeField("  =SUM(A1:A5)"))
        assertEquals("\"'\n=cmd\"", CsvExporter.escapeField("\n=cmd"))
        assertEquals("'\t=1+1", CsvExporter.escapeField("\t=1+1"))
        assertEquals("'\tfoo", CsvExporter.escapeField("\tfoo"))
        assertEquals("Normal note", CsvExporter.escapeField("Normal note"))
    }
}
