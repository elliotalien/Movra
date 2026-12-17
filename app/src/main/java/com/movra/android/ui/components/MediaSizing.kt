package com.movra.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min
import kotlin.math.roundToInt

/** Width / height, or null when either side is unknown. */
internal fun aspectRatioOf(width: Int, height: Int): Float? =
    if (width > 0 && height > 0) width.toFloat() / height else null

/**
 * Largest size with [ratio] that fits in [maxWidth] x [maxHeight] (all px).
 * Very wide or very tall media is kept at least [minWidth] x [minHeight] so it
 * stays tappable; the content is then letterboxed by `ContentScale.Fit`,
 * never cropped or stretched.
 */
internal fun fitMediaSize(
    ratio: Float,
    maxWidth: Int,
    maxHeight: Int,
    minWidth: Int = 0,
    minHeight: Int = 0,
): Pair<Int, Int> {
    val safeRatio = if (ratio.isFinite() && ratio > 0f) ratio else 1f
    var width = maxWidth.toFloat()
    var height = width / safeRatio
    if (height > maxHeight) {
        height = maxHeight.toFloat()
        width = height * safeRatio
    }
    val w = width.roundToInt().coerceAtLeast(min(minWidth, maxWidth)).coerceIn(1, maxOf(1, maxWidth))
    val h = height.roundToInt().coerceAtLeast(min(minHeight, maxHeight)).coerceIn(1, maxOf(1, maxHeight))
    return w to h
}

/**
 * Sizes the element to the media's own aspect ratio, filling the available
 * width but never taller than [maxHeight]; narrower media shrinks instead.
 */
internal fun Modifier.fitMedia(
    ratio: Float,
    maxHeight: Dp,
    minWidth: Dp = 120.dp,
    minHeight: Dp = 96.dp,
): Modifier = layout { measurable, constraints ->
    val maxH = maxHeight.roundToPx().let {
        if (constraints.hasBoundedHeight) min(it, constraints.maxHeight) else it
    }
    val maxW = if (constraints.hasBoundedWidth) constraints.maxWidth else maxH
    val (w, h) = fitMediaSize(ratio, maxW, maxH, minWidth.roundToPx(), minHeight.roundToPx())
    val width = w.coerceIn(constraints.minWidth, maxOf(constraints.minWidth, maxW))
    val height = h.coerceIn(constraints.minHeight, maxOf(constraints.minHeight, maxH))
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { placeable.place(0, 0) }
}

/** Tallest a chat media tile may be: 60% of the screen, capped for tablets. */
@Composable
internal fun mediaMaxHeight(): Dp {
    val screenHeight = LocalConfiguration.current.screenHeightDp
    return (screenHeight * 0.6f).dp.coerceIn(160.dp, 440.dp)
}
