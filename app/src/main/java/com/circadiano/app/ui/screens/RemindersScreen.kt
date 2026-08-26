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
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs

@Composable
fun RemindersScreen(
    state: CircadianoUiState,
    onBack: () -> Unit,
    onSave: (RelativeReminder) -> Unit,
    onDelete: (String) -> Unit,
) {
    val context = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(ReminderAnchor.SUNRISE) }
    var offset by remember { mutableIntStateOf(0) }
    var customMinute by remember { mutableIntStateOf(8 * 60) }
    var delivery by remember { mutableStateOf(DeliveryType.NOTIFICATION) }
    var sound by remember { mutableStateOf(true) }
    var vibrate by remember { mutableStateOf(true) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Scaffold(topBar = { ScreenHeader("Reminders", onBack, "Relative timing follows each solar day") }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Wake alarm lives under Settings → Sleep and follows your sleep schedule wake time.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.preferences.reminders.forEach { reminder ->
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(reminder.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                reminder.summary(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onDelete(reminder.id) }) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete reminder") }
                    }
                }
            }
            if (state.preferences.reminders.isEmpty() && !adding) {
                Text("No reminders yet. Solar timing continues to work without notifications.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (adding) {
                Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("New relative reminder", style = MaterialTheme.typography.titleLarge)
                        Text("Anchor", style = MaterialTheme.typography.labelMedium)
                        reminderAnchors.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { value ->
                                    FilterChip(selected = anchor == value, onClick = { anchor = value }, label = { Text(value.shortName()) }, modifier = Modifier.weight(1f))
                                }
                                repeat(3 - row.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (anchor == ReminderAnchor.CUSTOM_TIME) {
                            Text("Daily time", style = MaterialTheme.typography.labelMedium)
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
                        Text("Offset", style = MaterialTheme.typography.labelMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { offset = (offset - 15).coerceAtLeast(-180) }, modifier = Modifier.weight(1f)) { Text("−15 min") }
                            Text(formatOffset(offset), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp))
                            OutlinedButton(onClick = { offset = (offset + 15).coerceAtMost(180) }, modifier = Modifier.weight(1f)) { Text("+15 min") }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeliveryType.entries.forEach { type ->
                                FilterChip(selected = delivery == type, onClick = { delivery = type }, label = { Text(type.name.lowercase().replaceFirstChar(Char::uppercase)) }, modifier = Modifier.weight(1f))
                            }
                        }
                        ReminderToggle("Sound", "Use the selected channel sound", sound) { sound = it }
                        ReminderToggle("Vibration", "Vibrate when this reminder arrives", vibrate) { vibrate = it }
                        Button(
                            onClick = {
                                requestReminderPermissions(context, delivery, permissionLauncher)
                                onSave(
                                    RelativeReminder(
                                        id = UUID.randomUUID().toString(),
                                        label = if (anchor == ReminderAnchor.CUSTOM_TIME) "Custom ${formatMinuteOfDay(customMinute)}" else anchor.displayName(),
                                        anchor = anchor,
                                        offsetMinutes = offset,
                                        customMinuteOfDay = customMinute.takeIf { anchor == ReminderAnchor.CUSTOM_TIME },
                                        deliveryType = delivery,
                                        enabled = true,
                                        sound = sound,
                                        vibrate = vibrate,
                                    ),
                                )
                                adding = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Save reminder") }
                    }
                }
            } else {
                Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("Add reminder") }
            }
            Text("Alarm mode requests exact-alarm access. If it is not available, Circadiano automatically delivers a normal reminder instead.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    }
    if (delivery == DeliveryType.ALARM && Build.VERSION.SDK_INT >= 31) {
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

private fun ReminderAnchor.shortName() = when (this) {
    ReminderAnchor.CIVIL_DAWN -> "Dawn"
    ReminderAnchor.SUNRISE -> "Sunrise"
    ReminderAnchor.UVA_START -> "UVA"
    ReminderAnchor.UVB_START -> "UVB"
    ReminderAnchor.D_EFFECTIVE_START -> "D-UV"
    ReminderAnchor.SOLAR_NOON -> "Noon"
    ReminderAnchor.EATING_START -> "Eat start"
    ReminderAnchor.EATING_END -> "Eat end"
    ReminderAnchor.FOCUS_AM_START -> "Focus AM"
    ReminderAnchor.FOCUS_PM_START -> "Focus PM"
    ReminderAnchor.WORKOUT_AM_START -> "Workout AM"
    ReminderAnchor.WORKOUT_PM_START -> "Workout PM"
    ReminderAnchor.WIND_DOWN_START -> "Wind-down"
    ReminderAnchor.SUNSET -> "Sunset"
    ReminderAnchor.CIVIL_DUSK -> "Dusk"
    ReminderAnchor.CUSTOM_TIME -> "Custom"
}

private fun ReminderAnchor.displayName() = when (this) {
    ReminderAnchor.UVA_START -> "Modeled UVA begins"
    ReminderAnchor.UVB_START -> "Modeled UVB begins"
    ReminderAnchor.D_EFFECTIVE_START -> "D-effective UV begins"
    ReminderAnchor.EATING_START -> "Eating window opens"
    ReminderAnchor.EATING_END -> "Eating window closes"
    ReminderAnchor.FOCUS_AM_START -> "Morning focus window starts"
    ReminderAnchor.FOCUS_PM_START -> "Afternoon focus window starts"
    ReminderAnchor.WORKOUT_AM_START -> "Morning workout window starts"
    ReminderAnchor.WORKOUT_PM_START -> "Afternoon workout window starts"
    ReminderAnchor.WIND_DOWN_START -> "Wind-down window starts"
    else -> shortName()
}

private fun formatOffset(value: Int) = when {
    value == 0 -> "at event"
    value < 0 -> "${-value} min before"
    else -> "$value min after"
}



private val reminderTimeFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun formatMinuteOfDay(value: Int): String = LocalTime.of(value / 60, value % 60).format(reminderTimeFormat)

private fun RelativeReminder.summary(): String {
    val minuteOfDay = customMinuteOfDay
    val anchorText = if (anchor == ReminderAnchor.CUSTOM_TIME && minuteOfDay != null) {
        formatMinuteOfDay(minuteOfDay)
    } else {
        anchor.displayName()
    }
    val alerts = buildList {
        if (sound) add("sound")
        if (vibrate) add("vibrate")
        if (isEmpty()) add("silent")
    }.joinToString(" + ")
    return "$anchorText ${formatOffset(offsetMinutes)} • daily ${deliveryType.name.lowercase()} • $alerts"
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
