package dev.hivens.background.api

import androidx.compose.ui.geometry.Rect
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class BackgroundApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.backgroundApi")) { "the build did not pass nexira.backgroundApi" }
        assertEquals(BackgroundApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `every key carries the id its constant names, at the app level`() {
        assertEquals(BackgroundKeys.SETTINGS_ID, BackgroundKeys.Settings.id)
        assertEquals(BackgroundKeys.UPDATE_ID, BackgroundKeys.Update.id)
        assertEquals(BackgroundKeys.WALLPAPER_ID, BackgroundKeys.Wallpaper.id)
        assertEquals(BackgroundKeys.SOURCES_ID, BackgroundKeys.Sources.id)
        listOf(BackgroundKeys.Settings.level, BackgroundKeys.Update.level, BackgroundKeys.Wallpaper.level, BackgroundKeys.Sources.level).forEach { assertEquals(ScopeLevel.App, it) }
        assertEquals(BackgroundKeys.LEDGES_ID, BackgroundKeys.Ledges.id)
        assertEquals(BackgroundKeys.BEHIND_ID, BackgroundKeys.Behind.id)
        assertEquals(ScopeLevel.Composition, BackgroundKeys.Behind.level)
        assertEquals(BackgroundKeys.TROUBLE_ID, BackgroundKeys.Trouble.id)
        assertEquals(ScopeLevel.Composition, BackgroundKeys.Trouble.level)
        assertEquals(ScopeLevel.Composition, BackgroundKeys.Ledges.level, "a board per composition, its ledges its own")
    }

    @Test
    fun `a mode the build does not know reads as the default and is kept as written`() {
        val settings = BackgroundSettings(scaleModeWire = "kaleidoscope", loopModeWire = " playonce ")
        assertEquals(ScaleMode.COVER, settings.scaleMode)
        assertEquals("kaleidoscope", settings.scaleModeWire)
        assertEquals(BackgroundLoopMode.PlayOnce, settings.loopMode)
    }

    @Test
    fun `the idle intake takes nothing in`() {
        IdleWallpaperIntake.take(null)
        assertFalse(IdleWallpaperIntake.busy.value)
    }

    @Test
    fun `a ledge board keeps each ledge as last placed and drops it when it goes or has no size`() {
        val board = LedgeBoard()
        board.place("plate", Rect(10f, 20f, 110f, 60f))
        board.place("plate", Rect(12f, 22f, 112f, 62f))
        board.place("island", Rect(0f, 0f, 50f, 10f))
        assertEquals(setOf(Ledge("plate", Rect(12f, 22f, 112f, 62f)), Ledge("island", Rect(0f, 0f, 50f, 10f))), board.ledges().toSet())
        board.remove("island")
        board.place("plate", Rect.Zero)
        assertEquals(emptyList(), board.ledges())
    }
}
