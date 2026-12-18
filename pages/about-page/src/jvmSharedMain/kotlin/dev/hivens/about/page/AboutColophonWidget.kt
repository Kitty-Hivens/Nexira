package dev.hivens.about.page

import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import dev.hivens.ui.press.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import dev.hivens.about.page.api.AboutPage
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.Show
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.widget.api.SystemKeys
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
        val wide = maxWidth >= ROOMY_FROM
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (wide) 48.dp else 20.dp, vertical = if (wide) 44.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = SHEET_WIDTH).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Masthead(s)
                Ornament()
                Signatures(s)
                Spacer(Modifier.height(36.dp))
                Thanks(s)
                Ornament()
                BuiltWithSentence(s)
                Spacer(Modifier.height(36.dp))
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
 * update knows of it. The update's dialog says the rest, so this only opens it.
 */
@Composable
private fun Build(s: Strings) {
    val version = remember { "v" + AppInformation.found.version.removePrefix("v") }
    val built = remember(s.locale) { buildDate(s.locale) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement   = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        NxText(version, style = NxType.bodySmall, fontFamily = NxType.mono, color = NxInk.main)
        Dot()
        NxText(s.text("aboutBuildDate", built), style = NxType.bodySmall, color = NxInk.quiet)
    }

    val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
    val details = rememberScopedAction(UpdateKeys.ShowDetails) ?: return
    val target = view.target ?: return
    if (view.phase is UpdatePhase.UpToDate || view.phase is UpdatePhase.Unavailable) return
    Spacer(Modifier.height(12.dp))
    NxButton(
        label   = s.text("aboutNewVersion", "v" + target.removePrefix("v")),
        onClick = details,
        style   = NxButtonStyle.Secondary,
        icon    = NxIcon.Download,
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
 * what they did under it and their picture beside the name as a seal. They wrap onto further lines on a narrow screen.
 */
@Composable
private fun Signatures(s: Strings) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
        verticalArrangement   = Arrangement.spacedBy(28.dp),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        Signature(CREATOR_SIGNATURE, CREATOR_LOGIN, s.text("aboutRoleCreator"), s, first = true)
        TESTERS.forEach { login -> Signature(login, login, s.text("aboutRoleTester"), s, first = false) }
    }
}

/**
 * One signature. The name is written in the Latin script face in every language, since a name is written as its owner
 * writes it, and the Japanese face is cut to the Japanese lines alone.
 */
@Composable
private fun Signature(name: String, login: String, role: String, s: Strings, first: Boolean) {
    Column(Modifier.width(if (first) 230.dp else 170.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
 * What the launcher is built with, said as one sentence the way the last page of a book names its type and its paper.
 * The sentence is each language's own, with the libraries put in its places, and the libraries stand out of it.
 */
@Composable
private fun BuiltWithSentence(s: Strings) {
    val names = listOf(
        "Kotlin" to BuiltWith.KOTLIN_VERSION,
        "Compose" to BuiltWith.COMPOSE_VERSION,
        "Skia" to BuiltWith.SKIKO_VERSION,
        "Ktor" to BuiltWith.KTOR_VERSION,
        "Coil" to BuiltWith.COIL_VERSION,
    ).map { (name, version) -> "$name\u00A0$version" }
    val marked = s.text("aboutBuiltWith", *names.indices.map { "$MARK_OPEN$it$MARK_CLOSE" }.toTypedArray())
    val named = NxInk.main
    val sentence = remember(marked, named) {
        buildAnnotatedString {
            var from = 0
            MARKED.findAll(marked).forEach { match ->
                append(marked.substring(from, match.range.first))
                withStyle(SpanStyle(color = named, fontWeight = FontWeight.Medium)) { append(names[match.groupValues[1].toInt()]) }
                from = match.range.last + 1
            }
            append(marked.substring(from))
        }
    }
    NxText(
        text      = sentence,
        style     = NxType.bodyLarge,
        color     = NxInk.quiet,
        textAlign = TextAlign.Center,
        modifier  = Modifier.widthIn(max = SENTENCE_WIDTH),
    )
}

/** What stands in the words for a library, to be found again in the sentence the words make: private use characters. */
private const val MARK_OPEN = '\uE000'
private const val MARK_CLOSE = '\uE001'
private val MARKED = Regex("$MARK_OPEN(\\d+)$MARK_CLOSE")

/**
 * The last line of the sheet, small: who holds the copyright and since when, the licence, and the way to the page of
 * every licence the launcher and what it carries are under.
 */
@Composable
private fun Footer(s: Strings) {
    val show = rememberScopedCommand(PagesKeys.Show)
    val year = remember { commitYear() }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        NxText("© $year $CREATOR_LOGIN", style = NxType.bodySmall, color = NxInk.quiet)
        Dot()
        NxText("GPLv3", style = NxType.bodySmall, color = NxInk.quiet)
        Dot()
        NxText(
            text     = s.text("aboutLicenses"),
            style    = NxType.bodySmall,
            color    = NxColor.lead(),
            modifier = Modifier
                .clip(NxShapes.control)
                .clickable(enabled = show != null) { show?.invoke(Show(AboutPage.Licenses)) }
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

/** The year of the commit the build was made from, or of the clock where the build stamped none. */
private fun commitYear(): Int {
    val millis = AppInformation.found.committedAt ?: System.currentTimeMillis()
    return Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).year
}

/**
 * The machine the launcher runs on, folded away under a small handle: what a report of a fault asks for, and nothing a
 * reader of the sheet needs to see. Opened, it is one low and wide band in two halves, the machine on one side and
 * what the launcher runs in on the other, with the lines put on the clipboard at a press.
 */
@Composable
private fun MachineDrawer(s: Strings) {
    val rows = rememberSystemRows() ?: return
    val copy = rememberScopedCommand(SystemKeys.CopyText)
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, animationSpec = Motion.reveal.of())
    val handle = s.text("aboutSystemHandle")
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClickLabel = handle) { open = !open }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(NxIcon.ChevronLeft, null, tint = NxInk.quiet, modifier = Modifier.size(16.dp).rotate(turn))
        Spacer(Modifier.width(2.dp))
        Box(Modifier.size(5.dp).clip(CircleShape).background(NxColor.lead()))
        Spacer(Modifier.width(2.dp))
        Symbol(NxIcon.ChevronRight, handle, tint = NxInk.quiet, modifier = Modifier.size(16.dp).rotate(turn))
    }
    AnimatedVisibility(visible = open, enter = Motion.reveal.enter, exit = Motion.reveal.exit) {
        BoxWithConstraints(Modifier.padding(top = 10.dp).fillMaxWidth()) {
            val split = maxWidth >= SPLIT_FROM
            val band = Modifier
                .fillMaxWidth()
                .clip(NxShapes.card)
                .background(NxInk.line.copy(alpha = 0.06f))
                .border(1.dp, NxInk.line.copy(alpha = 0.15f), NxShapes.card)
                .padding(horizontal = 18.dp, vertical = 12.dp)
            val machine = rows.take(MACHINE_ROWS)
            val runtime = rows.drop(MACHINE_ROWS)
            if (split) {
                Row(band.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { machine.forEach { Fact(it) } }
                    Box(Modifier.padding(horizontal = 18.dp).width(1.dp).fillMaxHeight().background(NxInk.line.copy(alpha = 0.2f)))
                    Column(Modifier.weight(1f)) { runtime.forEach { Fact(it) } }
                    if (copy != null) CopyFacts(s) { copy(machineText(rows)) }
                }
            } else {
                Column(band) {
                    machine.forEach { Fact(it) }
                    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(NxInk.line.copy(alpha = 0.2f)))
                    runtime.forEach { Fact(it) }
                    if (copy != null) Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Spacer(Modifier.weight(1f))
                        CopyFacts(s) { copy(machineText(rows)) }
                    }
                }
            }
        }
    }
}

/** One fact of the machine on one line: what it is, quiet, and what it says, in the fixed width face. */
@Composable
private fun Fact(row: SystemRow) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Symbol(row.icon, null, tint = NxInk.quiet.copy(alpha = 0.5f), modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        NxText(row.label, style = NxType.bodySmall, color = NxInk.quiet, modifier = Modifier.width(FACT_LABEL_WIDTH))
        NxText(
            text       = row.value,
            style      = NxType.bodySmall,
            fontFamily = NxType.mono,
            color      = NxInk.main,
            maxLines   = 1,
            overflow   = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CopyFacts(s: Strings, copy: () -> Unit) {
    NxButton(
        label   = s.text("aboutCopy"),
        onClick = copy,
        style   = NxButtonStyle.Tertiary,
        icon    = NxIcon.ContentCopy,
        compact = true,
    )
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

/** From this width the sheet takes the wider margins. */
private val ROOMY_FROM = 760.dp

/** The widest the sentence of what the launcher is built with runs. */
private val SENTENCE_WIDTH = 620.dp

/** From this width the band of the machine's facts stands in two halves side by side. */
private val SPLIT_FROM = 620.dp

/** How many of the machine's facts are the machine's own, the rest being what the launcher runs in. */
private const val MACHINE_ROWS = 3

/** The room a fact's name takes, so the values of a half start on one line. */
private val FACT_LABEL_WIDTH = 64.dp
