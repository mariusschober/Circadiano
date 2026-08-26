package com.circadiano.app.alarm

import android.app.NotificationManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.circadiano.app.data.ThemePreference
import com.circadiano.app.ui.theme.CircadianoTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmActivity : ComponentActivity() {
    private var ringtone: Ringtone? = null
    private var reminderId: String = "alarm"
    private var label: String = "Circadian alarm"
    private var sound: Boolean = true
    private var vibrate: Boolean = true
    private var soundUri: String? = null
    private var handled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        reminderId = intent.getStringExtra(AlarmReceiver.EXTRA_ID) ?: reminderId
        label = intent.getStringExtra(AlarmReceiver.EXTRA_LABEL) ?: label
        sound = intent.getBooleanExtra(AlarmReceiver.EXTRA_SOUND, true)
        vibrate = intent.getBooleanExtra(AlarmReceiver.EXTRA_VIBRATE, true)
        soundUri = intent.getStringExtra(AlarmReceiver.EXTRA_SOUND_URI)
        // Ensure this alarm cannot fire again while the screen is open.
        ReminderScheduler(this).cancel(reminderId)
        startAlert()
        setContent {
            CircadianoTheme(ThemePreference.SYSTEM) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("CIRCADIANO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(label, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 28.dp))
                    Button(
                        onClick = { dismissAndReschedule(snooze = false) },
                        enabled = !handled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Dismiss") }
                    OutlinedButton(
                        onClick = { dismissAndReschedule(snooze = true) },
                        enabled = !handled,
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    ) { Text("Snooze 10 minutes") }
                }
            }
        }
    }

    override fun onDestroy() {
        stopAlert()
        super.onDestroy()
    }

    private fun dismissAndReschedule(snooze: Boolean) {
        if (handled) return
        handled = true
        stopAlert()
        val appContext = applicationContext
        val id = reminderId
        val lbl = label
        val snd = sound
        val vib = vibrate
        val uri = soundUri
        CoroutineScope(Dispatchers.IO).launch {
            if (snooze) {
                ReminderScheduler(appContext).scheduleSnooze(id, lbl, snd, vib, uri, 10)
                // Still mark wake as fired today so the main wake cannot re-arm for this morning.
                if (id == ReminderScheduler.WAKE_ALARM_ID || id.startsWith("snooze-${ReminderScheduler.WAKE_ALARM_ID}")) {
                    ReminderRescheduler.markWakeFiredAndReschedule(appContext)
                } else {
                    ReminderRescheduler.rescheduleAll(appContext, afterDismissId = id)
                }
            } else {
                ReminderScheduler(appContext).cancel(id)
                ReminderScheduler(appContext).cancel("snooze-$id")
                if (id == ReminderScheduler.WAKE_ALARM_ID || id.startsWith("snooze-")) {
                    ReminderRescheduler.markWakeFiredAndReschedule(appContext)
                } else {
                    ReminderRescheduler.rescheduleAll(appContext, afterDismissId = id)
                }
            }
        }
        finish()
    }

    private fun startAlert() {
        if (sound) {
            val uri = soundUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ringtone = RingtoneManager.getRingtone(this, uri).also {
                if (Build.VERSION.SDK_INT >= 28) it.isLooping = true
                it.play()
            }
        }
        if (vibrate) runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 350, 500), 0))
        }
    }

    private fun stopAlert() {
        ringtone?.stop()
        ringtone = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java).cancel()
            }
        }
        getSystemService(NotificationManager::class.java).cancel(reminderId.hashCode())
    }
}
