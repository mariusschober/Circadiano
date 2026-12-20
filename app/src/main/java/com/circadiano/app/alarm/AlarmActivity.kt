package com.circadiano.app.alarm

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.circadiano.app.R
import com.circadiano.app.data.ThemePreference
import com.circadiano.app.ui.theme.CircadianoTheme

/** Full-screen controller only. [RingingService] exclusively owns sound and vibration. */
class AlarmActivity : ComponentActivity() {
    private var occurrenceId by mutableStateOf("")
    private var label by mutableStateOf("")
    private var handled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        readIntent(intent)
        setContent {
            CircadianoTheme(ThemePreference.SYSTEM) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .safeDrawingPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = getString(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = label.ifBlank { getString(R.string.alarm_notification_title) },
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 28.dp),
                    )
                    Button(
                        onClick = { sendAction(snooze = false) },
                        enabled = !handled && occurrenceId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text(getString(R.string.alarm_dismiss)) }
                    OutlinedButton(
                        onClick = { sendAction(snooze = true) },
                        enabled = !handled && occurrenceId.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 56.dp),
                    ) { Text(getString(R.string.alarm_snooze), color = MaterialTheme.colorScheme.onBackground) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(intent: Intent) {
        occurrenceId = intent.getStringExtra(EXTRA_OCCURRENCE_ID).orEmpty()
        label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        handled = false
    }

    private fun sendAction(snooze: Boolean) {
        if (handled || occurrenceId.isBlank()) return
        handled = true
        val command = if (snooze) snoozeIntent(this, occurrenceId) else dismissIntent(this, occurrenceId)
        startForegroundService(command)
        finish()
    }

    companion object {
        private const val EXTRA_OCCURRENCE_ID = "occurrence_id"
        private const val EXTRA_LABEL = "label"

        fun intent(context: Context, occurrence: AlarmOccurrence) = Intent(context, AlarmActivity::class.java).apply {
            action = "com.circadiano.app.action.PRESENT_ALARM"
            data = AndroidAlarmScheduleGateway.occurrenceUri(occurrence.occurrenceId)
            putExtra(EXTRA_OCCURRENCE_ID, occurrence.occurrenceId)
            putExtra(EXTRA_LABEL, occurrence.label)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        private fun dismissIntent(context: Context, id: String) = RingingService.dismissIntent(context, id)
        private fun snoozeIntent(context: Context, id: String) = RingingService.snoozeIntent(context, id)
    }
}
