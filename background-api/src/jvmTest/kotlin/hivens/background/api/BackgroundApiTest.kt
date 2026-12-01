package hivens.background.api

import hivens.widget.model.ApiVersion
import hivens.widget.model.ScopeLevel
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
}
