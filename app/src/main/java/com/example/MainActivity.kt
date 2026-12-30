package com.example

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.FirestoreExpenseRepository
import com.example.ui.AuthScreen
import com.example.ui.ExpenseEntryScreen
import com.example.ui.HomeScreen
import com.example.ui.MoneyTrackRoute
import com.example.ui.MoneyTrackViewModel
import com.example.ui.SavedConfirmationDialog
import com.example.ui.SettingsSheet
import com.example.ui.theme.MoneyTrackTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MoneyTrackTheme {
                MoneyTrackRoot()
            }
        }
    }
}

@Composable
private fun MoneyTrackRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        key(user.uid) {
            MoneyTrackAppShell(user = user)
        }
    }
}

@Composable
private fun MoneyTrackAppShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val appContext = context.applicationContext

    val viewModel: MoneyTrackViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                MoneyTrackViewModel(
                    repository = FirestoreExpenseRepository(appContext),
                )
            }
        },
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.transientError) {
        val msg = uiState.transientError
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearTransientError()
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (uiState.route) {
            MoneyTrackRoute.Home -> {
                HomeScreen(
                    uiState = uiState,
                    onEnterManual = { viewModel.openManualEntry(receiptUri = null) },
                    onReceiptPicked = { uri -> viewModel.openManualEntry(receiptUri = uri) },
                    onEditExpense = viewModel::openEditExpense,
                    onOpenSettings = viewModel::openSettings,
                    onRetryLoad = viewModel::startObserving,
                    onLoadMore = viewModel::loadMoreExpenses,
                    onExportCsvToUri = { uri ->
                        viewModel.exportAllExpensesToCsv { csvContent ->
                            writeCsvToUri(appContext, uri, csvContent)
                        }
                    },
                )
            }

            MoneyTrackRoute.Entry -> {
                ExpenseEntryScreen(
                    draft = uiState.draft,
                    currency = uiState.currency,
                    isDeleting = uiState.isDeleting,
                    onBack = viewModel::navigateHome,
                    onDateChanged = viewModel::updateDraftDate,
                    onTitleChanged = viewModel::updateDraftTitle,
                    onCategoryChanged = viewModel::updateDraftCategory,
                    onAmountChanged = viewModel::updateDraftAmount,
                    onAddQuickAmount = viewModel::addQuickAmount,
                    onPaymentMethodChanged = viewModel::updateDraftPaymentMethod,
                    onNoteChanged = viewModel::updateDraftNote,
                    onReceiptChanged = viewModel::updateDraftReceipt,
                    onSave = viewModel::saveExpense,
                    onDelete = { id -> viewModel.deleteExpense(id, onSuccessNavigateHome = true) },
                )
            }
        }

        if (uiState.showSavedDialog) {
            SavedConfirmationDialog(
                savedTitle = uiState.lastSavedTitle,
                savedAmountMinor = uiState.lastSavedAmountMinor,
                totals = uiState.totals,
                currency = uiState.currency,
                onDoneHome = { viewModel.dismissSavedDialog(addAnother = false) },
                onAddAnother = { viewModel.dismissSavedDialog(addAnother = true) },
            )
        }

        if (uiState.showSettingsSheet) {
            SettingsSheet(
                accountName = user.displayName,
                accountEmail = user.email,
                selectedCurrency = uiState.currency,
                onSelectCurrency = viewModel::selectCurrency,
                onSignOut = {
                    viewModel.closeSettings()
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                    )
                },
                onDismiss = viewModel::closeSettings,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

private suspend fun writeCsvToUri(
    context: Context,
    uri: Uri,
    csvContent: String,
): Result<Unit> = withContext(Dispatchers.IO) {
    try {
        val output = context.contentResolver.openOutputStream(uri)
            ?: return@withContext Result.failure(IOException("Unable to open the selected file."))
        output.use { stream ->
            stream.write(csvContent.toByteArray(Charsets.UTF_8))
            stream.flush()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
