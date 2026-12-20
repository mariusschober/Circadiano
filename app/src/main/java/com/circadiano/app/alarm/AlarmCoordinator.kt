package com.circadiano.app.alarm

import android.content.Context
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.R
import com.circadiano.app.data.AppPreferences
import com.circadiano.core.location.TimezoneFallback
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.UserSignal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first

fun interface AlarmPreferencesSource {
    suspend fun load(): AppPreferences
}

fun interface AlarmSignalsSource {
    suspend fun load(): List<UserSignal>
}

interface OccurrencePresenter {
    suspend fun presentNotification(occurrence: AlarmOccurrence)
    suspend fun startRinging(occurrence: AlarmOccurrence): AlarmPresentation
    suspend fun cancelPresentation(occurrence: AlarmOccurrence)
}

enum class AlarmPresentation { SERVICE_REQUESTED, FALLBACK_NOTIFICATION }

enum class ReceiveResult { PRESENTED, QUEUED, DUPLICATE, MISSING, CANCELED }

class AlarmCoordinator(
    private val preferences: AlarmPreferencesSource,
    private val occurrences: OccurrenceStore,
    private val scheduler: AlarmScheduleGateway,
    private val presenter: OccurrencePresenter,
    private val planner: ReminderOccurrencePlanner,
    private val clock: AppClock,
    private val wakeLabel: String,
    private val signals: AlarmSignalsSource = AlarmSignalsSource { emptyList() },
) {
    suspend fun reconcileAll() {
        val preferences = preferences.load()
        val wanted = planner.definitions(preferences, wakeLabel).associateBy { it.reminder.id }
        val armed = occurrences.armed()
        armed
            .filterNot { it.definitionId == TEST_DEFINITION_ID }
            .map { it.definitionId }
            .distinct()
            .filterNot(wanted::containsKey)
            .forEach { cancelDefinition(it) }
        wanted.keys.forEach { reconcileDefinition(it) }
        // One-shots have no daily plan to reconstruct after restart or exact-access changes.
        for (oneShot in armed.filter { it.kind == OccurrenceKind.SNOOZE }) {
            if (oneShot.definitionId != TEST_DEFINITION_ID && wanted[oneShot.definitionId]?.reminder?.enabled != true) continue
            if (occurrences.get(oneShot.occurrenceId)?.state !in setOf(OccurrenceState.PENDING, OccurrenceState.ARMED)) continue
            if (oneShot.triggerAt <= clock.now().minus(DELIVERY_GRACE)) {
                timeout(oneShot.occurrenceId)
            } else {
                arm(oneShot)
            }
        }
    }

    suspend fun reconcileDefinition(definitionId: String, afterOccurrence: Instant? = null, keepOccurrenceId: String? = null): AlarmOccurrence? {
        val preferences = preferences.load()
        val definition = planner.definitions(preferences, wakeLabel).firstOrNull { it.reminder.id == definitionId }
        if (definition == null || !definition.reminder.enabled) {
            cancelDefinition(definitionId)
            return null
        }
        val location = preferences.savedLocation ?: TimezoneFallback.current()
        val firstMeal = signals.load().lastOrNull { it.type == SignalType.FIRST_MEAL }?.recordedAt
        val lastCompleted = occurrences.all()
            .asSequence()
            .filter { it.definitionId == definitionId && it.kind == OccurrenceKind.PARENT }
            .filter {
                it.state in setOf(
                    OccurrenceState.DELIVERED,
                    OccurrenceState.DISMISSED,
                    OccurrenceState.SNOOZED,
                    OccurrenceState.TIMED_OUT,
                )
            }
            .maxOfOrNull { it.triggerAt }
        val lowerBound = listOfNotNull(afterOccurrence, lastCompleted).maxOrNull()
        val active = occurrences.activeParents(definitionId)
        // The 45-second lead time applies to new schedules. Opening the app just before
        // delivery (or a cold start racing the receiver) must not advance an armed alarm.
        val imminent = active.firstOrNull {
            it.occurrenceId != keepOccurrenceId && it.scheduleZoneId == location.timeZoneId &&
                it.triggerAt > clock.now().minus(DELIVERY_GRACE) && it.triggerAt <= clock.now().plusSeconds(45)
        }
        val retained = imminent?.let {
            planner.next(definition, preferences, location, lowerBound, firstMeal, DELIVERY_GRACE.negated())
                ?.takeIf { candidate -> candidate.toEpochMilli() == it.triggerAt.toEpochMilli() }
        }
        val trigger = retained ?: planner.next(definition, preferences, location, lowerBound, firstMeal)
        if (trigger == null) {
            cancelDefinition(definitionId, keepOccurrenceId)
            return null
        }
        val id = OccurrenceIdentity.parent(definitionId, trigger, location.timeZoneId)
        val existing = occurrences.get(id)
        val value = AlarmOccurrence(
            occurrenceId = id,
            definitionId = definitionId,
            parentOccurrenceId = null,
            kind = OccurrenceKind.PARENT,
            deliveryType = definition.reminder.deliveryType,
            isWake = definition.isWake,
            triggerAt = trigger,
            scheduleZoneId = location.timeZoneId,
            requestCode = existing?.requestCode ?: occurrences.allocateRequestCode(id),
            label = definition.reminder.label,
            sound = definition.reminder.sound,
            vibrate = definition.reminder.vibrate,
            soundUri = definition.reminder.soundUri,
            state = OccurrenceState.PENDING,
            scheduleMode = null,
            createdAt = existing?.createdAt ?: clock.now(),
            updatedAt = clock.now(),
            lastError = null,
        )

        arm(value)
        active.filterNot { it.occurrenceId == id || it.occurrenceId == keepOccurrenceId }.forEach { stale ->
            scheduler.cancel(stale)
            occurrences.updateState(stale.occurrenceId, OccurrenceState.CANCELED)
        }
        return occurrences.get(id)
    }

    /** The next parent is durably reconciled before presentation or user interaction. */
    suspend fun receive(occurrenceId: String): ReceiveResult {
        val current = occurrences.get(occurrenceId) ?: return ReceiveResult.MISSING
        if (current.state !in setOf(OccurrenceState.PENDING, OccurrenceState.ARMED)) return ReceiveResult.DUPLICATE
        if (current.kind == OccurrenceKind.PARENT) {
            val next = reconcileDefinition(current.definitionId, current.triggerAt, keepOccurrenceId = current.occurrenceId)
            if (next == null && occurrences.get(current.occurrenceId)?.state == OccurrenceState.CANCELED) {
                return ReceiveResult.CANCELED
            }
        }
        if (!occurrences.markReceived(occurrenceId)) return ReceiveResult.DUPLICATE
        val received = occurrences.get(occurrenceId) ?: return ReceiveResult.MISSING
        if (received.deliveryType == DeliveryType.ALARM) {
            // A fallback alert cannot continuously ring or drive the service queue. A newly due
            // alarm deterministically replaces any older fallback presentation.
            occurrences.ringingQueue()
                .filter { it.occurrenceId != received.occurrenceId && it.state == OccurrenceState.FALLBACK_NOTIFIED }
                .forEach { timeout(it.occurrenceId) }
            // A service/fallback already owns the head occurrence. Later alarms remain durable
            // RECEIVED queue entries and are activated by the same service after the head ends.
            if (occurrences.ringingQueue().firstOrNull()?.occurrenceId != received.occurrenceId) {
                return ReceiveResult.QUEUED
            }
            val presentation = presenter.startRinging(received)
            if (presentation == AlarmPresentation.FALLBACK_NOTIFICATION) {
                occurrences.updateState(received.occurrenceId, OccurrenceState.FALLBACK_NOTIFIED)
            }
        } else {
            presenter.presentNotification(received)
            occurrences.updateState(received.occurrenceId, OccurrenceState.DELIVERED)
        }
        return ReceiveResult.PRESENTED
    }

    suspend fun dismiss(occurrenceId: String) {
        val occurrence = occurrences.get(occurrenceId) ?: return
        scheduler.cancel(occurrence)
        occurrences.updateState(occurrenceId, OccurrenceState.DISMISSED)
        presenter.cancelPresentation(occurrence)
    }

    suspend fun snooze(occurrenceId: String, duration: Duration): AlarmOccurrence? {
        val current = occurrences.get(occurrenceId) ?: return null
        val parentId = if (current.kind == OccurrenceKind.PARENT) current.occurrenceId else current.parentOccurrenceId ?: return null
        scheduler.cancel(current)
        occurrences.updateState(current.occurrenceId, OccurrenceState.SNOOZED)
        presenter.cancelPresentation(current)

        val childId = OccurrenceIdentity.snooze(parentId)
        val existing = occurrences.get(childId)
        existing?.let(scheduler::cancel)
        val now = clock.now()
        val child = current.copy(
            occurrenceId = childId,
            parentOccurrenceId = parentId,
            kind = OccurrenceKind.SNOOZE,
            triggerAt = now.plus(duration),
            requestCode = existing?.requestCode ?: occurrences.allocateRequestCode(childId),
            state = OccurrenceState.PENDING,
            scheduleMode = null,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            lastError = null,
        )
        arm(child)
        return occurrences.get(childId)
    }

    suspend fun timeout(occurrenceId: String) {
        val occurrence = occurrences.get(occurrenceId) ?: return
        scheduler.cancel(occurrence)
        occurrences.updateState(occurrenceId, OccurrenceState.TIMED_OUT)
        presenter.cancelPresentation(occurrence)
    }

    /** Arms a one-shot alarm through the same ledger, PendingIntent, receiver and service path. */
    suspend fun scheduleTestAlarm(label: String, delay: Duration = Duration.ofSeconds(15)): AlarmOccurrence {
        val preferences = preferences.load()
        val location = preferences.savedLocation ?: TimezoneFallback.current()
        val now = clock.now()
        val trigger = now.plus(delay.coerceAtLeast(Duration.ofSeconds(1)))
        val id = OccurrenceIdentity.parent(TEST_DEFINITION_ID, trigger, location.timeZoneId)
        val occurrence = AlarmOccurrence(
            occurrenceId = id,
            definitionId = TEST_DEFINITION_ID,
            parentOccurrenceId = id,
            kind = OccurrenceKind.SNOOZE,
            deliveryType = DeliveryType.ALARM,
            isWake = false,
            triggerAt = trigger,
            scheduleZoneId = location.timeZoneId,
            requestCode = occurrences.allocateRequestCode(id),
            label = label,
            sound = true,
            vibrate = true,
            soundUri = preferences.wakeAlarmSoundUri,
            state = OccurrenceState.PENDING,
            scheduleMode = null,
            createdAt = now,
            updatedAt = now,
            lastError = null,
        )
        arm(occurrence)
        return occurrences.get(id) ?: occurrence
    }

    private suspend fun arm(value: AlarmOccurrence) {
        // Replace the same PendingIntent even if the ledger says ARMED. Android may
        // have dropped it on reboot or when exact-alarm access was revoked.
        val pending = value.copy(
            state = OccurrenceState.PENDING, updatedAt = clock.now(), lastError = null,
            receivedAt = null, scheduledAt = null, scheduleMode = null,
        )
        occurrences.put(pending)
        val mode = try {
            scheduler.arm(pending)
        } catch (error: Exception) {
            occurrences.updateSchedule(value.occurrenceId, OccurrenceState.FAILED, null, error.message ?: error.javaClass.simpleName)
            return
        }
        occurrences.updateSchedule(value.occurrenceId, OccurrenceState.ARMED, mode, null)
    }

    suspend fun cancelDefinition(definitionId: String, keepOccurrenceId: String? = null) {
        occurrences.activeForDefinition(definitionId).filterNot { it.occurrenceId == keepOccurrenceId }.forEach { occurrence ->
            scheduler.cancel(occurrence)
            occurrences.updateState(occurrence.occurrenceId, OccurrenceState.CANCELED)
            presenter.cancelPresentation(occurrence)
        }
    }

    suspend fun recoverPresentations() {
        occurrences.all().filter {
            it.deliveryType != DeliveryType.ALARM && it.state == OccurrenceState.RECEIVED
        }.forEach { occurrence ->
            presenter.presentNotification(occurrence)
            occurrences.updateState(occurrence.occurrenceId, OccurrenceState.DELIVERED)
        }
        while (true) {
            val occurrence = occurrences.ringingQueue().firstOrNull() ?: return
            val receivedAt = occurrence.receivedAt ?: occurrence.triggerAt
            if (!clock.now().isBefore(receivedAt.plus(RingingService.MAX_RING_DURATION))) {
                timeout(occurrence.occurrenceId)
                continue
            }
            val retry = if (occurrence.state == OccurrenceState.FALLBACK_NOTIFIED) {
                occurrences.updateState(occurrence.occurrenceId, OccurrenceState.RECEIVED)
                occurrence.copy(state = OccurrenceState.RECEIVED)
            } else {
                occurrence
            }
            val presentation = presenter.startRinging(retry)
            if (presentation == AlarmPresentation.FALLBACK_NOTIFICATION) {
                occurrences.updateState(occurrence.occurrenceId, OccurrenceState.FALLBACK_NOTIFIED)
            }
            return
        }
    }

    companion object {
        private val DELIVERY_GRACE = Duration.ofMinutes(20)
        const val TEST_DEFINITION_ID = "test-alarm"
        fun create(context: Context): AlarmCoordinator {
            val app = context.applicationContext as CircadianoApplication
            val clock = AppClock(Instant::now)
            return AlarmCoordinator(
                preferences = AlarmPreferencesSource { app.container.preferences.preferences.first() },
                occurrences = app.container.occurrences,
                scheduler = AndroidAlarmScheduleGateway(context.applicationContext),
                presenter = AndroidOccurrencePresenter(context.applicationContext),
                planner = ReminderOccurrencePlanner(clock),
                clock = clock,
                wakeLabel = context.getString(R.string.alarm_wake_label),
                signals = AlarmSignalsSource { app.container.signals.recent.first() },
            )
        }
    }
}
