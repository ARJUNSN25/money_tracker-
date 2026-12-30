package com.example.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CsvExporter
import com.example.data.DateHelpers
import com.example.data.Expense
import com.example.data.MoneyRules
import com.example.data.SupportedCurrency
import com.example.ui.components.Interactive3DTiltCard
import com.example.ui.components.ThreeDAtmosphericBackground
import com.example.ui.components.ThreeDCard
import com.example.ui.components.ThreeDIconBadge
import com.example.ui.components.ThreeDTactileButton
import com.example.ui.theme.DarkCardBevel
import com.example.ui.theme.DarkCardRimTop
import com.example.ui.theme.DarkEmeraldCardBottom
import com.example.ui.theme.DarkEmeraldCardTop
import com.example.ui.theme.EmeraldDarkBevel
import com.example.ui.theme.EmeraldDeepBevel
import com.example.ui.theme.EmeraldHighlight
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldAccentLight
import com.example.ui.theme.LightCardBevel
import com.example.ui.theme.LightCardRimTop
import com.example.ui.theme.LogoPaperCanvas
import com.example.ui.theme.TerracottaDeepBevel
import com.example.ui.theme.TerracottaHighlight
import com.example.ui.theme.TerracottaSoftBevel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: MoneyTrackUiState,
    onEnterManual: () -> Unit,
    onReceiptPicked: (Uri) -> Unit,
    onEditExpense: (Expense) -> Unit,
    onOpenSettings: () -> Unit,
    onRetryLoad: () -> Unit,
    onLoadMore: () -> Unit,
    onExportCsvToUri: (Uri) -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val cameraDeniedMsg = stringResource(R.string.camera_permission_denied)
    val cameraUnavailableMsg = stringResource(R.string.camera_unavailable)

    var showImportSheet by remember { mutableStateOf(false) }
    var cameraMessage by remember { mutableStateOf<String?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                showImportSheet = false
                cameraMessage = null
                onReceiptPicked(uri)
            }
        },
    )

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            val capturedUri = pendingCameraUriString?.let(Uri::parse)
            pendingCameraUriString = null
            if (success && capturedUri != null) {
                showImportSheet = false
                cameraMessage = null
                onReceiptPicked(capturedUri)
            } else {
                deleteTempCameraPhotoIfOwned(context, capturedUri)
            }
        },
    )

    val launchCamera: () -> Unit = {
        val uri = createTempCameraPhotoUri(context)
        if (uri == null) {
            cameraMessage = cameraUnavailableMsg
        } else {
            pendingCameraUriString = uri.toString()
            try {
                cameraMessage = null
                takePictureLauncher.launch(uri)
            } catch (_: ActivityNotFoundException) {
                deleteTempCameraPhotoIfOwned(context, uri)
                pendingCameraUriString = null
                cameraMessage = cameraUnavailableMsg
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                launchCamera()
            } else {
                cameraMessage = cameraDeniedMsg
            }
        },
    )

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
        onResult = { uri ->
            if (uri != null) {
                onExportCsvToUri(uri)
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ThreeDIconBadge(
                                size = 38.dp,
                                shape = RoundedCornerShape(12.dp),
                                containerColor = LogoPaperCanvas,
                                bevelColor = if (isDark) EmeraldDarkBevel else LightCardBevel,
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.img_money_track_mark),
                                    contentDescription = stringResource(R.string.cd_app_logo),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    actions = {
                        ThreeDCard(
                            shape = CircleShape,
                            bevelDepth = 2.dp,
                            containerColor = MaterialTheme.colorScheme.surface,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .width(48.dp),
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("settings_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.cd_settings),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                    ),
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Hero Headline: exact requested greeting
                    item(key = "hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.home_headline),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.testTag("home_headline_text"),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.home_subtitle),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Interactive 3D Metallic Emerald & Sculpted Ceramic Totals Deck
                    item(key = "totals") {
                        TotalsSummaryRow(
                            todayTotalMinor = uiState.totals.todayTotalMinor,
                            monthTotalMinor = uiState.totals.monthTotalMinor,
                            currency = uiState.currency,
                            monthLabel = DateHelpers.formatMonthLabel(uiState.todayEpochDay),
                        )
                    }

                    // Exactly TWO tactile 3D extruded primary action buttons
                    item(key = "primary_actions") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ThreeDTactileButton(
                                onClick = onEnterManual,
                                height = 60.dp,
                                bevelDepth = 5.dp,
                                shape = RoundedCornerShape(18.dp),
                                topColor = EmeraldHighlight,
                                bottomColor = if (isDark) DarkEmeraldCardTop else MaterialTheme.colorScheme.primary,
                                bevelColor = if (isDark) EmeraldDarkBevel else EmeraldDeepBevel,
                                rimColor = Color.White.copy(alpha = 0.42f),
                                contentColor = Color.White,
                                tag = "enter_expense_manual_button",
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.btn_enter_manual),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            ThreeDTactileButton(
                                onClick = {
                                    cameraMessage = null
                                    showImportSheet = true
                                },
                                height = 58.dp,
                                bevelDepth = 5.dp,
                                shape = RoundedCornerShape(18.dp),
                                topColor = if (isDark) MaterialTheme.colorScheme.secondaryContainer else TerracottaHighlight.copy(alpha = 0.16f),
                                bottomColor = if (isDark) Color(0xFF4A2508) else MaterialTheme.colorScheme.secondaryContainer,
                                bevelColor = if (isDark) TerracottaDeepBevel else TerracottaSoftBevel,
                                rimColor = if (isDark) Color.White.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.8f),
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                tag = "auto_import_scan_button",
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DocumentScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(24.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.btn_auto_import),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Recent expenses section header with sculpted 3D Export CSV pill
                    item(key = "recent_header") {
                        val canExport = uiState.feedState is ExpensesFeedState.Success &&
                            uiState.feedState.expenses.isNotEmpty() &&
                            !uiState.isExportingCsv
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.label_recent_expenses),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (canExport) MaterialTheme.colorScheme.surface else Color.Transparent,
                                border = if (canExport) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                } else {
                                    null
                                },
                                shadowElevation = if (canExport) 2.dp else 0.dp,
                            ) {
                                TextButton(
                                    onClick = {
                                        csvExportLauncher.launch(
                                            CsvExporter.defaultFileName(uiState.todayEpochDay)
                                        )
                                    },
                                    enabled = canExport,
                                    modifier = Modifier.testTag("export_csv_button"),
                                ) {
                                    if (uiState.isExportingCsv) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.btn_exporting_csv),
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.FileDownload,
                                            contentDescription = stringResource(R.string.cd_export_csv),
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.btn_export_csv),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (val feed = uiState.feedState) {
                        ExpensesFeedState.Loading -> {
                            item(key = "loading") {
                                ThreeDCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp,
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "Loading your expenses…",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        is ExpensesFeedState.Error -> {
                            item(key = "error") {
                                ThreeDCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("expenses_error_card"),
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.4f),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        horizontalAlignment = Alignment.Start,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.ErrorOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = stringResource(R.string.error_load_expenses),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = feed.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        TextButton(
                                            onClick = onRetryLoad,
                                            modifier = Modifier.testTag("retry_load_button"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.btn_retry),
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        is ExpensesFeedState.Success -> {
                            if (feed.expenses.isEmpty()) {
                                item(key = "empty") {
                                    ThreeDCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("empty_expenses_card"),
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 24.dp, vertical = 28.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            ThreeDIconBadge(
                                                size = 60.dp,
                                                shape = CircleShape,
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Receipt,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(30.dp),
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Text(
                                                text = stringResource(R.string.empty_expenses_title),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = stringResource(R.string.empty_expenses_body),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(
                                    items = feed.expenses,
                                    key = { it.id },
                                ) { expense ->
                                    ExpenseRowCard(
                                        expense = expense,
                                        currency = uiState.currency,
                                        todayEpochDay = uiState.todayEpochDay,
                                        onClick = { onEditExpense(expense) },
                                    )
                                }

                                if (uiState.hasMoreExpenses) {
                                    item(key = "load_more") {
                                        OutlinedButton(
                                            onClick = onLoadMore,
                                            enabled = !uiState.isLoadingMore,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("load_more_expenses_button"),
                                        ) {
                                            if (uiState.isLoadingMore) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Loading older expenses…")
                                            } else {
                                                Text(stringResource(R.string.btn_load_more_expenses))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "bottom_space") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }

        if (showImportSheet) {
            AutoImportSourceSheet(
                cameraMessage = cameraMessage,
                onTakePhoto = {
                    val hasCamera = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasCamera) {
                        launchCamera()
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                onChooseGallery = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDismiss = {
                    showImportSheet = false
                    cameraMessage = null
                },
            )
        }
    }
}

@Composable
fun TotalsSummaryRow(
    todayTotalMinor: Long,
    monthTotalMinor: Long,
    currency: SupportedCurrency,
    monthLabel: String,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Primary metallic 3D Emerald card — Today's Total
        TotalMetric3DCard(
            label = stringResource(R.string.label_todays_total),
            amountFormatted = MoneyRules.formatMoney(todayTotalMinor, currency),
            subtitle = "Today",
            icon = Icons.Rounded.Today,
            surfaceBrush = Brush.linearGradient(
                colors = if (isDark) {
                    listOf(DarkEmeraldCardTop, DarkEmeraldCardBottom)
                } else {
                    listOf(EmeraldHighlight, MaterialTheme.colorScheme.primary)
                },
            ),
            bevelColor = if (isDark) EmeraldDarkBevel else EmeraldDeepBevel,
            rimColor = GoldAccentLight.copy(alpha = 0.55f),
            contentColor = Color.White,
            accentDotColor = GoldAccentLight,
            shadowTint = MaterialTheme.colorScheme.primary,
            tag = "todays_total_card",
            modifier = Modifier.weight(1f),
        )

        // Sculpted 3D Ceramic card — This Month Total
        TotalMetric3DCard(
            label = stringResource(R.string.label_month_total),
            amountFormatted = MoneyRules.formatMoney(monthTotalMinor, currency),
            subtitle = monthLabel,
            icon = Icons.Rounded.AccountBalanceWallet,
            surfaceBrush = Brush.verticalGradient(
                colors = listOf(
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ),
            bevelColor = if (isDark) DarkCardBevel else LightCardBevel,
            rimColor = if (isDark) DarkCardRimTop else LightCardRimTop,
            contentColor = MaterialTheme.colorScheme.onSurface,
            accentDotColor = GoldAccent,
            shadowTint = GoldAccent,
            tag = "month_total_card",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TotalMetric3DCard(
    label: String,
    amountFormatted: String,
    subtitle: String,
    icon: ImageVector,
    surfaceBrush: Brush,
    bevelColor: Color,
    rimColor: Color,
    contentColor: Color,
    accentDotColor: Color,
    shadowTint: Color,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Interactive3DTiltCard(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        bevelDepth = 6.dp,
        maxTiltDegrees = 12f,
        surfaceBrush = surfaceBrush,
        bevelColor = bevelColor,
        rimColor = rimColor,
        shadowTint = shadowTint,
        tag = tag,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(contentColor.copy(alpha = 0.14f))
                            .border(
                                width = 0.8.dp,
                                color = contentColor.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(9.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = contentColor.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentDotColor),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            AnimatedContent(
                targetState = amountFormatted,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                },
                label = "total_value_anim",
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ExpenseRowCard(
    expense: Expense,
    currency: SupportedCurrency,
    todayEpochDay: Long,
    onClick: () -> Unit,
) {
    val category = expense.parsedCategory
    val paymentMethod = expense.parsedPaymentMethod

    ThreeDCard(
        shape = RoundedCornerShape(18.dp),
        bevelDepth = 3.dp,
        tag = "expense_item_card",
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ThreeDIconBadge(
                size = 46.dp,
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Icon(
                    imageVector = category.icon(),
                    contentDescription = category.label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(23.dp),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = buildString {
                        append(DateHelpers.formatEpochDay(expense.dateEpochDay, todayEpochDay))
                        append(" · ")
                        append(paymentMethod.label)
                        if (expense.receiptAttached) {
                            append(" · Receipt")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (expense.note.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = expense.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = MoneyRules.formatMoney(expense.amountMinor, currency),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}
