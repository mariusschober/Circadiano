package com.circadiano.app.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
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
import java.io.File

private val Sand = Color(0xFFF5EEDC)
private val Night = Color(0xFF171817)
private val Moon = Color(0xFFF4EADB)
private val Violet = Color(0xFF5B2A92)
private val Moss = Color(0xFF315447)
private val Scrim = Color(0x990A0B0B)

object WidgetIntents {
    const val EXTRA_OPEN_SIGNAL = "open_signal_sheet"
    const val EXTRA_OPEN_ROUTE = "open_route"

    fun launch(context: Context, openSignal: Boolean = false, route: String? = null): Intent =
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openSignal) putExtra(EXTRA_OPEN_SIGNAL, true)
            if (!route.isNullOrBlank()) putExtra(EXTRA_OPEN_ROUTE, route)
        }
}

private fun isSystemDark(context: Context): Boolean =
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

private fun themePath(dark: String?, light: String?, isDark: Boolean): String? =
    if (isDark) dark ?: light else light ?: dark

class NextActionWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetStateStore.read(context)
        provideContent {
            HeroCard(
                context = context,
                label = "NEXT",
                title = snapshot.nextTitle,
                subtitle = snapshot.phaseLine,
                accent = Violet,
            )
        }
    }
}

class UvIndexWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetStateStore.read(context)
        provideContent {
            HeroCard(
                context = context,
                label = "UV INDEX",
                title = snapshot.uvCurrent,
                subtitle = snapshot.uvPeak.ifBlank { "Forecast" },
                accent = Violet,
                largeTitle = true,
            )
        }
    }
}

class RhythmWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetStateStore.read(context)
        provideContent {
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
                        contentDescription = "Today's rhythm",
                        modifier = GlanceModifier.fillMaxSize().padding(6.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
            } else {
                HeroCard(
                    context = context,
                    label = "TODAY'S RHYTHM",
                    title = snapshot.phaseLine,
                    subtitle = "Open app",
                    accent = Moss,
                )
            }
        }
    }
}

class CoastWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetStateStore.read(context)
        provideContent {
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
                ) {
                    Image(
                        provider = ImageProvider(coastBmp),
                        contentDescription = "Coast",
                        modifier = GlanceModifier.fillMaxSize().padding(4.dp),
                        contentScale = ContentScale.Fit,
                    )
                }
            } else {
                HeroCard(
                    context = context,
                    label = "COAST",
                    title = "Near sea only",
                    subtitle = "Shows within ~30 km",
                    accent = Moss,
                    route = "coast",
                )
            }
        }
    }
}

class SignalWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            HeroCard(
                context = context,
                label = "SIGNAL",
                title = "Add signal",
                subtitle = "Log meal, exercise, feel",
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
    largeTitle: Boolean = false,
    openSignal: Boolean = false,
    route: String? = null,
) {
    val muted = ColorProvider(Color(0xFFC4CFC5), Color(0xFFC4CFC5))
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
            modifier = GlanceModifier.fillMaxSize().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                    fontSize = if (largeTitle) 28.sp else 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 3,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = TextStyle(color = muted, fontSize = 12.sp),
                    maxLines = 2,
                )
            }
        }
    }
}

class NextActionWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextActionWidget()
}

class UvIndexWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UvIndexWidget()
}

class RhythmWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = RhythmWidget()
}

class CoastWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CoastWidget()
}

class SignalWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SignalWidget()
}
