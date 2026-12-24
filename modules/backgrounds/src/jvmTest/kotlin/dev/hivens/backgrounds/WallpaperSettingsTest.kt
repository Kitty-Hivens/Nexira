package dev.hivens.backgrounds

import dev.hivens.background.api.BackgroundSettings
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createTempDirectory
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalPathApi::class)
class WallpaperSettingsTest {

    private val dir: Path = createTempDirectory("wallpaper-settings")
    private val file: Path = dir.resolve(BackgroundsModule.SETTINGS_FILE)

    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    private fun settings() = WallpaperSettings(file) { content -> file.writeText(content()) }

    @Test
    fun `a change is live at once and there for the next start`() {
        val settings = settings()
        settings.update { it.copy(enabled = true, darkenAmount = 0.7f) }
        assertEquals(BackgroundSettings(enabled = true, darkenAmount = 0.7f), settings.value.value)
        assertEquals(settings.value.value, settings().value.value)
    }

    @Test
    fun `nothing changed is nothing written`() {
        settings().update { it.copy() }
        assertFalse(Files.exists(file))
    }

    // Each writer changes its own field of what is there now. On a copy of its own, one put back what the other had changed.
    @Test
    fun `one writer's change survives another's`() {
        val settings = settings()
        settings.update { it.copy(audioVolume = 0.25f) }
        settings.update { it.copy(imagePath = "/w/clip.mp4", enabled = true) }
        assertEquals(0.25f, settings.value.value.audioVolume)
        assertEquals("/w/clip.mp4", settings.value.value.imagePath)
    }

    @Test
    fun `the steps of a drag are one write while it waits, of the last of them, and the next change asks again`() {
        val queued = ArrayList<() -> String>()
        val settings = WallpaperSettings(file) { queued += it }
        repeat(50) { step -> settings.update { it.copy(blurRadius = step + 1f) } }
        assertEquals(1, queued.size)
        file.writeText(queued.single()())
        assertEquals(50f, settings().value.value.blurRadius)

        settings.update { it.copy(blurRadius = 3f) }
        assertEquals(2, queued.size)
    }

    @Test
    fun `a file that cannot be read stands for the defaults, and one word it does not know is kept`() {
        file.writeText("{ damaged")
        assertEquals(BackgroundSettings(), settings().value.value)

        file.writeText("""{"scaleMode":"FILL","darkenAmount":0.7}""")
        val settings = settings()
        settings.update { it.copy(opacity = 0.5f) }
        assertEquals("FILL", settings().value.value.scaleModeWire)
        assertEquals(0.7f, settings().value.value.darkenAmount)
    }
}
