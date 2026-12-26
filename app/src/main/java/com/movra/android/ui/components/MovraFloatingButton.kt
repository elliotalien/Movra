package com.movra.android.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Floating iOS 26 Liquid Glass orb action control: a 56dp translucent glass
 * disc inside a 64dp touch target, with a soft offset shadow, directional
 * specular top catchlight and rim, and tactile spring press physics.
 */
@Composable
fun MovraFloatingButton(
    icon: MovraIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
        label = "floatingButtonScale",
    )
    val iconTint = MaterialTheme.colorScheme.onSurface
    val glassTint = Color(0xFF221318).copy(alpha = 0.72f)
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFFF2F4).copy(alpha = 0.34f),
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.04f),
            Color(0xFFE03C4E).copy(alpha = 0.18f),
        ),
    )

    Box(
        modifier = modifier
            .size(64.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = contentDescription,
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.42f),
                    spotColor = Color.Black.copy(alpha = 0.56f),
                )
                .clip(CircleShape)
                .background(glassTint, CircleShape)
                .drawBehind {
                    val sheenHeight = size.height * 0.44f
                    drawOval(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.05f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = sheenHeight,
                        ),
                        topLeft = Offset(size.width * 0.12f, size.height * 0.03f),
                        size = Size(size.width * 0.76f, sheenHeight),
                    )
                }
                .border(width = 0.85.dp, brush = rimBrush, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MovraIcon(
                icon = icon,
                contentDescription = null,
                tint = iconTint,
                size = 22.dp,
            )
        }
    }
}
