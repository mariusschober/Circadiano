package com.circadiano.app.data

import java.io.InputStream
import java.text.Normalizer
import java.time.ZoneId
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Population-sorted GeoNames subset. Read only on explicit searches, never at startup. */
class OfflineCities(private val open: () -> InputStream) {
    suspend fun search(query: String): List<PlaceResult> {
        val native = query.trim().lowercase()
        if (native.length < 2) return emptyList()
        val key = Normalizer.normalize(native, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val exact = mutableListOf<PlaceResult>()
        val prefix = mutableListOf<PlaceResult>()
        val matches = mutableListOf<PlaceResult>()
        val context = currentCoroutineContext()
        open().bufferedReader().useLines { lines ->
            for (line in lines) {
                context.ensureActive()
                val ascii = line.substringBefore('\t')
                val name = line.substringAfter('\t').substringBefore('\t')
                val group = when {
                    ascii == key || name.equals(native, true) -> exact
                    ascii.startsWith(key) || name.startsWith(native, true) -> prefix
                    ascii.contains(key) || name.contains(native, true) -> matches
                    else -> continue
                }
                if (group.size >= 8) continue
                val fields = line.split('\t')
                if (fields.size != 6 || runCatching { ZoneId.of(fields[5]) }.isFailure) continue
                group += PlaceResult("$name, ${fields[2]}", fields[3].toDouble(), fields[4].toDouble(), fields[5])
                if (exact.size >= 8) break
            }
        }
        return (exact + prefix + matches).take(8)
    }
}
