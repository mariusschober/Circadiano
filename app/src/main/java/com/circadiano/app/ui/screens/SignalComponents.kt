package com.circadiano.app.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.core.model.SignalType
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun SelectableChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onClick()
            }),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MorningCheckInSheet(
    state: CircadianoUiState,
    onLog: (SignalType, Double?, String?, Instant) -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
) {
    var feel by remember { mutableStateOf<String?>(null) }
    var wakeRel by remember { mutableStateOf<String?>(null) }
    var morningLight by remember { mutableStateOf<Boolean?>(null) }
    val sunUp = state.solar.sunrise != null && !state.now.isBefore(state.solar.sunrise)
    ModalBottomSheet(sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onSkip, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Morning check-in", style = MaterialTheme.typography.headlineMedium)
            Text("Optional. Your answers stay on this device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Text("How do you feel after waking?", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Sleepy", "Moody", "Alert", "Energetic").forEach { label ->
                    SelectableChip(label, feel == label, Modifier.weight(1f)) { feel = label }
                }
            }

            Text("When did you wake vs sunrise?", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf("Before", "Around", "After").forEach { label ->
                    SelectableChip(label, wakeRel == label, Modifier.weight(1f)) { wakeRel = label }
                }
            }

            if (sunUp) {
                Text("Morning outdoor light yet?", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    SelectableChip("Yes", morningLight == true, Modifier.weight(1f)) { morningLight = true }
                    SelectableChip("No", morningLight == false, Modifier.weight(1f)) { morningLight = false }
                }
            }

            Button(
                onClick = {
                    val now = state.now
                    when (feel) {
                        "Sleepy" -> {
                            onLog(SignalType.SLEEPINESS, 2.0, "high", Instant.now())
                            onLog(SignalType.ENERGY, 0.0, "low", Instant.now())
                        }
                        "Moody" -> onLog(SignalType.MOOD, 0.0, "low", Instant.now())
                        "Alert" -> {
                            onLog(SignalType.SLEEPINESS, 0.0, "low", Instant.now())
                            onLog(SignalType.FOCUS, 2.0, "high", Instant.now())
                        }
                        "Energetic" -> onLog(SignalType.ENERGY, 2.0, "high", Instant.now())
                    }
                    val sunrise = state.solar.sunrise ?: now
                    val wakeTime = when (wakeRel) {
                        "Before" -> sunrise.minusMinutes(30)
                        "After" -> sunrise.plusMinutes(45)
                        "Around" -> sunrise
                        else -> now
                    }
                    if (wakeRel != null) {
                        val clamped = if (wakeTime.isAfter(now)) now else wakeTime
                        onLog(SignalType.WAKE_TIME, null, clamped.format(clockFormat), clamped.toInstant())
                    }
                    if (sunUp && morningLight != null) {
                        onLog(
                            SignalType.MORNING_LIGHT_EXPOSURE,
                            if (morningLight == true) 1.0 else 0.0,
                            if (morningLight == true) "yes" else "no",
                            Instant.now(),
                        )
                    }
                    onComplete()
                },
                enabled = feel != null && wakeRel != null && (!sunUp || morningLight != null),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save morning check-in") }

            TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.End)) { Text("Skip for today") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalSheet(
    now: ZonedDateTime,
    mealAlreadyLogged: Boolean,
    exerciseAlreadyLogged: Boolean,
    onDismiss: () -> Unit,
    onLog: (SignalType, Double?, String?, Instant) -> Unit,
    onFinished: () -> Unit = {},
) {
    var mood by remember { mutableStateOf<Int?>(null) }
    var energy by remember { mutableStateOf<Int?>(null) }
    var focus by remember { mutableStateOf<Int?>(null) }
    var sleepiness by remember { mutableStateOf<Int?>(null) }
    ModalBottomSheet(sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Add a signal", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Each tap saves an entry on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("How are you now?", style = MaterialTheme.typography.titleMedium)
            FeelingSelectRow("Mood", mood, listOf("Low" to 0, "Steady" to 1, "High" to 2)) { index, label ->
                mood = index
                onLog(SignalType.MOOD, index.toDouble(), label, Instant.now())
            }
            FeelingSelectRow("Energy", energy, listOf("Low" to 0, "Steady" to 1, "High" to 2)) { index, label ->
                energy = index
                onLog(SignalType.ENERGY, index.toDouble(), label, Instant.now())
            }
            FeelingSelectRow("Focus", focus, listOf("Low" to 0, "Steady" to 1, "High" to 2)) { index, label ->
                focus = index
                onLog(SignalType.FOCUS, index.toDouble(), label, Instant.now())
            }
            // High (left) = 2.0, Steady = 1.0, Low (right) = 0.0 — engine treats ≥2 as high sleepiness
            FeelingSelectRow("Sleepiness", sleepiness, listOf("High" to 2, "Steady" to 1, "Low" to 0)) { value, label ->
                sleepiness = value
                onLog(SignalType.SLEEPINESS, value.toDouble(), label, Instant.now())
            }

            if (!mealAlreadyLogged) {
                OptionalTimedRow("First meal", SignalType.FIRST_MEAL, now, onLog)
            } else {
                Text("First meal already logged today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!exerciseAlreadyLogged) {
                OptionalTimedRow("Exercise", SignalType.FIRST_EXERCISE, now, onLog)
            } else {
                Text("Exercise already logged today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Button(
                onClick = {
                    onFinished()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Done · update Next") }
        }
    }
}

@Composable
private fun FeelingSelectRow(
    label: String,
    selected: Int?,
    options: List<Pair<String, Int>>,
    onSelect: (Int, String) -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            options.forEach { (text, value) ->
                SelectableChip(text, selected == value, Modifier.weight(1f)) {
                    onSelect(value, text.lowercase())
                }
            }
        }
    }
}

@Composable
private fun OptionalTimedRow(
    label: String,
    type: SignalType,
    now: ZonedDateTime,
    onLog: (SignalType, Double?, String?, Instant) -> Unit,
) {
    val context = LocalContext.current
    var logged by remember { mutableStateOf(false) }
    var loggedTime by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Text("Optional — skipped unless you tap Now or pick a time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        if (logged) {
            Text("Logged ${loggedTime.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        val current = now.toLocalTime()
                        TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                val chosen = now.toLocalDate().atTime(LocalTime.of(hour, minute)).atZone(now.zone)
                                val actual = if (chosen.isAfter(now)) now.withSecond(0).withNano(0) else chosen
                                onLog(type, null, actual.format(clockFormat), actual.toInstant())
                                logged = true
                                loggedTime = actual.format(clockFormat)
                            },
                            current.hour,
                            current.minute,
                            true,
                        ).show()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Pick time") }
                Button(
                    onClick = {
                        val actual = now.withSecond(0).withNano(0)
                        onLog(type, null, "now", actual.toInstant())
                        logged = true
                        loggedTime = "now"
                    },
                    modifier = Modifier.width(96.dp),
                ) { Text("Now") }
            }
        }
    }
}
