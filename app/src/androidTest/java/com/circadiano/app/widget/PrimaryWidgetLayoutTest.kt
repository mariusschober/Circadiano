package com.circadiano.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.circadiano.app.R
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regression guard for the launch crash: the primary widget's RemoteViews layout must inflate
 * through the same engine used by AppWidgetManager.updateAppWidget. A layout element RemoteViews
 * cannot inflate (e.g. theme-attribute backgrounds) throws here before any widget is bound.
 */
@RunWith(AndroidJUnit4::class)
class PrimaryWidgetLayoutTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun widgetPrimaryLayoutInflatesWithLiveClockActions() {
        val views = RemoteViews(context.packageName, R.layout.widget_primary)
        views.setString(R.id.clock, "setTimeZone", "UTC")
        views.setTextViewText(R.id.updated_label, "updated 13:00")
        views.apply(context, null)
    }

    @Test
    fun widgetPrimaryReceiverIsARegisteredProvider() {
        val info = AppWidgetManager.getInstance(context)
            .getInstalledProviders()
            .firstOrNull { it.provider == ComponentName(context, PrimaryDayWidgetReceiver::class.java) }
        checkNotNull(info) { "PrimaryDayWidgetReceiver not registered as app widget provider" }
    }
}
