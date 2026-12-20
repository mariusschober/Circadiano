package com.circadiano.app.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.circadiano.app.MainActivity
import com.circadiano.app.R
import com.circadiano.app.data.BackgroundWidgetWork
import java.io.File

private val Sand = Color(0xFFF5EEDC)
private val Night = Color(0xFF171817)
private val Moon = Color(0xFFF4EADB)
private val Violet = Color(0xFFE7D5FF)
private val Moss = Color(0xFFBFE9DA)
private val Scrim = Color(0xB80A0B0B)

object WidgetIntents {
    const val EXTRA_OPEN_SIGNAL = "open_signal_sheet"
    const val EXTRA_OPEN_ROUTE = "open_route"

    fun launch(context: Context, openSignal: Boolean = false, route: String? = null): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openSignal) putExtra(EXTRA_OPEN_SIGNAL, true)
            if (!openSignal) putExtra(EXTRA_OPEN_ROUTE, route ?: "today")
        }
}

private fun isSystemDark(context: Context): Boolean =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

private fun themePath(dark: String?, light: String?, isDark: Boolean): String? =
    if (isDark) dark ?: light else light ?: dark

class NextActionWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        val label = context.getString(R.string.widget_label_next)
        provideContent {
            val snapshot = remember(context) { WidgetStateStore.observe(context) }.collectAsState(initial).value
            HeroCard(
                context = context,
                label = label,
                title = snapshot.nextTitle,
                subtitle = snapshot.phaseLine,
                accent = Violet,
            )
        }
    }
}

class UvIndexWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        val fallback = context.getString(R.string.widget_forecast)
        provideContent {
            val snapshot = remember(context) { WidgetStateStore.observe(context) }.collectAsState(initial).value
            HeroCard(
                context = context,
                label = if (snapshot.provider == "MET Norway") "CLEAR-SKY UV" else context.getString(R.string.widget_label_uv_index),
                title = if (snapshot.provider == "Offline") "Offline" else snapshot.uvCurrent,
                subtitle = if (snapshot.provider == "Offline") null else snapshot.uvPeak.ifBlank { fallback },
                source = snapshot.provider,
                accent = Violet,
                largeTitle = true,
            )
        }
    }
}

class RhythmWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        val rhythmDescription = context.getString(R.string.widget_rhythm_content_description)
        val label = context.getString(R.string.widget_label_today_rhythm)
        val openApp = context.getString(R.string.widget_open_app)
        provideContent {
            val snapshot = remember(context) { WidgetStateStore.observe(context) }.collectAsState(initial).value
            val path = snapshot.rhythmImagePath
            val isDark = isSystemDark(LocalContext.current)
            val rhythmBmp = themePath(snapshot.rhythmImageDarkPath, path, isDark)
                ?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
            if (rhythmBmp != null) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ColorProvider(Sand, Night))
                        .clickable(actionStartActivity(WidgetIntents.launch(context))),
                ) {
                    Image(
                        provider = ImageProvider(rhythmBmp),
                        contentDescription = rhythmDescription,
                        modifier = GlanceModifier.fillMaxSize().padding(6.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
            } else {
                HeroCard(
                    context = context,
                    label = label,
                    title = snapshot.phaseLine,
                    subtitle = openApp,
                    accent = Moss,
                )
            }
        }
    }
}

class CoastWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        val coastDescription = context.getString(R.string.widget_coast_content_description)
        val label = context.getString(R.string.widget_label_coast)
        val nearSea = context.getString(R.string.widget_near_sea_only)
        val nearSeaDetail = context.getString(R.string.widget_near_sea_detail)
        provideContent {
            val snapshot = remember(context) { WidgetStateStore.observe(context) }.collectAsState(initial).value
            val path = snapshot.coastImagePath
            val isDark = isSystemDark(LocalContext.current)
            val coastBmp = if (snapshot.coastAvailable) {
                themePath(snapshot.coastImageDarkPath, path, isDark)
                    ?.takeIf { File(it).exists() }?.let { BitmapFactory.decodeFile(it) }
            } else {
                null
            }
            if (coastBmp != null) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ColorProvider(Sand, Night))
                        .clickable(actionStartActivity(WidgetIntents.launch(context, route = "coast"))),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Image(
                        provider = ImageProvider(coastBmp),
                        contentDescription = coastDescription,
                        modifier = GlanceModifier.fillMaxSize().padding(4.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Text(
                        "Open-Meteo",
                        style = TextStyle(color = ColorProvider(Color(0xFF435348), Moon), fontSize = 10.sp),
                        modifier = GlanceModifier.padding(4.dp).clickable(actionStartActivity(
                            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://open-meteo.com/en/docs/marine-weather-api")),
                        )),
                    )
                }
            } else {
                HeroCard(
                    context = context,
                    label = label,
                    title = if (snapshot.provider == "Open-Meteo") nearSea else "Coast uses Open-Meteo",
                    subtitle = if (snapshot.provider == "Open-Meteo") nearSeaDetail else "Choose a forecast source in Settings",
                    accent = Moss,
                    route = "coast",
                )
            }
        }
    }
}

class SignalWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val label = context.getString(R.string.widget_label_signal)
        val title = context.getString(R.string.widget_add_signal)
        val subtitle = context.getString(R.string.widget_log_signal_detail)
        provideContent {
            HeroCard(
                context = context,
                label = label,
                title = title,
                subtitle = subtitle,
                accent = Violet,
                openSignal = true,
            )
        }
    }
}

@Composable
private fun HeroCard(
    context: Context,
    label: String,
    title: String,
    subtitle: String?,
    accent: Color,
    source: String = "",
    largeTitle: Boolean = false,
    openSignal: Boolean = false,
    route: String? = null,
) {
    val size = LocalSize.current
    val scale = LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)
    val short = size.height.value / scale < 76
    val narrow = size.width < 200.dp
    val muted = ColorProvider(Color(0xFFE5E9E4), Color(0xFFE5E9E4))
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity(WidgetIntents.launch(context, openSignal = openSignal, route = route))),
    ) {
        Image(
            provider = ImageProvider(R.drawable.circadiano_canary_sunrise),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(modifier = GlanceModifier.fillMaxSize().background(Scrim)) {}
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(horizontal = if (short || narrow) 6.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (short) {
                val summary = when {
                    source == "Offline" -> "UV offline"
                    source == "MET Norway" -> "Clear UV $title"
                    largeTitle -> "UV $title"
                    else -> title
                }
                Text(
                    text = summary,
                    style = TextStyle(color = ColorProvider(Moon, Moon), fontSize = if (narrow) 11.sp else 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = if (size.height.value / scale >= 36) 2 else 1,
                )
                return@Column
            }
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(accent, accent),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = title,
                style = TextStyle(
                    color = ColorProvider(Moon, Moon),
                    fontSize = if (largeTitle) 22.sp else if (narrow) 14.sp else 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = if (narrow) 2 else 1,
            )
            if (source == "Open-Meteo" || source == "MET Norway") {
                val url = if (source == "Open-Meteo") "https://open-meteo.com/" else "https://www.met.no/en"
                Text(source, style = TextStyle(color = muted, fontSize = 11.sp),
                    modifier = GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))))
            }
            if (!subtitle.isNullOrBlank() && size.height.value / scale >= (if (largeTitle || narrow) 110 else 90)) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = TextStyle(color = muted, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

abstract class ManagedGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        // This receiver must remain exported for the launcher. Never perform network work from an
        // exported callback; the unique periodic worker performs the initial/provider refresh.
        BackgroundWidgetWork.reconcile(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        BackgroundWidgetWork.reconcile(context)
    }
}

class NextActionWidgetReceiver : ManagedGlanceWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextActionWidget()
}

class UvIndexWidgetReceiver : ManagedGlanceWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UvIndexWidget()
}

class RhythmWidgetReceiver : ManagedGlanceWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RhythmWidget()
}

class CoastWidgetReceiver : ManagedGlanceWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CoastWidget()
}

class SignalWidgetReceiver : ManagedGlanceWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SignalWidget()
}
