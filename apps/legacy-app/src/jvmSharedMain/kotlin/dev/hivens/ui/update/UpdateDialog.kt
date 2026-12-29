package dev.hivens.ui.update

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import dev.hivens.ui.nx.NxVerticalScrollbar
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxDialog
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.ReleaseNotes
import dev.hivens.ui.press.Button
import dev.hivens.ui.press.NxButtonDefaults
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status
import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.LinkView
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.api.UpdateView
import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import kotlin.math.roundToInt
import kotlin.system.exitProcess

/**
 * The launcher update's dialog, drawn from [view] as the update publishes it: what the new version brings, how far it
 * has come and over what kind of line, and the one action that moves it on. Fetching is asked for here where the
 * person is asked first, and a version that is ready is started from here. Closing the dialog leaves the update going.
 *
 * A critical or mandatory update cannot be closed from the backdrop, and a mandatory one offers to quit instead of later.
 * A critical one holds the person until they ask for it and no longer: with no network it would hold them for good.
 * One that did not start holds nobody, and is given another start where the person asks for it.
 */
@Composable
fun UpdateDialog(view: UpdateView, onDismiss: () -> Unit) {
    val s = nexiraStrings()
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val fetch = rememberScopedAction(UpdateKeys.Fetch)
    val restart = rememberScopedAction(UpdateKeys.Restart)
    val check = rememberScopedAction(UpdateKeys.Check)
    val primaryFocus = remember { FocusRequester() }

    val phase = view.phase
    val givenUp = phase as? UpdatePhase.RolledBack
    val mandatory = (view.urgency as? UpdateUrgency.Mandatory)?.takeIf { givenUp == null }
    val blocking = mandatory != null || view.urgency == UpdateUrgency.Critical && phase == UpdatePhase.Available
    val ready = phase == UpdatePhase.Ready
    val working = phase is UpdatePhase.Fetching || phase == UpdatePhase.Assembling || phase == UpdatePhase.WaitingForNetwork


    val title = when {
        givenUp != null -> s.text("updateGivenUpTitle", givenUp.from)
        ready -> s.text("updateReadyTitle")
        mandatory != null -> s.text("updateTitleMandatory")
        view.urgency == UpdateUrgency.Critical -> s.text("updateTitleCritical")
        else -> s.text("updateTitle")
    }
    NxDialog(onDismissRequest = { if (!blocking) onDismiss() }, paneTitle = title) {
        // Focus follows the action that moves the update on, so Enter takes it without the mouse.
        LaunchedEffect(phase::class) {
            if (!working) {
                val _ = runCatching { primaryFocus.requestFocus() }
            }
        }
        Box(Modifier.sizeIn(minWidth = 280.dp, maxWidth = 560.dp), propagateMinConstraints = true) {
            NxSurface(kind = SurfaceKind.Dialog, modifier = Modifier.width(700.dp).wrapContentHeight(), shape = NxShapes.sheet) {
                Column(Modifier.padding(24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Symbol(
                            icon = if (blocking && !ready || givenUp != null) NxIcon.Warning else NxIcon.CloudDownload,
                            contentDescription = null,
                            tint = when {
                                givenUp != null -> NxColor.status(Status.Warning)
                                blocking && !ready -> NxColor.status(Status.Error)
                                else -> NxColor.lead()
                            },
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            NxText(title, style = NxType.titleLarge, color = if (blocking && !ready) NxColor.status(Status.Error) else NxInk.main, fontWeight = FontWeight.Bold)
                            NxText(if (givenUp != null) s.text("updateGivenUpStays", view.running) else s.text("updateVersion", view.target.orEmpty()), style = NxType.bodySmall, color = NxInk.quiet)
                        }
                    }

                    if (blocking && !ready) {
                        Spacer(Modifier.height(16.dp))
                        Banner(
                            when {
                                mandatory == null -> s.text("updateCriticalBanner")
                                mandatory.reason.isNullOrBlank() -> s.text("updateMandatoryBanner")
                                else -> s.text("updateMandatoryBannerWithReason", mandatory.reason)
                            },
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    NxDivider(color = NxInk.line)
                    Spacer(Modifier.height(16.dp))

                    if (givenUp != null) DidNotStart(givenUp.reason) else Highlights(view.notes)

                    AnimatedVisibility(visible = working, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Progress(phase, view.link)
                    }

                    (phase as? UpdatePhase.Failed)?.let { failed ->
                        Banner(
                            title = s.text("updateErrorTitle"),
                            text = failed.reason.ifBlank { s.text("updateErrorUnknown") } + if (failed.retrying) "\n" + s.text("updateRetriesItself") else "",
                        )
                        Spacer(Modifier.height(16.dp))
                    }

                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val page = view.page
                        if (page != null && openUrl != null) {
                            TextButton(onClick = { openUrl(page) }) {
                                Symbol(icon = NxIcon.OpenInNew, contentDescription = null, tint = NxInk.quiet, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                NxText(s.text("updateViewOnGitHub"), color = NxInk.quiet)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (!blocking || ready) {
                            TextButton(onClick = onDismiss) { NxText(s.text("updateLater"), color = NxInk.quiet) }
                            Spacer(Modifier.width(8.dp))
                        }
                        if (mandatory != null && !ready) {
                            TextButton(onClick = { exitProcess(0) }) { NxText(s.text("updateExit"), color = NxInk.quiet) }
                            Spacer(Modifier.width(8.dp))
                        }
                        when {
                            ready && restart != null -> Primary(s.text("updateInstall"), NxColor.status(Status.Success), primaryFocus, restart)
                            phase == UpdatePhase.Available && fetch != null ->
                                Primary(
                                    if (blocking) s.text("updateDownloadNow") else s.text("updateDownload"),
                                    if (blocking) NxColor.status(Status.Error) else NxColor.lead(),
                                    primaryFocus,
                                    fetch,
                                )
                            givenUp != null && fetch != null -> Primary(s.text("updateTryAgain"), NxColor.lead(), primaryFocus, fetch)
                            phase is UpdatePhase.Failed && check != null -> Primary(s.text("updateRetry"), NxColor.lead(), primaryFocus, check)
                            working -> {
                                val fill = NxColor.wash(NxColor.lead(), 0.5f)
                                Button(onClick = {}, enabled = false, colors = NxButtonDefaults.buttonColors(disabledContainerColor = fill), shape = NxShapes.control) {
                                    NxText(s.text("updateDownloading"), color = NxColor.on(fill))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** What the new version brings. The notes run long, so the box shows where in them the reader is and gives a bar to drag. */
@Composable
private fun Highlights(notes: String?) {
    val s = nexiraStrings()
    NxText(s.text("updateHighlights"), style = NxType.titleSmall, color = NxInk.main, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    val notesScroll = rememberScrollState()
    val notesHover = remember { MutableInteractionSource() }
    val notesHovered by notesHover.collectIsHoveredAsState()
    NxSurface(kind = SurfaceKind.Field, modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).hoverable(notesHover)) {
        ReleaseNotes(
            markdown = notes?.takeIf { it.isNotBlank() } ?: s.text("updateNoChangelog"),
            modifier = Modifier.padding(12.dp).verticalScroll(notesScroll),
        )
        NxVerticalScrollbar(
            state = notesScroll,
            revealed = notesHovered || notesScroll.isScrollInProgress,
            modifier = Modifier.align(Alignment.CenterEnd).matchParentSize().wrapContentWidth(Alignment.End),
        )
    }
    Spacer(Modifier.height(16.dp))
}

/** Why the version did not start and what can be done about it, in place of what it brings. */
@Composable
private fun DidNotStart(reason: String) {
    val s = nexiraStrings()
    if (reason.isNotBlank()) {
        NxText(reason, style = NxType.bodyLarge, color = NxInk.main)
        Spacer(Modifier.height(8.dp))
    }
    NxText(s.text("updateGivenUpHint"), style = NxType.bodyMedium, color = NxInk.quiet)
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun Primary(label: String, fill: Color, focus: FocusRequester, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.focusRequester(focus), colors = NxButtonDefaults.buttonColors(containerColor = fill), shape = NxShapes.control) {
        NxText(label, color = NxColor.on(fill), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Banner(text: String, title: String? = null) {
    val fill = NxColor.wash(NxColor.status(Status.Error), 0.1f)
    OnFill(fill) {
        Box(Modifier.fillMaxWidth().background(fill, NxShapes.card).padding(12.dp)) {
            Column {
                title?.let { NxText(it, style = NxType.titleSmall, color = NxColor.status(Status.Error), fontWeight = FontWeight.Bold) }
                NxText(text, style = NxType.bodyMedium, color = NxColor.status(Status.Error), fontWeight = if (title == null) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}

/** How far the update has come: bytes and speed while it fetches, what the line is like, and the wait for a network. */
@Composable
private fun Progress(phase: UpdatePhase, link: LinkView?) {
    val s = nexiraStrings()
    Column {
        when (phase) {
            is UpdatePhase.Fetching -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NxText(
                        text = if (phase.total > 0) "%.1f / %.1f MB".format(phase.done.mb(), phase.total.mb()) else "%.1f MB".format(phase.done.mb()),
                        style = NxType.bodySmall,
                        color = NxInk.quiet,
                    )
                    link?.takeIf { it.smoothedBytesPerSecond > 0 }?.let {
                        NxText("%.2f MB/s".format(it.smoothedBytesPerSecond.mb()), style = NxType.bodySmall, color = NxColor.lead(), fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val progress = if (phase.total > 0) (phase.done.toFloat() / phase.total).coerceIn(0f, 1f) else null
                NxProgressBar(progress, height = 8.dp)
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    NxText(linkLine(link) { key, args -> s.text(key, *args) }.orEmpty(), style = NxType.bodySmall, color = NxInk.quiet, modifier = Modifier.weight(1f))
                    progress?.let { NxText("${(it * 100).roundToInt()}%", style = NxType.bodySmall, color = NxInk.quiet) }
                }
            }
            UpdatePhase.Assembling -> {
                NxText(s.text("updateAssembling"), style = NxType.bodySmall, color = NxInk.quiet)
                Spacer(Modifier.height(8.dp))
                NxProgressBar(null, height = 8.dp)
            }
            UpdatePhase.WaitingForNetwork -> NxText(s.text("updateWaitingForNetwork"), style = NxType.bodySmall, color = NxInk.quiet)
            else -> Unit
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** What to say about the line under the bar: how much is left, or why it is slow. Null where there is nothing to say yet. */
private fun linkLine(link: LinkView?, text: (String, Array<out Any>) -> String): String? {
    link ?: return null
    return when (link.quality) {
        LinkQuality.Unstable -> text("updateLinkUnstable", emptyArray())
        LinkQuality.Slow -> listOfNotNull(text("updateLinkSlow", emptyArray()), eta(link.etaSeconds, text)).joinToString(" ")
        else -> eta(link.etaSeconds, text)
    }
}

private fun eta(seconds: Long?, text: (String, Array<out Any>) -> String): String? = when {
    seconds == null -> null
    seconds >= 90 -> text("updateEtaMinutes", arrayOf(((seconds + 30) / 60).toString()))
    else -> text("updateEtaSeconds", arrayOf(seconds.toString()))
}

private fun Long.mb(): Double = this / 1024.0 / 1024.0
