package com.movra.android.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val LightsOutBlack = Color(0xFF000000)
private val LightsOutSurface = Color(0xFF16181C)
private val LightsOutPill = Color(0xFF202327)
private val LightsOutDivider = Color(0xFF2F3336)
private val XBlue = Color(0xFF1D9BF0)
private val XBlueContainer = Color(0xFF0C2B42)

/**
 * Pure OLED black canvas matching X.com's Lights Out mode.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.background(LightsOutBlack),
        content = content,
    )
}

/**
 * Flat Lights Out elevated surface with a crisp 0.5dp hairline divider border.
 * Keeps existing signature parameters for backwards compatibility; specular
 * sheen is intentionally omitted in X.com's flat aesthetic.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color = LightsOutSurface,
    @Suppress("UNUSED_PARAMETER") highlightAlpha: Float = 0f,
    borderAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    val borderModifier = if (borderAlpha > 0f) {
        Modifier.border(width = 0.5.dp, color = LightsOutDivider, shape = shape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(tintColor, shape)
            .then(borderModifier),
        content = content,
    )
}

/**
 * Flat capsule (CircleShape) pill.
 * Unselected: #202327 fill with 0.5dp #2F3336 hairline border.
 * Selected: #0C2B42 fill with 1dp #1D9BF0 border for high contrast with both
 * onTertiaryContainer (#8ED0F9) and onBackground (#E7E9EA).
 */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current

    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.95f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "liquidGlassPillScale",
    )

    val targetTint = if (selected) XBlueContainer else LightsOutPill
    val targetBorderColor = if (selected) XBlue else LightsOutDivider
    val borderWidth = if (selected) 1.dp else 0.5.dp

    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "liquidGlassPillTint",
    )
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "liquidGlassPillBorder",
    )

    val interactiveModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
        ) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(tint, CircleShape)
            .border(width = borderWidth, color = borderColor, shape = CircleShape)
            .then(interactiveModifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * Clean flat circular button with a crisp 0.75dp #2F3336 border,
 * spring press scale, and CLOCK_TICK haptic feedback.
 */
@Composable
fun LiquidGlassOrb(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tintColor: Color = LightsOutSurface,
    borderAlpha: Float = 1f,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "liquidGlassOrbScale",
    )

    val borderModifier = if (borderAlpha > 0f) {
        Modifier.border(width = 0.75.dp, color = LightsOutDivider, shape = CircleShape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(tintColor, CircleShape)
            .then(borderModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
        content = content,
    )
}
