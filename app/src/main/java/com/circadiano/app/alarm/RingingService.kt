package com.circadiano.app.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.R
import com.circadiano.app.data.AppPreferences
import com.circadiano.app.notifications.NotificationChannels
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RingingService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var occurrences: OccurrenceStore
    private lateinit var ringer: AlarmRinger
    private var activeOccurrenceId: String? = null
    private var timeoutJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        occurrences = (application as CircadianoApplication).container.occurrences
        ringer = AndroidAlarmRinger(this)
        NotificationChannels.create(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // System UI may ignore a full-screen intent added to an existing notification.
        // Post the real alarm under its own ID and never replace live controls with a placeholder.
        if (activeOccurrenceId == null) startForegroundCompat(placeholderNotification(), PREPARING_ID)
        val action = intent?.action ?: ACTION_SYNC
        val id = intent?.getStringExtra(EXTRA_OCCURRENCE_ID)
        serviceScope.launch {
            AlarmOperationLock.run {
                when (action) {
                    ACTION_DISMISS -> id?.let { AlarmCoordinator.create(this@RingingService).dismiss(it) }
                    ACTION_SNOOZE -> id?.let {
                        val preferences = (application as CircadianoApplication).container.preferences.preferences.first()
                        AlarmCoordinator.create(this@RingingService).snooze(it, Duration.ofMinutes(preferences.alarmSnoozeMinutes.toLong()))
                    }
                    ACTION_TIMEOUT -> id?.let { AlarmCoordinator.create(this@RingingService).timeout(it) }
                }
                activateNext()
            }
        }
        return START_REDELIVER_INTENT
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        timeoutJob?.cancel()
        ringer.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun activateNext() {
        val queue = occurrences.ringingQueue()
        val next = queue.firstOrNull()
        if (next == null) {
            timeoutJob?.cancel()
            timeoutJob = null
            activeOccurrenceId = null
            ringer.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        if (next.state == OccurrenceState.FALLBACK_NOTIFIED) {
            occurrences.updateState(next.occurrenceId, OccurrenceState.RECEIVED)
        }
        if (next.state == OccurrenceState.RECEIVED || next.state == OccurrenceState.FALLBACK_NOTIFIED) {
            occurrences.transition(next.occurrenceId, OccurrenceState.RECEIVED, OccurrenceState.RINGING)
        }
        if (activeOccurrenceId != next.occurrenceId) {
            val remaining = remainingRingDuration(
                receivedAt = next.receivedAt ?: next.triggerAt,
                now = Instant.now(),
                maximum = MAX_RING_DURATION,
            )
            if (remaining.isZero) {
                AlarmCoordinator.create(this).timeout(next.occurrenceId)
                activateNext()
                return
            }
            ringer.stop()
            activeOccurrenceId = next.occurrenceId
            ringer.start(next)
            getSystemService(NotificationManager::class.java).cancel(next.requestCode)
            timeoutJob?.cancel()
            timeoutJob = serviceScope.launch {
                kotlinx.coroutines.delay(remaining.toMillis())
                AlarmOperationLock.run {
                    AlarmCoordinator.create(this@RingingService).timeout(next.occurrenceId)
                    activateNext()
                }
            }
        }
        startForegroundCompat(ringingNotification(next))
    }

    private fun startForegroundCompat(notification: Notification, id: Int = NOTIFICATION_ID) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(id, notification)
        }
    }

    private fun placeholderNotification(): Notification = Notification.Builder(this, NotificationChannels.RINGING)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(getString(R.string.alarm_notification_title))
        .setContentText(getString(R.string.alarm_preparing))
        .setCategory(Notification.CATEGORY_ALARM)
        .setOngoing(true)
        .build()

    private fun ringingNotification(occurrence: AlarmOccurrence): Notification {
        val activity = PendingIntent.getActivity(
            this,
            OccurrenceIdentity.requestCode("activity:${occurrence.occurrenceId}"),
            AlarmActivity.intent(this, occurrence),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismiss = actionIntent(occurrence, AlarmActionReceiver.ACTION_DISMISS)
        val snooze = actionIntent(occurrence, AlarmActionReceiver.ACTION_SNOOZE)
        val builder = Notification.Builder(this, NotificationChannels.RINGING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(occurrence.label)
            .setContentText(getString(R.string.alarm_ringing_notification))
            .setContentIntent(activity)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .addAction(Notification.Action.Builder(null, getString(R.string.alarm_snooze), snooze).build())
            .addAction(Notification.Action.Builder(null, getString(R.string.alarm_dismiss), dismiss).build())
        if (AndroidAlarmScheduleGateway(this).capabilities().fullScreenGranted) {
            builder.setFullScreenIntent(activity, true)
        }
        return builder.build()
    }

    private fun actionIntent(occurrence: AlarmOccurrence, action: String): PendingIntent = PendingIntent.getBroadcast(
        this,
        OccurrenceIdentity.requestCode("$action:${occurrence.occurrenceId}"),
        Intent(this, AlarmActionReceiver::class.java).apply {
            this.action = action
            data = AndroidAlarmScheduleGateway.occurrenceUri("$action-${occurrence.occurrenceId}")
            putExtra(AlarmActionReceiver.EXTRA_OCCURRENCE_ID, occurrence.occurrenceId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val ACTION_START = "com.circadiano.app.action.START_RINGING"
        private const val ACTION_SYNC = "com.circadiano.app.action.SYNC_RINGING"
        private const val ACTION_DISMISS = "com.circadiano.app.action.SERVICE_DISMISS"
        private const val ACTION_SNOOZE = "com.circadiano.app.action.SERVICE_SNOOZE"
        private const val ACTION_TIMEOUT = "com.circadiano.app.action.SERVICE_TIMEOUT"
        private const val EXTRA_OCCURRENCE_ID = "occurrence_id"
        private const val PREPARING_ID = 0x43495242
        private const val NOTIFICATION_ID = 0x43495243
        val MAX_RING_DURATION: Duration = Duration.ofMinutes(20)

        fun startIntent(context: Context, id: String) = serviceIntent(context, ACTION_START, id)
        fun dismissIntent(context: Context, id: String) = serviceIntent(context, ACTION_DISMISS, id)
        fun snoozeIntent(context: Context, id: String) = serviceIntent(context, ACTION_SNOOZE, id)
        fun syncIntent(context: Context) = serviceIntent(context, ACTION_SYNC, null)

        private fun serviceIntent(context: Context, action: String, id: String?) = Intent(context, RingingService::class.java).apply {
            this.action = action
            id?.let { putExtra(EXTRA_OCCURRENCE_ID, it) }
        }
    }
}

internal fun remainingRingDuration(receivedAt: Instant, now: Instant, maximum: Duration): Duration {
    val remaining = maximum.minus(Duration.between(receivedAt, now))
    return if (remaining.isNegative || remaining.isZero) Duration.ZERO else remaining
}

internal object AlarmSoundFallback {
    fun candidates(custom: String?, alarmDefault: String?, notificationDefault: String?): List<String> =
        listOfNotNull(custom?.takeIf(String::isNotBlank), alarmDefault, notificationDefault).distinct()
}

internal interface AlarmRinger {
    fun start(occurrence: AlarmOccurrence)
    fun stop()
}

internal object AlarmFallbackTone {
    const val SAMPLE_RATE = 8_000
    fun samples(): ShortArray = ShortArray(SAMPLE_RATE) { index ->
        if (index >= SAMPLE_RATE / 2) 0 else {
            val radians = 2.0 * Math.PI * 740.0 * index / SAMPLE_RATE
            (kotlin.math.sin(radians) * Short.MAX_VALUE * 0.18).toInt().toShort()
        }
    }
}

internal class AndroidAlarmRinger(private val context: Context) : AlarmRinger {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var player: MediaPlayer? = null
    private var fallbackTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null

    override fun start(occurrence: AlarmOccurrence) {
        if (occurrence.sound) playWithFallback(occurrence.soundUri)
        if (occurrence.vibrate) vibrate()
    }

    override fun stop() {
        try {
            player?.stop()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Media player was already stopped", error)
        }
        player?.release()
        player = null
        try {
            fallbackTrack?.stop()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Fallback track was already stopped", error)
        }
        fallbackTrack?.release()
        fallbackTrack = null
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusRequest = null
        vibrator().cancel()
    }

    private fun playWithFallback(custom: String?) {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            // Alarm state is durable and is not cleared by transient focus callbacks. Platform
            // policy still controls audibility through the alarm stream and DND settings.
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = request
        if (audioManager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        val candidates = AlarmSoundFallback.candidates(
            custom,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString(),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.toString(),
        )
        val selected = candidates.firstNotNullOfOrNull { rawUri -> createPlayer(Uri.parse(rawUri)) }
        selected?.let { created ->
            player = created
            created.start()
        } ?: playGeneratedFallback()
    }

    private fun createPlayer(uri: Uri): MediaPlayer? {
        val candidate = MediaPlayer()
        return try {
            candidate.apply {
                setAudioAttributes(attributes)
                setDataSource(context, uri)
                isLooping = true
                prepare()
            }
        } catch (_: Exception) {
            candidate.release()
            null
        }
    }

    private fun playGeneratedFallback() {
        val samples = AlarmFallbackTone.samples()
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(AlarmFallbackTone.SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            check(track.write(samples, 0, samples.size) == samples.size) { "Could not prepare fallback alarm tone" }
            track.setLoopPoints(0, samples.size, -1)
            fallbackTrack = track
            track.play()
        } catch (error: Exception) {
            track.release()
            Log.e(TAG, "Could not play the generated alarm fallback", error)
        }
    }

    private fun vibrate() {
        try {
            vibrator().vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 350, 500), 0))
        } catch (error: RuntimeException) {
            Log.w(TAG, "Alarm vibration could not start", error)
        }
    }

    private fun vibrator(): Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private companion object {
        const val TAG = "CircadianoRinger"
    }
}
