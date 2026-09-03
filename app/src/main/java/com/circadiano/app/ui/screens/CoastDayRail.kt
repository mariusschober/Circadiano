package com.circadiano.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.circadiano.app.R
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.core.model.MarineSnapshot
import com.circadiano.core.model.MarineTrend
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.TideKind
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val TideHighBlue = Color(0xFF5C79AA)
private val TideLowRed = Color(0xFFC45C4A)

@Composable
fun CoastPanelBody(
    marine: MarineSnapshot,
    solar: SolarSnapshot,
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    detailsLabel: String? = null,
    compactMetrics: Boolean = true,
) {
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    Column(modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        if (showHeader) {
            Row(Modifier.fillMaxWidth()) {
                Text("COAST", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                if (detailsLabel != null) {
                    Text(detailsLabel, style = MaterialTheme.typography.labelMedium, color = primary)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        CoastDayRail(
            marine = marine,
            solar = solar,
            now = now,
            trackColor = outline.copy(alpha = 0.35f),
            nowColor = onSurface,
        )
        Spacer(Modifier.height(10.dp))
        if (compactMetrics) {
            CompactCoastMetrics(marine, now)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CoastMetric(
                    label = "SEA",
                    value = marine.seaSurfaceTemperatureC?.let { DisplayUnits.temperature(it) } ?: "—",
                    detail = "surface",
                    modifier = Modifier.weight(1f),
                )
                CoastMetric(
                    label = "WAVES",
                    value = marine.significantWaveHeightM?.let { DisplayUnits.waveHeight(it) } ?: "—",
                    detail = marine.wavePeriodSeconds?.let { String.format(Locale.getDefault(), "%.0f s", it) } ?: "",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CompactCoastMetrics(marine: MarineSnapshot, now: ZonedDateTime) {
    val next = marine.nextExtremum
    val until = next?.let { Duration.between(now, it.at).coerceAtLeast(Duration.ZERO) }
    val trend = marine.seaLevelTrend.takeIf { it != MarineTrend.UNKNOWN }
        ?.name?.lowercase()?.replaceFirstChar(Char::uppercase)
        ?: "—"
    val untilText = until?.let { formatUntil(it) } ?: "—"
    val nextLabel = when (next?.kind) {
        TideKind.HIGH -> "to high"
        TideKind.LOW -> "to low"
        null -> ""
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CoastMetric(
            label = "SEA",
            value = marine.seaSurfaceTemperatureC?.let { DisplayUnits.temperature(it) } ?: "—",
            detail = "surface",
            modifier = Modifier.weight(1f),
        )
        CoastMetric(
            label = "WAVES",
            value = marine.significantWaveHeightM?.let { DisplayUnits.waveHeight(it) } ?: "—",
            detail = marine.wavePeriodSeconds?.let { String.format(Locale.getDefault(), "%.0f s", it) } ?: "",
            modifier = Modifier.weight(1f),
        )
        CoastMetric(
            label = trend.uppercase(),
            value = untilText,
            detail = nextLabel,
            modifier = Modifier.weight(1f),
            valueColor = when (marine.seaLevelTrend) {
                MarineTrend.RISING -> TideHighBlue
                MarineTrend.FALLING -> TideLowRed
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun CoastMetric(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1)
        if (detail.isNotBlank()) {
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
fun CoastDayRail(
    marine: MarineSnapshot,
    solar: SolarSnapshot,
    now: ZonedDateTime,
    trackColor: Color,
    nowColor: Color,
    modifier: Modifier = Modifier,
) {
    val start = solar.civilDawn ?: solar.sunrise ?: now.toLocalDate().atStartOfDay(now.zone)
    val end = solar.civilDusk ?: solar.sunset ?: start.plusHours(16)
    val totalMin = Duration.between(start, end).toMinutes().coerceAtLeast(1).toFloat()
    fun frac(t: ZonedDateTime): Float =
        (Duration.between(start, t).toMinutes().toFloat() / totalMin).coerceIn(0f, 1f)

    val marks = marine.tideExtrema.filter { !it.at.isBefore(start) && !it.at.isAfter(end) }
        .ifEmpty {
            listOfNotNull(
                marine.nextHigh?.let { com.circadiano.core.model.TideExtremum(TideKind.HIGH, it.at, it.value) },
                marine.nextLow?.let { com.circadiano.core.model.TideExtremum(TideKind.LOW, it.at, it.value) },
            ).filter { !it.at.isBefore(start.minusHours(6)) && !it.at.isAfter(end.plusHours(6)) }
        }

    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(28.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * 0.55f
                val left = 8f
                val right = size.width - 8f
                val width = right - left
                drawLine(trackColor, Offset(left, y), Offset(right, y), 3.dp.toPx(), StrokeCap.Round)
                marks.forEach { mark ->
                    val x = left + frac(mark.at) * width
                    val color = if (mark.kind == TideKind.HIGH) TideHighBlue else TideLowRed
                    drawCircle(color, 5.5.dp.toPx(), Offset(x, y))
                    drawCircle(Color.White.copy(alpha = 0.9f), 2.dp.toPx(), Offset(x, y))
                }
                val nowX = left + frac(now) * width
                drawLine(nowColor, Offset(nowX, 2f), Offset(nowX, size.height - 2f), 1.5.dp.toPx())
                drawCircle(nowColor, 3.5.dp.toPx(), Offset(nowX, y), style = Stroke(width = 1.5.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.anchor_dawn), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                marks.sortedBy { it.at }.take(4).forEach { mark ->
                    val color = if (mark.kind == TideKind.HIGH) TideHighBlue else TideLowRed
                    val prefix = if (mark.kind == TideKind.HIGH) "H" else "L"
                    Text("$prefix ${mark.at.format(clockFormat)}", fontSize = 11.sp, color = color, fontWeight = FontWeight.SemiBold)
                }
            }
            Text(stringResource(R.string.anchor_dusk), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatUntil(duration: Duration): String {
    val totalMin = duration.toMinutes().coerceAtLeast(0)
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
