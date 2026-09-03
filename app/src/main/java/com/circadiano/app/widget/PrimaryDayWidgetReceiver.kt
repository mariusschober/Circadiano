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
import com.circadiano.app.R
import com.circadiano.app.data.BackgroundWidgetWork
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PrimaryDayWidgetReceiver : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        BackgroundWidgetWork.setEnabled(context, true)
        renderAsync(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Provider broadcasts are externally reachable by platform design. They may repaint the
        // persisted snapshot, but only the non-exported refresh receiver or WorkManager may fetch.
        renderAsync(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle?,
    ) {
        if (AndroidWidgetInventory(context).installed().contains(CircadianoWidgetType.PRIMARY, appWidgetId)) {
            renderAsync(context)
        }
    }

    override fun onDisabled(context: Context) {
        BackgroundWidgetWork.setEnabled(context, AndroidWidgetInventory(context).installed().any)
    }

    private fun renderAsync(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Serialize externally initiated provider repaints with refresh and purge so an
                // already-started callback cannot restore a stale pre-purge snapshot afterward.
                WidgetRefreshLock.run { renderAll(context.applicationContext) }
            } catch (error: Exception) {
                Log.w(TAG, "Provider repaint failed", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val TAG = "PrimaryDayWidget"
        private const val STALE_MINUTES = 30L
        private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

        suspend fun renderAll(context: Context) {
            val snapshot = WidgetStateStore.read(context)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PrimaryDayWidgetReceiver::class.java))
            val errors = mutableListOf<Exception>()
            val bitmap = loadPrimaryBitmap(context, snapshot)
            try {
                ids.forEach { id ->
                    try {
                        manager.updateAppWidget(id, buildViews(context, id, snapshot, bitmap))
                    } catch (error: Exception) {
                        errors += error
                        Log.w(TAG, "failed to render primary widget $id", error)
                    }
                }
            } finally {
                bitmap?.recycle()
            }
            if (errors.isNotEmpty()) throw WidgetRefreshException(errors)
        }

        private fun loadPrimaryBitmap(context: Context, snapshot: WidgetSnapshot): android.graphics.Bitmap? {
            val dark = isSystemDark(context)
            val primaryPath = if (dark) snapshot.primaryImageDarkPath else snapshot.primaryImagePath
            val fallbackPath = if (dark) snapshot.primaryImagePath else snapshot.primaryImageDarkPath
            return primaryPath?.takeIf { File(it).exists() }?.let(BitmapFactory::decodeFile)
                ?: fallbackPath?.takeIf { File(it).exists() }?.let(BitmapFactory::decodeFile)
        }

        private fun buildViews(
            context: Context,
            widgetId: Int,
            snapshot: WidgetSnapshot,
            bitmap: android.graphics.Bitmap?,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_primary)
            if (bitmap != null) {
                views.setImageViewBitmap(R.id.primary_image, bitmap)
                views.setViewVisibility(R.id.primary_image, android.view.View.VISIBLE)
                views.setViewVisibility(R.id.fallback_label, android.view.View.GONE)
            } else {
                views.setViewVisibility(R.id.primary_image, android.view.View.GONE)
                views.setViewVisibility(R.id.fallback_label, android.view.View.VISIBLE)
                views.setTextViewText(R.id.fallback_label, snapshot.nextTitle.ifBlank { context.getString(R.string.widget_tap_to_open) })
            }
            val zone = runCatching { ZoneId.of(snapshot.timeZoneId ?: ZoneId.systemDefault().id) }
                .getOrElse { ZoneId.systemDefault() }
            views.setString(R.id.clock, "setTimeZone", zone.id)
            val now = Instant.now()
            val dataLabel = snapshot.dataFetchedAtMillis?.let { raw ->
                val at = Instant.ofEpochMilli(raw).atZone(zone)
                val stale = Duration.between(at.toInstant(), now).toMinutes() > STALE_MINUTES
                "${if (stale) context.getString(R.string.widget_cached) else context.getString(R.string.widget_data)} ${at.format(timeFormat)}"
            }
            val renderLabel = snapshot.renderedAtMillis?.let { raw ->
                val at = Instant.ofEpochMilli(raw).atZone(zone)
                "${context.getString(R.string.widget_rendered)} ${at.format(timeFormat)}"
            }
            views.setTextViewText(R.id.updated_label, listOfNotNull(dataLabel, renderLabel).joinToString(" · "))
            views.setOnClickPendingIntent(R.id.primary_image, openApp(context, widgetId))
            views.setOnClickPendingIntent(R.id.fallback_label, openApp(context, widgetId))
            views.setOnClickPendingIntent(R.id.refresh_button, refreshPending(context, widgetId))
            return views
        }

        private fun openApp(context: Context, widgetId: Int): PendingIntent = PendingIntent.getActivity(
            context,
            7000 + widgetId,
            WidgetIntents.launch(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun refreshPending(context: Context, widgetId: Int): PendingIntent = PendingIntent.getBroadcast(
            context,
            8000 + widgetId,
            Intent(context, WidgetRefreshReceiver::class.java).apply {
                action = WidgetRefreshReceiver.ACTION_REFRESH
                data = android.net.Uri.parse("circadiano://widget-refresh/$widgetId")
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun isSystemDark(context: Context): Boolean =
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}

/** Non-exported, ID-validated and throttled target for the custom manual-refresh action. */
class WidgetRefreshReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) return
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val inventory = AndroidWidgetInventory(context).installed()
        val valid = inventory.contains(CircadianoWidgetType.PRIMARY, id)
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!ManualWidgetRefreshPolicy.accept(valid, now, preferences.getLong(KEY_LAST_REFRESH, 0L))) return
        preferences.edit().putLong(KEY_LAST_REFRESH, now).commit()
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetRefreshCoordinator(context.applicationContext).refresh(forceNetwork = true)
            } catch (error: Exception) {
                Log.w(PrimaryDayWidgetReceiver.TAG, "Manual widget refresh failed", error)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.circadiano.app.action.REFRESH_PRIMARY_WIDGET"
        private const val PREFS = "circadiano_widget_refresh"
        private const val KEY_LAST_REFRESH = "last_refresh"
    }
}

internal object ManualWidgetRefreshPolicy {
    const val THROTTLE_MILLIS = 30_000L
    fun accept(validWidgetId: Boolean, nowMillis: Long, lastMillis: Long): Boolean =
        validWidgetId && (lastMillis <= 0L || nowMillis < lastMillis || nowMillis - lastMillis >= THROTTLE_MILLIS)
}
