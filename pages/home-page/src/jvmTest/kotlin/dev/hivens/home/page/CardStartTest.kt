package dev.hivens.home.page

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Translator
import dev.hivens.launch.LaunchBlock
import dev.hivens.launch.LaunchControlMode
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.packs.api.PackLaunch
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.PlayMark
import dev.hivens.ui.nx.PlayTone
import dev.hivens.ui.theme.NxThemed
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.Tag

/** What a press on a world or a server of the home comes to, as the launch of its pack stands. */
class CardStartTest {

    private val s = Translator.KEYS.strings(HomePageModule.ID)
    private val pressed = mutableListOf<String>()

    private fun control(mode: LaunchControlMode = LaunchControlMode.Play, block: LaunchBlock? = null, tone: PlayTone = PlayTone.Ready) =
        LaunchControl(mode, block, "the control's word", NxIcon.PlayArrow, tone, progress = null) { pressed += "control" }

    private fun card(control: LaunchControl, launch: PackLaunch? = null) = cardStart(control, launch, s) { pressed += "start" }

    @Test
    fun `a card starts its pack where Play would, leads to the sign-in where Play does, and otherwise takes no press`() {
        val ready = listOf(card(control()), card(control(), PackLaunch.Failed), card(control(block = LaunchBlock.NoIdentity)))
        ready.forEach { it.onClick?.invoke() }
        assertEquals(listOf("start", "start", "control"), pressed)
        assertEquals(setOf(PlayMark.Ready), ready.map { it.mark }.toSet())

        val other = card(control(block = LaunchBlock.OtherGameRunning, tone = PlayTone.Unavailable))
        assertEquals(listOf(PlayMark.Off, "the control's word", null), listOf(other.mark, other.label, other.onClick))
    }

    /** The control of a running game stops it, and a card is no place to press for that. */
    @Test
    fun `while the game of the pack is on its way or up a card shows that and takes no press`() {
        val stop = control(LaunchControlMode.Stop)
        val shown = listOf(PackLaunch.Preparing, PackLaunch.Downloading(0.5f), PackLaunch.Running, PackLaunch.Stopping).map { card(stop, it) }
        assertEquals(listOf(PlayMark.Waiting, PlayMark.Waiting, PlayMark.Running, PlayMark.Waiting), shown.map { it.mark })
        assertEquals(listOf("homePlacesStarting", "homePlacesStarting", "homePlacesRunning", "the control's word"), shown.map { it.label })
        assertEquals(emptyList(), shown.mapNotNull { it.onClick })
    }

    @Tag("integration")
    @Test
    fun `a card with a start is pressed for it, one that starts nothing now for nothing, and one without opens what it did`() {
        fun press(start: CardStart?) = TestScene(400, 160) {
            NxThemed(Themes.default, dark = true) { TwoToneCard("Base", 400.dp, { pressed += "open" }, start = start, picture = {}) {} }
        }.use { scene ->
            scene.render(0L).close()
            scene.click(Offset(200f, 60f))
        }
        press(card(control()))
        press(card(control(), PackLaunch.Running))
        press(null)
        assertEquals(listOf("start", "open"), pressed)
    }
}
