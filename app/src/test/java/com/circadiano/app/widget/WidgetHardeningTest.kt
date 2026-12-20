package com.circadiano.app.widget

import com.circadiano.core.model.TideExtremum
import com.circadiano.core.model.TideKind
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetHardeningTest {
    @Test
    fun `coast chooses the nearest future tide and indicates the next local day`() {
        val now = ZonedDateTime.parse("2026-12-20T23:10:00+02:00")
        val past = TideExtremum(TideKind.HIGH, now.minusHours(1), 1.0)
        val next = TideExtremum(TideKind.LOW, ZonedDateTime.parse("2026-12-20T22:15:00Z"), -1.0)
        val later = next.copy(at = next.at.plusHours(6), kind = TideKind.HIGH)
        assertEquals("", CircadianoWidgetUpdater.nextTideLabel(listOf(past), now))
        val label = CircadianoWidgetUpdater.nextTideLabel(listOf(later, past, next), now)
        assertTrue(label.startsWith("Low tide · ") && label.endsWith("00:15") && label != "Low tide · 00:15")
        assertEquals("Low tide · 00:15", CircadianoWidgetUpdater.nextTideLabel(listOf(next), now.plusMinutes(55)))
    }

    @Test
    fun `zero installed widgets requests no weather marine or bitmap work`() {
        val installed = InstalledWidgets(emptyMap())
        assertFalse(installed.any)
        assertFalse(installed.needsWeather)
        assertFalse(installed.needsMarine)
        assertFalse(installed.needsPrimaryBitmap)
        assertFalse(installed.needsRhythmBitmap)
    }

    @Test
    fun `only installed widget type requests its expensive inputs`() {
        val coast = InstalledWidgets(mapOf(CircadianoWidgetType.COAST to intArrayOf(41)))
        assertTrue(coast.any)
        assertTrue(coast.needsMarine)
        assertFalse(coast.needsRhythmBitmap)
        assertFalse(coast.needsWeather)
        assertFalse(coast.needsPrimaryBitmap)
    }

    @Test
    fun `same minute on next date invalidates render fingerprint`() {
        val original = inputs()
        assertNotEquals(
            WidgetRenderFingerprint.compute(original),
            WidgetRenderFingerprint.compute(original.copy(localDate = "2026-09-04")),
        )
    }

    @Test
    fun `location settings and forecast changes within one minute invalidate`() {
        val original = inputs()
        val key = WidgetRenderFingerprint.compute(original)
        assertNotEquals(key, WidgetRenderFingerprint.compute(original.copy(location = "1.0,2.0,UTC")))
        assertNotEquals(key, WidgetRenderFingerprint.compute(original.copy(modelSettings = "sleep=8")))
        assertNotEquals(key, WidgetRenderFingerprint.compute(original.copy(fetchedAt = "2026-09-03T10:00:20Z")))
    }

    @Test
    fun `manual refresh rejects exported spoof and rapid repeat`() {
        assertFalse(ManualWidgetRefreshPolicy.accept(false, 60_000, 0))
        assertFalse(ManualWidgetRefreshPolicy.accept(true, 60_000, 45_000))
        assertTrue(ManualWidgetRefreshPolicy.accept(true, 60_000, 0))
        assertTrue(ManualWidgetRefreshPolicy.accept(true, 1_000, 60_000))
    }

    @Test
    fun `static shortcut needs no jobs and rhythm needs only local updates`() {
        val signal = InstalledWidgets(mapOf(CircadianoWidgetType.SIGNAL to intArrayOf(1)))
        assertFalse(signal.needsPeriodicUpdate)
        assertFalse(signal.needsNetwork)
        val rhythm = InstalledWidgets(signal.ids + (CircadianoWidgetType.RHYTHM to intArrayOf(2)))
        assertTrue(rhythm.needsPeriodicUpdate)
        assertFalse(rhythm.needsNetwork)
        val day = InstalledWidgets(rhythm.ids + (CircadianoWidgetType.PRIMARY to intArrayOf(3)))
        assertTrue(day.needsPeriodicUpdate)
        assertTrue(day.needsNetwork)
    }

    @Test
    fun `chart aspect ratio survives small large and missing launcher bounds`() {
        assertEquals(RenderSize(320, 160), chartSize(250, 1080, 540))
        assertEquals(RenderSize(1080, 540), chartSize(0, 1080, 540))
        assertEquals(RenderSize(900, 280), chartSize(2048, 900, 280))
        assertEquals(RenderSize(540, 230), chartSize(540, 1080, 460))
    }

    private fun inputs() = WidgetFingerprintInputs(
        localDate = "2026-09-03",
        minuteOfDay = 600,
        zoneId = "Europe/Berlin",
        location = "52.5,13.4,Europe/Berlin",
        modelSettings = "sleep=7.5",
        windows = "windows",
        recommendation = "next",
        fetchedAt = "2026-09-03T10:00:00Z",
        latestSignalAt = null,
        widgets = "PRIMARY=[1]",
        dimensions = "800x600",
    )
}
