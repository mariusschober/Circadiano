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
        BackgroundWidgetWork.reconcile(context)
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
        BackgroundWidgetWork.reconcile(context)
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
        private const val STALE_MINUTES = 180L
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
            views.setImageViewBitmap(R.id.primary_image, bitmap)
            views.setContentDescription(R.id.primary_image, snapshot.dayDescription)
            views.setTextViewText(R.id.fallback_label, snapshot.nextTitle.ifBlank { context.getString(R.string.widget_tap_to_open) })
            views.setTextViewText(R.id.window_label, snapshot.nextWindowLine)
            views.setOnClickPendingIntent(R.id.fallback_label, PendingIntent.getActivity(
                context, 11000 + widgetId, WidgetIntents.launch(context, route = "day"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ))
            val aqi = snapshot.airQuality.takeIf { it.isNotBlank() }?.let { "EAQI $it" }
            val openMeteo = snapshot.provider == "Open-Meteo"
            val uvLabel = if (snapshot.provider == "MET Norway") "Clear-sky UV" else "UV"
            val conditions = if (snapshot.provider == "Offline") listOf(snapshot.phaseLine)
                else listOfNotNull(snapshot.temperature, "$uvLabel ${snapshot.uvCurrent}", aqi)
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
            val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val scale = context.resources.configuration.fontScale
            val tight = width in 1..299 || scale > 1.15f
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val textOnly = scale > 1.15f && height in 1..220 && snapshot.dayDescription.isNotBlank()
            views.setViewVisibility(R.id.primary_image, if (textOnly || bitmap == null) android.view.View.GONE else android.view.View.VISIBLE)
            views.setViewVisibility(R.id.solar_summary, if (textOnly) android.view.View.VISIBLE else android.view.View.GONE)
            views.setTextViewText(R.id.solar_summary, snapshot.dayDescription.replace(", ", "\n"))
            views.setViewVisibility(R.id.window_label, if (textOnly) android.view.View.GONE else android.view.View.VISIBLE)
            val summary = if (tight && openMeteo && aqi != null) {
                "${conditions.dropLast(1).joinToString(" · ")}\n$aqi"
            } else conditions.joinToString(" · ")
            views.setTextViewText(R.id.conditions, summary)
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
            val credit = if (openMeteo && aqi != null) "Open-Meteo · CAMS ENSEMBLE"
                else snapshot.provider.takeIf { it.isNotBlank() }
            val footer = listOfNotNull(credit, dataLabel ?: renderLabel).joinToString(if (textOnly) "\n" else " · ")
            views.setTextViewText(R.id.updated_label, footer)
            views.setOnClickPendingIntent(R.id.day_root, openApp(context, widgetId))
            views.setOnClickPendingIntent(R.id.refresh_button,
                if (openMeteo) refreshPending(context, widgetId) else openApp(context, widgetId))
            views.setContentDescription(R.id.refresh_button, context.getString(
                if (openMeteo) R.string.widget_refresh else R.string.widget_open_app))
            views.setViewVisibility(R.id.refresh_button, if (openMeteo) android.view.View.VISIBLE else android.view.View.GONE)
            views.setViewVisibility(R.id.conditions,
                if (snapshot.provider.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE)
            views.setOnClickPendingIntent(R.id.updated_label, openApp(context, widgetId))
            if (snapshot.provider == "Open-Meteo" || snapshot.provider == "MET Norway") {
                val url = if (openMeteo) "https://open-meteo.com/" else "https://www.met.no/en"
                val source = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                views.setOnClickPendingIntent(R.id.updated_label, PendingIntent.getActivity(
                    context, 9000 + widgetId, source, PendingIntent.FLAG_IMMUTABLE))
            }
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
        preferences.edit().putLong(KEY_LAST_REFRESH, now).apply()
        BackgroundWidgetWork.requestManual(context)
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
