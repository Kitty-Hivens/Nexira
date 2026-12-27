package dev.hivens.about.page

import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import dev.hivens.ui.press.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxShapes
import java.time.Instant
import java.time.ZoneOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.hivens.about.page.generated.resources.Res
import dev.hivens.about.page.generated.resources.feather
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxIconButton
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.WidthClass
import dev.hivens.ui.nx.widthClassFor
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.system.api.SystemKeys
import dev.hivens.widget.model.Widget
import org.jetbrains.compose.resources.painterResource

/**
 * The whole page about the launcher as one sheet, read from the top down the way the last page of a book is: who made
 * it and what it says of itself, who helped, and what it is made with and runs on.
 *
 * One widget rather than the cards arranged in two columns, because the sheet is one composition. The cards stay for
 * anybody who lays the page out by hand, and draw from the same pieces as this does.
 *
 * It scrolls its own content, so its sizes are declared: an unbounded slot is filled from the ceiling.
 */
@Widget(
    id = "about.colophon",
    displayName = "widget.about.colophon",
    minWidth = 360, minHeight = 320,
    prefWidth = 960, prefHeight = 900,
    maxWidth = 2400, maxHeight = 2400,
)
@Composable
fun AboutColophonWidget() = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    Colophon()
}

@Composable
private fun Colophon() {
    val s = strings(AboutPageModule.ID)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = widthClassFor(maxWidth) != WidthClass.Compact
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 48.dp else 20.dp)
                .padding(top = if (wide) 44.dp else 24.dp, bottom = FloatingRoom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = SHEET_WIDTH).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Masthead(s)
                Ornament()
                Signatures(s)
                Spacer(Modifier.height(36.dp))
                Thanks(s)
                Ornament()
                Footer(s)
                Spacer(Modifier.height(18.dp))
                MachineDrawer(s)
            }
        }
    }
}

/** The feather, the name, the motto in the hand it is written in, which build this is, and where the launcher lives. */
@Composable
private fun Masthead(s: Strings) {
    Image(
        painter            = painterResource(Res.drawable.feather),
        contentDescription = s.text("aboutLogoDesc"),
        modifier           = Modifier.size(112.dp),
        colorFilter        = ColorFilter.tint(NxColor.lead()),
    )
    Spacer(Modifier.height(18.dp))
    NxText(
        text       = AppInformation.found.name,
        style      = NxType.displaySmall,
        fontWeight = FontWeight.Black,
        color      = NxInk.main,
    )
    Spacer(Modifier.height(4.dp))
    NxText(
        text       = s.text("aboutDescription"),
        style      = NxType.headlineMedium,
        fontFamily = scriptFace(s.locale.language),
        color      = NxColor.lead(),
        textAlign  = TextAlign.Center,
    )
    Spacer(Modifier.height(16.dp))
    Build(s)
    Spacer(Modifier.height(24.dp))
    Links(s)
}

/**
 * The version that runs and when its commit was made, on one quiet line, and the newer one where the launcher's own
 * update knows of it. The update's dialog says the rest, so this only opens it, named for where the update stands: one
 * that is ready says so, one that has to be installed is drawn as the warning it is, and one that did not start is not
 * offered. One with no build for this computer is a line and no button.
 */
@Composable
private fun Build(s: Strings) {
    val version = remember { "v" + AppInformation.found.version.removePrefix("v") }
    val built = remember(s.locale) { buildDate(s.locale) }
    // No mark between the two: they part by their faces, and a mark left at the end of a line on a narrow sheet read as
    // a stray dot.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalArrangement   = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        // A line may part after a hyphen of a long build's version and not in the middle of its hash.
        NxText(version.replace("-", "-\u200B"), style = NxType.bodySmall, fontFamily = NxType.mono, color = NxInk.main, textAlign = TextAlign.Center)
        NxText(s.text("aboutBuildDate", built), style = NxType.bodySmall, color = NxInk.quiet)
    }

    val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
    val details = rememberScopedAction(UpdateKeys.ShowDetails) ?: return
    val target = view.target ?: return
    if (view.phase is UpdatePhase.UpToDate || view.phase is UpdatePhase.Unavailable) return
    val named = "v" + target.removePrefix("v")
    if (view.phase == UpdatePhase.NotBuiltHere) {
        Spacer(Modifier.height(12.dp))
        NxText(s.text("aboutNewVersionNotBuilt", named), style = NxType.bodySmall, color = NxInk.quiet, textAlign = TextAlign.Center)
        return
    }
    val ready = view.phase == UpdatePhase.Ready
    val givenUp = view.phase is UpdatePhase.RolledBack
    val urgent = view.urgency != UpdateUrgency.Normal && !ready && !givenUp
    Spacer(Modifier.height(12.dp))
    NxButton(
        label   = when {
            givenUp -> s.text("aboutNewVersionGivenUp", named)
            ready -> s.text("aboutNewVersionReady", named)
            urgent -> s.text("aboutNewVersionUrgent", named)
            else -> s.text("aboutNewVersion", named)
        },
        onClick = details,
        style   = if (urgent) NxButtonStyle.Destructive else NxButtonStyle.Secondary,
        icon    = when {
            givenUp -> NxIcon.Warning
            ready -> NxIcon.RestartAlt
            else -> NxIcon.Download
        },
        compact = true,
    )
}

/** Where the launcher's source, its issues and its releases are. */
@Composable
private fun Links(s: Strings) {
    val openUrl = rememberScopedCommand(SystemKeys.OpenUrl)
    val repository = "https://github.com/" + AppInformation.found.repository
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement   = Arrangement.spacedBy(10.dp),
    ) {
        LinkChip(s.text("aboutLinkGithub"), NxIcon.Code, openUrl?.let { open -> { open(repository) } })
        LinkChip(s.text("aboutLinkBugReport"), NxIcon.BugReport, openUrl?.let { open -> { open("$repository/issues") } })
        LinkChip(s.text("aboutLinkReleases"), NxIcon.Download, openUrl?.let { open -> { open("$repository/releases") } })
    }
}

@Composable
private fun LinkChip(label: String, icon: IconKey, open: (() -> Unit)?) {
    NxButton(
        label   = label,
        onClick = open ?: {},
        enabled = open != null,
        style   = NxButtonStyle.Tertiary,
        icon    = icon,
        compact = true,
    )
}

/**
 * Who made the launcher and who helped, as the signatures under a letter: each name written by hand over a rule, with
 * what they did under it and their picture beside the name as a seal. The maker signs alone, the testers stand under
 * the thanks, which the thanks to the player then closes. They wrap onto further lines on a narrow screen.
 */
@Composable
private fun Signatures(s: Strings) {
    Signature(CREATOR_SIGNATURE, CREATOR_LOGIN, s.text("aboutRoleCreator"), s, first = true)
    Spacer(Modifier.height(36.dp))
    NxText(
        text          = s.text("aboutSectionThanks").uppercase(s.locale),
        style         = NxType.labelMedium,
        letterSpacing = 2.sp,
        color         = NxInk.quiet,
    )
    Spacer(Modifier.height(18.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
        verticalArrangement   = Arrangement.spacedBy(28.dp),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        TESTERS.forEach { login -> Signature(login, login, s.text("aboutRoleTester"), s, first = false) }
    }
}

/**
 * One signature. The name is written in the Latin script face in every language, since a name is written as its owner
 * writes it, and the Japanese face is cut to the Japanese lines alone.
 */
@Composable
private fun Signature(name: String, login: String, role: String, s: Strings, first: Boolean) {
    Column(Modifier.width(IntrinsicSize.Max).widthIn(min = if (first) 230.dp else 170.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(login, if (first) 30.dp else 26.dp)
            Spacer(Modifier.width(10.dp))
            NxText(
                text       = name,
                style      = if (first) NxType.headlineMedium else NxType.headlineSmall,
                fontFamily = signatureFace(),
                color      = if (first) NxColor.lead() else NxInk.main,
                maxLines   = 1,
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(NxInk.line.copy(alpha = 0.35f)))
        Spacer(Modifier.height(6.dp))
        NxText(
            text          = role.uppercase(s.locale),
            style         = NxType.labelSmall,
            letterSpacing = 1.5.sp,
            color         = NxInk.quiet,
        )
    }
}

/**
 * The thanks to the player, written by hand after the signatures as a postscript: a line, and its reason set in under
 * it. Centred as a block, so the reason keeps its indent from the line above it rather than each being centred alone.
 */
@Composable
private fun Thanks(s: Strings) {
    val hand = scriptFace(s.locale.language)
    Column {
        NxText(
            text       = s.text("aboutThanksUsersLead"),
            style      = NxType.headlineSmall,
            fontFamily = hand,
            color      = NxColor.lead(),
        )
        NxText(
            text       = s.text("aboutThanksUsersWhy"),
            style      = NxType.headlineSmall,
            fontFamily = hand,
            color      = NxInk.main,
            modifier   = Modifier.padding(start = 44.dp),
        )
    }
}

/**
 * The last line of the sheet, small: who holds the copyright and since when, the licence, and the way to the
 * licences the launcher and what it carries are under.
 */
@Composable
private fun Footer(s: Strings) {
    var licences by rememberSaveable { mutableStateOf(false) }
    val year = remember { commitYear() }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        NxText("© $year $COPYRIGHT_HOLDER", style = NxType.bodySmall, color = NxInk.quiet)
        Dot()
        NxText("GPLv3", style = NxType.bodySmall, color = NxInk.quiet)
        Dot()
        NxText(
            text     = s.text("aboutLicenses"),
            style    = NxType.bodySmall,
            color    = NxColor.lead(),
            modifier = Modifier
                .clip(NxShapes.control)
                .clickable { licences = true }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
    if (licences) LicensesOverlay(onClose = { licences = false })
}

/** The year of the commit the build was made from, or of the clock where the build stamped none. */
private fun commitYear(): Int {
    val millis = AppInformation.found.committedAt ?: System.currentTimeMillis()
    return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).year
}

/**
 * The machine the launcher runs on, folded into a small handle, `‹•›`, at the foot of the sheet: what a report of a fault
 * asks for, and nothing a reader of the sheet needs to see. A press stretches the handle into one low line, the brackets
 * moving apart and the mark staying in the middle: what draws on its left, what runs the launcher on its right, each
 * fact cut short to its point, each half wrapping onto a second line within its share where the line is short. On a
 * compact width the halves stand above and below the mark. The whole of it goes on the clipboard from the button beside it.
 */
@Composable
private fun MachineDrawer(s: Strings) {
    val rows = rememberSystemRows() ?: return
    val copy = rememberScopedCommand(SystemKeys.CopyText)
    var open by rememberSaveable { mutableStateOf(false) }
    val drawing = rows.filter { it.side == SystemSide.Drawing }
    val running = rows.filter { it.side == SystemSide.Running }
    val band by animateColorAsState(if (open) NxInk.line.copy(alpha = 0.07f) else NxInk.line.copy(alpha = 0f), Motion.reveal.of())
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val oneLine = widthClassFor(maxWidth) != WidthClass.Compact
        BesideTheHandle(
            keepRoom = copy != null && oneLine,
            handle = {
                Row(
                    modifier = Modifier
                        .clip(NxShapes.card)
                        .background(band)
                        .clickable(onClickLabel = s.text("aboutSystemHandle")) { open = !open }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Symbol(NxIcon.ChevronLeft, null, tint = NxInk.quiet, modifier = Modifier.size(16.dp))
                    if (oneLine) {
                        AroundTheMark(
                            left   = { Unfolding(open, from = Alignment.End) { Facts(drawing, Alignment.End) } },
                            mark   = { Mark() },
                            right  = { Unfolding(open, from = Alignment.Start) { Facts(running, Alignment.Start) } },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                            Unfolding(open, from = Alignment.End) { Facts(drawing, Alignment.CenterHorizontally) }
                            Mark()
                            Unfolding(open, from = Alignment.Start) { Facts(running, Alignment.CenterHorizontally) }
                            if (copy != null) Unfolding(open, from = Alignment.CenterHorizontally) { CopyIcon(s) { copy(machineText(rows)) } }
                        }
                    }
                    Symbol(NxIcon.ChevronRight, s.text("aboutSystemHandle"), tint = NxInk.quiet, modifier = Modifier.size(16.dp))
                }
            },
            beside = {
                if (copy != null && oneLine) {
                    AnimatedVisibility(open, enter = fadeIn(Motion.reveal.of()), exit = fadeOut(Motion.reveal.of())) {
                        Row {
                            Spacer(Modifier.width(4.dp))
                            CopyIcon(s) { copy(machineText(rows)) }
                        }
                    }
                }
            },
        )
    }
}

/**
 * [handle] in the middle of the width it is given and [beside] after its end. With [keepRoom], room for [beside] is kept
 * on both sides whether it is shown or not, so the handle stays where it is as the button comes and goes. Without it
 * the handle has the whole width.
 */
@Composable
private fun BesideTheHandle(keepRoom: Boolean, handle: @Composable () -> Unit, beside: @Composable () -> Unit) {
    Layout(contents = listOf(handle, beside)) { (handles, besides), constraints ->
        val room = if (keepRoom) BESIDE_ROOM.roundToPx() else 0
        val bound = if (constraints.hasBoundedWidth) (constraints.maxWidth - 2 * room).coerceAtLeast(0) else Constraints.Infinity
        val drawn = handles.map { it.measure(Constraints(maxWidth = bound, maxHeight = constraints.maxHeight)) }
        val extra = besides.map { it.measure(Constraints(maxWidth = room, maxHeight = constraints.maxHeight)) }
        val handleWidth = drawn.maxOfOrNull { it.width } ?: 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else handleWidth + 2 * room
        val height = maxOf(drawn.maxOfOrNull { it.height } ?: 0, extra.maxOfOrNull { it.height } ?: 0)
        layout(width, height) {
            val start = (width - handleWidth) / 2
            drawn.forEach { it.place(start, (height - it.height) / 2) }
            extra.forEach { it.place(start + handleWidth, (height - it.height) / 2) }
        }
    }
}

/**
 * [mark] with [left] ending at it and [right] starting from it, both given the same room, so the mark is in the middle
 * of the whole however wide either half is, unfolded, folded or on the way.
 */
@Composable
private fun AroundTheMark(
    left: @Composable () -> Unit,
    mark: @Composable () -> Unit,
    right: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(left, mark, right), modifier = modifier) { (lefts, marks, rights), constraints ->
        val marked = marks.map { it.measure(Constraints(maxHeight = constraints.maxHeight)) }
        val markWidth = marked.maxOfOrNull { it.width } ?: 0
        val halfWidth = if (constraints.hasBoundedWidth) ((constraints.maxWidth - markWidth) / 2).coerceAtLeast(0) else Constraints.Infinity
        val half = Constraints(maxWidth = halfWidth, maxHeight = constraints.maxHeight)
        val leftDrawn = lefts.map { it.measure(half) }
        val rightDrawn = rights.map { it.measure(half) }
        val side = maxOf(leftDrawn.maxOfOrNull { it.width } ?: 0, rightDrawn.maxOfOrNull { it.width } ?: 0)
        val height = (leftDrawn + marked + rightDrawn).maxOfOrNull { it.height } ?: 0
        layout(2 * side + markWidth, height) {
            leftDrawn.forEach { it.place(side - it.width, (height - it.height) / 2) }
            marked.forEach { it.place(side, (height - it.height) / 2) }
            rightDrawn.forEach { it.place(side + markWidth, (height - it.height) / 2) }
        }
    }
}

/** What [BesideTheHandle] keeps on each side of the handle for the copy button. */
private val BESIDE_ROOM = 36.dp

/** The button that puts the machine's facts on the clipboard, a picture alone with its words for a screen reader. */
@Composable
private fun CopyIcon(s: Strings, copy: () -> Unit) {
    NxIconButton(NxIcon.ContentCopy, s.text("aboutCopy"), copy, tint = NxColor.lead(), iconSize = 16.dp)
}

/** Half of the line, coming out from the mark as the handle stretches and going back into it as it folds. */
@Composable
private fun Unfolding(open: Boolean, from: Alignment.Horizontal, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = open,
        enter   = expandHorizontally(Motion.reveal.of(), expandFrom = from) + fadeIn(Motion.reveal.of()),
        exit    = shrinkHorizontally(Motion.reveal.of(), shrinkTowards = from) + fadeOut(Motion.reveal.of()),
    ) {
        Box(Modifier.padding(horizontal = 10.dp)) { content() }
    }
}

/** The mark in the middle of the handle, which the two halves part around. */
@Composable
private fun Mark() {
    Box(Modifier.padding(horizontal = 3.dp, vertical = 4.dp).size(5.dp).clip(CircleShape).background(NxColor.lead()))
}

/** One half's facts on one line, each its picture and its point, in the fixed width face. */
@Composable
private fun Facts(facts: List<SystemRow>, align: Alignment.Horizontal) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp, align),
        verticalArrangement   = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        facts.forEach { fact ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Symbol(fact.icon, fact.label, tint = NxInk.quiet.copy(alpha = 0.6f), modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                NxText(fact.short, style = NxType.bodySmall, fontFamily = NxType.mono, color = NxInk.main, maxLines = 1)
            }
        }
    }
}

/** The facts as they go on the clipboard: the launcher and its version, then a line per fact. */
internal fun machineText(rows: List<SystemRow>): String {
    val app = AppInformation.found
    return (listOf("${app.name} ${app.version}") + rows.map { "${it.label}: ${it.value}" }).joinToString("\n")
}

/** A small round mark between two parts of a line, in the lead colour. */
@Composable
private fun Dot() {
    Box(Modifier.size(4.dp).clip(CircleShape).background(NxColor.lead().copy(alpha = 0.7f)))
}

/** What parts the sheet: two short rules and a mark between them, with room above and below. */
@Composable
private fun Ornament() {
    Row(Modifier.padding(vertical = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(64.dp).height(1.dp).background(NxInk.line.copy(alpha = 0.3f)))
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(6.dp).clip(CircleShape).background(NxColor.lead()))
        Spacer(Modifier.width(14.dp))
        Box(Modifier.width(64.dp).height(1.dp).background(NxInk.line.copy(alpha = 0.3f)))
    }
}

@Composable
private fun Avatar(login: String, size: Dp) {
    AsyncImage(
        model              = "https://github.com/$login.png?size=128",
        contentDescription = login,
        modifier           = Modifier.size(size).clip(CircleShape),
        contentScale       = ContentScale.Crop,
        filterQuality      = FilterQuality.High,
    )
}

/** The widest the sheet's text runs, so a line stays readable on a wide window. */
private val SHEET_WIDTH = 920.dp



