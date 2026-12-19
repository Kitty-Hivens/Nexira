package dev.hivens.mottie

import dev.hivens.launch.LaunchDefaultsNow
import dev.hivens.launch.LaunchModule
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.services.HostApi
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsStores
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(HostApi::class)
class GamesTest {
    private val data: Path = Files.createTempDirectory("mottie-games")

    private fun <T> started(block: (BroughtUp) -> T): T =
        BroughtUp(listOf(LaunchModule), data) { scope -> single<SettingsStores> { settingsIn(data, scope) } }.use(block)

    @Test
    fun `what is set for every game reaches the launch at once and is there at the next start`() {
        val set = LaunchDefaults(memoryMb = 4096, fullScreen = true)
        started { modules ->
            assertEquals(LaunchDefaults(), modules.app.find(LaunchKeys.Defaults)?.state?.value)
            modules.app.findCommand(LaunchKeys.UpdateDefaults)?.run(SettingsChange { set })
            assertEquals(set, modules.app.find(LaunchKeys.Defaults)?.state?.value)
            assertEquals(set, modules.own(LaunchDefaultsNow::class)())
            val until = System.nanoTime() + 5_000_000_000L
            while (!data.resolve("settings/launch.json").exists() && System.nanoTime() < until) Thread.sleep(5)
        }
        started { assertEquals(set, it.own(LaunchDefaultsNow::class)()) }
    }

    @Test
    fun `the tile says how a game is started`() {
        assertEquals("Память автоматически", LaunchDefaults().line())
        assertEquals("4,5 ГБ, 1280×720", LaunchDefaults(memoryMb = 4608, windowWidth = 1280, windowHeight = 720).line())
        assertEquals("-Xmx6G, на весь экран", LaunchDefaults(memoryMb = 4096, jvmArgs = "-Xmx6G -Da=b", fullScreen = true).line())
    }
}
