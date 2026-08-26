package com.circadiano.app.data

import com.circadiano.core.model.SignalType
import com.circadiano.core.model.UserSignal
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SignalRepository(private val dao: SignalDao) {
    val recent: Flow<List<UserSignal>> = dao.observeSince(0L)
        .map { values ->
            val cutoff = Instant.now().minus(Duration.ofDays(30)).toEpochMilli()
            values.filter { it.recordedAtEpochMillis >= cutoff }.map { it.toModel() }
        }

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

    suspend fun prune() = dao.prune(Instant.now().minus(Duration.ofDays(30)).toEpochMilli())

    suspend fun deleteAll() = dao.deleteAll()

    private fun UserSignalEntity.toModel() = UserSignal(
        id = id,
        type = SignalType.valueOf(type),
        recordedAt = Instant.ofEpochMilli(recordedAtEpochMillis),
        numericValue = numericValue,
        textValue = textValue,
    )
}
