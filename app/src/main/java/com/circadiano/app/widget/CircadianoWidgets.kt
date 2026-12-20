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
import androidx.glance.layout.Row
import androidx.glance.layout.width
import androidx.glance.layout.size
import androidx.glance.layout.fillMaxWidth
import androidx.glance.unit.ColorProvider as Palette
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.circadiano.app.MainActivity
import com.circadiano.app.R
import com.circadiano.app.data.BackgroundWidgetWork

private val ink = ColorProvider(Color(0xFF202C28), Color(0xFFF9F4E9))
private val secondary = ColorProvider(Color(0xFF46544F), Color(0xFFD3DCD7))
private val plum = ColorProvider(Color(0xFF624A8A), Color(0xFFDBC9FF))
private val amber = ColorProvider(Color(0xFF8A420B), Color(0xFFFFCF85))
private val sea = ColorProvider(Color(0xFF16647A), Color(0xFF9CDFF1))
private val moss = ColorProvider(Color(0xFF335B4A), Color(0xFFC1E2CA))
private val pearl = ColorProvider(Color.White, Color.White)
private val mint = ColorProvider(Color(0xFFD1F5D7), Color(0xFFD1F5D7))

object WidgetIntents {
    const val EXTRA_OPEN_SIGNAL = "open_signal_sheet"
    const val EXTRA_OPEN_ROUTE = "open_route"

    fun launch(context: Context, openSignal: Boolean = false, route: String? = null): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            // PendingIntent equality ignores extras. Give each destination a stable identity.
            action = "com.circadiano.app.WIDGET." + if (openSignal) "signal" else (route ?: "today")
            if (openSignal) putExtra(EXTRA_OPEN_SIGNAL, true)
            if (!openSignal) putExtra(EXTRA_OPEN_ROUTE, route ?: "today")
        }
}

@Composable
private fun snapshot(context: Context, initial: WidgetSnapshot): WidgetSnapshot =
    remember(context) { WidgetStateStore.observe(context) }.collectAsState(initial).value

@Composable
private fun WidgetText(value: String, size: Int, color: Palette = ink, bold: Boolean = false, lines: Int = 1) {
    Text(
        value,
        style = TextStyle(
            color = color, fontSize = size.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        ),
        maxLines = lines,
    )
}

@Composable
private fun WidgetCard(surface: Int, intent: Intent, content: @Composable (Boolean, Boolean) -> Unit) {
    val size = LocalSize.current
    val scale = LocalContext.current.resources.configuration.fontScale.coerceAtLeast(1f)
    val short = size.height.value / scale < 72
    val narrow = size.width.value / scale < 208
    Box(
        modifier = GlanceModifier.fillMaxSize()
            .background(ImageProvider(surface), ContentScale.FillBounds)
            .clickable(actionStartActivity(intent))
            .padding(horizontal = if (short) 9.dp else if (narrow) 12.dp else 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) { content(short, narrow) }
}

@Composable
private fun WidgetHeading(label: String, color: Palette, icon: Int) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = color, fontWeight = FontWeight.Bold, fontSize = 11.sp), maxLines = 1)
        Image(ImageProvider(icon), null, modifier = GlanceModifier.size(20.dp))
    }
}

@Composable
private fun ProviderLink(source: String, link: String) {
    Text(source, style = TextStyle(color = secondary, fontSize = 11.sp), maxLines = 1,
        modifier = GlanceModifier.clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link)))))
}

class NextActionWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        provideContent {
            val state = snapshot(context, initial)
            WidgetCard(R.drawable.widget_next_surface, WidgetIntents.launch(context, route = "day")) { short, narrow ->
                val title = when (state.nextTitle) {
                    "Eating window is open" -> "Eating window"
                    "Open Circadiano" -> "Open app"
                    else -> state.nextTitle
                }
                if (short) {
                    val compact = if (title == "Eating window" && LocalContext.current.resources.configuration.fontScale > 1.15f) "Eating" else title
                    WidgetText(compact, if (narrow) 12 else 15, plum, true, 2)
                } else Column {
                    WidgetHeading(context.getString(R.string.widget_label_next), plum, R.drawable.widget_next_icon)
                    Spacer(GlanceModifier.height(3.dp))
                    WidgetText(if (narrow) title else state.nextTitle, if (narrow) 15 else 20, bold = true, lines = if (narrow) 2 else 1)
                    if (!narrow || LocalSize.current.height >= 115.dp) {
                        Spacer(GlanceModifier.height(3.dp))
                        WidgetText(state.nextWindowLine.takeUnless { it == "—" } ?: state.phaseLine, 12, secondary)
                    }
                }
            }
        }
    }
}

class UvIndexWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        provideContent {
            val state = snapshot(context, initial)
            val met = state.provider == "MET Norway"
            val offline = state.provider == "Offline"
            val value = if (offline) "Offline" else state.uvCurrent
            WidgetCard(R.drawable.widget_uv_surface, WidgetIntents.launch(context, route = if (offline) "settings" else "uv")) { short, narrow ->
                if (short) {
                    WidgetText(if (met) "Clear UV $value" else "UV  $value", if (narrow) 13 else 16, amber, true)
                } else Column {
                    WidgetHeading(if (met) "CLEAR-SKY UV" else context.getString(R.string.widget_label_uv_index), amber, R.drawable.widget_uv_icon)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WidgetText(value, if (offline) 19 else if (narrow) 23 else 30, bold = true)
                        if (!narrow && state.uvPeak.isNotBlank()) {
                            Spacer(GlanceModifier.width(14.dp))
                            WidgetText(state.uvPeak.replaceFirstChar(Char::uppercase), 14, amber, true)
                        }
                    }
                    if (offline) WidgetText("Choose a forecast source", 12, secondary)
                    else if (state.provider.isNotBlank()) {
                        ProviderLink(state.provider, if (met) "https://www.met.no/en" else "https://open-meteo.com/")
                    }
                }
            }
        }
    }
}

class RhythmWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        provideContent {
            val state = snapshot(context, initial)
            val dark = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            val path = if (dark) state.rhythmImageDarkPath else state.rhythmImagePath
            val chart = remember(path, state.renderedAtMillis) { path?.let(BitmapFactory::decodeFile) }
            WidgetCard(R.drawable.widget_rhythm_surface, WidgetIntents.launch(context, route = "rhythm")) { short, _ ->
                Column(modifier = GlanceModifier.fillMaxSize().padding(vertical = 8.dp)) {
                    if (!short) WidgetHeading(context.getString(R.string.widget_label_today_rhythm), moss, R.drawable.widget_rhythm_icon)
                    if (chart != null) {
                        Image(ImageProvider(chart), state.rhythmDescription, contentScale = ContentScale.Fit,
                            modifier = GlanceModifier.fillMaxWidth().defaultWeight())
                    } else WidgetText("Open Circadiano to see your day", 14, secondary)
                }
            }
        }
    }
}

class CoastWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetStateStore.read(context)
        provideContent {
            val state = snapshot(context, initial)
            val supported = state.provider == "Open-Meteo"
            val tide = state.nextTide.ifBlank { state.coastTrend.takeUnless { it == "Unknown" }.orEmpty().ifBlank { "Sea conditions" } }
            WidgetCard(R.drawable.widget_coast_surface, WidgetIntents.launch(context, route = "coast")) { short, narrow ->
                val title = when {
                    !supported -> "Enable Open-Meteo"
                    !state.coastAvailable -> "Check the coast"
                    else -> tide
                }
                if (short) WidgetText(title, 14, sea, true)
                else Column {
                    WidgetHeading(context.getString(R.string.widget_label_coast), sea, R.drawable.widget_coast_icon)
                    WidgetText(title, if (narrow) 15 else 21, bold = true, lines = if (narrow) 2 else 1)
                    if (supported && state.coastAvailable) {
                        val seaLine = "Sea ${state.coastSea}   ·   Waves ${state.coastWaves}"
                        WidgetText(seaLine, if (narrow) 11 else 14, secondary)
                        if (LocalSize.current.height >= 128.dp) Spacer(GlanceModifier.height(6.dp))
                        ProviderLink("Open-Meteo", "https://open-meteo.com/en/docs/marine-weather-api")
                    } else {
                        WidgetText(if (supported) "Available near the sea" else "Forecast settings  ›", 12, secondary)
                    }
                }
            }
        }
    }
}

class SignalWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val title = context.getString(R.string.widget_add_signal)
        val detail = context.getString(R.string.widget_log_signal_detail)
        provideContent {
            val compactText = LocalContext.current.resources.configuration.fontScale > 1.15f && LocalSize.current.width < 160.dp
            WidgetCard(R.drawable.widget_signal_surface, WidgetIntents.launch(context, openSignal = true)) { short, narrow ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!compactText) {
                        Image(ImageProvider(R.drawable.widget_signal_icon), null,
                            modifier = GlanceModifier.size(if (short || narrow) 18.dp else 36.dp))
                        Spacer(GlanceModifier.width(if (narrow) 5.dp else 12.dp))
                    }
                    Column {
                        WidgetText(if (compactText) "Check in" else title, if (narrow) 12 else 19, pearl, true)
                        if (!short && !narrow) WidgetText(detail, 13, mint)
                    }
                }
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
