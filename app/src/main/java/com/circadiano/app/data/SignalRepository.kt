package com.circadiano.app.data

import com.circadiano.core.model.SignalType
import com.circadiano.core.model.UserSignal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SignalRepository(
    private val dao: SignalDao,
    private val now: () -> Instant = Instant::now,
) {
    private val cutoff = MutableStateFlow(retentionCutoff())
    val recent: Flow<List<UserSignal>> = cutoff
        .flatMapLatest(dao::observeSince)
        .map { values -> values.map { it.toModel() } }

    suspend fun add(type: SignalType, numericValue: Double? = null, textValue: String? = null, at: Instant = Instant.now()) {
        dao.insert(
            UserSignalEntity(
                type = type.name,
                recordedAtEpochMillis = at.toEpochMilli(),
                numericValue = numericValue,
                textValue = textValue,
            ),
        )
        prune()
    }

    suspend fun prune() {
        val value = retentionCutoff()
        dao.prune(value)
        cutoff.value = value
    }

    suspend fun deleteAll() = dao.deleteAll()
    suspend fun count(): Int = dao.count()

    private fun UserSignalEntity.toModel() = UserSignal(
        id = id,
        type = SignalType.entries.firstOrNull { it.name == type } ?: SignalType.UNKNOWN,
        recordedAt = Instant.ofEpochMilli(recordedAtEpochMillis),
        numericValue = numericValue,
        textValue = textValue,
    )

    private fun retentionCutoff(): Long = now().minus(Duration.ofDays(30)).toEpochMilli()
}
