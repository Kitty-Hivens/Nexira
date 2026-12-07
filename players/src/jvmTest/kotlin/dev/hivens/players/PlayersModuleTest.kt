package dev.hivens.players

import dev.hivens.widget.api.widgets
import dev.hivens.module.api.HostApis
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the module brings: the players and the small control, the key the picked tracks are copied by, and its words. */
class PlayersModuleTest {

    private val kinds = listOf(
        "home.new.player.cover", "home.new.player.seeded", "home.new.player.readout", "home.new.player.timeline",
        "home.new.player.wave", "home.new.player.ground", "home.new.player.record", "home.new.player.column",
        "home.new.player.tile", "home.new.player.token", "home.new.playback.mini",
    )

    @Test
    fun `the module brings every player kind and the small control on the desktop`() {
        assertEquals(kinds.toSet(), PlayersModule.widgets.all().keys.map { it.value }.toSet())
    }

    @Test
    fun `the copies of the picked tracks are the module's own key, made under what the engine offers`() {
        assertEquals(ScopeLevel.App, PickedAudioSource.level)
        assertTrue(HostApis.ENGINE in PlayersModule.requires, "the launcher's data directory is offered with the engine")
        assertTrue(PlayersModule.contributions.contains(PlayersKeys))
    }

    @Test
    fun `every player is named in every language the module ships, with the words it says`() {
        val keys = listOf(PlayersModule.name, "audioPickTrack", "audioRepeat") + kinds.map { "widget.$it" }
        listOf("en", "ru", "de", "ja").forEach { tag ->
            val words = PlayersModule.strings.tables.getValue(tag)
            keys.forEach { assertTrue(words[it].orEmpty().isNotBlank(), "$it in $tag") }
        }
    }
}
