package com.example.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.ExpenseTotals
import com.example.data.MoneyRules
import com.example.data.SupportedCurrency
import com.example.ui.components.ThreeDCard
import com.example.ui.components.ThreeDIconBadge
import com.example.ui.components.ThreeDTactileButton
import com.example.ui.theme.DarkEmeraldCardTop
import com.example.ui.theme.EmeraldDarkBevel
import com.example.ui.theme.EmeraldDeepBevel
import com.example.ui.theme.EmeraldHighlight
import com.example.ui.theme.GoldAccent

@Composable
fun SavedConfirmationDialog(
    savedTitle: String,
    savedAmountMinor: Long,
    totals: ExpenseTotals,
    currency: SupportedCurrency,
    onDoneHome: () -> Unit,
    onAddAnother: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val popScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.78f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dialog_pop",
    )

    Dialog(onDismissRequest = onDoneHome) {
        ThreeDCard(
            shape = RoundedCornerShape(28.dp),
            bevelDepth = 6.dp,
            borderColor = GoldAccent.copy(alpha = 0.45f),
            tag = "saved_confirmation_dialog",
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ThreeDIconBadge(
                    size = 64.dp,
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    bevelColor = if (isDark) EmeraldDarkBevel else EmeraldDeepBevel.copy(alpha = 0.45f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.saved_dialog_title),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$savedTitle · ${MoneyRules.formatMoney(savedAmountMinor, currency)}",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.saved_dialog_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TotalMiniBox(
                        label = stringResource(R.string.label_todays_total),
                        value = MoneyRules.formatMoney(totals.todayTotalMinor, currency),
                        highlighted = true,
                        modifier = Modifier.weight(1f),
                    )
                    TotalMiniBox(
                        label = stringResource(R.string.label_month_total),
                        value = MoneyRules.formatMoney(totals.monthTotalMinor, currency),
                        highlighted = false,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                ThreeDTactileButton(
                    onClick = onDoneHome,
                    height = 52.dp,
                    bevelDepth = 4.dp,
                    shape = RoundedCornerShape(16.dp),
                    topColor = EmeraldHighlight,
                    bottomColor = if (isDark) DarkEmeraldCardTop else MaterialTheme.colorScheme.primary,
                    bevelColor = if (isDark) EmeraldDarkBevel else EmeraldDeepBevel,
                    contentColor = Color.White,
                    tag = "saved_dialog_home_button",
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.btn_done),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onAddAnother,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("saved_dialog_add_another_button"),
                ) {
                    Text(stringResource(R.string.btn_add_another))
                }
            }
        }
    }
}

@Composable
private fun TotalMiniBox(
    label: String,
    value: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
) {
    val isDark = isSystemInDarkTheme()
    ThreeDCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        bevelDepth = 3.dp,
        containerColor = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        bevelColor = if (highlighted) {
            if (isDark) EmeraldDarkBevel else EmeraldDeepBevel.copy(alpha = 0.45f)
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                ),
                color = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                textAlign = TextAlign.Center,
            )
        }
    }
}
