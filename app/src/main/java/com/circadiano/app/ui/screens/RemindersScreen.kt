package com.circadiano.app.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.Context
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.circadiano.app.R
import com.circadiano.app.alarm.AlarmScheduleMode
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs

@Composable
fun RemindersScreen(
    state: CircadianoUiState,
    onBack: () -> Unit,
    onSave: (RelativeReminder) -> Unit,
    onDelete: (String) -> Unit,
    onCapabilitiesChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var label by remember { mutableStateOf("") }
    var anchor by remember { mutableStateOf(ReminderAnchor.SUNRISE) }
    var offset by remember { mutableIntStateOf(0) }
    var customMinute by remember { mutableIntStateOf(8 * 60) }
    var delivery by remember { mutableStateOf(DeliveryType.NOTIFICATION) }
    var sound by remember { mutableStateOf(true) }
    var vibrate by remember { mutableStateOf(true) }
    var soundUri by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onCapabilitiesChanged()
    }
    fun edit(reminder: RelativeReminder) {
        editingId = reminder.id
        label = reminder.label
        anchor = reminder.anchor
        offset = reminder.offsetMinutes
        customMinute = reminder.customMinuteOfDay ?: (8 * 60)
        delivery = reminder.deliveryType
        sound = reminder.sound
        vibrate = reminder.vibrate
        soundUri = reminder.soundUri
        adding = true
    }
    Scaffold(topBar = {
        ScreenHeader(
            stringResource(R.string.reminder_title),
            onBack,
            stringResource(R.string.reminder_subtitle),
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.reminder_wake_location_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.preferences.reminderStorageDiagnostic != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        stringResource(R.string.reminder_storage_diagnostic),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            state.preferences.reminders.forEach { reminder ->
                val duplicateLabel = stringResource(R.string.reminder_copy_label, reminder.label)
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                            Text(reminder.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                reminder.summary(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                                val occurrence = state.reminderOccurrences[reminder.id]
                                val zone = occurrence?.let { runCatching { ZoneId.of(it.scheduleZoneId) }.getOrNull() }
                                val capabilities = state.alarmStatus.capabilities
                                val presentationBlocked = !capabilities.notificationsGranted ||
                                    (reminder.deliveryType == DeliveryType.ALARM && !capabilities.fullScreenGranted)
                                val status = when {
                                    !reminder.enabled -> stringResource(R.string.status_disabled)
                                    presentationBlocked -> stringResource(R.string.status_needs_attention)
                                    occurrence == null -> stringResource(R.string.status_not_armed_attention)
                                    else -> stringResource(
                                        R.string.reminder_status_scheduled,
                                        when (occurrence.scheduleMode) {
                                            AlarmScheduleMode.EXACT -> stringResource(R.string.status_exact)
                                            AlarmScheduleMode.APPROXIMATE -> stringResource(R.string.status_approximate)
                                            null -> stringResource(R.string.status_pending)
                                        },
                                        occurrence.triggerAt.atZone(zone ?: ZoneId.systemDefault()).format(reminderStatusFormat),
                                        occurrence.scheduleZoneId,
                                    )
                                }
                                Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                if (reminder.enabled && (presentationBlocked || !capabilities.exactAlarmGranted || occurrence == null)) {
                                    TextButton(onClick = {
                                        if (occurrence == null && !presentationBlocked && capabilities.exactAlarmGranted) {
                                            onCapabilitiesChanged()
                                        } else {
                                            requestReminderPermissions(context, reminder.deliveryType, permissionLauncher)
                                        }
                                    }) {
                                        Text(stringResource(if (occurrence == null && !presentationBlocked) R.string.alarm_retry_schedule else R.string.alarm_resolve_access))
                                    }
                                }
                            }
                            Switch(
                                checked = reminder.enabled,
                                onCheckedChange = { enabled ->
                                    if (enabled) requestReminderPermissions(context, reminder.deliveryType, permissionLauncher)
                                    onSave(reminder.copy(enabled = enabled))
                                },
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { edit(reminder) }) { Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.reminder_edit)) }
                            IconButton(onClick = {
                                onSave(reminder.copy(id = UUID.randomUUID().toString(), label = duplicateLabel))
                            }) { Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.reminder_duplicate)) }
                            IconButton(onClick = {
                                if (editingId == reminder.id) {
                                    adding = false
                                    editingId = null
                                }
                                onDelete(reminder.id)
                            }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.reminder_delete)) }
                        }
                    }
                }
            }
            if (state.preferences.reminders.isEmpty() && !adding) {
                Text(stringResource(R.string.reminder_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (adding) {
                val defaultLabel = if (anchor == ReminderAnchor.CUSTOM_TIME) {
                    stringResource(R.string.reminder_custom_default, formatMinuteOfDay(customMinute))
                } else {
                    anchor.displayName()
                }
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(if (editingId == null) R.string.reminder_new else R.string.reminder_edit), style = MaterialTheme.typography.titleLarge)
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text(stringResource(R.string.reminder_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(stringResource(R.string.reminder_anchor), style = MaterialTheme.typography.labelMedium)
                        reminderAnchors.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { value ->
                                    FilterChip(selected = anchor == value, onClick = { anchor = value }, label = { Text(value.shortName()) }, modifier = Modifier.weight(1f))
                                }
                                repeat(2 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (anchor == ReminderAnchor.CUSTOM_TIME) {
                            Text(stringResource(R.string.reminder_daily_time), style = MaterialTheme.typography.labelMedium)
                            OutlinedButton(
                                onClick = {
                                    TimePickerDialog(
                                        context,
                                        { _, hour, minute -> customMinute = hour * 60 + minute },
                                        customMinute / 60,
                                        customMinute % 60,
                                        true,
                                    ).show()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(formatMinuteOfDay(customMinute)) }
                        }
                        Text(stringResource(R.string.reminder_offset), style = MaterialTheme.typography.labelMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { offset = (offset - 15).coerceAtLeast(-180) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.reminder_minus_15)) }
                            Text(formatOffset(offset), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                            OutlinedButton(onClick = { offset = (offset + 15).coerceAtMost(180) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.reminder_plus_15)) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeliveryType.entries.forEach { type ->
                                FilterChip(selected = delivery == type, onClick = { delivery = type }, label = { Text(type.displayName()) }, modifier = Modifier.weight(1f))
                            }
                        }
                        ReminderToggle(stringResource(R.string.reminder_sound), stringResource(R.string.reminder_sound_detail), sound) { sound = it }
                        ReminderToggle(stringResource(R.string.reminder_vibration), stringResource(R.string.reminder_vibration_detail), vibrate) { vibrate = it }
                        Button(
                            onClick = {
                                val enabled = editingId?.let { id ->
                                    state.preferences.reminders.firstOrNull { it.id == id }?.enabled
                                } ?: (editingId == null)
                                if (enabled) requestReminderPermissions(context, delivery, permissionLauncher)
                                onSave(
                                    RelativeReminder(
                                        id = editingId ?: UUID.randomUUID().toString(),
                                        label = label.ifBlank { defaultLabel },
                                        anchor = anchor,
                                        offsetMinutes = offset,
                                        customMinuteOfDay = customMinute.takeIf { anchor == ReminderAnchor.CUSTOM_TIME },
                                        deliveryType = delivery,
                                        enabled = enabled,
                                        sound = sound,
                                        vibrate = vibrate,
                                        soundUri = soundUri,
                                    ),
                                )
                                adding = false
                                editingId = null
                                label = ""
                                soundUri = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(if (editingId == null) R.string.reminder_add else R.string.reminder_save_changes)) }
                        TextButton(onClick = { adding = false; editingId = null; label = ""; soundUri = null }) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
            } else {
                Button(onClick = {
                    editingId = null
                    label = ""
                    anchor = ReminderAnchor.SUNRISE
                    offset = 0
                    customMinute = 8 * 60
                    delivery = DeliveryType.NOTIFICATION
                    sound = true
                    vibrate = true
                    soundUri = null
                    adding = true
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.reminder_add)) }
            }
            Text(stringResource(R.string.reminder_degraded_explanation), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun requestReminderPermissions(
    context: Context,
    delivery: DeliveryType,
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
    if (delivery == DeliveryType.ALARM && Build.VERSION.SDK_INT >= 34) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        if (!manager.canUseFullScreenIntent()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")))
        }
    }
}

private val reminderAnchors = listOf(
    ReminderAnchor.CIVIL_DAWN,
    ReminderAnchor.SUNRISE,
    ReminderAnchor.UVA_START,
    ReminderAnchor.UVB_START,
    ReminderAnchor.D_EFFECTIVE_START,
    ReminderAnchor.SOLAR_NOON,
    ReminderAnchor.EATING_START,
    ReminderAnchor.EATING_END,
    ReminderAnchor.FOCUS_AM_START,
    ReminderAnchor.FOCUS_PM_START,
    ReminderAnchor.WORKOUT_AM_START,
    ReminderAnchor.WORKOUT_PM_START,
    ReminderAnchor.WIND_DOWN_START,
    ReminderAnchor.SUNSET,
    ReminderAnchor.CIVIL_DUSK,
    ReminderAnchor.CUSTOM_TIME,
)

private val reminderStatusFormat = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")

@Composable
private fun ReminderAnchor.shortName() = stringResource(when (this) {
    ReminderAnchor.CIVIL_DAWN -> R.string.anchor_dawn
    ReminderAnchor.SUNRISE -> R.string.anchor_sunrise
    ReminderAnchor.UVA_START -> R.string.anchor_uva
    ReminderAnchor.UVB_START -> R.string.anchor_uvb
    ReminderAnchor.D_EFFECTIVE_START -> R.string.anchor_d_effective_short
    ReminderAnchor.SOLAR_NOON -> R.string.anchor_noon
    ReminderAnchor.EATING_START -> R.string.anchor_eating_start_short
    ReminderAnchor.EATING_END -> R.string.anchor_eating_end_short
    ReminderAnchor.FOCUS_AM_START -> R.string.anchor_focus_am_short
    ReminderAnchor.FOCUS_PM_START -> R.string.anchor_focus_pm_short
    ReminderAnchor.WORKOUT_AM_START -> R.string.anchor_workout_am_short
    ReminderAnchor.WORKOUT_PM_START -> R.string.anchor_workout_pm_short
    ReminderAnchor.WIND_DOWN_START -> R.string.anchor_wind_down_short
    ReminderAnchor.SUNSET -> R.string.anchor_sunset
    ReminderAnchor.CIVIL_DUSK -> R.string.anchor_dusk
    ReminderAnchor.CUSTOM_TIME -> R.string.anchor_custom
})

@Composable
private fun ReminderAnchor.displayName() = when (this) {
    ReminderAnchor.UVA_START -> stringResource(R.string.anchor_uva_begins)
    ReminderAnchor.UVB_START -> stringResource(R.string.anchor_uvb_begins)
    ReminderAnchor.D_EFFECTIVE_START -> stringResource(R.string.anchor_d_effective_begins)
    ReminderAnchor.EATING_START -> stringResource(R.string.anchor_eating_opens)
    ReminderAnchor.EATING_END -> stringResource(R.string.anchor_eating_closes)
    ReminderAnchor.FOCUS_AM_START -> stringResource(R.string.anchor_focus_am_begins)
    ReminderAnchor.FOCUS_PM_START -> stringResource(R.string.anchor_focus_pm_begins)
    ReminderAnchor.WORKOUT_AM_START -> stringResource(R.string.anchor_workout_am_begins)
    ReminderAnchor.WORKOUT_PM_START -> stringResource(R.string.anchor_workout_pm_begins)
    ReminderAnchor.WIND_DOWN_START -> stringResource(R.string.anchor_wind_down_begins)
    else -> shortName()
}

@Composable
private fun formatOffset(value: Int) = when {
    value == 0 -> stringResource(R.string.reminder_at_event)
    value < 0 -> stringResource(R.string.reminder_minutes_before, -value)
    else -> stringResource(R.string.reminder_minutes_after, value)
}



private val reminderTimeFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun formatMinuteOfDay(value: Int): String = LocalTime.of(value / 60, value % 60).format(reminderTimeFormat)

@Composable
private fun DeliveryType.displayName(): String = stringResource(
    if (this == DeliveryType.ALARM) R.string.delivery_alarm else R.string.delivery_notification,
)

@Composable
private fun RelativeReminder.summary(): String {
    val minuteOfDay = customMinuteOfDay
    val anchorText = if (anchor == ReminderAnchor.CUSTOM_TIME && minuteOfDay != null) {
        formatMinuteOfDay(minuteOfDay)
    } else {
        anchor.displayName()
    }
    val soundLabel = stringResource(R.string.reminder_sound_lowercase)
    val vibrateLabel = stringResource(R.string.reminder_vibrate_lowercase)
    val silentLabel = stringResource(R.string.reminder_silent_lowercase)
    val alerts = buildList {
        if (sound) add(soundLabel)
        if (vibrate) add(vibrateLabel)
        if (isEmpty()) add(silentLabel)
    }.joinToString(stringResource(R.string.reminder_alert_separator))
    val deliveryLabel = stringResource(
        if (deliveryType == DeliveryType.ALARM) R.string.delivery_alarm_lowercase else R.string.delivery_notification_lowercase,
    )
    return stringResource(
        R.string.reminder_summary,
        anchorText,
        formatOffset(offsetMinutes),
        deliveryLabel,
        alerts,
    )
}

@Composable
private fun ReminderToggle(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
