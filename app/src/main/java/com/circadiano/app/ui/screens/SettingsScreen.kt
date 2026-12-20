package com.circadiano.app.ui.screens

import android.Manifest
import android.app.Activity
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
import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.circadiano.app.BuildConfig
import com.circadiano.app.R
import com.circadiano.app.alarm.AlarmActionRequired
import com.circadiano.app.alarm.AlarmReadiness
import com.circadiano.app.data.ThemePreference
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.app.ui.theme.RhythmWindDown
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.rhythm.SleepScheduleMode
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val SLEEP_CYCLES = listOf(1.5, 3.0, 4.5, 6.0, 7.5, 9.0)

@Composable
fun SettingsScreen(
    scroll: ScrollState,
    state: CircadianoUiState,
    canShowInternalProtocol: Boolean,
    onBack: () -> Unit,
    onTheme: (ThemePreference) -> Unit,
    onProvider: (com.circadiano.app.data.ForecastProvider) -> Unit,
    onLocation: () -> Unit,
    onFasting: () -> Unit,
    onReminders: () -> Unit,
    onRecommendations: (Boolean) -> Unit,
    onProtocol: (Boolean) -> Unit,
    onSleepSchedule: (SleepScheduleMode, Int, Int, Double) -> Unit = { _, _, _, _ -> },
    onWakeAlarm: (Boolean, String?) -> Unit = { _, _ -> },
    onAlarmSnoozeMinutes: (Int) -> Unit = {},
    onTestAlarm: () -> Unit = {},
    onAlarmCapabilitiesChanged: () -> Unit = {},
    onApplyRecommendedSleep: () -> Unit = {},
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var showProtocolDisclaimer by remember { mutableStateOf(false) }
    var pendingProtocol by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onAlarmCapabilitiesChanged()
    }
    var previewRingtone by remember { mutableStateOf<android.media.Ringtone?>(null) }
    DisposableEffect(Unit) {
        onDispose { previewRingtone?.stop() }
    }
    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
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
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).navigationBarsPadding().padding(horizontal = 14.dp),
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

            ForecastSettings(state.preferences.forecastProvider, onProvider)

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
                        stringResource(R.string.alarm_sleep_planning_note),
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
                        ScheduleChip("Sunrise", state.preferences.sleepScheduleMode == SleepScheduleMode.WAKE_AT_SUNRISE, Modifier.weight(1f)) {
                            saveSleep(mode = SleepScheduleMode.WAKE_AT_SUNRISE)
                        }
                        ScheduleChip("Dawn", state.preferences.sleepScheduleMode == SleepScheduleMode.WAKE_AT_DAWN, Modifier.weight(1f)) {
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
                        stringResource(R.string.alarm_health_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToggleRow("Enabled", "Uses your sleep schedule wake time", state.preferences.wakeAlarmEnabled) { enabled ->
                        onWakeAlarm(enabled, state.preferences.wakeAlarmSoundUri)
                        if (enabled) requestAlarmPermissions(context, permissionLauncher)
                    }
                    val alarmStatusLabel = when (state.alarmStatus.readiness) {
                        AlarmReadiness.OFF -> stringResource(R.string.status_off)
                        AlarmReadiness.READY -> stringResource(R.string.status_ready)
                        AlarmReadiness.DEGRADED -> stringResource(R.string.status_approximate_delivery)
                        AlarmReadiness.NEEDS_ATTENTION -> stringResource(R.string.status_needs_attention)
                        AlarmReadiness.SCHEDULING_ERROR -> stringResource(R.string.status_scheduling_error)
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.alarm_health_title, alarmStatusLabel), style = MaterialTheme.typography.titleSmall)
                            val zone = state.alarmStatus.scheduleZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() }
                            val calculated = zone?.let { state.alarmStatus.calculatedNext?.atZone(it) }
                            val armed = zone?.let { state.alarmStatus.armedOccurrence?.triggerAt?.atZone(it) }
                            Text(
                                stringResource(R.string.alarm_health_calculated, calculated?.format(alarmHealthFormat) ?: stringResource(R.string.status_unavailable)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                stringResource(
                                    R.string.alarm_health_armed,
                                    armed?.format(alarmHealthFormat) ?: stringResource(R.string.status_not_armed),
                                    zone?.let { stringResource(R.string.alarm_health_zone_suffix, it.id) }.orEmpty(),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            val lastScheduled = zone?.let { state.alarmStatus.lastSchedulingSuccess?.atZone(it)?.format(alarmHealthFormat) }
                            val lastFired = zone?.let { state.alarmStatus.lastFiredOccurrence?.receivedAt?.atZone(it)?.format(alarmHealthFormat) }
                            Text(
                                stringResource(R.string.alarm_last_scheduled, lastScheduled ?: stringResource(R.string.status_unavailable)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                stringResource(R.string.alarm_last_fired, lastFired ?: stringResource(R.string.status_unavailable)),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                stringResource(
                                    R.string.alarm_active_ringing,
                                    stringResource(if (state.alarmStatus.activeRinging == null) R.string.answer_no else R.string.answer_yes),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                stringResource(
                                    R.string.alarm_health_delivery,
                                    when (state.alarmStatus.armedOccurrence?.scheduleMode) {
                                        com.circadiano.app.alarm.AlarmScheduleMode.EXACT -> stringResource(R.string.status_exact)
                                        com.circadiano.app.alarm.AlarmScheduleMode.APPROXIMATE -> stringResource(R.string.status_approximate)
                                        null -> stringResource(R.string.status_unavailable)
                                    },
                                    stringResource(if (state.alarmStatus.capabilities.notificationsGranted) R.string.capability_allowed else R.string.capability_blocked),
                                    stringResource(if (state.alarmStatus.capabilities.fullScreenGranted) R.string.capability_allowed else R.string.capability_blocked),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            state.alarmStatus.lastSchedulingError?.let {
                                Text(stringResource(R.string.alarm_last_error, it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            if (state.alarmStatus.actionRequired != AlarmActionRequired.NONE) {
                                val scheduleRetry = state.alarmStatus.actionRequired == AlarmActionRequired.ARM_OCCURRENCE ||
                                    state.alarmStatus.actionRequired == AlarmActionRequired.FIX_SCHEDULING_ERROR
                                Text(
                                    stringResource(
                                        when (state.alarmStatus.actionRequired) {
                                            AlarmActionRequired.ENABLE_NOTIFICATIONS -> R.string.alarm_action_notifications
                                            AlarmActionRequired.ALLOW_FULL_SCREEN -> R.string.alarm_action_full_screen
                                            AlarmActionRequired.ALLOW_EXACT_ALARMS -> R.string.alarm_action_exact
                                            AlarmActionRequired.ARM_OCCURRENCE -> R.string.alarm_action_not_armed
                                            AlarmActionRequired.FIX_SCHEDULING_ERROR -> R.string.alarm_action_schedule_error
                                            AlarmActionRequired.NONE -> R.string.alarm_health_explanation
                                        },
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = {
                                        when (state.alarmStatus.actionRequired) {
                                            AlarmActionRequired.ARM_OCCURRENCE,
                                            AlarmActionRequired.FIX_SCHEDULING_ERROR -> onAlarmCapabilitiesChanged()
                                            else -> requestAlarmPermissions(context, permissionLauncher)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        stringResource(
                                            if (scheduleRetry) R.string.alarm_retry_schedule else R.string.alarm_resolve_access,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    val soundName = state.preferences.wakeAlarmSoundUri?.let {
                        runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull()
                    } ?: stringResource(R.string.alarm_default_sound)
                    val soundPickerTitle = stringResource(R.string.alarm_sound_picker_title)
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, soundPickerTitle)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                state.preferences.wakeAlarmSoundUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
                            }
                            ringtonePicker.launch(intent)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(soundName) }
                    OutlinedButton(
                        onClick = {
                            if (previewRingtone?.isPlaying == true) {
                                previewRingtone?.stop()
                                previewRingtone = null
                            } else {
                                val uri = state.preferences.wakeAlarmSoundUri?.let(Uri::parse)
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                previewRingtone = RingtoneManager.getRingtone(context, uri)?.also { it.play() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(if (previewRingtone?.isPlaying == true) R.string.alarm_stop_preview else R.string.alarm_preview_sound)) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.alarm_snooze_minutes, state.preferences.alarmSnoozeMinutes), modifier = Modifier.weight(1f))
                        IconButton(onClick = { onAlarmSnoozeMinutes((state.preferences.alarmSnoozeMinutes - 1).coerceAtLeast(1)) }) {
                            Icon(Icons.Outlined.Remove, contentDescription = stringResource(R.string.alarm_shorter_snooze))
                        }
                        IconButton(onClick = { onAlarmSnoozeMinutes((state.preferences.alarmSnoozeMinutes + 1).coerceAtMost(60)) }) {
                            Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.alarm_longer_snooze))
                        }
                    }
                    val access = state.alarmStatus.capabilities
                    val canTest = access.notificationsGranted && access.exactAlarmGranted
                    OutlinedButton(
                        onClick = {
                            if (canTest) onTestAlarm() else requestAlarmPermissions(context, permissionLauncher)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (canTest) stringResource(R.string.alarm_test_in_seconds) else "Allow alerts for a test alarm")
                    }

                }
            }

            SectionLabel("OPTIONAL GUIDANCE")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    ToggleRow(
                        stringResource(R.string.settings_recommendation_title),
                        stringResource(R.string.settings_recommendation_detail),
                        state.preferences.recommendedActionsEnabled,
                        onChecked = onRecommendations,
                    )
                    if (canShowInternalProtocol || state.protocolAvailable) ToggleRow(
                        title = stringResource(R.string.protocol_title),
                        detail = stringResource(
                            if (state.protocolAvailable) R.string.protocol_detail else R.string.protocol_source_disabled,
                        ),
                        checked = state.preferences.protocolOptIn && state.protocolAvailable,
                        enabled = state.protocolAvailable,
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

            SectionLabel(stringResource(R.string.advanced_about_title))
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.advanced_about_summary),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = { advancedExpanded = !advancedExpanded },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(if (advancedExpanded) R.string.advanced_hide else R.string.advanced_show))
                    }
                    if (advancedExpanded) {
                        Text(
                            stringResource(R.string.model_and_provider_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(
                                R.string.advanced_build_status,
                                BuildConfig.VERSION_NAME,
                                stringResource(if (canShowInternalProtocol) R.string.advanced_internal_flavor else R.string.advanced_public_flavor),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (canShowInternalProtocol || state.protocolAvailable) Text(
                            if (state.protocolAvailable) {
                                stringResource(R.string.protocol_source_ready, state.protocolRules.size)
                            } else {
                                stringResource(
                                    R.string.protocol_source_diagnostic,
                                    state.protocolDiagnostic ?: stringResource(R.string.protocol_source_no_rules),
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.protocolAvailable) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                        )
                        if (state.preferences.protocolOptIn && state.protocolAvailable) {
                            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        stringResource(R.string.protocol_sleep_practice_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(stringResource(R.string.protocol_sleep_practice_precise), style = MaterialTheme.typography.bodySmall)
                                    OutlinedButton(onClick = onApplyRecommendedSleep, modifier = Modifier.fillMaxWidth()) {
                                        Text(stringResource(R.string.protocol_apply_schedule))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SectionLabel("PRIVACY")
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        "No account. Optional signals stay in private app storage for 30 days. Rounded coordinates are used only for weather, air quality and marine requests. A place-search phrase is sent to Open-Meteo only when you select Online and search.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SourceLink("Privacy and data use", "https://github.com/mariusschober/Circadiano/blob/main/docs/privacy-policy.md")
                    SourceLink("Forecast data licence · CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/")
                    SourceLink("City data · GeoNames", "https://www.geonames.org/")
                    SourceLink("Circadiano · MIT source code", "https://github.com/mariusschober/Circadiano")
                    state.deletionMessage?.let { message ->
                        Text(message, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedButton(enabled = !state.deletingData, onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        Text(if (state.deletingData) "Deleting…" else "Delete personal data", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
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
            title = { Text(stringResource(R.string.delete_personal_data_title)) },
            text = { Text(stringResource(R.string.delete_personal_data_contract)) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(stringResource(R.string.action_delete)) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun ScheduleChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) }, modifier = modifier)
}

@Composable
private fun ToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
        }
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

private fun formatSleepHours(hours: Double): String =
    if (hours % 1.0 == 0.0) "${hours.toInt()} h" else String.format(Locale.getDefault(), "%.1f h", hours)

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
        return
    }
    if (Build.VERSION.SDK_INT >= 31) {
        val manager = context.getSystemService(AlarmManager::class.java)
        if (!manager.canScheduleExactAlarms()) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
            return
        }
    }
    if (Build.VERSION.SDK_INT >= 34) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        if (!manager.canUseFullScreenIntent()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
        }
    }
}

private val settingsTimeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val alarmHealthFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy · HH:mm")
