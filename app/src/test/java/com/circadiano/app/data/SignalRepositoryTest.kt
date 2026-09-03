package com.circadiano.app.data

import com.circadiano.core.model.SignalType
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SignalRepositoryTest {
    private val now = Instant.parse("2026-09-03T12:00:00Z")

    @Test
    fun `startup prune physically removes expired rows without an insertion`() = runBlocking {
        val dao = FakeSignalDao(
            listOf(
                entity(1, "MOOD", now.minus(Duration.ofDays(31))),
                entity(2, "ENERGY", now.minus(Duration.ofDays(3))),
            ),
        )
        val repository = SignalRepository(dao) { now }

        repository.prune()

        assertEquals(listOf(2L), dao.rows.value.map { it.id })
        assertEquals(listOf(2L), repository.recent.first().map { it.id })
    }

    @Test
    fun `unknown historical signal type is tolerated`() = runBlocking {
        val dao = FakeSignalDao(listOf(entity(7, "RENAMED_IN_FUTURE", now.minusSeconds(60))))
        val repository = SignalRepository(dao) { now }

        assertEquals(SignalType.UNKNOWN, repository.recent.first().single().type)
    }

    private fun entity(id: Long, type: String, at: Instant) = UserSignalEntity(id, type, at.toEpochMilli(), null, null)
}

private class FakeSignalDao(initial: List<UserSignalEntity>) : SignalDao {
    val rows = MutableStateFlow(initial)
    override fun observeSince(since: Long): Flow<List<UserSignalEntity>> = rows.map { values ->
        values.filter { it.recordedAtEpochMillis >= since }.sortedBy { it.recordedAtEpochMillis }
    }

    override suspend fun insert(signal: UserSignalEntity): Long {
        val id = signal.id.takeIf { it != 0L } ?: ((rows.value.maxOfOrNull { it.id } ?: 0L) + 1L)
        rows.value = rows.value + signal.copy(id = id)
        return id
    }

    override suspend fun prune(before: Long) {
        rows.value = rows.value.filter { it.recordedAtEpochMillis >= before }
    }

    override suspend fun deleteAll() {
        rows.value = emptyList()
    }

    override suspend fun count(): Int = rows.value.size
}
