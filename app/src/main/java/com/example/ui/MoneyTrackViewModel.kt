package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CsvExporter
import com.example.data.DateHelpers
import com.example.data.Expense
import com.example.data.ExpenseCategory
import com.example.data.ExpensePageCursor
import com.example.data.ExpenseRepository
import com.example.data.ExpenseTotals
import com.example.data.MoneyRules
import com.example.data.MonthlySummary
import com.example.data.PaymentMethod
import com.example.data.SupportedCurrency
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ExpensesFeedState {
    data object Loading : ExpensesFeedState
    data class Success(val expenses: List<Expense>) : ExpensesFeedState
    data class Error(val message: String) : ExpensesFeedState
}

enum class FormFieldError {
    NONE,
    TITLE_REQUIRED,
    TITLE_TOO_LONG,
    AMOUNT_INVALID,
    AMOUNT_TOO_LARGE,
    NOTE_TOO_LONG,
}

data class ExpenseEntryDraft(
    val editingExpenseId: String? = null,
    val dateEpochDay: Long = DateHelpers.todayEpochDay(),
    val title: String = "",
    val category: ExpenseCategory = ExpenseCategory.FOOD,
    val amountInput: String = "",
    val paymentMethod: PaymentMethod = PaymentMethod.PHONEPE,
    val note: String = "",
    val receiptUri: Uri? = null,
    val hadReceiptAttached: Boolean = false,
    val titleError: FormFieldError = FormFieldError.NONE,
    val amountError: FormFieldError = FormFieldError.NONE,
    val noteError: FormFieldError = FormFieldError.NONE,
    val submitError: String? = null,
    val isSaving: Boolean = false,
) {
    val isEditing: Boolean get() = editingExpenseId != null
    val receiptAttachedFlag: Boolean get() = receiptUri != null || hadReceiptAttached
}

sealed interface MoneyTrackRoute {
    data object Home : MoneyTrackRoute
    data object Entry : MoneyTrackRoute
}

data class MoneyTrackUiState(
    val route: MoneyTrackRoute = MoneyTrackRoute.Home,
    val feedState: ExpensesFeedState = ExpensesFeedState.Loading,
    val currency: SupportedCurrency = SupportedCurrency.INR,
    val totals: ExpenseTotals = ExpenseTotals(),
    val todayEpochDay: Long = DateHelpers.todayEpochDay(),
    val draft: ExpenseEntryDraft = ExpenseEntryDraft(),
    val showSavedDialog: Boolean = false,
    val lastSavedAmountMinor: Long = 0L,
    val lastSavedTitle: String = "",
    val showSettingsSheet: Boolean = false,
    val isSavingCurrency: Boolean = false,
    val isDeleting: Boolean = false,
    val hasMoreExpenses: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isExportingCsv: Boolean = false,
    val statusMessage: String? = null,
    val transientError: String? = null,
)

class MoneyTrackViewModel(
    private val repository: ExpenseRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MoneyTrackUiState())
    val uiState: StateFlow<MoneyTrackUiState> = _uiState.asStateFlow()

    private var expensesJob: Job? = null
    private var summaryJob: Job? = null
    private var currencyJob: Job? = null
    private var initSummaryJob: Job? = null

    private var liveExpenses: List<Expense> = emptyList()
    private var olderExpenses: List<Expense> = emptyList()
    private var nextCursor: ExpensePageCursor? = null
    private var summaryInitializedForMonth: Int? = null
    private var observedYearMonth: Int? = null
    private var currentSummary: MonthlySummary? = null

    init {
        startObserving()
    }

    fun startObserving() {
        expensesJob?.cancel()
        summaryJob?.cancel()
        currencyJob?.cancel()
        initSummaryJob?.cancel()

        olderExpenses = emptyList()
        nextCursor = null
        val today = DateHelpers.todayEpochDay()
        val yearMonth = DateHelpers.epochDayToYearMonth(today)
        observedYearMonth = yearMonth

        _uiState.update {
            it.copy(
                feedState = ExpensesFeedState.Loading,
                todayEpochDay = today,
                hasMoreExpenses = false,
                isLoadingMore = false,
                transientError = null,
            )
        }

        expensesJob = viewModelScope.launch {
            repository.observeRecentExpenses(MoneyRules.DEFAULT_PAGE_SIZE)
                .map { page -> page }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    _uiState.update {
                        it.copy(
                            feedState = ExpensesFeedState.Error(
                                rootError.message ?: "Could not load your expenses right now."
                            )
                        )
                    }
                }
                .collect { page ->
                    liveExpenses = page.expenses
                    if (olderExpenses.isEmpty()) {
                        nextCursor = page.nextCursor
                    }
                    val merged = mergeExpenses(liveExpenses, olderExpenses)
                    val refreshedToday = DateHelpers.todayEpochDay()
                    _uiState.update { state ->
                        val updatedTotals = if (currentSummary != null) {
                            MoneyRules.totalsFromSummary(currentSummary, refreshedToday)
                        } else {
                            MoneyRules.calculateTotals(merged, refreshedToday)
                        }
                        state.copy(
                            feedState = ExpensesFeedState.Success(merged),
                            todayEpochDay = refreshedToday,
                            totals = updatedTotals,
                            hasMoreExpenses = if (olderExpenses.isEmpty()) page.hasMore else state.hasMoreExpenses,
                        )
                    }
                }
        }

        observeSummaryForMonth(yearMonth)

        currencyJob = viewModelScope.launch {
            repository.observeCurrency()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { currency ->
                    _uiState.update { it.copy(currency = currency) }
                }
        }
    }

    fun loadMoreExpenses() {
        val cursor = nextCursor ?: return
        if (_uiState.value.isLoadingMore || !_uiState.value.hasMoreExpenses) return

        _uiState.update { it.copy(isLoadingMore = true, transientError = null) }
        viewModelScope.launch {
            val result = repository.loadOlderExpenses(cursor, MoneyRules.DEFAULT_PAGE_SIZE)
            result.fold(
                onSuccess = { page ->
                    val existingOlderIds = olderExpenses.mapTo(mutableSetOf()) { it.id }
                    val newOlder = page.expenses.filterNot { it.id in existingOlderIds }
                    olderExpenses = olderExpenses + newOlder
                    nextCursor = page.nextCursor
                    val merged = mergeExpenses(liveExpenses, olderExpenses)
                    _uiState.update { state ->
                        state.copy(
                            feedState = ExpensesFeedState.Success(merged),
                            hasMoreExpenses = page.hasMore,
                            isLoadingMore = false,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            isLoadingMore = false,
                            transientError = err.localizedMessage
                                ?: "Could not load older expenses.",
                        )
                    }
                },
            )
        }
    }

    fun openManualEntry(receiptUri: Uri? = null) {
        refreshMonthIfNeeded()
        _uiState.update {
            it.copy(
                route = MoneyTrackRoute.Entry,
                draft = ExpenseEntryDraft(
                    dateEpochDay = DateHelpers.todayEpochDay(),
                    receiptUri = receiptUri,
                ),
                showSavedDialog = false,
                transientError = null,
            )
        }
    }

    fun openEditExpense(expense: Expense) {
        _uiState.update {
            it.copy(
                route = MoneyTrackRoute.Entry,
                draft = ExpenseEntryDraft(
                    editingExpenseId = expense.id,
                    dateEpochDay = expense.dateEpochDay,
                    title = expense.title,
                    category = expense.parsedCategory,
                    amountInput = MoneyRules.formatMinorForInput(expense.amountMinor),
                    paymentMethod = expense.parsedPaymentMethod,
                    note = expense.note,
                    hadReceiptAttached = expense.receiptAttached,
                ),
                showSavedDialog = false,
                transientError = null,
            )
        }
    }

    fun navigateHome() {
        refreshMonthIfNeeded()
        _uiState.update {
            it.copy(
                route = MoneyTrackRoute.Home,
                showSavedDialog = false,
                draft = it.draft.copy(submitError = null),
            )
        }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettingsSheet = true, transientError = null) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettingsSheet = false) }
    }

    fun dismissSavedDialog(addAnother: Boolean) {
        if (addAnother) {
            openManualEntry(receiptUri = null)
        } else {
            navigateHome()
        }
    }

    fun clearTransientError() {
        _uiState.update { it.copy(transientError = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun exportAllExpensesToCsv(writeCsv: suspend (String) -> Result<Unit>) {
        if (_uiState.value.isExportingCsv) return
        _uiState.update { it.copy(isExportingCsv = true, transientError = null, statusMessage = null) }

        viewModelScope.launch {
            val currentState = _uiState.value
            val cachedFeed = currentState.feedState
            val expenses = if (!currentState.hasMoreExpenses && cachedFeed is ExpensesFeedState.Success) {
                cachedFeed.expenses
            } else {
                val fetchResult = repository.fetchAllExpenses()
                fetchResult.getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isExportingCsv = false,
                            transientError = err.localizedMessage ?: "Could not load transactions for export.",
                        )
                    }
                    return@launch
                }
            }

            if (expenses.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isExportingCsv = false,
                        statusMessage = "No expenses to export yet.",
                    )
                }
                return@launch
            }

            val csvContent = CsvExporter.toCsv(expenses, _uiState.value.currency)
            val writeResult = writeCsv(csvContent)
            writeResult.fold(
                onSuccess = {
                    val label = if (expenses.size == 1) "expense" else "expenses"
                    _uiState.update {
                        it.copy(
                            isExportingCsv = false,
                            statusMessage = "Exported ${expenses.size} $label to CSV.",
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isExportingCsv = false,
                            transientError = err.localizedMessage ?: "Could not save CSV file.",
                        )
                    }
                },
            )
        }
    }

    fun updateDraftDate(epochDay: Long) {
        _uiState.update { it.copy(draft = it.draft.copy(dateEpochDay = epochDay)) }
    }

    fun updateDraftTitle(title: String) {
        _uiState.update {
            it.copy(
                draft = it.draft.copy(
                    title = title,
                    titleError = FormFieldError.NONE,
                    submitError = null,
                )
            )
        }
    }

    fun updateDraftCategory(category: ExpenseCategory) {
        _uiState.update { it.copy(draft = it.draft.copy(category = category)) }
    }

    fun updateDraftAmount(raw: String) {
        val filtered = raw.filter { it.isDigit() || it == '.' || it == ',' }
        if (filtered.count { it == '.' } > 1) return
        val dotIndex = filtered.indexOf('.')
        if (dotIndex != -1 && filtered.length - dotIndex - 1 > 2) return

        _uiState.update {
            it.copy(
                draft = it.draft.copy(
                    amountInput = filtered,
                    amountError = FormFieldError.NONE,
                    submitError = null,
                )
            )
        }
    }

    fun addQuickAmount(wholeAmount: Long) {
        if (wholeAmount <= 0L) return
        val currentMinor = MoneyRules.parseAmountToMinor(_uiState.value.draft.amountInput) ?: 0L
        val nextMinor = (currentMinor + wholeAmount * 100L).coerceAtMost(MoneyRules.MAX_AMOUNT_MINOR)
        _uiState.update {
            it.copy(
                draft = it.draft.copy(
                    amountInput = MoneyRules.formatMinorForInput(nextMinor),
                    amountError = FormFieldError.NONE,
                    submitError = null,
                )
            )
        }
    }

    fun updateDraftPaymentMethod(method: PaymentMethod) {
        _uiState.update { it.copy(draft = it.draft.copy(paymentMethod = method)) }
    }

    fun updateDraftNote(note: String) {
        _uiState.update {
            it.copy(
                draft = it.draft.copy(
                    note = note,
                    noteError = FormFieldError.NONE,
                    submitError = null,
                )
            )
        }
    }

    fun updateDraftReceipt(uri: Uri?) {
        _uiState.update {
            it.copy(
                draft = it.draft.copy(
                    receiptUri = uri,
                    hadReceiptAttached = if (uri == null) false else it.draft.hadReceiptAttached,
                )
            )
        }
    }

    fun saveExpense() {
        val currentDraft = _uiState.value.draft
        if (currentDraft.isSaving) return

        val trimmedTitle = currentDraft.title.trim()
        val trimmedNote = currentDraft.note.trim()

        val titleError = when {
            trimmedTitle.isEmpty() -> FormFieldError.TITLE_REQUIRED
            trimmedTitle.length > MoneyRules.MAX_TITLE_LENGTH -> FormFieldError.TITLE_TOO_LONG
            else -> FormFieldError.NONE
        }

        val amountMinor = MoneyRules.parseAmountToMinor(currentDraft.amountInput)
        val amountError = when {
            MoneyRules.isAmountTooLarge(currentDraft.amountInput) -> FormFieldError.AMOUNT_TOO_LARGE
            amountMinor == null -> FormFieldError.AMOUNT_INVALID
            else -> FormFieldError.NONE
        }

        val noteError = if (trimmedNote.length > MoneyRules.MAX_NOTE_LENGTH) {
            FormFieldError.NOTE_TOO_LONG
        } else {
            FormFieldError.NONE
        }

        if (titleError != FormFieldError.NONE || amountError != FormFieldError.NONE || noteError != FormFieldError.NONE) {
            _uiState.update {
                it.copy(
                    draft = it.draft.copy(
                        titleError = titleError,
                        amountError = amountError,
                        noteError = noteError,
                    )
                )
            }
            return
        }

        val validAmount = amountMinor ?: return
        val editingId = currentDraft.editingExpenseId

        _uiState.update { it.copy(draft = it.draft.copy(isSaving = true, submitError = null)) }

        viewModelScope.launch {
            val result = if (editingId == null) {
                repository.addExpense(
                    title = trimmedTitle,
                    amountMinor = validAmount,
                    category = currentDraft.category,
                    paymentMethod = currentDraft.paymentMethod,
                    dateEpochDay = currentDraft.dateEpochDay,
                    note = trimmedNote,
                    receiptAttached = currentDraft.receiptAttachedFlag,
                )
            } else {
                repository.updateExpense(
                    expenseId = editingId,
                    title = trimmedTitle,
                    amountMinor = validAmount,
                    category = currentDraft.category,
                    paymentMethod = currentDraft.paymentMethod,
                    dateEpochDay = currentDraft.dateEpochDay,
                    note = trimmedNote,
                    receiptAttached = currentDraft.receiptAttachedFlag,
                )
            }

            result.fold(
                onSuccess = {
                    if (editingId != null && olderExpenses.any { it.id == editingId }) {
                        olderExpenses = olderExpenses.map { exp ->
                            if (exp.id == editingId) {
                                exp.copy(
                                    title = trimmedTitle,
                                    amountMinor = validAmount,
                                    category = currentDraft.category.name,
                                    paymentMethod = currentDraft.paymentMethod.name,
                                    dateEpochDay = currentDraft.dateEpochDay,
                                    note = trimmedNote,
                                    receiptAttached = currentDraft.receiptAttachedFlag,
                                )
                            } else {
                                exp
                            }
                        }
                    }
                    _uiState.update { state ->
                        val merged = mergeExpenses(liveExpenses, olderExpenses)
                        state.copy(
                            feedState = ExpensesFeedState.Success(merged),
                            draft = state.draft.copy(isSaving = false, submitError = null),
                            totals = currentSummary?.let {
                                MoneyRules.totalsFromSummary(it, DateHelpers.todayEpochDay())
                            } ?: state.totals,
                            showSavedDialog = true,
                            lastSavedAmountMinor = validAmount,
                            lastSavedTitle = trimmedTitle,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            draft = state.draft.copy(
                                isSaving = false,
                                submitError = err.localizedMessage
                                    ?: "Could not save expense. Check your connection and try again.",
                            )
                        )
                    }
                }
            )
        }
    }

    fun deleteExpense(expenseId: String, onSuccessNavigateHome: Boolean = false) {
        if (_uiState.value.isDeleting) return
        _uiState.update { it.copy(isDeleting = true, transientError = null) }

        viewModelScope.launch {
            val result = repository.deleteExpense(expenseId)
            result.fold(
                onSuccess = {
                    olderExpenses = olderExpenses.filterNot { it.id == expenseId }
                    val merged = mergeExpenses(liveExpenses, olderExpenses)
                    _uiState.update { state ->
                        state.copy(
                            feedState = ExpensesFeedState.Success(merged),
                            isDeleting = false,
                            route = if (onSuccessNavigateHome) MoneyTrackRoute.Home else state.route,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            isDeleting = false,
                            transientError = err.localizedMessage
                                ?: "Could not delete expense. Please try again.",
                        )
                    }
                }
            )
        }
    }

    fun selectCurrency(currency: SupportedCurrency) {
        if (_uiState.value.currency == currency && !_uiState.value.isSavingCurrency) return
        val previous = _uiState.value.currency
        _uiState.update { it.copy(currency = currency, isSavingCurrency = true, transientError = null) }

        viewModelScope.launch {
            val result = repository.saveCurrency(currency)
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSavingCurrency = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            currency = previous,
                            isSavingCurrency = false,
                            transientError = err.localizedMessage
                                ?: "Could not save currency preference.",
                        )
                    }
                }
            )
        }
    }

    private fun refreshMonthIfNeeded() {
        val today = DateHelpers.todayEpochDay()
        val currentYm = DateHelpers.epochDayToYearMonth(today)
        if (observedYearMonth != currentYm) {
            observedYearMonth = currentYm
            currentSummary = null
            _uiState.update { it.copy(todayEpochDay = today) }
            observeSummaryForMonth(currentYm)
        }
    }

    private fun observeSummaryForMonth(yearMonth: Int) {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            repository.observeMonthSummary(yearMonth)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    // Keep existing totals if summary stream briefly errors
                }
                .collect { summary ->
                    currentSummary = summary
                    val refreshedToday = DateHelpers.todayEpochDay()
                    if (summary != null) {
                        _uiState.update { state ->
                            state.copy(
                                todayEpochDay = refreshedToday,
                                totals = MoneyRules.totalsFromSummary(summary, refreshedToday),
                            )
                        }
                    } else if (summaryInitializedForMonth != yearMonth) {
                        summaryInitializedForMonth = yearMonth
                        initSummaryJob?.cancel()
                        initSummaryJob = viewModelScope.launch {
                            repository.ensureMonthSummaryInitialized(yearMonth)
                        }
                    }
                }
        }
    }

    private fun mergeExpenses(live: List<Expense>, older: List<Expense>): List<Expense> {
        if (older.isEmpty()) return live
        val liveIds = live.mapTo(mutableSetOf()) { it.id }
        return (live + older.filterNot { it.id in liveIds })
            .sortedWith(
                compareByDescending<Expense> { it.dateEpochDay }
                    .thenByDescending { it.createdAt?.seconds ?: 0L }
                    .thenByDescending { it.createdAt?.nanoseconds ?: 0 }
            )
    }
}
