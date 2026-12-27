package dev.hivens.catalogue.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.InstallProblem
import dev.hivens.catalogue.api.InstallRefusal
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.catalogue.api.SkipReason
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.pack.ui.kit.loaderLabel
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status

// What an install from the catalogue says on the way: the action a card carries and the phases it moves through, why a
// project was left out or refused, and what the last install from a project's page came to, under its button.

/** What a pack runs, as a reader would write it: "NeoForge 1.21.1". */
@Composable
fun runtimeLabel(mcVersion: String, loader: String): String =
    listOf(loader.takeIf { it.isNotBlank() }?.let { loaderLabel(it) }, mcVersion.takeIf { it.isNotBlank() })
        .filterNotNull()
        .joinToString(" ")

fun InstallProblem.label(s: Strings): String = when (this) {
    InstallProblem.NoBuild -> s.text("installTargetNoBuild")
    is InstallProblem.Refused -> when (reason) {
        InstallRefusal.GameRunning -> s.text("installRefusedGameRunning")
        InstallRefusal.Busy -> s.text("installRefusedBusy")
    }
    InstallProblem.NotLanded -> s.text("contentInstallFailed")
    is InstallProblem.LeftOut -> reason.reason(s)
    InstallProblem.SourceCannotInstall -> s.text("installSourceCannotInstall")
}

/**
 * Where a card stands after this. A refusal is no failure of the install: the pack was in use, so the same action is
 * offered as before, and never as a retry.
 */
val InstallProblem.phase: CardPhase get() = if (this is InstallProblem.Refused) CardPhase.Offered else CardPhase.Failed

/** What the line that says this is coloured by. */
val InstallProblem.tone: Status get() = if (this is InstallProblem.Refused) Status.Warning else Status.Error

/** Why an install left a project out, in the reader's words. */
fun SkipReason.reason(s: Strings): String = when (this) {
    SkipReason.NoBuild -> s.text("installTargetNoBuild")
    SkipReason.LookupFailed -> s.text("installSkipLookupFailed")
    SkipReason.NotPlaceable -> s.text("installSkipNotPlaceable")
    SkipReason.NotAllowed -> s.text("installTargetNotTaken")
    SkipReason.NameTaken -> s.text("installSkipNameTaken")
    SkipReason.Failed -> s.text("contentInstallFailed")
    SkipReason.NotAttempted -> s.text("installSkipNotAttempted")
    SkipReason.TooDeep -> s.text("installSkipTooDeep")
    SkipReason.PackOwned -> s.text("installSkipPackOwned")
    SkipReason.SwitchedOff -> s.text("installSkipSwitchedOff")
    SkipReason.Present, SkipReason.AlreadyInstalled -> ""
}

/** Where a card's install stands. [AfterGame] is offered as well, for once the game of the pack is closed. */
enum class CardPhase { Offered, AfterGame, Working, Installed, Failed }

/** What a card offers where the game of its pack [holds] the install up, see [rememberGameHolds]. */
fun CardPhase.heldUp(holds: Boolean): CardPhase = if (holds && this == CardPhase.Offered) CardPhase.AfterGame else this

/**
 * Whether the game of the pack [packId] holds up an install into it. It does for a mod, since a game reads its mods once,
 * as it starts, and holds up no resource pack and no shader.
 */
@Composable
fun rememberGameHolds(packId: String?, mod: Boolean): Boolean {
    val launch = rememberScopedSource(PackKeys.Launches).valueOrNull()?.let { it[packId] }
    return mod && launch != null && launch != PackLaunch.Failed
}

/**
 * A card's install, in the catalogue's outlined accent: offered, now or for after the
 * game, under way with a spinner, done and disabled, or failed with the action offered again.
 *
 * One control changing what it says rather than four controls swapped in and out,
 * so the eye stays on the place it clicked. A failure keeps the action and the
 * card says why under its summary: silence after a click reading as success is the
 * failure this replaced.
 */
@Composable
fun CardInstall(phase: CardPhase, onInstall: () -> Unit) {
    val s = strings(CatalogueKitModule.ID)
    // Resolved here: a role is read in composition, and the transition is built outside it.
    val tap = Motion.tap
    // As wide as the widest of what it can say, so its edge stays where the reader pressed.
    val said = listOf("browseDetailInstallButton", "installAfterGame", "modPageInstalling", "installInstalled", "contentInstallRetry").map { s.text(it) }
    Box(contentAlignment = Alignment.CenterEnd) {
        said.forEach { RoomFor(it) }
        AnimatedContent(
            targetState    = phase,
            modifier       = Modifier.matchParentSize(),
            transitionSpec = {
                (fadeIn(tap.of()) + scaleIn(tap.of(), initialScale = 0.9f)) togetherWith
                    fadeOut(tap.of()) using SizeTransform(clip = false) { _, _ -> tap.of() }
            },
            contentAlignment = Alignment.CenterEnd,
            label          = "cardInstall",
        ) { p ->
            when (p) {
                CardPhase.Offered -> OutlinedAction(s.text("browseDetailInstallButton"), NxColor.lead(), NxColor.lead(), onClick = onInstall) {
                    Symbol(NxIcon.Download, contentDescription = null, tint = NxColor.lead(), size = ACTION_ICON)
                }
                CardPhase.AfterGame -> NxTooltip(s.text("installAfterGameHint")) {
                    OutlinedAction(s.text("installAfterGame"), NxColor.lead(), NxColor.lead(), onClick = onInstall) {
                        Symbol(NxIcon.HourglassEmpty, contentDescription = null, tint = NxColor.lead(), size = ACTION_ICON)
                    }
                }
                CardPhase.Working -> OutlinedAction(s.text("modPageInstalling"), NxInk.line, NxInk.quiet, onClick = null) {
                    NxSpinner(color = NxColor.lead(), strokeWidth = 2.dp, modifier = Modifier.size(ACTION_ICON - 2.dp))
                }
                CardPhase.Installed -> OutlinedAction(s.text("installInstalled"), NxInk.line, NxInk.quiet, onClick = null) {
                    Symbol(NxIcon.Check, contentDescription = null, tint = NxColor.lead(), size = ACTION_ICON)
                }
                CardPhase.Failed -> OutlinedAction(s.text("contentInstallRetry"), NxColor.status(Status.Error), NxColor.status(Status.Error), onClick = onInstall) {
                    Symbol(NxIcon.Refresh, contentDescription = null, tint = NxColor.status(Status.Error), size = ACTION_ICON)
                }
            }
        }
    }
}

/** Holds the room an [OutlinedAction] saying [label] takes, and draws nothing. */
@Composable
private fun RoomFor(label: String) {
    Row(Modifier.alpha(0f).clearAndSetSemantics {}.padding(horizontal = 12.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.size(ACTION_ICON))
        NxText(label, style = NxType.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * The outlined pill a card's action is drawn as: [edge] for the outline, [ink] for
 * the label. With no [onClick] it is a statement rather than a control, so the
 * outline dims and nothing answers the pointer.
 */
@Composable
private fun OutlinedAction(
    label: String,
    edge: Color,
    ink: Color,
    onClick: (() -> Unit)?,
    leading: @Composable () -> Unit,
) {
    val shape = NxShapes.control
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val fill by animateColorAsState(
        targetValue   = if (hovered && onClick != null) NxColor.wash(edge, 0.14f) else Color.Transparent,
        animationSpec = Motion.tap.of(),
        label         = "actionFill",
    )
    Row(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(fill)
            .border(1.dp, edge.copy(alpha = if (onClick != null) 0.85f else 0.5f), shape)
            .hoverable(interaction, enabled = onClick != null)
            .then(if (onClick != null) Modifier.layerTrigger().clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        leading()
        NxText(label, style = NxType.labelLarge, color = ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * What there is to say of an install from this page, under its button: that it has to wait
 * for the game, and what the last one came to. The project page's header and a single
 * build's page both draw it.
 */
@Composable
fun InstallNotes(state: ProjectPageView) {
    val s = strings(CatalogueKitModule.ID)
    val offered = state.install is InstallOffer.Install && !state.installing
    val held = rememberGameHolds(state.packId, mod = state.project?.projectType == ProjectTypes.MOD)
    if (offered && held && state.installRefusal == null) {
        NxText(s.text("installAfterGameHint"), style = NxType.labelSmall, color = NxInk.quiet)
    }
    // Why nothing happened, under the button that was pressed, naming the
    // two things that decided it. Without this the click did nothing and
    // said nothing, which reads as the launcher having ignored it.
    if (state.installNoBuild) {
        // Names the axes that are actually KNOWN. Filling a blank one with
        // the unknown placeholder produced "no build for Unknown / Unknown",
        // which is a sentence about our own ignorance rather than about
        // the pack.
        val target = listOf(state.packMcVersion, state.packLoader.takeIf { it.isNotBlank() }?.let { loaderLabel(it) }.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" / ")
        NxText(
            if (target.isBlank()) s.text("modPageNoBuildAny") else s.text("modPageNoBuildFor", target),
            style = NxType.labelSmall,
            color = NxColor.status(Status.Warning),
        )
    }
    // Said under the button, where the click was. A mod that landed without
    // something it requires is installed and will not run, and this is the
    // only place on the page that would ever mention it.
    if (state.installMissing.isNotEmpty()) {
        NxText(
            s.text("modPageInstallMissing", state.installMissing.size),
            style = NxType.labelSmall,
            color = NxColor.status(Status.Warning),
        )
    }
    // Each one by name and why, because the count alone sends the reader
    // looking for what it means. A long list stops at a few; the rest is a
    // count, since a column of twenty reasons under a button is not read.
    state.installLeftOut.take(MAX_LEFT_OUT_LINES).forEach { left ->
        NxText(
            s.text("installSkipLine", left.title, left.reason.reason(s)),
            style = NxType.labelSmall,
            color = NxInk.quiet,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = LEFT_OUT_MEASURE),
        )
    }
    // Why nothing ran, said where the click was. A refused install and a
    // broken one are different things to do something about.
    state.installRefusal?.let { refusal ->
        NxText(
            InstallProblem.Refused(refusal).label(s),
            style = NxType.labelSmall,
            color = NxColor.status(Status.Warning),
        )
    }
}

/** How many left-out projects are named under the button before the rest is only counted. */
private const val MAX_LEFT_OUT_LINES = 3
private val LEFT_OUT_MEASURE = 320.dp

/** The action icon of a card's install. */
private val ACTION_ICON = 16.dp
