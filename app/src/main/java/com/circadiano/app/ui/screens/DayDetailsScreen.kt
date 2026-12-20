package com.circadiano.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.circadiano.app.R
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.core.model.TimeWindow
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@Composable
fun DayDetailsScreen(
    state: CircadianoUiState,
    onBack: () -> Unit,
    onFastingStarted: (Instant?) -> Unit = {},
) {
    Scaffold(topBar = { ScreenHeader("Day details", onBack, state.now.toLocalDate().toString()) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.recommendation?.let { recommendation ->
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(15.dp)) {
                        Text("WHY THIS?", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(recommendation.displayTitle, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
                        Text(
                            recommendation.detailReason.ifBlank { recommendation.reason },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 5.dp),
                        )
                        if (recommendation.contributingInputs.isNotEmpty()) {
                            Text(
                                recommendation.contributingInputs.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 7.dp),
                            )
                        }
                    }
                }
            }

            FastingTimerCard(state, onFastingStarted)

            DetailCard("Solar day") {
                DetailLine("Civil dawn", state.solar.civilDawn?.format(timeFormat()) ?: "—")
                DetailLine("Sunrise", state.solar.sunrise?.format(timeFormat()) ?: state.solar.polarState.name)
                DetailLine("Solar noon", state.solar.solarNoon.format(timeFormat()))
                DetailLine("Sunset", state.solar.sunset?.format(timeFormat()) ?: state.solar.polarState.name)
                DetailLine("Civil dusk", state.solar.civilDusk?.format(timeFormat()) ?: "—")
                DetailLine("Day length", "${state.solar.dayLength.toHours()} h ${state.solar.dayLength.toMinutesPart()} min")
            }
            DetailCard("Light windows • modeled") {
                DetailLine("UVA proxy", state.spectral.uva.asText())
                DetailLine("UVB proxy", state.spectral.uvb.asText())
                DetailLine("Vitamin D-effective UV", state.spectral.dEffective.asText())
                Text(
                    stringResource(R.string.spectral_model_definition),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            DetailCard("Action windows") {
                listOf(
                    state.windows.eating,
                    state.windows.focusMorning,
                    state.windows.focusAfternoon,
                    state.windows.workoutMorning,
                    state.windows.workoutAfternoon,
                    state.windows.windDown,
                    state.windows.sleep,
                ).forEach { DetailLine(it.label, it.asText()) }
            }

            if (state.coastAvailable) {
                val marine = state.marine
                if (marine != null) {
                    DetailCard("Coast") {
                        DetailLine("Sea temperature", marine.seaSurfaceTemperatureC?.let(DisplayUnits::temperature) ?: "—")
                        DetailLine("Waves", marine.significantWaveHeightM?.let(DisplayUnits::waveHeight) ?: "—")
                        DetailLine("Tide trend", marine.seaLevelTrend.name.lowercase().replaceFirstChar(Char::uppercase))
                        marine.nextHigh?.let {
                            DetailLine(
                                stringResource(R.string.coast_next_high),
                                stringResource(R.string.coast_extremum_value, it.at.format(timeFormat()), it.value),
                            )
                        }
                        marine.nextLow?.let {
                            DetailLine(
                                stringResource(R.string.coast_next_low),
                                stringResource(R.string.coast_extremum_value, it.at.format(timeFormat()), it.value),
                            )
                        }
                    }
                }
            }

            if (state.protocolAvailable) TimingPackCard(state)

            DetailCard("Logged today") {
                val today = state.signals.filter {
                    it.recordedAt.atZone(ZoneId.of(state.location.timeZoneId)).toLocalDate() == state.now.toLocalDate()
                }
                if (today.isEmpty()) {
                    Text("No optional signals logged.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                today.forEach { signal ->
                    val value = signal.textValue ?: signal.numericValue?.toString().orEmpty()
                    DetailLine(
                        signal.type.name.lowercase().replace('_', ' ').replaceFirstChar(Char::uppercase),
                        "${signal.recordedAt.atZone(state.now.zone).format(timeFormat())}${if (value.isNotBlank()) " • $value" else ""}",
                    )
                }
            }
        }
    }
}

@Composable
private fun FastingTimerCard(state: CircadianoUiState, onFastingStarted: (Instant?) -> Unit) {
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            tick = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val started = state.preferences.fastingStartedAt
    val target = Duration.ofHours(state.preferences.fastingHours.toLong())
    val elapsed = started?.let { Duration.between(it, Instant.ofEpochMilli(tick)).coerceAtLeast(Duration.ZERO) }
    val remaining = elapsed?.let { (target - it).coerceAtLeast(Duration.ZERO) }
    val finish = started?.plus(target)
    DetailCard("Fasting timer") {
        Text(
            "${state.preferences.fastingHours}:${state.preferences.eatingHours} protocol",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (started == null) {
            Text("Not running", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
            Button(onClick = { onFastingStarted(Instant.now()) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text("Start fasting timer")
            }
        } else {
            val done = remaining?.isZero == true
            DetailLine("Status", if (done) "Complete" else "Running")
            DetailLine("Remaining", formatDuration(remaining ?: Duration.ZERO))
            DetailLine("Elapsed", formatDuration(elapsed ?: Duration.ZERO))
            finish?.let {
                DetailLine("Finish time", it.atZone(state.now.zone).format(timeFormat()))
            }
            OutlinedButton(onClick = { onFastingStarted(null) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text("Stop and reset")
            }
        }
    }
}

@Composable
private fun TimingPackCard(state: CircadianoUiState) {
    val pack = state.packSummary
    DetailCard("Kruse timing protocol") {
        Text(
            pack.disclaimer,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        if (!pack.enabled) {
            Text(
                "Enable “Kruse timing protocol” in Settings to activate optional protocol cues from your signals.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            if (pack.active.isNotEmpty()) {
                Text("Active now", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 4.dp))
                pack.active.forEach { cue ->
                    Text(cue.title, style = MaterialTheme.typography.titleMedium)
                    Text(cue.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        cue.context,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                    )
                    if (cue.contributingInputs.isNotEmpty()) {
                        Text(
                            cue.contributingInputs.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }
            } else {
                Text("No active protocol cue right now.", style = MaterialTheme.typography.bodyMedium)
            }
            if (pack.upcoming.isNotEmpty()) {
                Text("Upcoming", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                pack.upcoming.take(4).forEach { cue ->
                    Text(cue.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                    Text(cue.context, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (pack.inputSnapshot.isNotEmpty()) {
            Text("Today’s inputs", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Text(
                pack.inputSnapshot.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            content()
        }
    }
}

@Composable
internal fun DetailLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.1f))
    }
}

private fun formatDuration(value: Duration): String {
    val seconds = value.seconds.coerceAtLeast(0)
    return "%02d:%02d:%02d".format(seconds / 3600, (seconds % 3600) / 60, seconds % 60)
}

private fun TimeWindow?.asText() = this?.let { "${it.start.format(timeFormat())}–${it.end.format(timeFormat())}" } ?: "Not available today"
private fun timeFormat() = DateTimeFormatter.ofPattern("HH:mm")
