package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

enum class ExpenseCategory(val label: String) {
    FOOD("Food"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    BILLS("Bills"),
    HEALTH("Health"),
    SHOPPING("Shopping"),
    EDUCATION("Education"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): ExpenseCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    PHONEPE("PhonePe"),
    GPAY("Google Pay"),
    UPI("UPI"),
    CARD("Card"),
    BANK("Bank");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class SupportedCurrency(
    val code: String,
    val symbol: String,
    val displayName: String,
    val locale: Locale,
) {
    INR("INR", "₹", "Indian Rupee", Locale("en", "IN")),
    USD("USD", "$", "US Dollar", Locale.US),
    EUR("EUR", "€", "Euro", Locale.GERMANY),
    GBP("GBP", "£", "British Pound", Locale.UK),
    JPY("JPY", "¥", "Japanese Yen", Locale.JAPAN),
    AUD("AUD", "A$", "Australian Dollar", Locale("en", "AU")),
    CAD("CAD", "C$", "Canadian Dollar", Locale.CANADA),
    SGD("SGD", "S$", "Singapore Dollar", Locale("en", "SG"));

    companion object {
        fun fromCode(raw: String?): SupportedCurrency =
            entries.firstOrNull { it.code == raw } ?: INR
    }
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val currencyCode: String = SupportedCurrency.INR.code,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amountMinor: Long = 0L,
    val category: String = ExpenseCategory.OTHER.name,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val dateEpochDay: Long = 0L,
    val note: String = "",
    val receiptAttached: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: ExpenseCategory
        get() = ExpenseCategory.fromRaw(category)

    val parsedPaymentMethod: PaymentMethod
        get() = PaymentMethod.fromRaw(paymentMethod)
}

@Keep
@IgnoreExtraProperties
data class MonthlySummary(
    @DocumentId val id: String = "",
    val userId: String = "",
    val yearMonth: Long = 0L,
    val totalMinor: Long = 0L,
    val expenseCount: Long = 0L,
    val dailyTotals: Map<String, Long> = emptyMap(),
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class ExpensePageCursor(
    val dateEpochDay: Long,
    val createdAt: Timestamp?,
)

data class ExpensePage(
    val expenses: List<Expense>,
    val nextCursor: ExpensePageCursor?,
    val hasMore: Boolean,
)

data class ExpenseTotals(
    val todayTotalMinor: Long = 0L,
    val monthTotalMinor: Long = 0L,
    val todayCount: Int = 0,
    val monthCount: Int = 0,
)

object MoneyRules {
    const val MAX_TITLE_LENGTH = 120
    const val MAX_NOTE_LENGTH = 300
    const val MAX_AMOUNT_MINOR = 99_999_999_999L
    const val MIN_EPOCH_DAY = 0L
    const val MAX_EPOCH_DAY = 100_000L
    const val DEFAULT_PAGE_SIZE = 25
    val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")
    private val STRICT_DECIMAL_REGEX = Regex("^[0-9]+(\\.[0-9]{1,2})?$")
    private val MAX_AMOUNT_MINOR_BD = BigDecimal.valueOf(MAX_AMOUNT_MINOR)

    fun isAmountTooLarge(input: String): Boolean {
        val cleaned = input.trim().replace(",", "")
        if (!STRICT_DECIMAL_REGEX.matches(cleaned)) return false
        val bd = cleaned.toBigDecimalOrNull() ?: return false
        val minor = bd.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY)
        return minor > MAX_AMOUNT_MINOR_BD
    }

    fun parseAmountToMinor(input: String): Long? {
        val cleaned = input.trim().replace(",", "")
        if (cleaned.isEmpty() || !STRICT_DECIMAL_REGEX.matches(cleaned)) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        if (bd <= BigDecimal.ZERO) return null
        val minorBd = bd.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY)
        if (minorBd < BigDecimal.ONE || minorBd > MAX_AMOUNT_MINOR_BD) return null
        return minorBd.toLong()
    }

    fun formatMinorForInput(amountMinor: Long): String {
        if (amountMinor <= 0L) return ""
        val whole = amountMinor / 100L
        val cents = abs(amountMinor % 100L)
        return if (cents == 0L) {
            whole.toString()
        } else {
            "$whole.${cents.toString().padStart(2, '0')}"
        }
    }

    fun formatMoney(amountMinor: Long, currency: SupportedCurrency): String {
        val value = amountMinor / 100.0
        val hasDecimals = amountMinor % 100L != 0L
        val formatter = NumberFormat.getNumberInstance(currency.locale).apply {
            minimumFractionDigits = if (hasDecimals) 2 else 0
            maximumFractionDigits = if (hasDecimals) 2 else 0
            isGroupingUsed = true
        }
        return "${currency.symbol}${formatter.format(value)}"
    }

    fun calculateTotals(expenses: List<Expense>, todayEpochDay: Long): ExpenseTotals {
        val todayYm = DateHelpers.epochDayToYearMonth(todayEpochDay)
        var todaySum = 0L
        var monthSum = 0L
        var todayCount = 0
        var monthCount = 0

        for (expense in expenses) {
            if (expense.amountMinor <= 0L) continue
            if (expense.dateEpochDay == todayEpochDay) {
                todaySum += expense.amountMinor
                todayCount++
            }
            if (DateHelpers.epochDayToYearMonth(expense.dateEpochDay) == todayYm) {
                monthSum += expense.amountMinor
                monthCount++
            }
        }

        return ExpenseTotals(
            todayTotalMinor = todaySum,
            monthTotalMinor = monthSum,
            todayCount = todayCount,
            monthCount = monthCount,
        )
    }

    fun totalsFromSummary(summary: MonthlySummary?, todayEpochDay: Long): ExpenseTotals {
        if (summary == null) return ExpenseTotals()
        val expectedYm = DateHelpers.epochDayToYearMonth(todayEpochDay).toLong()
        if (summary.yearMonth != expectedYm) return ExpenseTotals()
        val dayKey = DateHelpers.dayOfMonthFromEpochDay(todayEpochDay).toString()
        val todayTotal = (summary.dailyTotals[dayKey] ?: 0L).coerceAtLeast(0L)
        return ExpenseTotals(
            todayTotalMinor = todayTotal,
            monthTotalMinor = summary.totalMinor.coerceAtLeast(0L),
            todayCount = 0,
            monthCount = summary.expenseCount.coerceAtLeast(0L).toInt(),
        )
    }
}
