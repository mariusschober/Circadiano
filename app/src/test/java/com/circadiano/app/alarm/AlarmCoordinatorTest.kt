package com.circadiano.app.alarm

import com.circadiano.app.data.AppPreferences
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.rhythm.SleepScheduleMode
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmCoordinatorTest {
    private val location = LocationSnapshot(
        latitude = 52.52,
        longitude = 13.405,
        timeZoneId = "Europe/Berlin",
        source = LocationSource.SAVED_PLACE,
        displayName = "Berlin",
        capturedAt = Instant.EPOCH,
    )

    @Test
    fun `received parent persists and arms next parent before presentation`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val current = fixture.store.armed().single()
        fixture.events.clear()
        fixture.clock.value = current.triggerAt

        assertEquals(ReceiveResult.PRESENTED, fixture.coordinator.receive(current.occurrenceId))

        val next = fixture.store.activeParents(current.definitionId).single()
        assertTrue(next.triggerAt.isAfter(current.triggerAt))
        assertEquals(OccurrenceState.ARMED, next.state)
        assertTrue(fixture.events.indexOf("arm:${next.occurrenceId}") < fixture.events.indexOf("ring:${current.occurrenceId}"))
        assertEquals(current.triggerAt, fixture.store.get(current.occurrenceId)?.receivedAt)
    }

    @Test
    fun `notification reminder recurs without activity or dismissal`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.NOTIFICATION)
        fixture.coordinator.reconcileAll()
        val current = fixture.store.armed().single()
        fixture.clock.value = current.triggerAt

        fixture.coordinator.receive(current.occurrenceId)

        assertEquals(1, fixture.presenter.notifications.size)
        assertEquals(OccurrenceState.DELIVERED, fixture.store.get(current.occurrenceId)?.state)
        assertEquals(1, fixture.store.activeParents(current.definitionId).size)
    }

    @Test
    fun `duplicate receiver delivery is idempotent`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val current = fixture.store.armed().single()
        fixture.clock.value = current.triggerAt

        assertEquals(ReceiveResult.PRESENTED, fixture.coordinator.receive(current.occurrenceId))
        assertEquals(ReceiveResult.DUPLICATE, fixture.coordinator.receive(current.occurrenceId))

        assertEquals(1, fixture.presenter.ringing.size)
        assertEquals(1, fixture.store.activeParents(current.definitionId).size)
    }

    @Test
    fun `ordinary reminder snooze is structured stable and never becomes wake`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val parent = fixture.store.armed().single()
        fixture.clock.value = parent.triggerAt
        fixture.coordinator.receive(parent.occurrenceId)

        val first = fixture.coordinator.snooze(parent.occurrenceId, Duration.ofMinutes(10))!!
        fixture.clock.value = fixture.clock.value.plusSeconds(30)
        val repeated = fixture.coordinator.snooze(first.occurrenceId, Duration.ofMinutes(15))!!

        assertEquals(OccurrenceKind.SNOOZE, repeated.kind)
        assertEquals(parent.occurrenceId, repeated.parentOccurrenceId)
        assertEquals(first.occurrenceId, repeated.occurrenceId)
        assertFalse(repeated.isWake)
        assertFalse(repeated.occurrenceId.contains("snooze-snooze"))
    }

    @Test
    fun `wake snooze preserves the already armed next parent`() = runBlocking {
        val now = MutableClock(Instant.parse("2026-01-15T01:00:00Z"))
        val store = FakeOccurrenceStore()
        val gateway = FakeScheduleGateway(mutableListOf())
        val presenter = FakePresenter(mutableListOf())
        val preferences = AppPreferences(
            savedLocation = location,
            wakeAlarmEnabled = true,
            sleepScheduleMode = SleepScheduleMode.FIXED_BEDTIME,
            fixedBedMinuteOfDay = 22 * 60,
            preferredSleepHours = 8.0,
        )
        val coordinator = coordinator(now, store, gateway, presenter, preferences)
        coordinator.reconcileAll()
        val current = store.armed().single()
        now.value = current.triggerAt
        coordinator.receive(current.occurrenceId)
        val tomorrow = store.activeParents(ReminderScheduler.WAKE_ALARM_ID).single()

        val child = coordinator.snooze(current.occurrenceId, Duration.ofMinutes(10))!!

        assertTrue(child.isWake)
        assertEquals(current.occurrenceId, child.parentOccurrenceId)
        assertEquals(tomorrow.occurrenceId, store.activeParents(ReminderScheduler.WAKE_ALARM_ID).single().occurrenceId)
    }

    @Test
    fun `occurrence date identity uses saved schedule zone`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val occurrence = fixture.store.armed().single()

        assertEquals("Europe/Berlin", occurrence.scheduleZoneId)
        assertEquals(11, occurrence.triggerAt.atZone(java.time.ZoneId.of(occurrence.scheduleZoneId)).hour)
    }

    @Test
    fun `collision resistant request code is persisted and reused`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val first = fixture.store.armed().single()
        fixture.coordinator.reconcileAll()
        val second = fixture.store.armed().single()

        assertNotEquals(first.occurrenceId.hashCode(), first.requestCode)
        assertEquals(first.requestCode, second.requestCode)
    }

    @Test
    fun `exact access denial is truthful approximate delivery`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val capabilities = AlarmCapabilityState(notificationsGranted = true, exactAlarmGranted = false, fullScreenGranted = true)
        val gateway = FakeScheduleGateway(mutableListOf(), capabilities)
        val preferences = AppPreferences(savedLocation = location, wakeAlarmEnabled = true)
        coordinator(clock, store, gateway, FakePresenter(mutableListOf()), preferences).reconcileAll()
        val status = AlarmStatusReader(
            store,
            gateway,
            ReminderOccurrencePlanner(clock),
            "Wake alarm",
        ).read(preferences)

        assertEquals(AlarmReadiness.DEGRADED, status.readiness)
        assertEquals(AlarmActionRequired.ALLOW_EXACT_ALARMS, status.actionRequired)
        assertEquals(AlarmScheduleMode.APPROXIMATE, store.armed().single().scheduleMode)
    }

    @Test
    fun `reconciliation re-arms after exact access is revoked`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val gateway = FakeScheduleGateway(mutableListOf(), AlarmCapabilityState(true, true, true))
        val preferences = AppPreferences(savedLocation = location, wakeAlarmEnabled = true)
        val coordinator = coordinator(clock, store, gateway, FakePresenter(mutableListOf()), preferences)
        coordinator.reconcileAll()
        assertEquals(AlarmScheduleMode.EXACT, store.armed().single().scheduleMode)

        gateway.capabilityState = AlarmCapabilityState(true, false, true)
        coordinator.reconcileAll()

        assertEquals(AlarmScheduleMode.APPROXIMATE, store.armed().single().scheduleMode)
        assertEquals(2, gateway.armCalls)
    }

    @Test
    fun `boot style reconciliation re-arms a persisted armed occurrence`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        fixture.coordinator.reconcileAll()

        assertEquals(2, fixture.gateway.armCalls)
        assertEquals(1, fixture.store.armed().size)
    }

    @Test
    fun `foreground service rejection is persisted as actionable fallback without losing recurrence`() = runBlocking {
        val fixture = fixture(
            deliveryType = DeliveryType.ALARM,
            presentation = AlarmPresentation.FALLBACK_NOTIFICATION,
        )
        fixture.coordinator.reconcileAll()
        val current = fixture.store.armed().single()
        fixture.clock.value = current.triggerAt

        assertEquals(ReceiveResult.PRESENTED, fixture.coordinator.receive(current.occurrenceId))

        assertEquals(OccurrenceState.FALLBACK_NOTIFIED, fixture.store.get(current.occurrenceId)?.state)
        assertEquals(current.occurrenceId, fixture.store.ringingQueue().single().occurrenceId)
        assertEquals(OccurrenceState.ARMED, fixture.store.activeParents(current.definitionId).single().state)
    }

    @Test
    fun `new alarm deterministically replaces an older fallback presentation`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val events = mutableListOf<String>()
        val presenter = FakePresenter(events)
        val coordinator = coordinator(
            clock,
            store,
            FakeScheduleGateway(events),
            presenter,
            AppPreferences(savedLocation = location),
        )
        fun child(id: String, state: OccurrenceState) = AlarmOccurrence(
            id, "parent", "parent", OccurrenceKind.SNOOZE, DeliveryType.ALARM, false, clock.value,
            location.timeZoneId, OccurrenceIdentity.requestCode(id), id, true, true, null,
            state, AlarmScheduleMode.EXACT, clock.value, clock.value, null, receivedAt = clock.value,
        )
        store.put(child("old", OccurrenceState.FALLBACK_NOTIFIED))
        store.put(child("new", OccurrenceState.ARMED))

        assertEquals(ReceiveResult.PRESENTED, coordinator.receive("new"))

        assertEquals(OccurrenceState.TIMED_OUT, store.get("old")?.state)
        assertEquals(listOf("new"), presenter.ringing.map { it.occurrenceId })
    }

    @Test
    fun `missing presentation capabilities require attention rather than On`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        suspend fun status(capabilities: AlarmCapabilityState): AlarmStatus {
            val store = FakeOccurrenceStore()
            val gateway = FakeScheduleGateway(mutableListOf(), capabilities)
            val preferences = AppPreferences(savedLocation = location, wakeAlarmEnabled = true)
            coordinator(clock, store, gateway, FakePresenter(mutableListOf()), preferences).reconcileAll()
            return AlarmStatusReader(store, gateway, ReminderOccurrencePlanner(clock), "Wake alarm").read(preferences)
        }

        assertEquals(AlarmActionRequired.ENABLE_NOTIFICATIONS, status(AlarmCapabilityState(false, true, true)).actionRequired)
        assertEquals(AlarmActionRequired.ALLOW_FULL_SCREEN, status(AlarmCapabilityState(true, true, false)).actionRequired)
    }

    @Test
    fun `enabled intent without an actually armed occurrence needs attention`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val gateway = FakeScheduleGateway(mutableListOf(), AlarmCapabilityState(true, true, true))
        val preferences = AppPreferences(savedLocation = location, wakeAlarmEnabled = true)

        val status = AlarmStatusReader(
            store,
            gateway,
            ReminderOccurrencePlanner(clock),
            "Wake alarm",
        ).read(preferences)

        assertEquals(AlarmReadiness.NEEDS_ATTENTION, status.readiness)
        assertEquals(AlarmActionRequired.ARM_OCCURRENCE, status.actionRequired)
        assertEquals(null, status.armedOccurrence)
    }

    @Test
    fun `fixed bedtime alarm status and armed occurrence share the coming wake resolver`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-07-19T00:00:00Z")) // 02:00 in Berlin
        val store = FakeOccurrenceStore()
        val gateway = FakeScheduleGateway(mutableListOf(), AlarmCapabilityState(true, true, true))
        val preferences = AppPreferences(
            savedLocation = location,
            wakeAlarmEnabled = true,
            sleepScheduleMode = SleepScheduleMode.FIXED_BEDTIME,
            fixedBedMinuteOfDay = 22 * 60,
            preferredSleepHours = 7.5,
        )
        val coordinator = coordinator(clock, store, gateway, FakePresenter(mutableListOf()), preferences)

        coordinator.reconcileAll()
        val status = AlarmStatusReader(
            store,
            gateway,
            ReminderOccurrencePlanner(clock),
            "Wake alarm",
        ).read(preferences)

        assertEquals(status.calculatedNext, status.armedOccurrence?.triggerAt)
        val localWake = status.armedOccurrence!!.triggerAt.atZone(java.time.ZoneId.of(location.timeZoneId))
        assertEquals(java.time.LocalDate.of(2026, 7, 19), localWake.toLocalDate())
        assertEquals(java.time.LocalTime.of(5, 30), localWake.toLocalTime())
    }

    @Test
    fun `older scheduling failure does not override a newer armed success`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val gateway = FakeScheduleGateway(mutableListOf(), AlarmCapabilityState(true, true, true))
        val preferences = AppPreferences(savedLocation = location, wakeAlarmEnabled = true)
        val old = clock.value.minusSeconds(3_600)
        val future = clock.value.plusSeconds(3_600)
        store.put(
            AlarmOccurrence(
                "old-failure", ReminderScheduler.WAKE_ALARM_ID, null, OccurrenceKind.PARENT,
                DeliveryType.ALARM, true, future.minusSeconds(60), location.timeZoneId, 91,
                "Wake alarm", true, true, null, OccurrenceState.FAILED, null, old, old,
                "old failure",
            ),
        )
        store.put(
            AlarmOccurrence(
                "new-success", ReminderScheduler.WAKE_ALARM_ID, null, OccurrenceKind.PARENT,
                DeliveryType.ALARM, true, future, location.timeZoneId, 92,
                "Wake alarm", true, true, null, OccurrenceState.ARMED, AlarmScheduleMode.EXACT,
                clock.value, clock.value, null, scheduledAt = clock.value,
            ),
        )

        val status = AlarmStatusReader(store, gateway, ReminderOccurrencePlanner(clock), "Wake alarm").read(preferences)

        assertEquals(AlarmReadiness.READY, status.readiness)
        assertEquals(null, status.lastSchedulingError)
    }

    @Test
    fun `overlapping alarms are ordered deterministically`() = runBlocking {
        val store = FakeOccurrenceStore()
        val at = Instant.parse("2026-01-15T08:00:00Z")
        fun occurrence(id: String) = AlarmOccurrence(
            id, id, null, OccurrenceKind.PARENT, DeliveryType.ALARM, false, at, "UTC",
            OccurrenceIdentity.requestCode(id), id, true, true, null, OccurrenceState.RECEIVED,
            AlarmScheduleMode.EXACT, at, at, null,
        )
        store.put(occurrence("b"))
        store.put(occurrence("a"))

        assertEquals(listOf("a", "b"), store.ringingQueue().map { it.occurrenceId })
    }

    @Test
    fun `overlapping received alarms use one presenter and queue the rest`() = runBlocking {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val events = mutableListOf<String>()
        val presenter = FakePresenter(events)
        val coordinator = coordinator(
            clock,
            store,
            FakeScheduleGateway(events),
            presenter,
            AppPreferences(savedLocation = location),
        )
        fun child(id: String, trigger: Instant) = AlarmOccurrence(
            id, "parent", "parent", OccurrenceKind.SNOOZE, DeliveryType.ALARM, false, trigger,
            location.timeZoneId, OccurrenceIdentity.requestCode(id), id, true, true, null,
            OccurrenceState.ARMED, AlarmScheduleMode.EXACT, clock.value, clock.value, null,
        )
        store.put(child("first", clock.value))
        store.put(child("second", clock.value.plusSeconds(1)))

        assertEquals(ReceiveResult.PRESENTED, coordinator.receive("first"))
        assertEquals(ReceiveResult.QUEUED, coordinator.receive("second"))

        assertEquals(listOf("first"), presenter.ringing.map { it.occurrenceId })
        assertEquals(listOf("first", "second"), store.ringingQueue().map { it.occurrenceId })
    }

    @Test
    fun `received and ringing alarms recover after process recreation`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val occurrence = fixture.store.armed().single()

        fixture.store.updateState(occurrence.occurrenceId, OccurrenceState.RECEIVED)
        fixture.coordinator.recoverPresentations()
        fixture.store.updateState(occurrence.occurrenceId, OccurrenceState.RINGING)
        fixture.coordinator.recoverPresentations()

        assertEquals(listOf(occurrence.occurrenceId, occurrence.occurrenceId), fixture.presenter.ringing.map { it.occurrenceId })
    }

    @Test
    fun `presentation recovery times out an alarm against its original receive time`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val occurrence = fixture.store.armed().single()
        fixture.clock.value = occurrence.triggerAt
        fixture.coordinator.receive(occurrence.occurrenceId)
        fixture.presenter.ringing.clear()
        fixture.clock.value = occurrence.triggerAt.plus(RingingService.MAX_RING_DURATION).plusSeconds(1)

        fixture.coordinator.recoverPresentations()

        assertEquals(OccurrenceState.TIMED_OUT, fixture.store.get(occurrence.occurrenceId)?.state)
        assertTrue(fixture.presenter.ringing.isEmpty())
    }

    @Test
    fun `ringing restart keeps the original fail safe deadline`() {
        val received = Instant.parse("2026-01-15T08:00:00Z")
        assertEquals(
            Duration.ofMinutes(3),
            remainingRingDuration(received, received.plus(Duration.ofMinutes(17)), Duration.ofMinutes(20)),
        )
        assertEquals(
            Duration.ZERO,
            remainingRingDuration(received, received.plus(Duration.ofMinutes(21)), Duration.ofMinutes(20)),
        )
    }

    @Test
    fun `canceled occurrence does not advance next valid parent`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        val canceledAt = Instant.parse("2026-01-16T10:00:00Z")
        val canceledId = OccurrenceIdentity.parent("ordinary", canceledAt, location.timeZoneId)
        fixture.store.put(
            AlarmOccurrence(
                canceledId, "ordinary", null, OccurrenceKind.PARENT, DeliveryType.ALARM, false,
                canceledAt, location.timeZoneId, OccurrenceIdentity.requestCode(canceledId), "Canceled",
                true, true, null, OccurrenceState.CANCELED, AlarmScheduleMode.EXACT,
                fixture.clock.now(), fixture.clock.now(), null,
            ),
        )

        fixture.coordinator.reconcileAll()

        assertEquals(
            Instant.parse("2026-01-15T10:00:00Z"),
            fixture.store.armed().single().triggerAt,
        )
    }

    @Test
    fun `deleting a definition cancels its parent and snooze child`() = runBlocking {
        val fixture = fixture(deliveryType = DeliveryType.ALARM)
        fixture.coordinator.reconcileAll()
        val parent = fixture.store.armed().single()
        fixture.clock.value = parent.triggerAt
        fixture.coordinator.receive(parent.occurrenceId)
        val child = fixture.coordinator.snooze(parent.occurrenceId, Duration.ofMinutes(10))!!

        fixture.coordinator.cancelDefinition(parent.definitionId)

        assertTrue(fixture.store.activeForDefinition(parent.definitionId).isEmpty())
        assertFalse(fixture.gateway.scheduled.containsKey(child.occurrenceId))
        assertEquals(OccurrenceState.CANCELED, fixture.store.get(child.occurrenceId)?.state)
    }

    @Test
    fun `resume immediately before delivery and cold receiver startup preserve the due alarm`() = runBlocking {
        val f = fixture(DeliveryType.ALARM)
        f.coordinator.reconcileAll()
        val due = f.store.armed().single()
        for (offset in listOf(-44L, 2L)) {
            f.clock.value = due.triggerAt.plusSeconds(offset)
            f.coordinator.reconcileAll()
            assertEquals(due.occurrenceId, f.store.armed().single().occurrenceId)
        }
        assertEquals(ReceiveResult.PRESENTED, f.coordinator.receive(due.occurrenceId))
        assertTrue(f.store.armed().single().triggerAt > due.triggerAt)
        assertEquals(ReceiveResult.DUPLICATE, f.coordinator.receive(due.occurrenceId))
    }

    @Test
    fun `edits with the same trigger replace the delivery payload in place`() = runBlocking {
        val f = fixture(DeliveryType.NOTIFICATION)
        f.coordinator.reconcileAll()
        val old = f.store.armed().single()
        val updated = f.preferences.reminders.single().copy(
            label = "Updated", deliveryType = DeliveryType.ALARM, sound = true, vibrate = false, soundUri = "content://tone",
        )
        coordinator(f.clock, f.store, f.gateway, f.presenter, f.preferences.copy(reminders = listOf(updated))).reconcileAll()
        val new = f.store.armed().single()
        assertEquals(old.requestCode, new.requestCode)
        assertEquals(old.occurrenceId, new.occurrenceId)
        assertEquals("Updated", new.label)
        assertEquals(DeliveryType.ALARM, new.deliveryType)
        assertEquals("content://tone", new.soundUri)
        assertFalse(new.vibrate)
    }

    @Test
    fun `recovery restores test and snooze without resurrecting dismissed or stale alarms`() = runBlocking {
        val f = fixture(DeliveryType.ALARM)
        val test = f.coordinator.scheduleTestAlarm("Test")
        f.gateway.scheduled.clear()
        f.coordinator.reconcileAll()
        assertTrue(f.gateway.scheduled.containsKey(test.occurrenceId))
        f.clock.value = test.triggerAt
        assertEquals(ReceiveResult.PRESENTED, f.coordinator.receive(test.occurrenceId))
        val snoozed = f.coordinator.snooze(test.occurrenceId, Duration.ofMinutes(5))!!
        assertEquals(null, snoozed.receivedAt)
        f.gateway.scheduled.clear()
        f.coordinator.reconcileAll()
        assertTrue(f.gateway.scheduled.containsKey(snoozed.occurrenceId))
        assertFalse(f.gateway.scheduled.containsKey(test.occurrenceId))
        f.clock.value = snoozed.triggerAt.plusSeconds(1800)
        f.coordinator.reconcileAll()
        assertEquals(OccurrenceState.TIMED_OUT, f.store.get(snoozed.occurrenceId)?.state)
        assertFalse(f.gateway.scheduled.containsKey(snoozed.occurrenceId))
    }

    private fun fixture(
        deliveryType: DeliveryType,
        capabilities: AlarmCapabilityState = AlarmCapabilityState(true, true, true),
        presentation: AlarmPresentation = AlarmPresentation.SERVICE_REQUESTED,
    ): Fixture {
        val clock = MutableClock(Instant.parse("2026-01-15T08:00:00Z"))
        val store = FakeOccurrenceStore()
        val events = mutableListOf<String>()
        val gateway = FakeScheduleGateway(events, capabilities)
        val presenter = FakePresenter(events, presentation)
        val preferences = AppPreferences(
            savedLocation = location,
            reminders = listOf(
                RelativeReminder(
                    id = "ordinary",
                    label = "Stand outside",
                    anchor = ReminderAnchor.CUSTOM_TIME,
                    customMinuteOfDay = 11 * 60,
                    offsetMinutes = 0,
                    deliveryType = deliveryType,
                    enabled = true,
                ),
            ),
        )
        return Fixture(clock, store, presenter, gateway, preferences, events, coordinator(clock, store, gateway, presenter, preferences))
    }

    private fun coordinator(
        clock: MutableClock,
        store: FakeOccurrenceStore,
        gateway: FakeScheduleGateway,
        presenter: FakePresenter,
        preferences: AppPreferences,
    ) = AlarmCoordinator(
        preferences = AlarmPreferencesSource { preferences },
        occurrences = store,
        scheduler = gateway,
        presenter = presenter,
        planner = ReminderOccurrencePlanner(clock),
        clock = clock,
        wakeLabel = "Wake alarm",
    )

    private data class Fixture(
        val clock: MutableClock,
        val store: FakeOccurrenceStore,
        val presenter: FakePresenter,
        val gateway: FakeScheduleGateway,
        val preferences: AppPreferences,
        val events: MutableList<String>,
        val coordinator: AlarmCoordinator,
    )
}

private class MutableClock(var value: Instant) : AppClock {
    override fun now(): Instant = value
}

private class FakeScheduleGateway(
    private val events: MutableList<String>,
    var capabilityState: AlarmCapabilityState = AlarmCapabilityState(true, true, true),
) : AlarmScheduleGateway {
    val scheduled = linkedMapOf<String, AlarmOccurrence>()
    var armCalls = 0
    override fun capabilities() = capabilityState
    override fun arm(occurrence: AlarmOccurrence): AlarmScheduleMode {
        armCalls++
        events += "arm:${occurrence.occurrenceId}"
        scheduled[occurrence.occurrenceId] = occurrence
        return if (capabilityState.exactAlarmGranted) AlarmScheduleMode.EXACT else AlarmScheduleMode.APPROXIMATE
    }

    override fun cancel(occurrence: AlarmOccurrence) {
        scheduled.remove(occurrence.occurrenceId)
    }
}

private class FakePresenter(
    private val events: MutableList<String>,
    private val presentation: AlarmPresentation = AlarmPresentation.SERVICE_REQUESTED,
) : OccurrencePresenter {
    val notifications = mutableListOf<AlarmOccurrence>()
    val ringing = mutableListOf<AlarmOccurrence>()
    override suspend fun presentNotification(occurrence: AlarmOccurrence) {
        events += "notify:${occurrence.occurrenceId}"
        notifications += occurrence
    }

    override suspend fun startRinging(occurrence: AlarmOccurrence): AlarmPresentation {
        events += "ring:${occurrence.occurrenceId}"
        ringing += occurrence
        return presentation
    }

    override suspend fun cancelPresentation(occurrence: AlarmOccurrence) = Unit
}

private class FakeOccurrenceStore : OccurrenceStore {
    private val values = linkedMapOf<String, AlarmOccurrence>()
    override suspend fun get(id: String) = values[id]
    override suspend fun activeParents(definitionId: String) = values.values.filter {
        it.definitionId == definitionId && it.kind == OccurrenceKind.PARENT && it.state in setOf(OccurrenceState.PENDING, OccurrenceState.ARMED)
    }.sortedBy { it.triggerAt }
    override suspend fun activeForDefinition(definitionId: String) = values.values.filter {
        it.definitionId == definitionId && it.state in setOf(
            OccurrenceState.PENDING,
            OccurrenceState.ARMED,
            OccurrenceState.RECEIVED,
            OccurrenceState.RINGING,
            OccurrenceState.FALLBACK_NOTIFIED,
        )
    }.sortedBy { it.triggerAt }
    override suspend fun ringingQueue() = values.values.filter {
        it.deliveryType == DeliveryType.ALARM && it.state in setOf(
            OccurrenceState.RECEIVED,
            OccurrenceState.RINGING,
            OccurrenceState.FALLBACK_NOTIFIED,
        )
    }.sortedWith(compareBy(AlarmOccurrence::triggerAt, AlarmOccurrence::occurrenceId))
    override suspend fun armed() = values.values.filter { it.state in setOf(OccurrenceState.PENDING, OccurrenceState.ARMED) }
        .sortedBy { it.triggerAt }
    override suspend fun all() = values.values.toList()
    override suspend fun put(value: AlarmOccurrence) { values[value.occurrenceId] = value }
    override suspend fun allocateRequestCode(occurrenceId: String): Int {
        var code = OccurrenceIdentity.requestCode(occurrenceId).coerceAtLeast(1)
        while (values.values.any { it.requestCode == code && it.occurrenceId != occurrenceId }) code++
        return code
    }
    override suspend fun markReceived(id: String): Boolean {
        val value = values[id] ?: return false
        if (value.state !in setOf(OccurrenceState.PENDING, OccurrenceState.ARMED)) return false
        values[id] = value.copy(state = OccurrenceState.RECEIVED, receivedAt = value.triggerAt)
        return true
    }
    override suspend fun transition(id: String, from: OccurrenceState, to: OccurrenceState): Boolean {
        val value = values[id] ?: return false
        if (value.state != from) return false
        values[id] = value.copy(state = to)
        return true
    }
    override suspend fun updateSchedule(id: String, state: OccurrenceState, mode: AlarmScheduleMode?, error: String?) {
        val value = values.getValue(id)
        values[id] = value.copy(
            state = state,
            scheduleMode = mode,
            lastError = error,
            scheduledAt = value.triggerAt.takeIf { state == OccurrenceState.ARMED },
        )
    }
    override suspend fun updateState(id: String, state: OccurrenceState) {
        values[id] = values.getValue(id).copy(state = state)
    }
    override suspend fun prune() = Unit
    override suspend fun deleteAll() = values.clear()
}
