package com.circadiano.app.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.circadiano.app.data.ThemePreference
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.app.ui.theme.RhythmWindDown
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.rhythm.SleepScheduleMode
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val SLEEP_CYCLES = listOf(1.5, 3.0, 4.5, 6.0, 7.5, 9.0)

@Composable
fun SettingsScreen(
    state: CircadianoUiState,
    canShowInternalProtocol: Boolean,
    onBack: () -> Unit,
    onTheme: (ThemePreference) -> Unit,
    onLocation: () -> Unit,
    onFasting: () -> Unit,
    onReminders: () -> Unit,
    onRecommendations: (Boolean) -> Unit,
    onProtocol: (Boolean) -> Unit,
    onSleepSchedule: (SleepScheduleMode, Int, Int, Double) -> Unit = { _, _, _, _ -> },
    onWakeAlarm: (Boolean, String?) -> Unit = { _, _ -> },
    onApplyRecommendedSleep: () -> Unit = {},
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var showProtocolDisclaimer by remember { mutableStateOf(false) }
    var pendingProtocol by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        onWakeAlarm(state.preferences.wakeAlarmEnabled, uri?.toString())
    }

    fun saveSleep(
        mode: SleepScheduleMode = state.preferences.sleepScheduleMode,
        offset: Int = state.preferences.sleepWakeOffsetMinutes,
        bed: Int = state.preferences.fixedBedMinuteOfDay,
        hours: Double = state.preferences.preferredSleepHours,
    ) = onSleepSchedule(mode, offset, bed, hours)

    Scaffold(topBar = { ScreenHeader("Settings", onBack, "Your controls stay on this device") }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 14.dp),
        ) {
            SectionLabel("APPEARANCE")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Theme", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 10.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ThemePreference.entries.forEach { value ->
                            FilterChip(
                                selected = state.preferences.theme == value,
                                onClick = { onTheme(value) },
                                label = { Text(value.name.lowercase().replaceFirstChar(Char::uppercase)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Text(DisplayUnits.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            SectionLabel("DAY MODEL")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column {
                    NavigationRow(Icons.Outlined.LocationOn, "Location", "${state.location.displayName} • ${state.location.source.name.lowercase().replace('_', ' ')}", onLocation)
                    NavigationRow(
                        Icons.Outlined.Restaurant,
                        "Eating window",
                        "${state.preferences.fastingHours}:${state.preferences.eatingHours} • first meal +${state.preferences.firstMealOffsetMinutesAfterSunrise}m after sunrise",
                        onFasting,
                    )
                    NavigationRow(Icons.Outlined.Alarm, "Reminders", "Solar and custom timing reminders", onReminders)
                }
            }

            SectionLabel("SLEEP")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sleep duration", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Use +/−. 90-minute cycle lengths (1.5–9 h) show in bold green.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { saveSleep(hours = (state.preferences.preferredSleepHours - 0.5).coerceAtLeast(5.0)) }) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Shorter sleep")
                        }
                        val isCycle = state.preferences.preferredSleepHours in SLEEP_CYCLES
                        Text(
                            formatSleepHours(state.preferences.preferredSleepHours),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = if (isCycle) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCycle) RhythmWindDown else MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                        )
                        IconButton(onClick = { saveSleep(hours = (state.preferences.preferredSleepHours + 0.5).coerceAtMost(10.0)) }) {
                            Icon(Icons.Outlined.Add, contentDescription = "Longer sleep")
                        }
                    }

                    Text("Schedule sleep by", style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScheduleChip("Sunrise wake", state.preferences.sleepScheduleMode == SleepScheduleMode.WAKE_AT_SUNRISE, Modifier.weight(1f)) {
                            saveSleep(mode = SleepScheduleMode.WAKE_AT_SUNRISE)
                        }
                        ScheduleChip("Dawn wake", state.preferences.sleepScheduleMode == SleepScheduleMode.WAKE_AT_DAWN, Modifier.weight(1f)) {
                            saveSleep(mode = SleepScheduleMode.WAKE_AT_DAWN)
                        }
                        ScheduleChip("Fixed bed", state.preferences.sleepScheduleMode == SleepScheduleMode.FIXED_BEDTIME, Modifier.weight(1f)) {
                            saveSleep(mode = SleepScheduleMode.FIXED_BEDTIME)
                        }
                    }

                    when (state.preferences.sleepScheduleMode) {
                        SleepScheduleMode.WAKE_AT_SUNRISE, SleepScheduleMode.WAKE_AT_DAWN -> {
                            val anchor = if (state.preferences.sleepScheduleMode == SleepScheduleMode.WAKE_AT_SUNRISE) "sunrise" else "dawn"
                            Text("Wake relative to $anchor", style = MaterialTheme.typography.labelMedium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    saveSleep(offset = (state.preferences.sleepWakeOffsetMinutes - 15).coerceAtLeast(-180))
                                }) { Icon(Icons.Outlined.Remove, contentDescription = "Earlier wake") }
                                Text(
                                    formatWakeOffsetLabel(state.preferences.sleepWakeOffsetMinutes, anchor),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                )
                                IconButton(onClick = {
                                    saveSleep(offset = (state.preferences.sleepWakeOffsetMinutes + 15).coerceAtMost(180))
                                }) { Icon(Icons.Outlined.Add, contentDescription = "Later wake") }
                            }
                        }
                        SleepScheduleMode.FIXED_BEDTIME -> {
                            Text("Bedtime", style = MaterialTheme.typography.labelMedium)
                            OutlinedButton(
                                onClick = {
                                    val minute = state.preferences.fixedBedMinuteOfDay
                                    TimePickerDialog(
                                        context,
                                        { _, h, m -> saveSleep(bed = h * 60 + m) },
                                        minute / 60,
                                        minute % 60,
                                        true,
                                    ).show()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(LocalTime.of(state.preferences.fixedBedMinuteOfDay / 60, state.preferences.fixedBedMinuteOfDay % 60).format(settingsTimeFormat))
                            }
                        }
                    }

                    Text(
                        "Sleep bar ${state.windows.sleep.start.format(settingsTimeFormat)}–${state.windows.sleep.end.format(settingsTimeFormat)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Text("Wake alarm", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Full-screen alarm at the wake time on your sleep bar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToggleRow("Enabled", "Uses your sleep schedule wake time", state.preferences.wakeAlarmEnabled) { enabled ->
                        if (enabled) requestAlarmPermissions(context, permissionLauncher)
                        onWakeAlarm(enabled, state.preferences.wakeAlarmSoundUri)
                    }
                    val soundName = state.preferences.wakeAlarmSoundUri?.let {
                        runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull()
                    } ?: "Default alarm sound"
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Wake alarm sound")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                state.preferences.wakeAlarmSoundUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                            }
                            ringtonePicker.launch(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(soundName) }

                    if (state.preferences.protocolOptIn) {
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Protocol sleep practice", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    "Best practice in the timing pack: wake with local sunrise, sleep about 7.5 hours (five 90-minute cycles), and keep wind-down dark before bed. That yokes wake to the solar morning and keeps sleep in clean cycles.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                OutlinedButton(onClick = onApplyRecommendedSleep, modifier = Modifier.fillMaxWidth()) {
                                    Text("Apply recommended schedule")
                                }
                            }
                        }
                    }
                }
            }

            SectionLabel("OPTIONAL GUIDANCE")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    ToggleRow("Show one recommended action", "Uses solar timing, forecast and signals", state.preferences.recommendedActionsEnabled, onRecommendations)
                    ToggleRow(
                        title = "Kruse timing protocol",
                        detail = "Optional timing cues from solar day and your signals",
                        checked = state.preferences.protocolOptIn,
                        onChecked = { enabled ->
                            if (enabled && !state.preferences.protocolOptIn) {
                                pendingProtocol = true
                                showProtocolDisclaimer = true
                            } else {
                                onProtocol(enabled)
                            }
                        },
                    )
                }
            }

            SectionLabel("PRIVACY")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "No account. Optional signals stay in private app storage for 30 days. Rounded coordinates are used only for weather, air quality and marine requests. A place-search phrase is sent to Open-Meteo only when you choose to search.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        Text("Delete personal data", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            Text(
                "UVA, UVB and D-effective times are modeled from solar elevation and forecast UV. Forecast and place data: Open-Meteo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp),
            )
        }
    }

    if (showProtocolDisclaimer) {
        AlertDialog(
            onDismissRequest = { showProtocolDisclaimer = false; pendingProtocol = false },
            title = { Text("Enable timing protocol?") },
            text = {
                Text(
                    "The Kruse timing pack adds optional protocol cues (meal timing, training preference, dawn outdoor session, and related steps) on top of the solar day compass. " +
                        "These are lifestyle timing suggestions from that protocol framework. They are not a diagnosis, treatment, or substitute for care from a qualified professional. " +
                        "You can turn the pack off anytime.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showProtocolDisclaimer = false
                    if (pendingProtocol) onProtocol(true)
                    pendingProtocol = false
                }) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showProtocolDisclaimer = false
                    pendingProtocol = false
                }) { Text("Cancel") }
            },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete personal data?") },
            text = { Text("This removes signals, fasting state, reminders and saved location. Theme choice is retained.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ScheduleChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) }, modifier = modifier)
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

private fun formatSleepHours(hours: Double): String =
    if (hours % 1.0 == 0.0) "${hours.toInt()} h" else String.format("%.1f h", hours)

private fun formatWakeOffsetLabel(offsetMinutes: Int, anchor: String): String = when {
    offsetMinutes == 0 -> "At $anchor"
    offsetMinutes < 0 -> "${abs(offsetMinutes)} min before $anchor"
    else -> "$offsetMinutes min after $anchor"
}

private fun requestAlarmPermissions(
    context: android.content.Context,
    permissionLauncher: androidx.activity.result.ActivityResultLauncher<String>,
) {
    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (Build.VERSION.SDK_INT >= 31) {
        val manager = context.getSystemService(AlarmManager::class.java)
        if (!manager.canScheduleExactAlarms()) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
        }
    }
}

private val settingsTimeFormat = DateTimeFormatter.ofPattern("HH:mm")
