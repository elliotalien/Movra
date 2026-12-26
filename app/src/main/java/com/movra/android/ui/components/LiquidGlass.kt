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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val BackdropBase = Color(0xFF080406)
private val AmbientCrimsonPool = Color(0xFF3D0E1B)
private val AmbientOxbloodPool = Color(0xFF280912)
private val SpecularRoseWhite = Color(0xFFFFF2F4)
private val RimCrimsonTint = Color(0xFFE03C4E)

/**
 * Atmospheric obsidian-oxblood canvas with two ultra-soft radial ambient light
 * pools so translucent Liquid Glass surfaces have subtle crimson luminance to
 * refract across the screen.
 */
@Composable
fun LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .background(BackdropBase)
            .drawBehind {
                val topEndRadius = size.maxDimension * 0.72f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AmbientCrimsonPool.copy(alpha = 0.28f),
                            AmbientCrimsonPool.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = topEndRadius,
                    ),
                    radius = topEndRadius,
                    center = Offset(size.width * 0.92f, size.height * 0.08f),
                )

                val bottomStartRadius = size.maxDimension * 0.68f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AmbientOxbloodPool.copy(alpha = 0.22f),
                            AmbientOxbloodPool.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.10f, size.height * 0.90f),
                        radius = bottomStartRadius,
                    ),
                    radius = bottomStartRadius,
                    center = Offset(size.width * 0.10f, size.height * 0.90f),
                )
            },
        content = content,
    )
}

/**
 * Layered translucent Liquid Glass surface with a tinted base fill, vertical
 * top-sheen specular highlight across the upper 42%, and a directional 0.85dp
 * gradient rim border catching light from the top-left edge.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    tintColor: Color = Color(0xFF1F1116).copy(alpha = 0.62f),
    highlightAlpha: Float = 0.18f,
    borderAlpha: Float = 0.24f,
    content: @Composable BoxScope.() -> Unit,
) {
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            SpecularRoseWhite.copy(alpha = borderAlpha),
            Color.White.copy(alpha = borderAlpha * 0.42f),
            Color.White.copy(alpha = borderAlpha * 0.12f),
            RimCrimsonTint.copy(alpha = borderAlpha * 0.28f),
        ),
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(tintColor, shape)
            .drawBehind {
                val sheenHeight = size.height * 0.42f
                if (sheenHeight > 0f && highlightAlpha > 0f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = highlightAlpha),
                                Color.White.copy(alpha = highlightAlpha * 0.28f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = sheenHeight,
                        ),
                        size = size.copy(height = sheenHeight),
                    )
                }
            }
            .border(width = 0.85.dp, brush = rimBrush, shape = shape),
        content = content,
    )
}

/**
 * Capsule (CircleShape) Liquid Glass pill with luminous specular rim,
 * crimson/bone selected state, and tactile spring press scale when clickable.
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

    val targetTint = if (selected) {
        Color(0xFF47141E).copy(alpha = 0.82f)
    } else {
        Color(0xFF1F1116).copy(alpha = 0.60f)
    }
    val targetBorderTop = if (selected) {
        Color(0xFFFFD6DA).copy(alpha = 0.44f)
    } else {
        SpecularRoseWhite.copy(alpha = 0.26f)
    }
    val targetBorderBottom = if (selected) {
        RimCrimsonTint.copy(alpha = 0.50f)
    } else {
        RimCrimsonTint.copy(alpha = 0.14f)
    }
    val highlightAlpha = if (selected) 0.22f else 0.16f

    val tint by animateColorAsState(
        targetValue = targetTint,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "liquidGlassPillTint",
    )
    val borderTop by animateColorAsState(
        targetValue = targetBorderTop,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "liquidGlassPillBorderTop",
    )
    val borderBottom by animateColorAsState(
        targetValue = targetBorderBottom,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "liquidGlassPillBorderBottom",
    )

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            borderTop,
            Color.White.copy(alpha = if (selected) 0.18f else 0.10f),
            borderBottom,
        ),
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
            .drawBehind {
                val sheenHeight = size.height * 0.46f
                if (sheenHeight > 0f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = highlightAlpha),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = sheenHeight,
                        ),
                        size = size.copy(height = sheenHeight),
                    )
                }
            }
            .border(width = 0.85.dp, brush = rimBrush, shape = CircleShape)
            .then(interactiveModifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * Circular floating Liquid Glass button with a top specular crescent highlight,
 * directional gradient rim, spring press scale, and CLOCK_TICK haptic feedback.
 */
@Composable
fun LiquidGlassOrb(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    tintColor: Color = Color(0xFF221318).copy(alpha = 0.70f),
    borderAlpha: Float = 0.26f,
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

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            SpecularRoseWhite.copy(alpha = borderAlpha),
            Color.White.copy(alpha = borderAlpha * 0.36f),
            Color.White.copy(alpha = borderAlpha * 0.10f),
            RimCrimsonTint.copy(alpha = borderAlpha * 0.24f),
        ),
    )

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(tintColor, CircleShape)
            .drawBehind {
                val sheenHeight = this.size.height * 0.44f
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = sheenHeight,
                    ),
                    topLeft = Offset(this.size.width * 0.12f, this.size.height * 0.03f),
                    size = this.size.copy(
                        width = this.size.width * 0.76f,
                        height = sheenHeight,
                    ),
                )
            }
            .border(width = 0.85.dp, brush = rimBrush, shape = CircleShape)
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
