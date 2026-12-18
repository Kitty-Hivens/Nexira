package dev.hivens.about.page

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import dev.hivens.ui.nx.NxRow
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
        val wide = maxWidth >= TWO_COLUMNS_FROM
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
                People(s, wide)
                Ornament()
                Workings(s, wide)
                Spacer(Modifier.height(36.dp))
                NxText(
                    text      = s.text("aboutLicenseText"),
                    style     = NxType.bodySmall,
                    color     = NxInk.quiet,
                    textAlign = TextAlign.Center,
                )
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

/** Who made the launcher and who helped, side by side where there is room, and the thanks to the player under both. */
@Composable
private fun ColumnScope.People(s: Strings, wide: Boolean) {
    if (wide) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { Creator(s) }
            Spacer(Modifier.width(COLUMN_GAP))
            Column(Modifier.weight(1f)) { Testers(s) }
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            Creator(s)
            Spacer(Modifier.height(24.dp))
            Testers(s)
        }
    }
    Spacer(Modifier.height(32.dp))
    Thanks(s)
}

@Composable
private fun Creator(s: Strings) {
    Heading(s.text("aboutSectionCreator"))
    NxRow(
        title    = CREATOR_NAME,
        subtitle = s.text("aboutRoleCreator"),
        leading  = { Avatar(CREATOR_LOGIN, 44.dp) },
    )
}

@Composable
private fun Testers(s: Strings) {
    Heading(s.text("aboutSectionThanks"))
    TESTERS.forEach { login -> Tester(login, s.text("aboutRoleTester")) }
}

/**
 * The thanks to the player, written by hand: a line, and its reason set in under it. Centred as a block, so the reason
 * keeps its indent from the line above it rather than each being centred on its own.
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

/** What the launcher is made with and what it runs on, side by side where there is room. */
@Composable
private fun Workings(s: Strings, wide: Boolean) {
    if (wide) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { BuiltWithList(s) }
            Spacer(Modifier.width(COLUMN_GAP))
            Column(Modifier.weight(1f)) { Machine(s) }
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            BuiltWithList(s)
            Spacer(Modifier.height(24.dp))
            Machine(s)
        }
    }
}

/** The libraries the launcher is built on, a name and what it does here, as a ledger of two columns. */
@Composable
private fun BuiltWithList(s: Strings) {
    Heading(s.text("aboutSectionTechnologies"))
    builtWith(s).forEach { (name, what) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NxText(name, style = NxType.bodyMedium, fontWeight = FontWeight.Medium, color = NxInk.main)
            Spacer(Modifier.width(12.dp))
            NxText(
                text      = what,
                style     = NxType.bodyMedium,
                color     = NxInk.quiet,
                textAlign = TextAlign.End,
                modifier  = Modifier.weight(1f),
            )
        }
    }
}

/**
 * The machine the launcher runs on, with the lines put on the clipboard at a press: what a report of a fault is asked
 * for first, as plain text and with the build it came from on top.
 */
@Composable
private fun Machine(s: Strings) {
    val rows = rememberSystemRows() ?: return
    val copy = rememberScopedCommand(SystemKeys.CopyText)
    Heading(s.text("aboutSectionSystem")) {
        if (copy != null) {
            NxButton(
                label   = s.text("aboutCopy"),
                onClick = { copy(machineText(rows)) },
                style   = NxButtonStyle.Tertiary,
                icon    = NxIcon.ContentCopy,
                compact = true,
            )
        }
    }
    rows.forEach { InfoRow(it.icon, it.label, it.value) }
}

/** The facts as they go on the clipboard: the launcher and its version, then a line per fact. */
internal fun machineText(rows: List<SystemRow>): String {
    val app = AppInformation.found
    return (listOf("${app.name} ${app.version}") + rows.map { "${it.label}: ${it.value}" }).joinToString("\n")
}

/**
 * The title over a part of the sheet, with room on its right for what acts on that part. Every title takes the same
 * height whether it has an action or not, so the titles of two parts side by side stand on one line.
 */
@Composable
private fun Heading(text: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(HEADING_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        SectionLabel(text)
        Spacer(Modifier.weight(1f))
        action()
    }
    Spacer(Modifier.height(6.dp))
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

/** From this width the people and the workings stand in two columns. */
private val TWO_COLUMNS_FROM = 760.dp

private val COLUMN_GAP = 48.dp

/** The height of a part's title, which a compact button on its right fits within. */
private val HEADING_HEIGHT = 36.dp
