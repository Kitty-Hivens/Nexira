package dev.hivens.mottie

import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.data.SettingsData
import dev.hivens.packs.api.GameDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class GamesTest {
    private class Held(var at: SettingsData) : ISettingsService {
        override fun getSettings() = at
        override fun saveSettings(settings: SettingsData) { at = settings }
    }

    @Test
    fun `what is set for every game is written over nothing else of the settings`() {
        val held = Held(SettingsData(locale = "ru"))
        val done = Job()
        val games = Games(held, CoroutineScope(done))
        games.set { it.copy(memoryMb = 4096) }
        games.set { it.copy(fullScreen = true) }
        runBlocking { done.children.toList().joinAll() }
        assertEquals(SettingsData(locale = "ru", game = GameDefaults(memoryMb = 4096, fullScreen = true)), held.at)
    }

    @Test
    fun `the tile says how a game is started`() {
        assertEquals("Память автоматически", GameDefaults().line())
        assertEquals("4,5 ГБ, 1280×720", GameDefaults(memoryMb = 4608, windowWidth = 1280, windowHeight = 720).line())
        assertEquals("-Xmx6G, на весь экран", GameDefaults(memoryMb = 4096, jvmArgs = "-Xmx6G -Da=b", fullScreen = true).line())
    }
}
