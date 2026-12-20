package com.circadiano.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.ui.buildCircadianoState
import com.circadiano.app.ui.loadProtocolRules
import com.circadiano.core.location.TimezoneFallback
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

enum class CircadianoWidgetType { NEXT, UV, RHYTHM, COAST, SIGNAL, PRIMARY }

data class InstalledWidgets(val ids: Map<CircadianoWidgetType, IntArray>) {
    val any: Boolean get() = ids.values.any { it.isNotEmpty() }
    val needsPeriodicUpdate: Boolean get() = ids.any { (type, ids) ->
        type != CircadianoWidgetType.SIGNAL && ids.isNotEmpty()
    }
    val needsNetwork: Boolean get() = needsWeather || needsMarine
    val needsWeather: Boolean get() = has(CircadianoWidgetType.NEXT) || has(CircadianoWidgetType.UV) || has(CircadianoWidgetType.PRIMARY)
    val needsMarine: Boolean get() = has(CircadianoWidgetType.COAST)
    val needsRhythmBitmap: Boolean get() = has(CircadianoWidgetType.RHYTHM)
    val needsCoastBitmap: Boolean get() = has(CircadianoWidgetType.COAST)
    val needsPrimaryBitmap: Boolean get() = has(CircadianoWidgetType.PRIMARY)
    fun has(type: CircadianoWidgetType): Boolean = ids[type]?.isNotEmpty() == true
    fun contains(type: CircadianoWidgetType, id: Int): Boolean = ids[type]?.contains(id) == true
}

fun interface WidgetInventory {
    fun installed(): InstalledWidgets
}

class AndroidWidgetInventory(private val context: Context) : WidgetInventory {
    override fun installed(): InstalledWidgets {
        val manager = AppWidgetManager.getInstance(context)
        fun ids(receiver: Class<*>): IntArray = manager.getAppWidgetIds(ComponentName(context, receiver))
        return InstalledWidgets(
            mapOf(
                CircadianoWidgetType.NEXT to ids(NextActionWidgetReceiver::class.java),
                CircadianoWidgetType.UV to ids(UvIndexWidgetReceiver::class.java),
                CircadianoWidgetType.RHYTHM to ids(RhythmWidgetReceiver::class.java),
                CircadianoWidgetType.COAST to ids(CoastWidgetReceiver::class.java),
                CircadianoWidgetType.SIGNAL to ids(SignalWidgetReceiver::class.java),
                CircadianoWidgetType.PRIMARY to ids(PrimaryDayWidgetReceiver::class.java),
            ),
        )
    }
}

enum class WidgetRefreshResult { NO_WIDGETS, UPDATED, FAILED }

/** One awaited, coalesced path for provider callbacks, workers and foreground-triggered redraws. */
class WidgetRefreshCoordinator(
    private val context: Context,
    private val inventory: WidgetInventory = AndroidWidgetInventory(context),
) {
    suspend fun refresh(
        forceNetwork: Boolean = false,
        allowNetwork: Boolean = true,
    ): WidgetRefreshResult = WidgetRefreshLock.run {
        require(!forceNetwork || allowNetwork) { "A forced widget refresh requires network access" }
        val installed = inventory.installed()
        if (!installed.needsPeriodicUpdate) {
            return@run WidgetRefreshResult.NO_WIDGETS
        }
        val app = context.applicationContext as CircadianoApplication
        try {
            val preferences = app.container.preferences.preferences.first()
            val provider = preferences.forecastProvider
            val online = allowNetwork && provider.allowsBackgroundNetwork
            val location = preferences.savedLocation ?: TimezoneFallback.current()
            val signals = app.container.signals.recent.first()
            val results = coroutineScope {
                val weather = if (installed.needsWeather) async {
                    withTimeoutOrNull(NETWORK_BUDGET_MILLIS) {
                        if (online) app.container.weather.load(location, forceNetwork, provider).getOrNull()
                        else app.container.weather.loadCached(location, provider)
                    }
                } else null
                val marine = if (installed.needsMarine && provider.allowsMarine) async {
                    withTimeoutOrNull(NETWORK_BUDGET_MILLIS) {
                        if (online) app.container.marine.load(location, forceNetwork).getOrNull()
                        else app.container.marine.loadCached(location)
                    }
                } else null
                weather?.await() to marine?.await()
            }
            val state = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                buildCircadianoState(
                    container = app.container,
                    preferences = preferences,
                    signals = signals,
                    weather = results.first,
                    marine = results.second,
                    protocolRules = loadProtocolRules(app.container),
                    locationOverride = location,
                )
            }
            if (app.container.preferences.preferences.first().forecastProvider != provider) {
                return@run WidgetRefreshResult.NO_WIDGETS
            }
            CircadianoWidgetUpdater.updateInstalled(context, state, installed, forcePng = forceNetwork)
            WidgetRefreshResult.UPDATED
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            WidgetRefreshResult.FAILED
        }
    }

    companion object {
        private const val NETWORK_BUDGET_MILLIS = 12_000L
    }
}

/** Shared with personal-data purge so a canceled worker cannot repopulate cleared derived data. */
internal object WidgetRefreshLock {
    private val mutex = Mutex()
    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock { block() }
}
