package com.example.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Zero-overhead backdrop token retained for API compatibility across tool screens.
 */
class Backdrop private constructor()

/**
 * Retained for API compatibility across tool screens; unused in the clean plain-surface theme.
 */
val LocalLiquidBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Semantic surface tones with simple, restrained solid colors across Light and Dark themes.
 */
enum class GlassTone {
    Neutral,
    Elevated,
    Cobalt,
    Amber,
    Emerald,
    Error
}

@Composable
fun isDarkGlassTheme(): Boolean {
    return MaterialTheme.colorScheme.background.luminance() < 0.5f
}

/**
 * Clean, completely plain solid background matching the active Light or Dark theme.
 */
@Composable
fun LiquidAmbientBackground(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    )
}

/**
 * Subtle tactile press scale feedback for interactive controls.
 */
fun Modifier.glassPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.975f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "surfacePressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Clean solid surface styling with crisp hairline borders and optional soft elevation
 * for floating navigation chrome and dialogs.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape,
    tone: GlassTone = GlassTone.Neutral,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    useRealBackdrop: Boolean = false,
    blurRadius: Dp = 16.dp,
    refractionHeight: Dp = 12.dp,
    refractionAmount: Dp = 20.dp,
    enableLens: Boolean = true,
    chromaticAberration: Boolean = false,
    elevatedShadow: Boolean = false,
    borderWidth: Dp = 1.dp
): Modifier {
    val isDark = isDarkGlassTheme()
    val colorScheme = MaterialTheme.colorScheme
    val surfaceColor = resolveSurfaceColor(tone = tone, colorScheme = colorScheme)
    val borderColor = resolveBorderColor(tone = tone, isDark = isDark, colorScheme = colorScheme)

    val shadowModifier = if (elevatedShadow) {
        Modifier.shadow(
            elevation = if (isDark) 6.dp else 4.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.08f),
            spotColor = Color.Black.copy(alpha = if (isDark) 0.40f else 0.10f)
        )
    } else {
        Modifier
    }

    return this
        .then(shadowModifier)
        .clip(shape)
        .background(color = surfaceColor, shape = shape)
        .border(
            width = borderWidth,
            color = borderColor,
            shape = shape
        )
}

private fun resolveSurfaceColor(
    tone: GlassTone,
    colorScheme: androidx.compose.material3.ColorScheme
): Color {
    return when (tone) {
        GlassTone.Neutral -> colorScheme.surfaceContainerLowest
        GlassTone.Elevated -> colorScheme.surfaceContainerLowest
        GlassTone.Cobalt -> colorScheme.primaryContainer
        GlassTone.Amber -> colorScheme.secondaryContainer
        GlassTone.Emerald -> colorScheme.tertiaryContainer
        GlassTone.Error -> colorScheme.errorContainer
    }
}

private fun resolveBorderColor(
    tone: GlassTone,
    isDark: Boolean,
    colorScheme: androidx.compose.material3.ColorScheme
): Color {
    return when (tone) {
        GlassTone.Cobalt -> colorScheme.primary.copy(alpha = if (isDark) 0.34f else 0.24f)
        GlassTone.Amber -> colorScheme.outlineVariant
        GlassTone.Emerald -> colorScheme.tertiary.copy(alpha = if (isDark) 0.34f else 0.24f)
        GlassTone.Error -> colorScheme.error.copy(alpha = 0.36f)
        GlassTone.Elevated -> colorScheme.outlineVariant
        GlassTone.Neutral -> colorScheme.outlineVariant
    }
}

/**
 * Clean minimal container card with solid background and hairline border.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    tone: GlassTone = GlassTone.Neutral,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    useRealBackdrop: Boolean = false,
    blurRadius: Dp = 16.dp,
    enableLens: Boolean = false,
    elevatedShadow: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    role: Role = Role.Button,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = modifier
            .then(
                if (onClick != null) Modifier.glassPressScale(interactionSource) else Modifier
            )
            .liquidGlass(
                shape = shape,
                tone = tone,
                elevatedShadow = false
            )
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                            role = role,
                            onClick = onClick
                        )
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Clean floating pill bar for toolbars, docks, badges, and mode switchers.
 */
@Composable
fun LiquidGlassFloatingBar(
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    tone: GlassTone = GlassTone.Elevated,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    blurRadius: Dp = 18.dp,
    chromaticAberration: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .liquidGlass(
                shape = shape,
                tone = tone,
                elevatedShadow = true,
                borderWidth = 1.dp
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

/**
 * Clean minimal Top App Bar with plain solid surface and crisp bottom hairline.
 */
@Composable
fun LiquidGlassTopBar(
    title: String,
    subtitle: String? = null,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(18.dp),
                    tone = GlassTone.Elevated,
                    elevatedShadow = false,
                    borderWidth = 1.dp
                )
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.widthIn(min = 48.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                navigationIcon?.invoke()
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.widthIn(min = 48.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions?.invoke(this)
            }
        }
    }
}

/**
 * Clean circular icon button (48.dp minimum accessible touch target).
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: GlassTone = GlassTone.Neutral,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    content: @Composable BoxScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor = when (tone) {
        GlassTone.Neutral -> MaterialTheme.colorScheme.surfaceContainerLow
        GlassTone.Elevated -> MaterialTheme.colorScheme.surfaceContainerLowest
        GlassTone.Cobalt -> MaterialTheme.colorScheme.primaryContainer
        GlassTone.Amber -> MaterialTheme.colorScheme.secondaryContainer
        GlassTone.Emerald -> MaterialTheme.colorScheme.tertiaryContainer
        GlassTone.Error -> MaterialTheme.colorScheme.errorContainer
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .glassPressScale(interactionSource, pressedScale = 0.92f)
            .padding(4.dp)
            .clip(CircleShape)
            .background(bgColor, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            }
        ) {
            content()
        }
    }
}

/**
 * Simple solid action button with clean contrast and tactile ripple feedback.
 */
@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: GlassTone = GlassTone.Cobalt,
    cornerRadius: Dp = 14.dp,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor = when (tone) {
        GlassTone.Cobalt -> MaterialTheme.colorScheme.primary
        GlassTone.Amber -> MaterialTheme.colorScheme.secondaryContainer
        GlassTone.Emerald -> MaterialTheme.colorScheme.tertiaryContainer
        GlassTone.Error -> MaterialTheme.colorScheme.errorContainer
        GlassTone.Elevated -> MaterialTheme.colorScheme.surfaceContainerLowest
        GlassTone.Neutral -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = when (tone) {
        GlassTone.Cobalt -> MaterialTheme.colorScheme.onPrimary
        GlassTone.Amber -> MaterialTheme.colorScheme.onSecondaryContainer
        GlassTone.Emerald -> MaterialTheme.colorScheme.onTertiaryContainer
        GlassTone.Error -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when (tone) {
        GlassTone.Cobalt -> Color.Transparent
        GlassTone.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .glassPressScale(interactionSource, pressedScale = 0.97f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .clip(shape)
            .background(containerColor, shape)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(1.dp, borderColor, shape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            content()
        }
    }
}

/**
 * Clean selectable filter / mode chip with crisp solid state transitions.
 */
@Composable
fun LiquidGlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selectedTone: GlassTone = GlassTone.Cobalt,
    backdrop: Backdrop? = LocalLiquidBackdrop.current
) {
    val shape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val activeBgColor by animateColorAsState(
        targetValue = if (selected) {
            when (selectedTone) {
                GlassTone.Amber -> MaterialTheme.colorScheme.secondaryContainer
                GlassTone.Emerald -> MaterialTheme.colorScheme.tertiaryContainer
                GlassTone.Error -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            }
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = spring(),
        label = "chipBgColor"
    )
    val activeBorderColor by animateColorAsState(
        targetValue = if (selected) {
            when (selectedTone) {
                GlassTone.Amber -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                GlassTone.Emerald -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                GlassTone.Error -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            }
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = spring(),
        label = "chipBorderColor"
    )
    val activeContentColor by animateColorAsState(
        targetValue = if (selected) {
            when (selectedTone) {
                GlassTone.Amber -> MaterialTheme.colorScheme.onSecondaryContainer
                GlassTone.Emerald -> MaterialTheme.colorScheme.onTertiaryContainer
                GlassTone.Error -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            }
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(),
        label = "chipContentColor"
    )

    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .glassPressScale(interactionSource, pressedScale = 0.96f)
            .clip(shape)
            .background(activeBgColor, shape)
            .border(1.dp, activeBorderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = activeContentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = activeContentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

data class LiquidNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val selected: Boolean,
    val showBadge: Boolean = false,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Clean floating bottom navigation bar with solid surface, subtle border,
 * and smooth sliding active pill indicator.
 */
@Composable
fun LiquidGlassFloatingNavBar(
    items: List<LiquidNavItem>,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    pageProgress: Float? = null
) {
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(60.dp)
                .liquidGlass(
                    shape = CircleShape,
                    tone = GlassTone.Elevated,
                    elevatedShadow = true,
                    borderWidth = 1.dp
                )
                .padding(5.dp)
        ) {
            val count = items.size.coerceAtLeast(1)
            val tabWidth = maxWidth / count
            val animatedOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessHigh
                ),
                label = "navPillOffset"
            )
            val indicatorOffset = if (pageProgress != null) {
                tabWidth * pageProgress.coerceIn(0f, (count - 1).toFloat())
            } else {
                animatedOffset
            }

            // Simple solid pill indicator
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val itemColor by animateColorAsState(
                        targetValue = if (item.selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = spring(),
                        label = "navItemColor"
                    )

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .glassPressScale(interactionSource, pressedScale = 0.95f)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = item.onClick
                            )
                            .padding(horizontal = 6.dp)
                            .testTag(item.testTag),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BadgedBox(
                            badge = {
                                if (item.showBadge) {
                                    Badge(containerColor = MaterialTheme.colorScheme.primary)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = itemColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = itemColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean minimal Navigation Rail for wide screens (retained for compatibility).
 */
@Composable
fun LiquidGlassNavigationRail(
    items: List<LiquidNavItem>,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .width(88.dp)
            .fillMaxHeight()
            .liquidGlass(
                shape = RoundedCornerShape(24.dp),
                tone = GlassTone.Elevated,
                elevatedShadow = true,
                borderWidth = 1.dp
            )
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        items.forEach { item ->
            val interactionSource = remember { MutableInteractionSource() }
            val itemColor by animateColorAsState(
                targetValue = if (item.selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = spring(),
                label = "railItemColor"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .glassPressScale(interactionSource, pressedScale = 0.95f)
                    .clip(RoundedCornerShape(16.dp))
                    .then(
                        if (item.selected) {
                            Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        role = Role.Tab,
                        onClick = item.onClick
                    )
                    .padding(vertical = 12.dp, horizontal = 6.dp)
                    .testTag(item.testTag),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BadgedBox(
                    badge = {
                        if (item.showBadge) {
                            Badge(containerColor = MaterialTheme.colorScheme.primary)
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (item.selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = itemColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = itemColor,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Clean minimal Dialog with solid surface and crisp hairline border.
 */
@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidBackdrop.current,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .liquidGlass(
                    shape = RoundedCornerShape(24.dp),
                    tone = GlassTone.Elevated,
                    elevatedShadow = true,
                    borderWidth = 1.dp
                )
                .padding(20.dp),
            content = content
        )
    }
}
