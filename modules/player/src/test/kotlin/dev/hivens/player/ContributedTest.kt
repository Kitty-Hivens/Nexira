package dev.hivens.player

import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import dev.hivens.player.api.ChannelClaim
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerContribution
import dev.hivens.services.LevelServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ContributedTest {

    @Test
    fun `a player is opened once, and closed when its module goes`() = runTest(UnconfinedTestDispatcher()) {
        val music = Contribution()
        val wallpaper = Contribution()
        val taken = MutableStateFlow(of(music))
        val players = players(taken)
        assertEquals(listOf<ChannelPlayer>(music.player), players.all.value, "there for the first reader")

        taken.value = of(music, wallpaper)
        assertEquals(listOf<ChannelPlayer>(music.player, wallpaper.player), players.all.value)
        assertEquals(1, music.opened)

        taken.value = of(wallpaper)
        assertEquals(listOf<ChannelPlayer>(wallpaper.player), players.all.value)
        assertFalse(music.scope!!.isActive)
        assertTrue(wallpaper.scope!!.isActive)
    }

    @Test
    fun `a player that does not open leaves the others`() = runTest(UnconfinedTestDispatcher()) {
        val music = Contribution()
        val players = players(MutableStateFlow(of(Contribution(broken = true), music)))
        assertEquals(listOf<ChannelPlayer>(music.player), players.all.value)
    }

    private fun TestScope.players(taken: StateFlow<List<TakenContribution<ModuleContribution>>>) =
        Contributed(taken, backgroundScope, { it.ofKind<PlayerContribution>() }) { player, own -> player.item.open(player.services, own) }

    private fun of(vararg items: Contribution): List<TakenContribution<ModuleContribution>> = items.map { TakenContribution("test", it) }

    private class Contribution(private val broken: Boolean = false) : PlayerContribution {
        override val id = "test"
        override val label = "Test"
        var opened = 0
        var scope: CoroutineScope? = null
        val player = object : ChannelPlayer {
            override val claim = ChannelClaim()
            override val now = MutableStateFlow(NowPlaying())
            override fun run(command: PlayerCommand) = Unit
            override fun hold(held: Boolean) = Unit
        }

        override fun open(services: LevelServices, scope: CoroutineScope): ChannelPlayer {
            check(!broken) { "broken" }
            opened++
            this.scope = scope
            return player
        }
    }
}
