package dev.hivens.home.page

import dev.hivens.i18n.api.Strings
import dev.hivens.pack.ui.kit.LaunchControl
import dev.hivens.packs.api.PackLaunch
import dev.hivens.ui.nx.PlayMark

/** What a card that starts a game has on it: the [mark] with the [label] for it, and [onClick], null where a press starts nothing now. */
internal class CardStart(val mark: PlayMark, val label: String, val onClick: (() -> Unit)?)

/**
 * A card that starts its pack by [start]. Whether it can be started is the word of its launch [control], which leads to the
 * sign-in where nobody is signed in, and while its game is on its way or up, [launch], the card only shows that.
 */
internal fun cardStart(control: LaunchControl, launch: PackLaunch?, s: Strings, start: () -> Unit): CardStart = when (launch) {
    PackLaunch.Running -> CardStart(PlayMark.Running, s.text("homePlacesRunning"), null)
    PackLaunch.Preparing, is PackLaunch.Downloading -> CardStart(PlayMark.Waiting, s.text("homePlacesStarting"), null)
    PackLaunch.Stopping -> CardStart(PlayMark.Waiting, control.label, null)
    PackLaunch.Failed, null -> when {
        control.block == null -> CardStart(PlayMark.Ready, control.label, start)
        control.actionable -> CardStart(PlayMark.Ready, control.label, control.onClick)
        else -> CardStart(PlayMark.Off, control.label, null)
    }
}
