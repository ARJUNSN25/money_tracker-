package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DarkCardBevel
import com.example.ui.theme.DarkCardRimTop
import com.example.ui.theme.EmeraldDeepBevel
import com.example.ui.theme.EmeraldGlowDark
import com.example.ui.theme.EmeraldGlowLight
import com.example.ui.theme.GoldGlowDark
import com.example.ui.theme.GoldGlowLight
import com.example.ui.theme.LightCardBevel
import com.example.ui.theme.LightCardRimTop

/**
 * Full-screen atmospheric lighting backdrop with soft emerald and antique-gold depth orbs,
 * giving 3D cards and buttons a realistic surface plane to float above.
 */
@Composable
fun ThreeDAtmosphericBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val baseBg = MaterialTheme.colorScheme.background
    val topGlow = if (isDark) EmeraldGlowDark else EmeraldGlowLight
    val goldGlow = if (isDark) GoldGlowDark else GoldGlowLight
    val lowerTint = if (isDark) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                // Soft vertical tonal wash for depth horizon
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(baseBg, lowerTint, baseBg),
                    ),
                )
                // Upper-right emerald studio key light
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.08f),
                        radius = size.maxDimension * 0.56f,
                    ),
                    radius = size.maxDimension * 0.56f,
                    center = Offset(size.width * 0.88f, size.height * 0.08f),
                )
                // Mid-left antique gold bounce light
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(goldGlow, Color.Transparent),
                        center = Offset(size.width * 0.06f, size.height * 0.42f),
                        radius = size.maxDimension * 0.48f,
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.06f, size.height * 0.42f),
                )
                // Subtle bottom ambient rim glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlow.copy(alpha = topGlow.alpha * 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.72f, size.height * 0.92f),
                        radius = size.maxDimension * 0.44f,
                    ),
                    radius = size.maxDimension * 0.44f,
                    center = Offset(size.width * 0.72f, size.height * 0.92f),
                )
            },
        content = content,
    )
}

/**
 * Hero 3D showcase container that users can drag directly in any direction to tilt in real
 * perspective space with a sliding specular light sheen and spring rebound on release.
 */
@Composable
fun Interactive3DShowcaseCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(30.dp),
    maxTiltDegrees: Float = 18f,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    bevelColor: Color? = null,
    borderColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val resolvedBevel = bevelColor ?: if (isDark) DarkCardBevel else LightCardBevel
    val resolvedRim = borderColor ?: if (isDark) DarkCardRimTop else LightCardRimTop

    var targetRotX by remember { mutableFloatStateOf(0f) }
    var targetRotY by remember { mutableFloatStateOf(0f) }
    var cardSize by remember { mutableFloatStateOf(300f) }

    val animRotX by animateFloatAsState(
        targetValue = targetRotX,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "showcase_rot_x",
    )
    val animRotY by animateFloatAsState(
        targetValue = targetRotY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "showcase_rot_y",
    )
    val isTilted = targetRotX != 0f || targetRotY != 0f
    val animScale by animateFloatAsState(
        targetValue = if (isTilted) 1.035f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "showcase_scale",
    )

    Box(
        modifier = modifier
            .onSizeChanged { cardSize = maxOf(it.width, it.height).toFloat().coerceAtLeast(1f) }
            .pointerInput(maxTiltDegrees) {
                detectDragGestures(
                    onDragStart = { offset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val nx = ((offset.x / cardSize) - 0.5f) * 2f
                        val ny = ((offset.y / cardSize) - 0.5f) * 2f
                        targetRotY = (nx * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                        targetRotX = (-ny * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val nx = ((change.position.x / cardSize) - 0.5f) * 2f
                        val ny = ((change.position.y / cardSize) - 0.5f) * 2f
                        targetRotY = (nx * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                        targetRotX = (-ny * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                    },
                    onDragEnd = {
                        targetRotX = 0f
                        targetRotY = 0f
                    },
                    onDragCancel = {
                        targetRotX = 0f
                        targetRotY = 0f
                    },
                )
            }
            .graphicsLayer {
                rotationX = animRotX
                rotationY = animRotY
                scaleX = animScale
                scaleY = animScale
                cameraDistance = 12f * density
            },
    ) {
        // Extruded 3D plinth base underneath
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 8.dp)
                .shadow(
                    elevation = 20.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.24f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.35f else 0.28f),
                )
                .background(resolvedBevel, shape),
        )
        // Main top face with moving specular sheen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(containerColor)
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            resolvedRim,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            resolvedBevel.copy(alpha = 0.65f),
                        ),
                    ),
                    shape = shape,
                )
                .drawWithContent {
                    drawContent()
                    // Dynamic light sheen sweeps across face opposite to the tilt vector
                    val sheenCenterX = size.width * (0.5f - (animRotY / (maxTiltDegrees * 2.2f)))
                    val sheenCenterY = size.height * (0.35f + (animRotX / (maxTiltDegrees * 2.2f)))
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.16f else 0.32f),
                                Color.Transparent,
                            ),
                            center = Offset(sheenCenterX, sheenCenterY),
                            radius = size.maxDimension * 0.85f,
                        ),
                    )
                },
            content = content,
        )
    }
}

/**
 * Scroll-safe interactive 3D card for dashboards and lists.
 * Passively observes press position (never swallows vertical scroll gestures!) so pressing
 * any corner dips and tilts that exact corner in 3D space with a moving specular gleam.
 */
@Composable
fun Interactive3DTiltCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    bevelDepth: Dp = 5.dp,
    maxTiltDegrees: Float = 9f,
    surfaceBrush: Brush,
    bevelColor: Color,
    rimColor: Color,
    shadowTint: Color = MaterialTheme.colorScheme.primary,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current.density
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    var targetRotX by remember { mutableFloatStateOf(0f) }
    var targetRotY by remember { mutableFloatStateOf(0f) }
    var sizePx by remember { mutableFloatStateOf(1f) }
    var heightPx by remember { mutableFloatStateOf(1f) }

    val animRotX by animateFloatAsState(
        targetValue = targetRotX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "card_rot_x",
    )
    val animRotY by animateFloatAsState(
        targetValue = targetRotY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "card_rot_y",
    )
    val animPressDepth by animateDpAsState(
        targetValue = if (isPressed || targetRotX != 0f || targetRotY != 0f) bevelDepth * 0.62f else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "card_press_depth",
    )
    val animScale by animateFloatAsState(
        targetValue = if (isPressed || targetRotX != 0f || targetRotY != 0f) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "card_scale",
    )

    Box(
        modifier = modifier
            .padding(bottom = bevelDepth)
            .onSizeChanged { s: IntSize ->
                sizePx = s.width.toFloat().coerceAtLeast(1f)
                heightPx = s.height.toFloat().coerceAtLeast(1f)
            }
            .pointerInput(maxTiltDegrees) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val nx = ((down.position.x / sizePx) - 0.5f) * 2f
                    val ny = ((down.position.y / heightPx) - 0.5f) * 2f
                    targetRotY = (nx * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                    targetRotX = (-ny * maxTiltDegrees).coerceIn(-maxTiltDegrees, maxTiltDegrees)
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    targetRotX = 0f
                    targetRotY = 0f
                }
            }
            .graphicsLayer {
                rotationX = animRotX
                rotationY = animRotY
                scaleX = animScale
                scaleY = animScale
                cameraDistance = 14f * density
            },
    ) {
        // Grounded 3D extruded bevel base
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = bevelDepth)
                .shadow(
                    elevation = if (isPressed) 4.dp else 12.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.16f),
                    spotColor = shadowTint.copy(alpha = if (isDark) 0.3f else 0.22f),
                )
                .background(bevelColor, shape),
        )
        // Top sculpted face
        val faceModifier = Modifier
            .fillMaxWidth()
            .offset(y = animPressDepth)
            .clip(shape)
            .background(surfaceBrush)
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(rimColor, rimColor.copy(alpha = 0.18f)),
                ),
                shape = shape,
            )
            .drawWithContent {
                drawContent()
                val sheenX = size.width * (0.35f - (animRotY / 28f))
                val sheenY = size.height * (0.18f + (animRotX / 28f))
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isDark) 0.11f else 0.20f),
                            Color.Transparent,
                        ),
                        center = Offset(sheenX, sheenY),
                        radius = size.maxDimension * 0.9f,
                    ),
                )
            }
            .let { base ->
                if (tag != null) base.testTag(tag) else base
            }
            .let { base ->
                if (onClick != null) {
                    base.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(color = Color.White.copy(alpha = 0.35f)),
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    base
                }
            }

        Box(modifier = faceModifier, content = content)
    }
}

/**
 * Tactile 3D extruded push-button with physical bevel base, top specular highlight,
 * spring compression animation, and crisp haptic feedback.
 */
@Composable
fun ThreeDTactileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 60.dp,
    bevelDepth: Dp = 5.dp,
    shape: Shape = RoundedCornerShape(18.dp),
    topColor: Color = MaterialTheme.colorScheme.primary,
    bottomColor: Color = EmeraldDeepBevel,
    bevelColor: Color = bottomColor,
    rimColor: Color = Color.White.copy(alpha = 0.38f),
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    tag: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val resolvedTop = if (enabled) topColor else MaterialTheme.colorScheme.surfaceVariant
    val resolvedBottom = if (enabled) bottomColor else MaterialTheme.colorScheme.surfaceVariant
    val resolvedBevel = if (enabled) bevelColor else MaterialTheme.colorScheme.outlineVariant
    val resolvedContent = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)

    val pressOffset by animateDpAsState(
        targetValue = if (isPressed && enabled) bevelDepth - 1.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "btn_press_offset",
    )

    Box(
        modifier = modifier
            .height(height + bevelDepth),
    ) {
        // Extruded 3D bottom lip + cast shadow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .align(Alignment.BottomCenter)
                .shadow(
                    elevation = if (isPressed || !enabled) 2.dp else 10.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.2f),
                    spotColor = resolvedBevel.copy(alpha = 0.45f),
                )
                .background(resolvedBevel, shape),
        )
        // Raised tactile face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = pressOffset)
                .clip(shape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(resolvedTop, resolvedBottom),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            if (enabled) rimColor else Color.Transparent,
                            Color.Transparent,
                        ),
                    ),
                    shape = shape,
                )
                .let { base -> if (tag != null) base.testTag(tag) else base }
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = resolvedContent.copy(alpha = 0.22f)),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                )
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides resolvedContent,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    content = content,
                )
            }
        }
    }
}

/**
 * Clean sculpted 3D card container for grouping form inputs, settings, and dialog sections.
 */
@Composable
fun ThreeDCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    bevelDepth: Dp = 4.dp,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    bevelColor: Color? = null,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val resolvedBevel = bevelColor ?: if (isDark) DarkCardBevel else LightCardBevel
    val resolvedRim = if (isDark) DarkCardRimTop else LightCardRimTop
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val animOffset by animateDpAsState(
        targetValue = if (isPressed && onClick != null) bevelDepth * 0.65f else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessHigh),
        label = "flat3d_offset",
    )

    Box(modifier = modifier.padding(bottom = bevelDepth)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = bevelDepth)
                .let { base ->
                    if (bevelDepth > 3.dp) {
                        base.shadow(
                            elevation = if (isPressed) 2.dp else 7.dp,
                            shape = shape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.10f),
                        )
                    } else {
                        base
                    }
                }
                .background(resolvedBevel, shape),
        )
        val topMod = Modifier
            .fillMaxWidth()
            .offset(y = animOffset)
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(containerColor, containerColor.copy(alpha = 0.96f)),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(resolvedRim, borderColor),
                ),
                shape = shape,
            )
            .let { base -> if (tag != null) base.testTag(tag) else base }
            .let { base ->
                if (onClick != null) {
                    base.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    base
                }
            }
        Box(modifier = topMod, content = content)
    }
}

/**
 * Raised 3D icon badge with subtle vertical sheen and bottom lip, used for category tiles and logo badges.
 */
@Composable
fun ThreeDIconBadge(
    size: Dp = 46.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    bevelColor: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val resolvedBevel = bevelColor ?: if (isDark) DarkCardBevel else LightCardBevel
    val resolvedRim = if (isDark) DarkCardRimTop else LightCardRimTop

    Box(modifier = Modifier.size(width = size, height = size + 3.dp)) {
        Box(
            modifier = Modifier
                .size(size)
                .offset(y = 3.dp)
                .background(resolvedBevel, shape),
        )
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            containerColor,
                            containerColor.copy(alpha = 0.88f),
                        ),
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(resolvedRim.copy(alpha = 0.85f), Color.Transparent),
                    ),
                    shape = shape,
                ),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

/**
 * Tactile 3D selectable chip with at least 48.dp touch target, spring scale bounce,
 * and extruded bottom lip when unselected that depresses smoothly when selected.
 */
@Composable
fun ThreeDSelectableChip(
    selected: Boolean,
    onClick: () -> Unit,
    selectedContainerColor: Color,
    selectedContentColor: Color,
    selectedBevelColor: Color,
    modifier: Modifier = Modifier,
    tag: String? = null,
    leadingContent: @Composable (() -> Unit)? = null,
    label: @Composable () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    val bgColor by animateColorAsState(
        targetValue = if (selected) selectedContainerColor else MaterialTheme.colorScheme.surface,
        label = "chip_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) selectedContentColor else MaterialTheme.colorScheme.onSurface,
        label = "chip_fg",
    )
    val bevelColor by animateColorAsState(
        targetValue = if (selected) selectedBevelColor else if (isDark) DarkCardBevel else LightCardBevel,
        label = "chip_bevel",
    )
    val faceOffset by animateDpAsState(
        targetValue = if (selected) 1.5.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chip_offset",
    )
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chip_scale",
    )

    Box(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        // 3D base lip
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(top = 3.dp)
                .background(bevelColor, shape),
        )
        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            shape = shape,
            color = bgColor,
            contentColor = fgColor,
            border = BorderStroke(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) selectedBevelColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .height(47.dp)
                .offset(y = faceOffset)
                .let { base -> if (tag != null) base.testTag(tag) else base },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp),
            ) {
                if (leadingContent != null) {
                    leadingContent()
                    Spacer(modifier = Modifier.width(6.dp))
                }
                label()
            }
        }
    }
}
