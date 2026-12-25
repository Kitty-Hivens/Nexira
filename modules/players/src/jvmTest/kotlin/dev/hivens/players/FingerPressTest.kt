package dev.hivens.players

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import dev.hivens.player.api.PlayerStatus
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** A measure takes the press of a finger, which may rest on it before it moves, and leaves the right click of a mouse. */
@Tag("integration")
class FingerPressTest {

    /** Whether a press of a finger and one of the mouse's second button at [at] were taken by [content]. */
    private fun taken(at: Offset, content: @Composable () -> Unit): List<Boolean> {
        val heard = ArrayList<Boolean>()
        TestScene(400, 120) {
            NxThemed(Themes.default, dark = true) {
                PlayersWords("en") {
                    Box(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    if (event.type == PointerEventType.Press) heard += event.changes.first().isConsumed
                                }
                            }
                        },
                    ) { content() }
                }
            }
        }.use { scene ->
            scene.render(0L).close()
            scene.touch(PointerEventType.Press, at)
            scene.touch(PointerEventType.Release, at)
            scene.click(at, PointerButton.Secondary)
        }
        return heard
    }

    @Test
    fun `the measures of the small control`() {
        val volumes = ArrayList<Float>()
        val seeks = ArrayList<Long>()
        val control: @Composable () -> Unit = {
            PlaybackMiniControl(
                state = Transport(PlayerStatus.Playing, positionMs = 0L, durationMs = 200_000L), track = ShownTrack("Bus Stop"), volume = 0.7f, queueSize = 1,
                onPick = {}, onPlayPause = {}, onVolume = { volumes += it }, onSeek = { seeks += it },
            )
        }
        assertEquals(listOf(true, false), taken(VOLUME, control))
        assertEquals(0.5f, volumes.first(), 0.02f, "the press landed on the volume")
        assertEquals(listOf(true, false), taken(TIMELINE, control))
        assertEquals(100_000.0, seeks.first().toDouble(), 1_000.0, "the press landed on the measure of the track")
    }

    @Test
    fun `the strip of a waveform`() = assertEquals(listOf(true, false), taken(TIMELINE) { Box(Modifier.fillMaxSize().seekAlong(vertical = false) {}) })

    private companion object {
        /** The middles of the two on a control 400 wide: 12 in from the edge, 10 from the top, the row of 30 and 8 under it. */
        val VOLUME = Offset(333f, 25f)
        val TIMELINE = Offset(200f, 57f)
    }
}
