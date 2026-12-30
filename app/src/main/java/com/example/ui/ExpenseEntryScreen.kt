package com.example.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DateHelpers
import com.example.data.ExpenseCategory
import com.example.data.MoneyRules
import com.example.data.PaymentMethod
import com.example.data.SupportedCurrency
import com.example.ui.components.ThreeDAtmosphericBackground
import com.example.ui.components.ThreeDCard
import com.example.ui.components.ThreeDSelectableChip
import com.example.ui.components.ThreeDTactileButton
import com.example.ui.theme.DarkEmeraldCardTop
import com.example.ui.theme.EmeraldDarkBevel
import com.example.ui.theme.EmeraldDeepBevel
import com.example.ui.theme.EmeraldHighlight
import com.example.ui.theme.TerracottaDeepBevel
import com.example.ui.theme.TerracottaSoftBevel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEntryScreen(
    draft: ExpenseEntryDraft,
    currency: SupportedCurrency,
    isDeleting: Boolean,
    onBack: () -> Unit,
    onDateChanged: (Long) -> Unit,
    onTitleChanged: (String) -> Unit,
    onCategoryChanged: (ExpenseCategory) -> Unit,
    onAmountChanged: (String) -> Unit,
    onAddQuickAmount: (Long) -> Unit,
    onPaymentMethodChanged: (PaymentMethod) -> Unit,
    onNoteChanged: (String) -> Unit,
    onReceiptChanged: (Uri?) -> Unit,
    onSave: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val cameraDeniedMsg = stringResource(R.string.camera_permission_denied)
    val cameraUnavailableMsg = stringResource(R.string.camera_unavailable)
    val amountFocusRequester = remember { FocusRequester() }

    BackHandler(enabled = !draft.isSaving && !isDeleting, onBack = onBack)

    var showDatePicker by remember { mutableStateOf(false) }
    var showReceiptZoom by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var cameraNotice by remember { mutableStateOf<String?>(null) }
    var pendingRetakeUriString by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(draft.isEditing, draft.receiptUri) {
        if (!draft.isEditing && draft.receiptUri != null && draft.amountInput.isEmpty()) {
            amountFocusRequester.requestFocus()
        }
    }

    val replacePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                cameraNotice = null
                onReceiptChanged(uri)
            }
        },
    )

    val retakePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val capturedUri = pendingRetakeUriString?.let(Uri::parse)
            pendingRetakeUriString = null
            if (success && capturedUri != null) {
                cameraNotice = null
                onReceiptChanged(capturedUri)
            } else {
                deleteTempCameraPhotoIfOwned(context, capturedUri)
            }
        },
    )

    val launchRetakeCamera: () -> Unit = {
        val uri = createTempCameraPhotoUri(context)
        if (uri == null) {
            cameraNotice = cameraUnavailableMsg
        } else {
            pendingRetakeUriString = uri.toString()
            try {
                cameraNotice = null
                retakePictureLauncher.launch(uri)
            } catch (_: ActivityNotFoundException) {
                deleteTempCameraPhotoIfOwned(context, uri)
                pendingRetakeUriString = null
                cameraNotice = cameraUnavailableMsg
            }
        }
    }

    val retakePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                launchRetakeCamera()
            } else {
                cameraNotice = cameraDeniedMsg
            }
        },
    )

    ThreeDAtmosphericBackground {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(
                                if (draft.isEditing) R.string.entry_title_edit else R.string.entry_title_add
                            ),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    },
                    navigationIcon = {
                        ThreeDCard(
                            shape = CircleShape,
                            bevelDepth = 2.dp,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .width(48.dp),
                        ) {
                            IconButton(
                                onClick = onBack,
                                enabled = !draft.isSaving && !isDeleting,
                                modifier = Modifier.testTag("entry_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.cd_back),
                                )
                            }
                        }
                    },
                    actions = {
                        if (draft.isEditing && draft.editingExpenseId != null) {
                            ThreeDCard(
                                shape = CircleShape,
                                bevelDepth = 2.dp,
                                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.25f),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .width(48.dp),
                            ) {
                                IconButton(
                                    onClick = { showDeleteConfirm = true },
                                    enabled = !draft.isSaving && !isDeleting,
                                    modifier = Modifier.testTag("entry_delete_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = stringResource(R.string.btn_delete_expense),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .imePadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ThreeDTactileButton(
                            onClick = onSave,
                            enabled = !draft.isSaving && !isDeleting,
                            height = 56.dp,
                            bevelDepth = 5.dp,
                            shape = RoundedCornerShape(18.dp),
                            topColor = EmeraldHighlight,
                            bottomColor = if (isDark) DarkEmeraldCardTop else MaterialTheme.colorScheme.primary,
                            bevelColor = if (isDark) EmeraldDarkBevel else EmeraldDeepBevel,
                            contentColor = Color.White,
                            tag = "save_expense_button",
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp),
                        ) {
                            if (draft.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Saving…",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        if (draft.isEditing) R.string.btn_update_expense else R.string.btn_save_expense
                                    ),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Optional on-device receipt photo preview card
                    if (draft.receiptUri != null) {
                        ReceiptPreviewCard(
                            receiptUri = draft.receiptUri,
                            cameraNotice = cameraNotice,
                            onExpand = { showReceiptZoom = true },
                            onRetake = {
                                val hasCamera = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCamera) {
                                    launchRetakeCamera()
                                } else {
                                    retakePermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            onReplaceFromGallery = {
                                replacePhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onRemove = {
                                cameraNotice = null
                                onReceiptChanged(null)
                            },
                        )
                    } else if (draft.hadReceiptAttached) {
                        ThreeDCard(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.receipt_badge_attached),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }

                    // Server / submit error banner
                    if (draft.submitError != null) {
                        ThreeDCard(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("entry_submit_error"),
                        ) {
                            Text(
                                text = draft.submitError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }

                    // Section 1: Amount & Date sculpted 3D card
                    ThreeDCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.field_amount),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = draft.amountInput,
                                    onValueChange = onAmountChanged,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(amountFocusRequester)
                                        .testTag("amount_input"),
                                    placeholder = {
                                        Text(
                                            text = stringResource(R.string.field_amount_placeholder),
                                            style = MaterialTheme.typography.headlineSmall,
                                        )
                                    },
                                    prefix = {
                                        Text(
                                            text = "${currency.symbol} ",
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    },
                                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    singleLine = true,
                                    isError = draft.amountError != FormFieldError.NONE,
                                    supportingText = when (draft.amountError) {
                                        FormFieldError.AMOUNT_INVALID -> {
                                            { Text(stringResource(R.string.error_amount_required)) }
                                        }
                                        FormFieldError.AMOUNT_TOO_LARGE -> {
                                            { Text(stringResource(R.string.error_amount_too_large)) }
                                        }
                                        else -> null
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next,
                                    ),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = entryTextFieldColors(),
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(50L, 100L, 200L, 500L).forEach { preset ->
                                        Surface(
                                            onClick = { onAddQuickAmount(preset) },
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("quick_amount_$preset"),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 14.dp),
                                            ) {
                                                Text(
                                                    text = "+${currency.symbol}$preset",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontFeatureSettings = "tnum",
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Column {
                                val todayDay = remember { DateHelpers.todayEpochDay() }
                                val yesterdayDay = todayDay - 1L
                                Text(
                                    text = stringResource(R.string.field_date),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    val isToday = draft.dateEpochDay == todayDay
                                    val isYesterday = draft.dateEpochDay == yesterdayDay
                                    Surface(
                                        onClick = { onDateChanged(todayDay) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = if (isToday) 1.5.dp else 1.dp,
                                            color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("quick_date_today"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Today",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { onDateChanged(yesterdayDay) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isYesterday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            width = if (isYesterday) 1.5.dp else 1.dp,
                                            color = if (isYesterday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("quick_date_yesterday"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Yesterday",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = if (isYesterday) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    onClick = { showDatePicker = true },
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("date_picker_field"),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CalendarToday,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = DateHelpers.formatEpochDay(draft.dateEpochDay),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "Change",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section 2: Title & Note sculpted 3D card
                    ThreeDCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.field_title),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = draft.title,
                                    onValueChange = onTitleChanged,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("title_input"),
                                    placeholder = {
                                        Text(text = stringResource(R.string.field_title_placeholder))
                                    },
                                    singleLine = true,
                                    isError = draft.titleError != FormFieldError.NONE,
                                    supportingText = when (draft.titleError) {
                                        FormFieldError.TITLE_REQUIRED -> {
                                            { Text(stringResource(R.string.error_title_required)) }
                                        }
                                        FormFieldError.TITLE_TOO_LONG -> {
                                            { Text(stringResource(R.string.error_title_too_long)) }
                                        }
                                        else -> null
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Next,
                                    ),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = entryTextFieldColors(),
                                )
                            }

                            Column {
                                Text(
                                    text = stringResource(R.string.field_note),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = draft.note,
                                    onValueChange = onNoteChanged,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("note_input"),
                                    placeholder = {
                                        Text(text = stringResource(R.string.field_note_placeholder))
                                    },
                                    minLines = 2,
                                    maxLines = 4,
                                    isError = draft.noteError != FormFieldError.NONE,
                                    supportingText = {
                                        val errText = if (draft.noteError == FormFieldError.NOTE_TOO_LONG) {
                                            stringResource(R.string.error_note_too_long)
                                        } else {
                                            "${draft.note.length}/${MoneyRules.MAX_NOTE_LENGTH}"
                                        }
                                        Text(text = errText)
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Sentences,
                                        imeAction = ImeAction.Done,
                                    ),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = entryTextFieldColors(),
                                )
                            }
                        }
                    }

                    // Section 3: Tactile 3D Category chips
                    ThreeDCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.field_category),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                ExpenseCategory.entries.forEach { category ->
                                    val selected = draft.category == category
                                    ThreeDSelectableChip(
                                        selected = selected,
                                        onClick = { onCategoryChanged(category) },
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedBevelColor = if (isDark) EmeraldDarkBevel else EmeraldDeepBevel.copy(alpha = 0.55f),
                                        tag = "category_chip_${category.name.lowercase()}",
                                        leadingContent = {
                                            Icon(
                                                imageVector = category.icon(),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = category.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // Section 4: Tactile 3D Payment Method chips
                    ThreeDCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.field_payment_method),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PaymentMethod.entries.forEach { method ->
                                    val selected = draft.paymentMethod == method
                                    ThreeDSelectableChip(
                                        selected = selected,
                                        onClick = { onPaymentMethodChanged(method) },
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        selectedBevelColor = if (isDark) TerracottaDeepBevel else TerracottaSoftBevel,
                                        tag = "payment_chip_${method.name.lowercase()}",
                                        leadingContent = {
                                            Icon(
                                                imageVector = method.icon(),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = method.label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = DateHelpers.epochDayToUtcMillis(draft.dateEpochDay),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onDateChanged(DateHelpers.utcMillisToEpochDay(millis))
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showReceiptZoom && draft.receiptUri != null) {
        Dialog(
            onDismissRequest = { showReceiptZoom = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.9f))
                    .padding(16.dp),
            ) {
                AsyncImage(
                    model = draft.receiptUri,
                    contentDescription = stringResource(R.string.cd_receipt_photo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center),
                )
                IconButton(
                    onClick = { showReceiptZoom = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(24.dp))
                        .testTag("close_receipt_zoom_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && draft.editingExpenseId != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_dialog_title)) },
            text = { Text(stringResource(R.string.delete_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(draft.editingExpenseId)
                    },
                    modifier = Modifier.testTag("confirm_delete_button"),
                ) {
                    Text(
                        text = stringResource(R.string.btn_delete_expense),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            },
        )
    }
}

@Composable
private fun ReceiptPreviewCard(
    receiptUri: Uri,
    cameraNotice: String?,
    onExpand: () -> Unit,
    onRetake: () -> Unit,
    onReplaceFromGallery: () -> Unit,
    onRemove: () -> Unit,
) {
    ThreeDCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("receipt_preview_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.receipt_preview_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.receipt_preview_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (cameraNotice != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = cameraNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            AsyncImage(
                model = receiptUri,
                contentDescription = stringResource(R.string.cd_receipt_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onExpand),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onRetake,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("retake_receipt_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.receipt_action_retake),
                        maxLines = 1,
                    )
                }
                OutlinedButton(
                    onClick = onReplaceFromGallery,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("replace_receipt_button"),
                ) {
                    Text(
                        text = stringResource(R.string.receipt_action_gallery),
                        maxLines = 1,
                    )
                }
            }
            TextButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.End)
                    .height(48.dp)
                    .testTag("remove_receipt_button"),
            ) {
                Text(
                    text = stringResource(R.string.receipt_action_remove),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun entryTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    errorContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
)
