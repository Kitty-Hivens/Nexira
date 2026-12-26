package dev.hivens.player

import dev.hivens.player.api.ChannelClaim
import dev.hivens.player.api.ChannelPlayer
import dev.hivens.player.api.NowPlaying
import dev.hivens.player.api.PlayerAbility
import dev.hivens.player.api.PlayerCommand
import dev.hivens.player.api.PlayerStatus
import dev.hivens.player.api.RepeatMode
import dev.hivens.player.api.Track
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

/** Who holds the channel, in the cases a person meets: the music, a wallpaper linked to the player and one that is not. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChannelTest {

    private val music = FakePlayer("music", opensFiles = true)
    private val wallpaper = FakePlayer("wallpaper")
    private val players = MutableStateFlow<List<ChannelPlayer>>(listOf(music, wallpaper))

    private fun channel(test: suspend TestScope.(Channel) -> Unit) = runTest(UnconfinedTestDispatcher()) {
        test(Channel(players, backgroundScope))
    }

    @Test
    fun `a channel nobody asks for is empty, and a command to it does nothing`() = channel { channel ->
        channel.run(PlayerCommand.Play)
        assertEquals(NowPlaying(), channel.now.value)
        assertEquals(emptyList(), music.ran)
    }

    @Test
    fun `a wallpaper that is not linked never asks, and the music does not lose the channel to it`() = channel { channel ->
        music.claim.take()
        assertEquals("music", channel.now.value.track?.id)
        assertEquals(emptyList(), wallpaper.held)
    }

    @Test
    fun `linking the wallpaper takes the channel, and the music is quiet before the wallpaper is told`() = channel { channel ->
        val order = mutableListOf<String>()
        music.onHold = { order += "music $it" }
        wallpaper.onHold = { order += "wallpaper $it" }
        music.claim.take()
        wallpaper.claim.take()
        assertEquals(listOf("music true", "music false", "wallpaper true"), order)
        assertEquals("wallpaper", channel.now.value.track?.id)
        channel.run(PlayerCommand.Pause)
        assertEquals(listOf<PlayerCommand>(PlayerCommand.Pause), wallpaper.ran)
    }

    @Test
    fun `unlinking gives the channel back to the music, and nothing starts it`() = channel { channel ->
        music.claim.take()
        wallpaper.claim.take()
        wallpaper.claim.drop()
        assertEquals("music", channel.now.value.track?.id)
        assertEquals(listOf(true, false, true), music.held)
        assertEquals(emptyList(), music.ran)
    }

    @Test
    fun `a song opened under a linked wallpaper goes to the music, which takes the channel`() = channel { channel ->
        wallpaper.claim.take()
        val open = PlayerCommand.Open(listOf(Path.of("song.flac")))
        music.onRun = { if (it is PlayerCommand.Open) music.claim.take() }
        channel.run(open)
        assertEquals(listOf<PlayerCommand>(open), music.ran)
        assertEquals("music", channel.now.value.track?.id)
        assertEquals(listOf(true, false), wallpaper.held)
    }

    @Test
    fun `music that is only loaded shows while nothing else asks, and gives way to a linked wallpaper`() = channel { channel ->
        music.claim.standBy()
        assertEquals("music", channel.now.value.track?.id)
        wallpaper.claim.take()
        assertEquals("wallpaper", channel.now.value.track?.id)
        // Stopped, the music stands by again, and the linked wallpaper has the channel back.
        music.claim.take()
        music.claim.standBy()
        assertEquals("wallpaper", channel.now.value.track?.id)
    }

    @Test
    fun `what the holder plays is followed, and what another plays is not`() = channel { channel ->
        music.claim.take()
        music.now.value = music.now.value.copy(status = PlayerStatus.Paused)
        wallpaper.now.value = wallpaper.now.value.copy(status = PlayerStatus.Failed)
        assertEquals(PlayerStatus.Paused, channel.now.value.status)
    }

    @Test
    fun `a player taken away lets go of the channel`() = channel { channel ->
        music.claim.take()
        wallpaper.claim.take()
        players.value = listOf(music)
        assertEquals("music", channel.now.value.track?.id)
        players.value = emptyList()
        assertEquals(NowPlaying(), channel.now.value)
    }

    @Test
    fun `an output that goes away pauses what plays, but not a live stream nor what stands`() = channel { channel ->
        music.now.value = music.now.value.copy(can = setOf(PlayerAbility.Pause))
        music.claim.take()
        channel.outputLost()
        assertEquals(listOf<PlayerCommand>(PlayerCommand.Pause), music.ran)
        music.now.value = music.now.value.copy(status = PlayerStatus.Paused)
        channel.outputLost()
        music.now.value = music.now.value.copy(status = PlayerStatus.Playing, can = emptySet())
        channel.outputLost()
        assertEquals(1, music.ran.size)
    }

    @Test
    fun `a player that throws does not take the channel down`() = channel { channel ->
        music.onHold = { error("broken") }
        music.onRun = { error("broken") }
        music.claim.take()
        channel.run(PlayerCommand.Play)
        wallpaper.claim.take()
        assertEquals("wallpaper", channel.now.value.track?.id)
        assertEquals(listOf(true), wallpaper.held)
    }

    @Test
    fun `an empty channel is set through the player that opens files, and shows how it is set`() = channel { channel ->
        music.onRun = { if (it is PlayerCommand.SetVolume) music.now.value = music.now.value.copy(volume = it.volume) }
        channel.run(PlayerCommand.SetVolume(0.3f))
        channel.run(PlayerCommand.SetRepeat(RepeatMode.Queue))
        assertEquals(listOf(PlayerCommand.SetVolume(0.3f), PlayerCommand.SetRepeat(RepeatMode.Queue)), music.ran)
        assertEquals(NowPlaying(volume = 0.3f), channel.now.value)

        wallpaper.claim.take()
        channel.run(PlayerCommand.SetVolume(0.5f))
        assertEquals(listOf<PlayerCommand>(PlayerCommand.SetVolume(0.5f)), wallpaper.ran, "one that is held is set itself")
    }

    private class FakePlayer(id: String, override val opensFiles: Boolean = false) : ChannelPlayer {
        override val claim = ChannelClaim()
        override val now = MutableStateFlow(NowPlaying(status = PlayerStatus.Playing, track = Track(id, id)))
        val ran = mutableListOf<PlayerCommand>()
        val held = mutableListOf<Boolean>()
        var onRun: (PlayerCommand) -> Unit = {}
        var onHold: (Boolean) -> Unit = {}

        override fun run(command: PlayerCommand) {
            ran += command
            onRun(command)
        }

        override fun hold(held: Boolean) {
            this.held += held
            onHold(held)
        }
    }
}
