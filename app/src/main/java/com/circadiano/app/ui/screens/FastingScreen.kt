package com.circadiano.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.core.rhythm.FastingProtocol
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable
fun FastingScreen(
    state: CircadianoUiState,
    onBack: () -> Unit,
    onProtocol: (FastingProtocol) -> Unit,
    onFastingStarted: (Instant?) -> Unit,
    onFirstMealOffset: (Int) -> Unit = {},
) {
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(topBar = { ScreenHeader("Eating window", onBack, "Projected on the solar day") }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).navigationBarsPadding()) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Window") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Fasting timer") })
            }
            if (tab == 0) WindowTab(state, onProtocol, onFirstMealOffset) else TimerTab(state, onFastingStarted)
        }
    }
}

@Composable
private fun WindowTab(
    state: CircadianoUiState,
    onProtocol: (FastingProtocol) -> Unit,
    onFirstMealOffset: (Int) -> Unit,
) {
    val offset = state.preferences.firstMealOffsetMinutesAfterSunrise
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Choose a protocol", style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            FastingProtocol.Common.take(3).forEach { protocol ->
                FilterChip(
                    selected = state.preferences.fastingHours == protocol.fastingHours,
                    onClick = { onProtocol(protocol) },
                    label = { Text(protocol.label) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            FastingProtocol.Common.drop(3).forEach { protocol ->
                FilterChip(
                    selected = state.preferences.fastingHours == protocol.fastingHours,
                    onClick = { onProtocol(protocol) },
                    label = { Text(protocol.label) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("First meal after sunrise", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (offset == 0) "At sunrise (protocol-style)"
                    else "${offset / 60}h ${offset % 60}m after sunrise",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { onFirstMealOffset((offset - 15).coerceAtLeast(0)) }, modifier = Modifier.weight(1f)) { Text("−") }
                    Text(
                        if (offset == 0) "Sunrise" else "+$offset min",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    OutlinedButton(onClick = { onFirstMealOffset((offset + 15).coerceAtMost(360)) }, modifier = Modifier.weight(1f)) { Text("+") }
                }
                if (state.preferences.protocolOptIn) {
                    Text(
                        "Timing pack default is first meal at sunrise. Default app model is +2 hours. Logging a first meal still overrides today's band.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Today's projection", style = MaterialTheme.typography.titleMedium)
                Text(
                    "First meal ${state.windows.eating.start.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(
                    "Eating until ${state.windows.eating.end.format(DateTimeFormatter.ofPattern("HH:mm"))} • ${state.windows.eatingHours} hours",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EatingDayRail(state.windows.eating, state.now)
            }
        }
    }
}

@Composable
private fun EatingDayRail(window: com.circadiano.core.model.TimeWindow, now: ZonedDateTime) {
    val outline = MaterialTheme.colorScheme.outline
    val secondary = MaterialTheme.colorScheme.secondary
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val y = size.height / 2
            drawLine(outline.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), StrokeCap.Round)
            val start = (window.start.hour * 60 + window.start.minute) / 1440f
            val end = (window.end.hour * 60 + window.end.minute) / 1440f
            drawLine(secondary, Offset(size.width * start, y), Offset(size.width * end, y), 11.dp.toPx(), StrokeCap.Round)
            val current = (now.hour * 60 + now.minute) / 1440f
            drawCircle(onSurface, 4.dp.toPx(), Offset(size.width * current, y))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("00", "06", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
private fun TimerTab(state: CircadianoUiState, onFastingStarted: (Instant?) -> Unit) {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.preferences.fastingStartedAt) {
        while (state.preferences.fastingStartedAt != null) {
            tick = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val started = state.preferences.fastingStartedAt
    val target = Duration.ofHours(state.preferences.fastingHours.toLong())
    val elapsed = started?.let { Duration.between(it, Instant.ofEpochMilli(tick)).coerceAtLeast(Duration.ZERO) }
    val remaining = elapsed?.let { (target - it).coerceAtLeast(Duration.ZERO) }
    val complete = started != null && remaining != null && remaining.isZero
    Column(
        Modifier.fillMaxSize().padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(210.dp).background(MaterialTheme.colorScheme.surface, CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        started == null -> "${state.preferences.fastingHours} h"
                        complete -> "00:00:00"
                        else -> formatDuration(remaining ?: Duration.ZERO)
                    },
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(
                    when {
                        started == null -> "selected fast"
                        complete -> "fast complete"
                        else -> "remaining"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (elapsed != null) Text("${formatDuration(elapsed)} elapsed", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (started == null) {
            Button(onClick = { onFastingStarted(Instant.now()) }, modifier = Modifier.fillMaxWidth().padding(top = 28.dp)) { Text("Start fasting timer") }
        } else {
            OutlinedButton(onClick = { onFastingStarted(null) }, modifier = Modifier.fillMaxWidth().padding(top = 28.dp)) { Text("Stop and reset") }
        }
        Text("Optional counter only. It does not change the projected eating band unless you log a first meal. Remaining time also shows on Today's Eating row while running.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 14.dp))
    }
}

private fun formatDuration(value: Duration): String {
    val seconds = value.seconds.coerceAtLeast(0)
    return "%02d:%02d:%02d".format(seconds / 3600, (seconds % 3600) / 60, seconds % 60)
}
