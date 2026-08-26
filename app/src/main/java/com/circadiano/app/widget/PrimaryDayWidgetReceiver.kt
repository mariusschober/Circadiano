package com.circadiano.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.util.Log
import android.widget.RemoteViews
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.R
import com.circadiano.app.ui.buildCircadianoState
import com.circadiano.app.ui.loadProtocolRules
import com.circadiano.core.location.TimezoneFallback
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Headless widget refresh: rebuild state from repositories and repaint everything. */
object PrimaryDayWidgetRefresher {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refresh(context: Context, widgetIds: IntArray? = null, forceForecast: Boolean = false) {
        val app = context.applicationContext as CircadianoApplication
        scope.launch {
            runCatching {
                val preferences = kotlinx.coroutines.withTimeoutOrNull(6000) {
                    app.container.preferences.preferences.first()
                } ?: return@runCatching Log.w(PrimaryDayWidgetReceiver.TAG, "preferences timeout")
                val location = preferences.savedLocation ?: TimezoneFallback.current()
                val signals = kotlinx.coroutines.withTimeoutOrNull(4000) {
                    app.container.signals.recent.first()
                } ?: emptyList()
                val weather = kotlinx.coroutines.withTimeoutOrNull(8000) {
                    app.container.weather.load(location, force = forceForecast).getOrNull()
                } ?: app.container.weather.load(location, force = false).getOrNull()
                val marine = kotlinx.coroutines.withTimeoutOrNull(8000) {
                    app.container.marine.load(location, force = forceForecast).getOrNull()
                } ?: app.container.marine.load(location, force = false).getOrNull()
                val state = buildCircadianoState(
                    container = app.container,
                    preferences = preferences,
                    signals = signals,
                    weather = weather,
                    marine = marine,
                    protocolRules = loadProtocolRules(app.container),
                    locationOverride = location,
                )
                CircadianoWidgetUpdater.updateAll(app, state, forcePng = forceForecast)
            }.onFailure { Log.w(PrimaryDayWidgetReceiver.TAG, "background widget refresh failed", it) }
        }
    }
}

class PrimaryDayWidgetReceiver : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        // Immediate cached paint — never show widget_loading after reboot/install
        runCatching { renderAll(context) }
        PrimaryDayWidgetRefresher.refresh(context, null, forceForecast = false)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        runCatching { renderAll(context) }
        PrimaryDayWidgetRefresher.refresh(context, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle?) {
        runCatching { renderAll(context) }
        PrimaryDayWidgetRefresher.refresh(context, intArrayOf(appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            // Paint cached snapshot instantly so tap feels alive, then rebuild
            runCatching { renderAll(context) }
            val id = intent.getIntExtra(EXTRA_WIDGET_ID, -1)
            PrimaryDayWidgetRefresher.refresh(
                context,
                if (id >= 0) intArrayOf(id) else null,
                forceForecast = true,
            )
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val TAG = "PrimaryDayWidget"
        const val ACTION_REFRESH = "com.circadiano.app.action.REFRESH_PRIMARY_WIDGET"
        const val EXTRA_WIDGET_ID = "widget_id"
        private const val STALE_MINUTES = 30L
        private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

        fun renderAll(context: Context) {
            val snapshot = WidgetStateStore.readBlocking(context)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PrimaryDayWidgetReceiver::class.java))
            ids.forEach { id ->
                runCatching { manager.updateAppWidget(id, buildViews(context, id, snapshot)) }
                    .onFailure { Log.w(TAG, "failed to render primary widget $id", it) }
            }
        }

        private fun buildViews(context: Context, widgetId: Int, snapshot: WidgetSnapshot): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_primary)
            val dark = isSystemDark(context)
            val primaryPath = if (dark) snapshot.primaryImageDarkPath else snapshot.primaryImagePath
            val fallbackPath = if (dark) snapshot.primaryImagePath else snapshot.primaryImageDarkPath
            val bitmap = primaryPath?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
                ?: fallbackPath?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.primary_image, bitmap)
                views.setViewVisibility(R.id.primary_image, android.view.View.VISIBLE)
                views.setViewVisibility(R.id.fallback_label, android.view.View.GONE)
            } else {
                views.setViewVisibility(R.id.primary_image, android.view.View.GONE)
                views.setViewVisibility(R.id.fallback_label, android.view.View.VISIBLE)
                views.setTextViewText(R.id.fallback_label, snapshot.nextTitle.ifBlank { "Tap to open Circadiano" })
            }
            val zoneId = runCatching { ZoneId.of(snapshot.timeZoneId ?: ZoneId.systemDefault().id) }
                .getOrElse { ZoneId.systemDefault() }.id
            runCatching { views.setString(R.id.clock, "setTimeZone", zoneId) }
                .onFailure { Log.w(TAG, "setTimeZone failed for $zoneId", it) }
            snapshot.lastUpdatedAtMillis?.let { ts ->
                runCatching {
                    val at = Instant.ofEpochMilli(ts).atZone(ZoneId.of(zoneId))
                    val stale = Duration.between(at, Instant.now()).toMinutes() > STALE_MINUTES
                    views.setTextViewText(R.id.updated_label, "${if (stale) "cached" else "updated"} ${at.format(timeFormat)}")
                }
            } ?: run { views.setTextViewText(R.id.updated_label, "") }
            views.setOnClickPendingIntent(R.id.primary_image, openApp(context, widgetId))
            views.setOnClickPendingIntent(R.id.fallback_label, openApp(context, widgetId))
            views.setOnClickPendingIntent(R.id.refresh_button, refreshPending(context, widgetId))
            return views
        }

        private fun openApp(context: Context, widgetId: Int): PendingIntent {
            val launch = WidgetIntents.launch(context)
            return PendingIntent.getActivity(
                context,
                7000 + widgetId,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun refreshPending(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, PrimaryDayWidgetReceiver::class.java)
                .setAction(ACTION_REFRESH)
                .putExtra(EXTRA_WIDGET_ID, widgetId)
            return PendingIntent.getBroadcast(
                context,
                8000 + widgetId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun isSystemDark(context: Context): Boolean =
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}