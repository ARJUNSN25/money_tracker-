package com.example.data

import kotlin.math.abs

/**
 * Generates RFC 4180 CSV exports for recorded expenses with formula-injection protection.
 */
object CsvExporter {
    private const val HEADER =
        "Date,Title,Category,Amount,Currency,Payment Method,Note,Receipt Referenced"

    fun defaultFileName(todayEpochDay: Long = DateHelpers.todayEpochDay()): String =
        "money_track_expenses_${DateHelpers.formatIsoDate(todayEpochDay)}.csv"

    fun formatAmountPlain(amountMinor: Long): String {
        val sign = if (amountMinor < 0L) "-" else ""
        val absMinor = abs(amountMinor)
        val whole = absMinor / 100L
        val cents = absMinor % 100L
        return "$sign$whole.${cents.toString().padStart(2, '0')}"
    }

    fun toCsv(expenses: List<Expense>, currency: SupportedCurrency): String {
        val sb = StringBuilder()
        sb.append(HEADER).append("\r\n")

        for (expense in expenses) {
            val fields = listOf(
                DateHelpers.formatIsoDate(expense.dateEpochDay),
                escapeField(expense.title),
                escapeField(expense.parsedCategory.label),
                formatAmountPlain(expense.amountMinor),
                currency.code,
                escapeField(expense.parsedPaymentMethod.label),
                escapeField(expense.note),
                if (expense.receiptAttached) "Yes" else "No",
            )
            sb.append(fields.joinToString(",")).append("\r\n")
        }
        return sb.toString()
    }

    internal fun escapeField(raw: String): String {
        val neutralized = if (isFormulaRisk(raw)) "'$raw" else raw
        val needsQuotes = neutralized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    private fun isFormulaRisk(value: String): Boolean {
        val trimmed = value.trimStart { it == ' ' || it == '\u00A0' || it == '\n' || it == '\r' || it == '\t' }
        val first = trimmed.firstOrNull() ?: return false
        if (first == '=' || first == '+' || first == '-' || first == '@') return true
        val rawFirst = value.firstOrNull() ?: return false
        return rawFirst == '\t' || rawFirst == '\r'
    }
}
