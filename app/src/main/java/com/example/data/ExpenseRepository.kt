package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

interface ExpenseRepository {
    fun observeRecentExpenses(pageSize: Int = MoneyRules.DEFAULT_PAGE_SIZE): Flow<ExpensePage>
    suspend fun loadOlderExpenses(
        cursor: ExpensePageCursor,
        pageSize: Int = MoneyRules.DEFAULT_PAGE_SIZE,
    ): Result<ExpensePage>

    suspend fun fetchAllExpenses(batchSize: Int = 200): Result<List<Expense>>

    fun observeMonthSummary(yearMonth: Int): Flow<MonthlySummary?>
    suspend fun ensureMonthSummaryInitialized(yearMonth: Int): Result<Unit>
    fun observeCurrency(): Flow<SupportedCurrency>

    suspend fun addExpense(
        title: String,
        amountMinor: Long,
        category: ExpenseCategory,
        paymentMethod: PaymentMethod,
        dateEpochDay: Long,
        note: String,
        receiptAttached: Boolean,
    ): Result<Unit>

    suspend fun updateExpense(
        expenseId: String,
        title: String,
        amountMinor: Long,
        category: ExpenseCategory,
        paymentMethod: PaymentMethod,
        dateEpochDay: Long,
        note: String,
        receiptAttached: Boolean,
    ): Result<Unit>

    suspend fun deleteExpense(expenseId: String): Result<Unit>
    suspend fun saveCurrency(currency: SupportedCurrency): Result<Unit>
}

class FirestoreExpenseRepository(
    private val db: FirebaseFirestore,
) : ExpenseRepository {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    private fun expensesCollection(uid: String) =
        db.collection("users").document(uid).collection("expenses")

    private fun summaryDocument(uid: String, yearMonth: Int): DocumentReference =
        db.collection("users")
            .document(uid)
            .collection("summaries")
            .document(DateHelpers.monthKeyFromYearMonth(yearMonth))

    private fun buildPage(docs: List<DocumentSnapshot>, pageSize: Int): ExpensePage {
        val hasMore = docs.size > pageSize
        val visibleDocs = if (hasMore) docs.take(pageSize) else docs
        val expenses = visibleDocs.mapNotNull { doc ->
            doc.toObject(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        val lastDoc = visibleDocs.lastOrNull()
        val nextCursor = if (hasMore && lastDoc != null) {
            ExpensePageCursor(
                dateEpochDay = lastDoc.getLong("dateEpochDay") ?: 0L,
                createdAt = lastDoc.getTimestamp(
                    "createdAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ),
            )
        } else {
            null
        }
        return ExpensePage(
            expenses = expenses,
            nextCursor = nextCursor,
            hasMore = hasMore,
        )
    }

    override fun observeRecentExpenses(pageSize: Int): Flow<ExpensePage> = flow {
        val uid = requireUserId()
        val path = "users/$uid/expenses"
        val queryLimit = (pageSize + 1).toLong()
        emitAll(
            expensesCollection(uid)
                .orderBy("dateEpochDay", Query.Direction.DESCENDING)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(queryLimit)
                .snapshots()
                .map { snapshot -> buildPage(snapshot.documents, pageSize) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun loadOlderExpenses(
        cursor: ExpensePageCursor,
        pageSize: Int,
    ): Result<ExpensePage> {
        var queryPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses"
        return try {
            val uid = requireUserId()
            queryPath = "users/$uid/expenses"
            val queryLimit = (pageSize + 1).toLong()
            val baseQuery = expensesCollection(uid)
                .orderBy("dateEpochDay", Query.Direction.DESCENDING)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(queryLimit)

            val pagedQuery = if (cursor.createdAt != null) {
                baseQuery.startAfter(cursor.dateEpochDay, cursor.createdAt)
            } else {
                baseQuery.startAfter(cursor.dateEpochDay)
            }

            val snapshot = pagedQuery.get().await()
            Result.success(buildPage(snapshot.documents, pageSize))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, queryPath)
            Result.failure(e)
        }
    }

    override suspend fun fetchAllExpenses(batchSize: Int): Result<List<Expense>> {
        var queryPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses"
        return try {
            val uid = requireUserId()
            queryPath = "users/$uid/expenses"
            val safeBatch = batchSize.coerceIn(1, 500).toLong()
            val allExpenses = mutableListOf<Expense>()
            var lastSnapshot: DocumentSnapshot? = null

            while (true) {
                var query = expensesCollection(uid)
                    .orderBy("dateEpochDay", Query.Direction.DESCENDING)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(safeBatch)
                val cursor = lastSnapshot
                if (cursor != null) {
                    query = query.startAfter(cursor)
                }

                val snapshot = query.get().await()
                if (snapshot.isEmpty) break

                for (doc in snapshot.documents) {
                    doc.toObject(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let(allExpenses::add)
                }
                if (snapshot.documents.size < safeBatch) break
                lastSnapshot = snapshot.documents.last()
            }

            Result.success(allExpenses)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, queryPath)
            Result.failure(e)
        }
    }

    override fun observeMonthSummary(yearMonth: Int): Flow<MonthlySummary?> = flow {
        val uid = requireUserId()
        val ref = summaryDocument(uid, yearMonth)
        val path = ref.path
        emitAll(
            ref.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null else readMonthlySummary(snapshot)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun ensureMonthSummaryInitialized(yearMonth: Int): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/summaries"
        return try {
            val uid = requireUserId()
            val summaryRef = summaryDocument(uid, yearMonth)
            docPath = summaryRef.path

            val existingSummary = summaryRef.get().await()
            if (existingSummary.exists()) return Result.success(Unit)

            // One-time scoped backfill strictly for this calendar month
            val startDay = DateHelpers.monthStartEpochDay(yearMonth)
            val endDay = DateHelpers.monthEndEpochDay(yearMonth)
            val monthExpenses = expensesCollection(uid)
                .whereGreaterThanOrEqualTo("dateEpochDay", startDay)
                .whereLessThanOrEqualTo("dateEpochDay", endDay)
                .get()
                .await()

            var totalMinor = 0L
            var count = 0L
            val dailyTotals = mutableMapOf<String, Long>()
            for (doc in monthExpenses.documents) {
                val amount = (doc.get("amountMinor") as? Number)?.toLong() ?: 0L
                val epochDay = (doc.get("dateEpochDay") as? Number)?.toLong() ?: continue
                if (amount <= 0L) continue
                totalMinor += amount
                count++
                val dayKey = DateHelpers.dayOfMonthFromEpochDay(epochDay).toString()
                dailyTotals[dayKey] = (dailyTotals[dayKey] ?: 0L) + amount
            }

            db.runTransaction { tx ->
                val fresh = tx.get(summaryRef)
                if (!fresh.exists()) {
                    tx.set(
                        summaryRef,
                        mapOf(
                            "userId" to uid,
                            "yearMonth" to yearMonth.toLong(),
                            "totalMinor" to totalMinor.coerceAtLeast(0L),
                            "expenseCount" to count.coerceAtLeast(0L),
                            "dailyTotals" to dailyTotals,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override fun observeCurrency(): Flow<SupportedCurrency> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users")
                .document(uid)
                .snapshots()
                .map { snapshot ->
                    val raw = snapshot.getString("currencyCode")
                    SupportedCurrency.fromCode(raw)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun addExpense(
        title: String,
        amountMinor: Long,
        category: ExpenseCategory,
        paymentMethod: PaymentMethod,
        dateEpochDay: Long,
        note: String,
        receiptAttached: Boolean,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(cleanTitle.length in 1..MoneyRules.MAX_TITLE_LENGTH) { "Invalid expense title" }
            require(amountMinor in 1L..MoneyRules.MAX_AMOUNT_MINOR) { "Invalid expense amount" }
            require(dateEpochDay in MoneyRules.MIN_EPOCH_DAY..MoneyRules.MAX_EPOCH_DAY) { "Invalid date" }
            require(cleanNote.length <= MoneyRules.MAX_NOTE_LENGTH) { "Note too long" }

            val expenseRef = expensesCollection(uid).document()
            val yearMonth = DateHelpers.epochDayToYearMonth(dateEpochDay)
            val dayKey = DateHelpers.dayOfMonthFromEpochDay(dateEpochDay).toString()
            val summaryRef = summaryDocument(uid, yearMonth)
            docPath = expenseRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "amountMinor" to amountMinor,
                "category" to category.name,
                "paymentMethod" to paymentMethod.name,
                "dateEpochDay" to dateEpochDay,
                "note" to cleanNote,
                "receiptAttached" to receiptAttached,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            db.runTransaction { tx ->
                // All transaction reads must execute before writes
                val summarySnap = tx.get(summaryRef)
                tx.set(expenseRef, payload)
                applySummaryDelta(
                    tx = tx,
                    summaryRef = summaryRef,
                    summarySnap = summarySnap,
                    uid = uid,
                    yearMonth = yearMonth,
                    dayDeltas = mapOf(dayKey to amountMinor),
                    countDelta = 1L,
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateExpense(
        expenseId: String,
        title: String,
        amountMinor: Long,
        category: ExpenseCategory,
        paymentMethod: PaymentMethod,
        dateEpochDay: Long,
        note: String,
        receiptAttached: Boolean,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanNote = note.trim()
            require(MoneyRules.SAFE_ID_REGEX.matches(expenseId)) { "Invalid expense ID" }
            require(cleanTitle.length in 1..MoneyRules.MAX_TITLE_LENGTH) { "Invalid expense title" }
            require(amountMinor in 1L..MoneyRules.MAX_AMOUNT_MINOR) { "Invalid expense amount" }
            require(dateEpochDay in MoneyRules.MIN_EPOCH_DAY..MoneyRules.MAX_EPOCH_DAY) { "Invalid date" }
            require(cleanNote.length <= MoneyRules.MAX_NOTE_LENGTH) { "Note too long" }

            val expenseRef = expensesCollection(uid).document(expenseId)
            docPath = expenseRef.path
            val updates = mapOf(
                "title" to cleanTitle,
                "amountMinor" to amountMinor,
                "category" to category.name,
                "paymentMethod" to paymentMethod.name,
                "dateEpochDay" to dateEpochDay,
                "note" to cleanNote,
                "receiptAttached" to receiptAttached,
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            db.runTransaction { tx ->
                val oldSnap = tx.get(expenseRef)
                check(oldSnap.exists()) { "Expense no longer exists." }

                val oldAmount = (oldSnap.get("amountMinor") as? Number)?.toLong() ?: 0L
                val oldEpochDay = (oldSnap.get("dateEpochDay") as? Number)?.toLong() ?: dateEpochDay
                val oldYm = DateHelpers.epochDayToYearMonth(oldEpochDay)
                val newYm = DateHelpers.epochDayToYearMonth(dateEpochDay)
                val oldDayKey = DateHelpers.dayOfMonthFromEpochDay(oldEpochDay).toString()
                val newDayKey = DateHelpers.dayOfMonthFromEpochDay(dateEpochDay).toString()

                val oldSummaryRef = summaryDocument(uid, oldYm)
                val oldSummarySnap = tx.get(oldSummaryRef)
                val newSummaryRef = if (newYm == oldYm) oldSummaryRef else summaryDocument(uid, newYm)
                val newSummarySnap = if (newYm == oldYm) oldSummarySnap else tx.get(newSummaryRef)

                tx.update(expenseRef, updates)

                if (oldYm == newYm) {
                    val deltas = mutableMapOf<String, Long>()
                    if (oldDayKey == newDayKey) {
                        deltas[newDayKey] = amountMinor - oldAmount
                    } else {
                        deltas[oldDayKey] = -oldAmount
                        deltas[newDayKey] = amountMinor
                    }
                    applySummaryDelta(
                        tx = tx,
                        summaryRef = newSummaryRef,
                        summarySnap = newSummarySnap,
                        uid = uid,
                        yearMonth = newYm,
                        dayDeltas = deltas,
                        countDelta = 0L,
                    )
                } else {
                    applySummaryDelta(
                        tx = tx,
                        summaryRef = oldSummaryRef,
                        summarySnap = oldSummarySnap,
                        uid = uid,
                        yearMonth = oldYm,
                        dayDeltas = mapOf(oldDayKey to -oldAmount),
                        countDelta = -1L,
                    )
                    applySummaryDelta(
                        tx = tx,
                        summaryRef = newSummaryRef,
                        summarySnap = newSummarySnap,
                        uid = uid,
                        yearMonth = newYm,
                        dayDeltas = mapOf(newDayKey to amountMinor),
                        countDelta = 1L,
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteExpense(expenseId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(MoneyRules.SAFE_ID_REGEX.matches(expenseId)) { "Invalid expense ID" }
            val expenseRef = expensesCollection(uid).document(expenseId)
            docPath = expenseRef.path

            db.runTransaction { tx ->
                val oldSnap = tx.get(expenseRef)
                if (!oldSnap.exists()) return@runTransaction

                val oldAmount = (oldSnap.get("amountMinor") as? Number)?.toLong() ?: 0L
                val oldEpochDay = (oldSnap.get("dateEpochDay") as? Number)?.toLong() ?: 0L
                val oldYm = DateHelpers.epochDayToYearMonth(oldEpochDay)
                val oldDayKey = DateHelpers.dayOfMonthFromEpochDay(oldEpochDay).toString()
                val summaryRef = summaryDocument(uid, oldYm)
                val summarySnap = tx.get(summaryRef)

                tx.delete(expenseRef)
                if (summarySnap.exists()) {
                    applySummaryDelta(
                        tx = tx,
                        summaryRef = summaryRef,
                        summarySnap = summarySnap,
                        uid = uid,
                        yearMonth = oldYm,
                        dayDeltas = mapOf(oldDayKey to -oldAmount),
                        countDelta = -1L,
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun saveCurrency(currency: SupportedCurrency): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            // Single merge write eliminates the previous get() + set()/update() round-trip
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "currencyCode" to currency.code,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun readMonthlySummary(snapshot: DocumentSnapshot): MonthlySummary {
        val rawMap = snapshot.get("dailyTotals") as? Map<*, *> ?: emptyMap<Any, Any>()
        val safeDaily = mutableMapOf<String, Long>()
        for ((k, v) in rawMap) {
            val key = k as? String ?: continue
            val value = (v as? Number)?.toLong() ?: 0L
            if (value > 0L) safeDaily[key] = value
        }
        return MonthlySummary(
            id = snapshot.id,
            userId = snapshot.getString("userId").orEmpty(),
            yearMonth = (snapshot.get("yearMonth") as? Number)?.toLong() ?: 0L,
            totalMinor = (snapshot.get("totalMinor") as? Number)?.toLong() ?: 0L,
            expenseCount = (snapshot.get("expenseCount") as? Number)?.toLong() ?: 0L,
            dailyTotals = safeDaily,
            updatedAt = snapshot.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        )
    }

    private fun applySummaryDelta(
        tx: Transaction,
        summaryRef: DocumentReference,
        summarySnap: DocumentSnapshot,
        uid: String,
        yearMonth: Int,
        dayDeltas: Map<String, Long>,
        countDelta: Long,
    ) {
        val exists = summarySnap.exists()
        val currentTotal = if (exists) (summarySnap.get("totalMinor") as? Number)?.toLong() ?: 0L else 0L
        val currentCount = if (exists) (summarySnap.get("expenseCount") as? Number)?.toLong() ?: 0L else 0L
        val currentMap = mutableMapOf<String, Long>()
        if (exists) {
            val rawMap = summarySnap.get("dailyTotals") as? Map<*, *> ?: emptyMap<Any, Any>()
            for ((k, v) in rawMap) {
                val key = k as? String ?: continue
                val value = (v as? Number)?.toLong() ?: 0L
                if (value > 0L) currentMap[key] = value
            }
        }

        var totalDelta = 0L
        for ((dayKey, delta) in dayDeltas) {
            totalDelta += delta
            val updated = (currentMap[dayKey] ?: 0L) + delta
            if (updated > 0L) {
                currentMap[dayKey] = updated
            } else {
                currentMap.remove(dayKey)
            }
        }

        val newTotal = (currentTotal + totalDelta).coerceAtLeast(0L)
        val newCount = (currentCount + countDelta).coerceAtLeast(0L)

        if (exists) {
            tx.update(
                summaryRef,
                mapOf(
                    "totalMinor" to newTotal,
                    "expenseCount" to newCount,
                    "dailyTotals" to currentMap,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        } else {
            tx.set(
                summaryRef,
                mapOf(
                    "userId" to uid,
                    "yearMonth" to yearMonth.toLong(),
                    "totalMinor" to newTotal,
                    "expenseCount" to newCount,
                    "dailyTotals" to currentMap,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
    }
}
