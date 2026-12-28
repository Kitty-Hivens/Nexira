package dev.hivens.media.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.media.api.MediaApi
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxContextMenu
import dev.hivens.ui.nx.NxMenuAlign
import dev.hivens.ui.nx.NxMenuDivider
import dev.hivens.ui.nx.NxMenuItem
import dev.hivens.ui.nx.NxMenuMark

/** What a video can be set to and done with beside its controls, each null where it cannot be told now. */
internal class Settings(
    /** The best first, and none for a video that is one file. */
    val qualities: List<Int> = emptyList(),
    val quality: Int? = null,
    val setQuality: ((Int) -> Unit)? = null,
    val rate: Float = 1f,
    val setRate: ((Float) -> Unit)? = null,
    val loop: Boolean = false,
    val setLoop: ((Boolean) -> Unit)? = null,
    val browse: (() -> Unit)? = null,
    val copyLink: (() -> Unit)? = null,
    val quick: Boolean = false,
    val setQuick: ((Boolean) -> Unit)? = null,
    val facts: Boolean = false,
    val setFacts: ((Boolean) -> Unit)? = null,
)

private enum class Leaf { All, Quality, Speed }

/**
 * The three dots and what is behind them. A question with several answers is a leaf of the same menu, with the way back at its
 * top, so it stands where the first one does. [onOpen] is told whether any of it is on screen.
 */
@Composable
internal fun More(settings: Settings, size: Dp, room: Dp, align: NxMenuAlign = NxMenuAlign.Start, onOpen: (Boolean) -> Unit) {
    val s = strings(MediaApi.ID)
    var open by remember { mutableStateOf(false) }
    var leaf by remember { mutableStateOf(Leaf.All) }
    val tell by rememberUpdatedState(onOpen)
    val done = { what: () -> Unit ->
        open = false
        what()
    }
    Box {
        Glyph(NxIcon.MoreVert, s.text("videoMore"), size, room = room) {
            leaf = Leaf.All
            open = true
        }
        NxContextMenu(open, onDismissRequest = { open = false }, align = align, minWidth = 240.dp, onShownChange = { tell(it) }) {
            when (leaf) {
                Leaf.All -> Everything(settings, onLeaf = { leaf = it }, done)
                Leaf.Quality -> Answers(s.text("videoQuality"), settings.qualities.map { it to qualityName(it) }, settings.quality, onBack = { leaf = Leaf.All }) { picked -> done { settings.setQuality?.invoke(picked) } }
                Leaf.Speed -> Answers(s.text("videoSpeed"), RATES.map { it to rateName(it) }, settings.rate, onBack = { leaf = Leaf.All }) { picked -> done { settings.setRate?.invoke(picked) } }
            }
        }
    }
}

@Composable
private fun Everything(settings: Settings, onLeaf: (Leaf) -> Unit, done: (() -> Unit) -> Unit) {
    val s = strings(MediaApi.ID)
    if (settings.quality != null && settings.setQuality != null) {
        NxMenuItem(s.text("videoQuality"), icon = NxIcon.Tune, hint = qualityName(settings.quality)) { onLeaf(Leaf.Quality) }
    }
    if (settings.setRate != null) NxMenuItem(s.text("videoSpeed"), icon = NxIcon.Speed, hint = rateName(settings.rate)) { onLeaf(Leaf.Speed) }
    // A switch leaves the menu open, so its mark is seen to come and go.
    settings.setLoop?.let { set -> NxMenuItem(s.text("videoRepeat"), icon = NxIcon.Repeat, selected = settings.loop) { set(!settings.loop) } }
    if (settings.browse != null || settings.copyLink != null) NxMenuDivider()
    settings.browse?.let { NxMenuItem(s.text("videoOpenInBrowser"), icon = NxIcon.OpenInNew) { done(it) } }
    settings.copyLink?.let { NxMenuItem(s.text("videoCopyLink"), icon = NxIcon.ContentCopy) { done(it) } }
    if (settings.setQuick != null || settings.setFacts != null) NxMenuDivider()
    settings.setQuick?.let { set -> NxMenuItem(s.text("videoQuick"), icon = QUICK, selected = settings.quick) { set(!settings.quick) } }
    settings.setFacts?.let { set -> NxMenuItem(s.text("videoFacts"), icon = FACTS, selected = settings.facts) { set(!settings.facts) } }
}

/** One question with its answers, the one in force marked. */
@Composable
private fun <T> Answers(question: String, answers: List<Pair<T, String>>, now: T?, onBack: () -> Unit, onPick: (T) -> Unit) {
    NxMenuItem(question, icon = NxIcon.ArrowBack, mark = NxMenuMark.None, onClick = onBack)
    NxMenuDivider()
    for ((answer, name) in answers) NxMenuItem(name, selected = answer == now) { onPick(answer) }
}

internal fun qualityName(quality: Int): String = "${quality}p"

@Composable
internal fun rateName(rate: Float): String = if (rate == 1f) strings(MediaApi.ID).text("videoSpeedUsual") else rate.toString().removeSuffix(".0") + "\u00D7"

private val RATES = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
private val FACTS = IconKey.named("analytics")
private val QUICK = IconKey.named("science")
