package com.autofishfeeder.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.autofishfeeder.app.ui.theme.OceanBlue
import com.autofishfeeder.app.ui.theme.PhAcidAmber
import com.autofishfeeder.app.ui.theme.PhAlkalineCoral
import com.autofishfeeder.app.ui.theme.PhSafeGreen

data class PhReading(
    val timestampMs: Long,
    val value: Float
)

private val CHART_HEIGHT = 180.dp
private val Y_AXIS_WIDTH = 36.dp

@Composable
fun PhLineChart(
    readings: List<PhReading>,
    modifier: Modifier = Modifier,
    minPh: Float = 5.5f,
    maxPh: Float = 9.0f
) {
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val axisColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    val yLabels = listOf(maxPh, 8.0f, 7.0f, 6.5f, minPh).distinct().sortedDescending()
    val latestPh = readings.lastOrNull()?.value

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            PhYAxisLabels(
                labels = yLabels,
                minPh = minPh,
                maxPh = maxPh,
                color = labelColor
            )

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(CHART_HEIGHT)
            ) {
                val leftPad = 4f
                val rightPad = 8f
                val topPad = 8f
                val bottomPad = 8f
                val chartWidth = size.width - leftPad - rightPad
                val chartHeight = size.height - topPad - bottomPad

                fun phToY(ph: Float): Float {
                    val ratio = (ph - minPh) / (maxPh - minPh)
                    return topPad + chartHeight * (1f - ratio.coerceIn(0f, 1f))
                }

                drawRect(
                    color = PhSafeGreen.copy(alpha = 0.2f),
                    topLeft = Offset(leftPad, phToY(8.0f)),
                    size = Size(chartWidth, phToY(6.5f) - phToY(8.0f))
                )

                listOf(6.5f, 7.0f, 7.5f, 8.0f).forEach { ph ->
                    val y = phToY(ph)
                    drawLine(
                        color = gridColor,
                        start = Offset(leftPad, y),
                        end = Offset(leftPad + chartWidth, y),
                        strokeWidth = 1f
                    )
                }

                latestPh?.let { ph ->
                    val y = phToY(ph.coerceIn(minPh, maxPh))
                    drawLine(
                        color = OceanBlue.copy(alpha = 0.35f),
                        start = Offset(leftPad, y),
                        end = Offset(leftPad + chartWidth, y),
                        strokeWidth = 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                }

                if (readings.isNotEmpty()) {
                    if (readings.size >= 2) {
                        val path = Path()
                        readings.forEachIndexed { index, reading ->
                            val x = leftPad + chartWidth * index / (readings.size - 1)
                            val y = phToY(reading.value.coerceIn(minPh, maxPh))
                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(
                            path = path,
                            color = OceanBlue,
                            style = Stroke(width = 3f, cap = StrokeCap.Round)
                        )
                    }

                    readings.forEachIndexed { index, reading ->
                        val x = if (readings.size == 1) {
                            leftPad + chartWidth
                        } else {
                            leftPad + chartWidth * index / (readings.size - 1)
                        }
                        val y = phToY(reading.value.coerceIn(minPh, maxPh))
                        val isLatest = index == readings.lastIndex
                        val dotColor = when {
                            reading.value < 6.5f -> PhAcidAmber
                            reading.value > 8.0f -> PhAlkalineCoral
                            else -> PhSafeGreen
                        }
                        val radius = if (isLatest) 8f else 6f
                        drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                        drawCircle(color = OceanBlue, radius = radius / 2f, center = Offset(x, y))
                    }
                }

                drawLine(
                    color = axisColor,
                    start = Offset(leftPad, topPad + chartHeight),
                    end = Offset(leftPad + chartWidth, topPad + chartHeight),
                    strokeWidth = 2f
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Y_AXIS_WIDTH),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Older",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
            Text(
                text = "Now",
                style = MaterialTheme.typography.labelSmall,
                color = labelColor
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            PhLegendItem(color = PhSafeGreen, label = "Normal 6.5–8.0")
            PhLegendItem(color = PhAcidAmber, label = "Acidic")
            PhLegendItem(color = PhAlkalineCoral, label = "Alkaline")
        }
    }
}

@Composable
private fun PhYAxisLabels(
    labels: List<Float>,
    minPh: Float,
    maxPh: Float,
    color: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier
            .width(Y_AXIS_WIDTH)
            .height(CHART_HEIGHT)
    ) {
        labels.forEach { ph ->
            val fractionFromTop = 1f - ((ph - minPh) / (maxPh - minPh))
            Text(
                text = String.format("%.1f", ph),
                style = MaterialTheme.typography.labelSmall,
                color = color,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = CHART_HEIGHT * fractionFromTop - 8.dp)
            )
        }
    }
}

@Composable
private fun PhLegendItem(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(modifier = Modifier.size(10.dp)) {
            drawCircle(color = color, radius = size.minDimension / 2f)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
        )
    }
}
