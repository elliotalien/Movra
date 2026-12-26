package com.movra.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Authored line icons. One 24-unit grid, one 2dp round-cap stroke. */
enum class MovraIcon {
    Back, Download, Check, Close, LogOut, Retry, File, Image, Video, Mic, Music,
    Alert, ChevronRight, Lock, Mail, Chat, Play, Pause, Settings, Delete, Archive,
    VolumeOn, VolumeOff
}

@Composable
fun MovraIcon(
    icon: MovraIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Box(
        modifier = modifier.then(semanticsModifier).size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val unit = this.size.width / 24f
            val stroke = Stroke(width = 2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)

            fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(tint, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)
            fun polyline(vararg points: Pair<Float, Float>) {
                val path = Path().apply {
                    moveTo(points.first().first * unit, points.first().second * unit)
                    points.drop(1).forEach { (x, y) -> lineTo(x * unit, y * unit) }
                }
                drawPath(path, tint, style = stroke)
            }
            fun circle(cx: Float, cy: Float, r: Float, fill: Boolean = false) {
                drawCircle(
                    color = tint,
                    radius = r * unit,
                    center = p(cx, cy),
                    style = if (fill) androidx.compose.ui.graphics.drawscope.Fill else stroke
                )
            }
            fun roundRect(x: Float, y: Float, w: Float, h: Float, r: Float, fill: Boolean = false) {
                drawRoundRect(
                    color = tint,
                    topLeft = p(x, y),
                    size = Size(w * unit, h * unit),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r * unit, r * unit),
                    style = if (fill) androidx.compose.ui.graphics.drawscope.Fill else stroke
                )
            }
            fun arc(x: Float, y: Float, w: Float, h: Float, start: Float, sweep: Float) {
                drawArc(
                    color = tint,
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = p(x, y),
                    size = Size(w * unit, h * unit),
                    style = stroke
                )
            }

            when (icon) {
                MovraIcon.Back -> {
                    line(19f, 12f, 5f, 12f)
                    polyline(11f to 6f, 5f to 12f, 11f to 18f)
                }
                MovraIcon.Download -> {
                    line(12f, 4f, 12f, 15f)
                    polyline(7f to 10.5f, 12f to 15.5f, 17f to 10.5f)
                    line(5f, 19.5f, 19f, 19.5f)
                }
                MovraIcon.Check -> polyline(5f to 12.5f, 10f to 17.5f, 19f to 7f)
                MovraIcon.Close -> {
                    line(6f, 6f, 18f, 18f)
                    line(18f, 6f, 6f, 18f)
                }
                MovraIcon.LogOut -> {
                    polyline(10f to 4f, 5f to 4f, 5f to 20f, 10f to 20f)
                    line(10f, 12f, 20f, 12f)
                    polyline(16f to 8f, 20f to 12f, 16f to 16f)
                }
                MovraIcon.Retry -> {
                    arc(4f, 4f, 16f, 16f, -50f, 250f)
                    line(17.1f, 5.9f, 17.1f, 2.2f)
                    line(17.1f, 5.9f, 13.4f, 5.9f)
                }
                MovraIcon.File -> {
                    polyline(6f to 21f, 6f to 3f, 14f to 3f, 19f to 8f, 19f to 21f, 6f to 21f)
                    polyline(14f to 3f, 14f to 8f, 19f to 8f)
                }
                MovraIcon.Image -> {
                    roundRect(3f, 3f, 18f, 18f, 4f)
                    circle(8.5f, 9f, 1.4f, fill = true)
                    polyline(4.5f to 17f, 9.5f to 12f, 13f to 15.5f, 16f to 12.5f, 20f to 17f)
                }
                MovraIcon.Video -> {
                    roundRect(3f, 6f, 18f, 12f, 3.5f)
                    polyline(10f to 9.5f, 15f to 12f, 10f to 14.5f, 10f to 9.5f)
                }
                MovraIcon.Mic -> {
                    roundRect(9f, 3f, 6f, 11f, 3f)
                    arc(6f, 6.5f, 12f, 12f, 0f, 180f)
                    line(12f, 18.5f, 12f, 21f)
                    line(8.5f, 21f, 15.5f, 21f)
                }
                MovraIcon.Music -> {
                    circle(7f, 17f, 2.2f, fill = true)
                    circle(17f, 15f, 2.2f, fill = true)
                    polyline(9.2f to 17f, 9.2f to 7f, 19.2f to 5f, 19.2f to 15f)
                    line(9.2f, 10f, 19.2f, 8f)
                }
                MovraIcon.Alert -> {
                    circle(12f, 12f, 9f)
                    line(12f, 7.5f, 12f, 13f)
                    circle(12f, 16.6f, 1.1f, fill = true)
                }
                MovraIcon.ChevronRight -> polyline(9f to 5f, 16f to 12f, 9f to 19f)
                MovraIcon.Lock -> {
                    roundRect(5f, 10f, 14f, 11f, 3f)
                    arc(8f, 4f, 8f, 10f, 180f, 180f)
                    line(8f, 10f, 8f, 9f)
                    line(16f, 10f, 16f, 9f)
                    line(12f, 14f, 12f, 17f)
                }
                MovraIcon.Mail -> {
                    roundRect(3f, 5f, 18f, 14f, 3f)
                    polyline(4.5f to 7.5f, 12f to 13f, 19.5f to 7.5f)
                }
                MovraIcon.Chat -> {
                    roundRect(3f, 4f, 18f, 13f, 5f)
                    polyline(8f to 17f, 6f to 21f, 12f to 17f)
                }
                MovraIcon.Play -> {
                    val path = Path().apply {
                        moveTo(8f * unit, 5f * unit)
                        lineTo(19f * unit, 12f * unit)
                        lineTo(8f * unit, 19f * unit)
                        close()
                    }
                    drawPath(path, tint)
                }
                MovraIcon.Pause -> {
                    roundRect(7f, 5f, 3.4f, 14f, 1.2f, fill = true)
                    roundRect(13.6f, 5f, 3.4f, 14f, 1.2f, fill = true)
                }
                MovraIcon.Archive -> {
                    roundRect(3f, 4f, 18f, 4.5f, 1.5f)
                    polyline(5f to 8.5f, 5f to 19.5f, 19f to 19.5f, 19f to 8.5f)
                    line(10f, 13f, 14f, 13f)
                }
                MovraIcon.Delete -> {
                    line(4f, 7f, 20f, 7f)
                    polyline(9f to 7f, 9f to 4.5f, 15f to 4.5f, 15f to 7f)
                    polyline(6f to 7f, 7.4f to 20f, 16.6f to 20f, 18f to 7f)
                    line(10f, 11f, 10f, 16.5f)
                    line(14f, 11f, 14f, 16.5f)
                }
                MovraIcon.Settings -> {
                    // Eight-tooth cog with a centre hole.
                    val teeth = 8
                    val pitch = Math.PI * 2.0 / teeth
                    val outerRadius = 9.3f
                    val rootRadius = 7.0f
                    val outerHalf = 0.15
                    val rootHalf = 0.28
                    fun point(angle: Double, radius: Float): Offset {
                        val x = (12f + cos(angle).toFloat() * radius) * unit
                        val y = (12f + sin(angle).toFloat() * radius) * unit
                        return Offset(x, y)
                    }
                    val gear = Path()
                    for (i in 0 until teeth) {
                        val center = i * pitch - Math.PI / 2.0
                        val rootStart = point(center - rootHalf, rootRadius)
                        val toothStart = point(center - outerHalf, outerRadius)
                        val toothEnd = point(center + outerHalf, outerRadius)
                        val rootEnd = point(center + rootHalf, rootRadius)
                        if (i == 0) gear.moveTo(rootStart.x, rootStart.y) else gear.lineTo(rootStart.x, rootStart.y)
                        gear.lineTo(toothStart.x, toothStart.y)
                        gear.lineTo(toothEnd.x, toothEnd.y)
                        gear.lineTo(rootEnd.x, rootEnd.y)
                    }
                    gear.close()
                    drawPath(gear, tint, style = stroke)
                    circle(12f, 12f, 3.1f)
                }
                MovraIcon.VolumeOn -> {
                    val speaker = Path().apply {
                        moveTo(11f * unit, 5f * unit)
                        lineTo(6f * unit, 9f * unit)
                        lineTo(3f * unit, 9f * unit)
                        lineTo(3f * unit, 15f * unit)
                        lineTo(6f * unit, 15f * unit)
                        lineTo(11f * unit, 19f * unit)
                        close()
                    }
                    drawPath(speaker, tint, style = stroke)
                    drawArc(
                        color = tint,
                        startAngle = -50f,
                        sweepAngle = 100f,
                        useCenter = false,
                        topLeft = p(11.5f, 8.5f),
                        size = Size(6.5f * unit, 7f * unit),
                        style = stroke,
                    )
                    drawArc(
                        color = tint,
                        startAngle = -50f,
                        sweepAngle = 100f,
                        useCenter = false,
                        topLeft = p(12.5f, 5.5f),
                        size = Size(9.5f * unit, 13f * unit),
                        style = stroke,
                    )
                }
                MovraIcon.VolumeOff -> {
                    val speaker = Path().apply {
                        moveTo(11f * unit, 5f * unit)
                        lineTo(6f * unit, 9f * unit)
                        lineTo(3f * unit, 9f * unit)
                        lineTo(3f * unit, 15f * unit)
                        lineTo(6f * unit, 15f * unit)
                        lineTo(11f * unit, 19f * unit)
                        close()
                    }
                    drawPath(speaker, tint, style = stroke)
                    line(16f, 9f, 21f, 15f)
                    line(21f, 9f, 16f, 15f)
                }
            }
        }
    }
}

/** Draws a small indeterminate spinner in the app's line language. */
@Composable
fun MovraSpinner(
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    size: Dp = 22.dp,
    strokeWidth: Dp = 2.dp,
) {
    androidx.compose.material3.CircularProgressIndicator(
        modifier = modifier.size(size),
        color = color,
        strokeWidth = strokeWidth,
        trackColor = Color.Transparent,
    )
}

