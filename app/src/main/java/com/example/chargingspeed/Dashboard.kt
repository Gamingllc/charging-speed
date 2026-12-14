package com.example.chargingspeed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*

// Restrained Semantic Accents (used strictly for state meaning)
val Red = Color(0xFFFF453A)
val Green = Color(0xFF32D74B)
val Blue = Color(0xFF3B82F6)
val Amber = Color(0xFFFFB340)
val Violet = Color(0xFF8B5CF6)

private val TabularDisplay = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontFeatureSettings = "tnum"
)

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ink.copy(alpha = 0.035f))
            .border(1.dp, ink.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
            .padding(18.dp),
        content = content
    )
}

@Composable
fun Tile(
    item: MetricItem,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val ink = MaterialTheme.colorScheme.onSurface
    val valueColor = item.accent ?: ink

    Panel(
        modifier = modifier.pointerInput(item.label) {
            detectTapGestures(
                onPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tryAwaitRelease()
                }
            )
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = item.label.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.2.sp,
                color = ink.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(item.icon),
                contentDescription = item.label,
                modifier = Modifier.size(16.dp),
                tint = item.accent ?: ink.copy(alpha = 0.55f)
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = item.value,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.4).sp,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularDisplay
        )
    }
}

@Composable
fun MetricGrid(items: List<MetricItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { item ->
                    Tile(
                        item = item,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

data class MetricItem(
    val icon: Int,
    val label: String,
    val value: String,
    val accent: Color? = null
)

@Composable
fun InfoRow(
    label: String,
    value: String,
    icon: Int? = null
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = label,
                    modifier = Modifier.size(15.dp),
                    tint = ink.copy(alpha = 0.5f)
                )
            }
            Text(
                text = label,
                fontSize = 13.sp,
                color = ink.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularDisplay
        )
    }
}

@Composable
fun SpeedGauge(
    watts: Float,
    level: Int,
    charging: Boolean,
    full: Boolean
) {
    val haptics = LocalHapticFeedback.current
    val ink = MaterialTheme.colorScheme.onSurface

    val powerTier = when {
        charging && watts >= 25f -> 4
        charging && watts >= 15f -> 3
        charging && watts >= 5f -> 2
        charging -> 1
        watts < -0.2f -> -1
        else -> 0
    }
    LaunchedEffect(powerTier) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val rawTarget = sign(watts) * sqrt(min(abs(watts), 30f) / 30f)
    val shown by animateFloatAsState(
        targetValue = rawTarget,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "needleSpring"
    )

    val stateAccent by animateColorAsState(
        targetValue = when {
            charging -> Green
            watts < -0.2f -> Red
            else -> ink.copy(alpha = 0.5f)
        },
        animationSpec = tween(350),
        label = "stateAccent"
    )

    val statusText = when {
        full -> "FULL"
        charging && watts >= 18f -> "FAST CHARGING"
        charging -> "CHARGING"
        watts < -0.2f -> "DISCHARGING"
        else -> "IDLE"
    }

    Panel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "POWER FLOW",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.4.sp,
                color = ink.copy(alpha = 0.5f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(stateAccent, CircleShape)
                )
                Text(
                    text = statusText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    color = ink.copy(alpha = 0.8f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.9f)
        ) {
            val strokePx = 8.dp.toPx()
            val r = min(size.width / 2f, size.height) - 14.dp.toPx()
            val c = Offset(size.width / 2f, size.height - 8.dp.toPx())
            val corner = Offset(c.x - r, c.y - r)
            val box = Size(r * 2f, r * 2f)

            drawArc(
                color = ink.copy(alpha = 0.08f),
                startAngle = 180f,
                sweepAngle = 86f,
                useCenter = false,
                topLeft = corner,
                size = box,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = ink.copy(alpha = 0.08f),
                startAngle = 274f,
                sweepAngle = 86f,
                useCenter = false,
                topLeft = corner,
                size = box,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val activeSweep = shown * 86f
            val activeStart = 270f + if (shown < 0f) -4f else 4f
            if (abs(activeSweep) > 0.5f) {
                drawArc(
                    color = stateAccent,
                    startAngle = activeStart,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = corner,
                    size = box,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            fun point(deg: Float, length: Float): Offset {
                val a = Math.toRadians(deg.toDouble())
                return Offset(
                    c.x + length * cos(a).toFloat(),
                    c.y + length * sin(a).toFloat()
                )
            }

            val needleDeg = 270f + shown * 88f
            for (i in 0..24) {
                val deg = 180f + i * 7.5f
                val isMajor = i % 6 == 0
                drawLine(
                    color = ink.copy(alpha = if (isMajor) 0.45f else 0.14f),
                    start = point(deg, r - 22.dp.toPx()),
                    end = point(deg, r - if (isMajor) 13.dp.toPx() else 17.dp.toPx()),
                    strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            val tip = point(needleDeg, r - 26.dp.toPx())
            val tail = point(needleDeg + 180f, 10.dp.toPx())
            drawLine(
                color = ink,
                start = tail,
                end = tip,
                strokeWidth = 2.2.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawCircle(color = ink, radius = 5.dp.toPx(), center = c)
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = String.format("%+.1f", watts),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-1.0).sp,
                        color = ink,
                        style = TabularDisplay
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "W",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Text(
                    text = "Net power",
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.5f)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$level",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-1.0).sp,
                        color = ink,
                        style = TabularDisplay
                    )
                    Text(
                        text = "%",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = ink.copy(alpha = 0.5f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                Text(
                    text = "Battery level",
                    fontSize = 12.sp,
                    color = ink.copy(alpha = 0.5f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(ink.copy(alpha = 0.08f))
        ) {
            val fillColor = when {
                level <= 15 -> Red
                charging -> Green
                else -> ink.copy(alpha = 0.75f)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth((level.coerceIn(0, 100)) / 100f)
                    .fillMaxHeight()
                    .background(fillColor)
            )
        }
    }
}

@Composable
fun HistoryGraph(
    points: List<Int>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    spanMinutes: Long? = null
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val haptics = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()

    var scrubIndex by remember { mutableStateOf<Int?>(null) }

    val minLevel = remember(points) { points.minOrNull() }
    val maxLevel = remember(points) { points.maxOrNull() }
    val delta = remember(points) {
        if (points.size >= 2) points.last() - points.first() else null
    }
    val activeLevel = scrubIndex?.let { points.getOrNull(it) }

    val span = spanMinutes?.let {
        if (it < 60) " in ${it}m" else " in ${it / 60}h ${it % 60}m"
    } ?: ""

    val headlineText = remember(activeLevel, scrubIndex, delta, points, span) {
        when {
            activeLevel != null && scrubIndex != null -> "$activeLevel% · #${scrubIndex!! + 1}"
            delta != null -> "${if (delta > 0) "+" else ""}$delta%$span"
            points.isNotEmpty() -> "${points.last()}%"
            else -> "—"
        }
    }

    val headlineAccent = remember(activeLevel, delta) {
        when {
            activeLevel != null -> ink
            (delta ?: 0) > 0 -> Green
            (delta ?: 0) < 0 -> Red
            else -> ink
        }
    }

    val lineAccent = remember(delta) {
        when {
            (delta ?: 0) > 0 -> Green
            (delta ?: 0) < 0 -> Amber
            else -> ink
        }
    }

    val axisStyle = remember(ink, compact) {
        TextStyle(
            fontSize = if (compact) 8.sp else 9.sp,
            fontWeight = FontWeight.Medium,
            fontFeatureSettings = "tnum",
            color = ink.copy(alpha = 0.45f)
        )
    }

    Panel(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "HISTORY",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.2.sp,
                color = ink.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                painter = painterResource(R.drawable.ic_battery),
                contentDescription = "History",
                modifier = Modifier.size(16.dp),
                tint = if ((delta ?: 0) > 0) Green else ink.copy(alpha = 0.55f)
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = headlineText,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.4).sp,
            color = headlineAccent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularDisplay
        )

        Spacer(Modifier.height(10.dp))

        val graphHeight = if (compact) 76.dp else 104.dp

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(graphHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Collecting…",
                    fontSize = 11.sp,
                    color = ink.copy(alpha = 0.45f)
                )
            }
        } else {
            val minVal = minLevel ?: 0
            val maxVal = maxLevel ?: 100
            val range = max(1, maxVal - minVal)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(graphHeight)
                    .pointerInput(points) {
                        fun indexForX(x: Float): Int {
                            val fraction = (x / size.width.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                            return (fraction * points.lastIndex)
                                .roundToInt()
                                .coerceIn(0, points.lastIndex)
                        }

                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val idx = indexForX(offset.x)
                                if (scrubIndex != idx) {
                                    scrubIndex = idx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = { scrubIndex = null },
                            onDragCancel = { scrubIndex = null },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val idx = indexForX(change.position.x)
                                if (scrubIndex != idx) {
                                    scrubIndex = idx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    }
            ) {
                val maxLabel = textMeasurer.measure("$maxVal%", style = axisStyle)
                val minLabel = textMeasurer.measure("$minVal%", style = axisStyle)

                val topPad = maxLabel.size.height + 4.dp.toPx()
                val bottomPad = minLabel.size.height + 4.dp.toPx()
                val chartTop = topPad
                val chartBottom = (size.height - bottomPad).coerceAtLeast(chartTop + 1f)
                val chartHeight = chartBottom - chartTop

                drawLine(
                    color = ink.copy(alpha = 0.08f),
                    start = Offset(0f, chartTop),
                    end = Offset(size.width, chartTop),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = ink.copy(alpha = 0.08f),
                    start = Offset(0f, chartBottom),
                    end = Offset(size.width, chartBottom),
                    strokeWidth = 1.dp.toPx()
                )

                drawText(
                    textLayoutResult = maxLabel,
                    topLeft = Offset(
                        x = (size.width - maxLabel.size.width).coerceAtLeast(0f),
                        y = 0f
                    )
                )
                drawText(
                    textLayoutResult = minLabel,
                    topLeft = Offset(
                        x = (size.width - minLabel.size.width).coerceAtLeast(0f),
                        y = (size.height - minLabel.size.height).coerceAtLeast(0f)
                    )
                )

                val stepX = size.width / points.lastIndex.coerceAtLeast(1).toFloat()
                val coords = points.mapIndexed { index, value ->
                    val norm = ((value - minVal).toFloat() / range).coerceIn(0f, 1f)
                    Offset(
                        x = index * stepX,
                        y = chartBottom - (norm * chartHeight)
                    )
                }

                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) {
                        val prev = coords[i - 1]
                        val curr = coords[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, chartBottom)
                    lineTo(coords.first().x, chartBottom)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineAccent.copy(alpha = 0.2f),
                            lineAccent.copy(alpha = 0.0f)
                        ),
                        startY = chartTop,
                        endY = chartBottom
                    )
                )

                drawPath(
                    path = linePath,
                    color = lineAccent.copy(alpha = 0.9f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                val focusIdx = scrubIndex?.coerceIn(0, coords.lastIndex) ?: coords.lastIndex
                val target = coords[focusIdx]

                if (scrubIndex != null) {
                    drawLine(
                        color = ink.copy(alpha = 0.35f),
                        start = Offset(target.x, chartTop),
                        end = Offset(target.x, chartBottom),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                drawCircle(
                    color = ink,
                    radius = if (scrubIndex != null) 4.dp.toPx() else 3.dp.toPx(),
                    center = target
                )
            }
        }
    }
}