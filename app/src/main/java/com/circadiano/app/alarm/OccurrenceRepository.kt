package com.circadiano.app.alarm

import com.circadiano.app.data.AlarmOccurrenceDao
import com.circadiano.app.data.AlarmOccurrenceEntity
import com.circadiano.core.model.DeliveryType
import java.time.Duration
import java.time.Instant

interface OccurrenceStore {
    suspend fun get(id: String): AlarmOccurrence?
    suspend fun activeParents(definitionId: String): List<AlarmOccurrence>
    suspend fun activeForDefinition(definitionId: String): List<AlarmOccurrence>
    suspend fun ringingQueue(): List<AlarmOccurrence>
    suspend fun armed(): List<AlarmOccurrence>
    suspend fun all(): List<AlarmOccurrence>
    suspend fun put(value: AlarmOccurrence)
    suspend fun allocateRequestCode(occurrenceId: String): Int
    suspend fun markReceived(id: String): Boolean
    suspend fun transition(id: String, from: OccurrenceState, to: OccurrenceState): Boolean
    suspend fun updateSchedule(id: String, state: OccurrenceState, mode: AlarmScheduleMode?, error: String?)
    suspend fun updateState(id: String, state: OccurrenceState)
    suspend fun prune()
    suspend fun deleteAll()
}

class RoomOccurrenceStore(
    private val dao: AlarmOccurrenceDao,
    private val now: () -> Instant = Instant::now,
) : OccurrenceStore {
    override suspend fun get(id: String): AlarmOccurrence? = dao.get(id)?.toModel()
    override suspend fun activeParents(definitionId: String) = dao.activeParents(definitionId).mapNotNull(AlarmOccurrenceEntity::toModel)
    override suspend fun activeForDefinition(definitionId: String) = dao.activeForDefinition(definitionId).mapNotNull(AlarmOccurrenceEntity::toModel)
    override suspend fun ringingQueue() = dao.ringingQueue().mapNotNull(AlarmOccurrenceEntity::toModel)
    override suspend fun armed() = dao.armed().mapNotNull(AlarmOccurrenceEntity::toModel)
    override suspend fun all() = dao.all().mapNotNull(AlarmOccurrenceEntity::toModel)
    override suspend fun put(value: AlarmOccurrence) = dao.put(value.toEntity())

    override suspend fun allocateRequestCode(occurrenceId: String): Int {
        var candidate = OccurrenceIdentity.requestCode(occurrenceId).coerceAtLeast(1)
        repeat(1024) {
            val existing = dao.getByRequestCode(candidate)
            if (existing == null || existing.occurrenceId == occurrenceId) return candidate
            candidate = if (candidate == Int.MAX_VALUE) 1 else candidate + 1
        }
        error("Unable to allocate a collision-free alarm request code")
    }

    override suspend fun markReceived(id: String): Boolean =
        dao.markReceived(id, now().toEpochMilli()) == 1

    override suspend fun transition(id: String, from: OccurrenceState, to: OccurrenceState): Boolean =
        dao.transition(id, from.name, to.name, now().toEpochMilli()) == 1

    override suspend fun updateSchedule(id: String, state: OccurrenceState, mode: AlarmScheduleMode?, error: String?) {
        val timestamp = now().toEpochMilli()
        dao.updateSchedule(
            id = id,
            state = state.name,
            scheduleMode = mode?.name,
            error = error,
            scheduledAt = timestamp.takeIf { state == OccurrenceState.ARMED },
            updatedAt = timestamp,
        )
    }

    override suspend fun updateState(id: String, state: OccurrenceState) {
        dao.updateState(id, state.name, now().toEpochMilli())
    }

    override suspend fun prune() = dao.pruneTerminal(now().minus(Duration.ofDays(14)).toEpochMilli())
    override suspend fun deleteAll() = dao.deleteAll()
}

private fun AlarmOccurrenceEntity.toModel(): AlarmOccurrence? {
    val parsedKind = OccurrenceKind.entries.firstOrNull { it.name == kind } ?: return null
    val parsedDelivery = DeliveryType.entries.firstOrNull { it.name == deliveryType } ?: return null
    val parsedState = OccurrenceState.entries.firstOrNull { it.name == state } ?: return null
    return AlarmOccurrence(
        occurrenceId = occurrenceId,
        definitionId = definitionId,
        parentOccurrenceId = parentOccurrenceId,
        kind = parsedKind,
        deliveryType = parsedDelivery,
        isWake = isWake,
        triggerAt = Instant.ofEpochMilli(triggerAtEpochMillis),
        scheduleZoneId = scheduleZoneId,
        requestCode = requestCode,
        label = label,
        sound = sound,
        vibrate = vibrate,
        soundUri = soundUri,
        state = parsedState,
        scheduleMode = scheduleMode?.let { raw -> AlarmScheduleMode.entries.firstOrNull { it.name == raw } },
        createdAt = Instant.ofEpochMilli(createdAtEpochMillis),
        updatedAt = Instant.ofEpochMilli(updatedAtEpochMillis),
        lastError = lastError,
        scheduledAt = scheduledAtEpochMillis?.let(Instant::ofEpochMilli),
        receivedAt = receivedAtEpochMillis?.let(Instant::ofEpochMilli),
    )
}

private fun AlarmOccurrence.toEntity() = AlarmOccurrenceEntity(
    occurrenceId = occurrenceId,
    definitionId = definitionId,
    parentOccurrenceId = parentOccurrenceId,
    kind = kind.name,
    deliveryType = deliveryType.name,
    isWake = isWake,
    triggerAtEpochMillis = triggerAt.toEpochMilli(),
    scheduleZoneId = scheduleZoneId,
    requestCode = requestCode,
    label = label,
    sound = sound,
    vibrate = vibrate,
    soundUri = soundUri,
    state = state.name,
    scheduleMode = scheduleMode?.name,
    createdAtEpochMillis = createdAt.toEpochMilli(),
    updatedAtEpochMillis = updatedAt.toEpochMilli(),
    lastError = lastError,
    scheduledAtEpochMillis = scheduledAt?.toEpochMilli(),
    receivedAtEpochMillis = receivedAt?.toEpochMilli(),
)
