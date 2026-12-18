package dev.hivens.about.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import dev.hivens.about.page.generated.resources.feather
import dev.hivens.about.page.generated.resources.marck_script
import dev.hivens.about.page.generated.resources.yuji_syuku_motto
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.hivens.about.page.generated.resources.Res
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.ui.nx.NxDialog
import dev.hivens.widget.api.SystemKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.WidthClass
import dev.hivens.ui.nx.widthClassFor
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The licences, over the about page rather than a page of their own: read, closed, and the sheet is where it was.
 *
 * A list on the left of what has a licence to show and the text of the one chosen on the right, each scrolling by
 * itself, where the window is of the kit's expanded width. On a narrower one the list and the text take the whole panel
 * in turn, with a way back from the text to the list. Escape, back and a press beside the panel close it, as every dialog of the kit does.
 *
 * What other modules carry is theirs to name and is not listed here yet: a module has no way to say it so far.
 */
@Composable
internal fun LicensesOverlay(onClose: () -> Unit) {
    val s = strings(AboutPageModule.ID)
    val entries = remember(s) { entries(s) }
    NxDialog(onDismissRequest = onClose, defaultWidth = false, paneTitle = s.text("aboutLicenses")) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val wide = widthClassFor(maxWidth) == WidthClass.Expanded
            NxSurface(
                kind     = SurfaceKind.Dialog,
                modifier = Modifier
                    .fillMaxWidth(if (wide) 0.86f else 0.94f)
                    .widthIn(max = PANEL_WIDTH)
                    .fillMaxHeight(if (wide) 0.84f else 0.9f),
                shape    = NxShapes.sheet,
            ) {
                var chosen by rememberSaveable { mutableStateOf(if (wide) 0 else -1) }
                Column(Modifier.fillMaxSize()) {
                    Header(
                        title   = s.text("aboutLicenses"),
                        back    = if (!wide && chosen >= 0) ({ chosen = -1 }) else null,
                        close   = onClose,
                        closing = s.text("licensesClose"),
                        going   = s.text("licensesBack"),
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(NxInk.line.copy(alpha = 0.15f)))
                    if (wide) {
                        Row(Modifier.fillMaxSize()) {
                            EntryList(entries, chosen.coerceAtLeast(0), Modifier.width(LIST_WIDTH).fillMaxHeight()) { chosen = it }
                            Box(Modifier.width(1.dp).fillMaxHeight().background(NxInk.line.copy(alpha = 0.15f)))
                            Detail(entries[chosen.coerceAtLeast(0)], s, Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        val reveal = Motion.reveal
                        AnimatedContent(
                            targetState  = chosen,
                            transitionSpec = { fadeIn(reveal.of()) togetherWith fadeOut(reveal.of()) },
                            label        = "licences",
                        ) { shown ->
                            if (shown < 0) EntryList(entries, -1, Modifier.fillMaxSize()) { chosen = it }
                            else Detail(entries[shown], s, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

/** The panel's title, a way back to the list where the text took the whole panel, and the way out. */
@Composable
private fun Header(title: String, back: (() -> Unit)?, close: () -> Unit, closing: String, going: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) RoundIcon(NxIcon.ArrowBack, going, back) else Spacer(Modifier.width(12.dp))
        Spacer(Modifier.width(4.dp))
        NxText(title, style = NxType.titleMedium, fontWeight = FontWeight.Bold, color = NxInk.main, modifier = Modifier.weight(1f))
        RoundIcon(NxIcon.Close, closing, close)
    }
}

@Composable
private fun RoundIcon(icon: IconKey, label: String, onClick: () -> Unit) {
    Box(Modifier.clip(CircleShape).clickable(onClickLabel = label, onClick = onClick).padding(8.dp)) {
        Symbol(icon, label, tint = NxInk.quiet, modifier = Modifier.size(20.dp))
    }
}

/** Everything that has a licence to show, grouped, each with its mark and its licence's tag, the one shown marked. */
@Composable
private fun EntryList(entries: List<Entry>, chosen: Int, modifier: Modifier, choose: (Int) -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(vertical = 10.dp)) {
        var group: String? = null
        entries.forEachIndexed { index, entry ->
            if (entry.group != group) {
                group = entry.group
                Box(Modifier.padding(start = 20.dp, end = 20.dp, top = if (index == 0) 6.dp else 18.dp, bottom = 6.dp)) {
                    SectionLabel(entry.group)
                }
            }
            val on = index == chosen
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .clip(NxShapes.control)
                    .background(if (on) NxColor.lead().copy(alpha = 0.12f) else NxInk.line.copy(alpha = 0f))
                    .clickable { choose(index) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { entry.mark(22.dp) }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    NxText(entry.name, style = NxType.bodyMedium, fontWeight = FontWeight.Medium, color = if (on) NxColor.lead() else NxInk.main)
                    // Where the licence has a tag, the tag says it under the name, and the panel beside it says it whole.
                    if (entry.tag == null) {
                        NxText(entry.licence, style = NxType.bodySmall, color = NxInk.quiet)
                    } else {
                        Spacer(Modifier.height(3.dp))
                        Tag(entry.tag, entry.copyleft)
                    }
                }
            }
        }
    }
}

/**
 * What is chosen: its mark, name and licence, what is said of it, what the licence allows, asks and leaves out where it
 * is one the page knows, and the licence's own text set as a document.
 */
@Composable
private fun Detail(entry: Entry, s: Strings, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).clip(NxShapes.card).background(NxColor.lead().copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) { entry.mark(36.dp) }
            Spacer(Modifier.width(16.dp))
            Column {
                NxText(entry.name, style = NxType.titleLarge, fontWeight = FontWeight.Bold, color = NxInk.main)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    entry.tag?.let { Tag(it, entry.copyleft); Spacer(Modifier.width(8.dp)) }
                    NxText(entry.licence, style = NxType.bodySmall, color = NxInk.quiet)
                }
            }
        }
        entry.about?.let { about ->
            Spacer(Modifier.height(18.dp))
            about()
        }
        entry.terms?.let { terms ->
            Spacer(Modifier.height(22.dp))
            TermsOf(terms, s)
        }
        entry.text?.let { read ->
            Spacer(Modifier.height(26.dp))
            SectionLabel(s.text("licensesFullText"))
            Spacer(Modifier.height(10.dp))
            val text by produceState<String?>(null, entry) { value = runCatching { read() }.getOrNull() }
            text?.let { Document(it) }
        }
    }
}

/** A licence's short name on a tag: in the lead colour where it asks for changes to be shared alike, quiet otherwise. */
@Composable
private fun Tag(text: String, copyleft: Boolean) {
    val colour = if (copyleft) NxColor.lead() else NxInk.quiet
    Box(Modifier.clip(CircleShape).background(colour.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        NxText(text, style = NxType.labelSmall, fontWeight = FontWeight.Bold, color = colour)
    }
}

/** What a licence allows, what it asks in return and where it stops, in three columns where there is room. */
@Composable
private fun TermsOf(terms: Terms, s: Strings) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = listOf(
            Triple(s.text("licensesCan"), NxIcon.CheckCircle, terms.can),
            Triple(s.text("licensesMust"), NxIcon.Info, terms.must),
            Triple(s.text("licensesLimits"), NxIcon.Block, terms.limits),
        )
        val tints = listOf(NxColor.lead(), NxInk.main, NxInk.quiet)
        if (maxWidth >= TERMS_SIDE_BY_SIDE) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                columns.forEachIndexed { i, (title, icon, items) -> TermColumn(title, icon, tints[i], items, Modifier.weight(1f).fillMaxHeight()) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                columns.forEachIndexed { i, (title, icon, items) -> TermColumn(title, icon, tints[i], items, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun TermColumn(title: String, icon: IconKey, tint: Color, items: List<String>, modifier: Modifier) {
    Column(
        modifier
            .clip(NxShapes.card)
            .background(NxInk.line.copy(alpha = 0.05f))
            .border(1.dp, NxInk.line.copy(alpha = 0.12f), NxShapes.card)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            NxText(title, style = NxType.labelLarge, fontWeight = FontWeight.Bold, color = tint)
        }
        Spacer(Modifier.height(8.dp))
        items.forEach { item ->
            Row(Modifier.padding(vertical = 3.dp)) {
                Box(Modifier.padding(top = 7.dp).size(4.dp).clip(CircleShape).background(tint.copy(alpha = 0.7f)))
                Spacer(Modifier.width(8.dp))
                NxText(item, style = NxType.bodySmall, color = NxInk.main)
            }
        }
    }
}

/**
 * A licence's text set as a document: a sheet of its own, a book's measure, and the lines a licence writes in capitals,
 * its title and the heads of its parts, set off from the body.
 */
@Composable
private fun Document(text: String) {
    val head = NxInk.main
    val body = NxInk.quiet
    val set = remember(text, head, body) {
        buildAnnotatedString {
            text.lines().forEachIndexed { i, line ->
                if (i > 0) append('\n')
                val letters = line.filter { it.isLetter() }
                val heading = letters.length >= 4 && letters.all { it.isUpperCase() }
                withStyle(SpanStyle(color = if (heading) head else body, fontWeight = if (heading) FontWeight.Bold else FontWeight.Normal)) {
                    append(line)
                }
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(NxShapes.card)
            .background(NxInk.line.copy(alpha = 0.05f))
            .border(1.dp, NxInk.line.copy(alpha = 0.12f), NxShapes.card)
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        NxText(set, style = NxType.bodySmall, fontFamily = NxType.mono, modifier = Modifier.widthIn(max = DOCUMENT_WIDTH))
    }
}

/**
 * One thing among the licences: the group it stands in, how it is drawn, its name, its licence and the licence's short
 * tag, whether that asks for changes to be shared alike, what is said of it, the licence's terms, and its text.
 */
private class Entry(
    val group: String,
    val name: String,
    val licence: String,
    val tag: String?,
    val copyleft: Boolean,
    val mark: @Composable (Dp) -> Unit,
    val about: (@Composable () -> Unit)? = null,
    val terms: Terms? = null,
    val text: (suspend () -> String?)? = null,
)

private fun entries(s: Strings): List<Entry> {
    val name = AppInformation.found.name
    val launcher = s.text("licensesGroupLauncher")
    val shipped = shippedThirdParty()
    return listOf(
        Entry(launcher, name, licenceName("GPL-3.0-only"), "GPL-3.0", copyleft = true,
            mark = { size -> FeatherMark(size) },
            about = {
                NxText(s.text("licensesGplSummary", name), style = NxType.bodyMedium, color = NxInk.main)
                Spacer(Modifier.height(10.dp))
                SourceLink(s)
            },
            terms = termsOf("GPL-3.0-only", s), text = ::gplText),
        Entry(launcher, s.text("licensesSectionBuiltWith"), "Kotlin, Compose, Skia, Ktor, Coil", null, copyleft = false,
            mark = { size -> Symbol(NxIcon.Code, null, tint = NxColor.lead(), modifier = Modifier.size(size)) },
            about = { BuiltWithSentence(s) }),
    ) + shipped.libraries.map { library ->
        Entry(s.text("licensesGroupLibraries"), library.name, licenceName(library.license), library.license, copyleft(library.license),
            mark = { size -> Symbol(LIBRARY_ICON, null, tint = NxColor.lead(), modifier = Modifier.size(size)) },
            about = { LibraryFacts(library, s) },
            terms = termsOf(library.license, s), text = { library.text?.let { classpathText(it) } ?: standardText(library.license) })
    } + shipped.components.sortedBy { KINDS.indexOf(it.kind).let { k -> if (k < 0) KINDS.size else k } }.map { component ->
        val own = component.module == OWN_MODULE
        Entry(s.text(groupOf(component.kind)), component.name, licenceName(component.license), component.license, copyleft(component.license),
            mark = { size ->
                when {
                    own && component.name == MARCK -> FaceMark("Aa", marckFace(), size)
                    own && component.name == YUJI -> FaceMark(JAPANESE_MOTTO.take(1), yujiFace(), size)
                    else -> Symbol(iconOf(component.kind), null, tint = NxColor.lead(), modifier = Modifier.size(size))
                }
            },
            about = when {
                own && component.name == MARCK -> ({ Specimen(marckFace(), latinMotto(s), MARCK_LETTERS) })
                own && component.name == YUJI -> ({ Specimen(yujiFace(), JAPANESE_MOTTO, null) })
                component.url != null -> ({ ProjectLink(component.url, s) })
                else -> null
            },
            terms = termsOf(component.license, s),
            text = { component.text?.let { classpathText(it) } ?: standardText(component.license) })
    }
}

/** What a library is in the launcher: the versions and the artifacts of it shipped, and where it lives. */
@Composable
private fun LibraryFacts(library: ShippedLibrary, s: Strings) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NxText(s.text("licensesVersion"), style = NxType.bodySmall, color = NxInk.quiet, modifier = Modifier.width(FACT_WIDTH))
            NxText(library.versions.joinToString(", "), style = NxType.bodySmall, fontFamily = NxType.mono, color = NxInk.main)
        }
        Row {
            NxText(s.text("licensesArtifacts"), style = NxType.bodySmall, color = NxInk.quiet, modifier = Modifier.width(FACT_WIDTH))
            NxText(library.artifacts.joinToString("\n"), style = NxType.bodySmall, fontFamily = NxType.mono, color = NxInk.main)
        }
        library.url?.let { ProjectLink(it, s) }
    }
}

/** Where a library or a font lives, opened in the browser. */
@Composable
private fun ProjectLink(url: String, s: Strings) {
    val open = rememberScopedCommand(SystemKeys.OpenUrl)
    Row(
        modifier = Modifier.clip(NxShapes.control).clickable(enabled = open != null) { open?.invoke(url) }.padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NxText(s.text("licensesProject"), style = NxType.labelLarge, color = NxColor.lead())
        Spacer(Modifier.width(4.dp))
        Symbol(NxIcon.OpenInNew, null, tint = NxColor.lead().copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
    }
}

/** The kinds of what a module carries, in the order their groups stand. */
private val KINDS = listOf("font", "icons", "native")

private fun groupOf(kind: String): String = when (kind) {
    "font" -> "licensesSectionFonts"
    "icons" -> "licensesGroupIcons"
    else -> "licensesGroupNative"
}

private fun iconOf(kind: String): IconKey = when (kind) {
    "font" -> IconKey.named("font_download")
    "icons" -> IconKey.named("category")
    else -> NxIcon.Memory
}

/** A library's mark in the list, asked of the icon look by its Material Symbols name. */
private val LIBRARY_ICON: IconKey = IconKey.named("deployed_code")

/** This module, whose own faces are shown at work rather than by a sign. */
private const val OWN_MODULE = ":pages:about-page"
private const val MARCK = "Marck Script"
private const val YUJI = "Yuji Syuku"

/** The room a fact's name takes beside a library's facts. */
private val FACT_WIDTH = 90.dp

/**
 * Where the source of this very build is: the release's tag, or the commit a build between releases was made from. The
 * source is not carried inside the launcher, it is offered where the launcher is published, and this is the way to it.
 */
@Composable
private fun SourceLink(s: Strings) {
    val open = rememberScopedCommand(SystemKeys.OpenUrl)
    val url = remember { sourceUrl(AppInformation.found.repository, AppInformation.found.version) }
    Row(
        modifier = Modifier.clip(NxShapes.control).clickable(enabled = open != null) { open?.invoke(url) }.padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(NxIcon.Code, null, tint = NxColor.lead(), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        NxText(s.text("licensesSourceOfThisVersion"), style = NxType.labelLarge, color = NxColor.lead())
        Spacer(Modifier.width(4.dp))
        Symbol(NxIcon.OpenInNew, null, tint = NxColor.lead().copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
    }
}

/**
 * The source of [version] in [repository]: the commit where the version names one, as `git describe` writes it between
 * releases (`-g` and the abbreviated hash, a `-dirty` mark dropped), and the release's tag otherwise.
 */
internal fun sourceUrl(repository: String, version: String): String {
    val commit = COMMIT_IN_VERSION.find(version)?.groupValues?.get(1)
    val ref = commit ?: ("v" + version.removePrefix("v"))
    return "https://github.com/$repository/tree/$ref"
}

private val COMMIT_IN_VERSION = Regex("""-g([0-9a-f]{7,40})(?:-dirty)?$""")

/** The feather of the about page, the launcher's own mark, in the lead colour. */
@Composable
private fun FeatherMark(size: Dp) {
    Image(painterResource(Res.drawable.feather), null, Modifier.size(size), colorFilter = ColorFilter.tint(NxColor.lead()))
}

/** A letter or two written in a face, as that face's mark in the list. */
@Composable
private fun FaceMark(text: String, face: FontFamily, size: Dp) {
    val px = with(LocalDensity.current) { (size * 0.8f).toSp() }
    NxText(text, fontFamily = face, fontSize = px, color = NxColor.lead(), maxLines = 1)
}

/** A face shown at work: a line written in it large, and the letters it draws smaller under it. */
@Composable
private fun Specimen(face: FontFamily, line: String, letters: String?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(NxShapes.card)
            .background(NxColor.lead().copy(alpha = 0.06f))
            .padding(horizontal = 22.dp, vertical = 16.dp),
    ) {
        NxText(line, style = NxType.headlineMedium, fontFamily = face, color = NxInk.main)
        letters?.let {
            Spacer(Modifier.height(6.dp))
            NxText(it, style = NxType.titleMedium, fontFamily = face, color = NxInk.quiet)
        }
    }
}

/**
 * The motto as Marck Script can write it: in the launcher's language, or in English where that is Japanese, which the face
 * has no letters for.
 */
private fun latinMotto(s: Strings): String =
    if (s.locale.language == "ja") AboutPageModule.strings.tables["en"]?.get("aboutDescription").orEmpty() else s.text("aboutDescription")

/**
 * The letters Marck Script is shown drawing: the first five of the Cyrillic and the Latin alphabets in both cases, and
 * the digits. Letters and not words, so they are made from the alphabets rather than kept in any language's words.
 */
private val MARCK_LETTERS: String = listOf(
    (0x410..0x414).joinToString(" ") { "${it.toChar()}${(it + 0x20).toChar()}" },
    ('A'..'E').joinToString(" ") { "$it${it.lowercaseChar()}" },
    ('0'..'9').joinToString(""),
).joinToString(" · ")

@Composable
private fun marckFace(): FontFamily = FontFamily(Font(Res.font.marck_script))

@Composable
private fun yujiFace(): FontFamily = FontFamily(Font(Res.font.yuji_syuku_motto))

/**
 * The Japanese motto, whatever language the launcher speaks: the cut of Yuji Syuku holds the Japanese lines alone, so it
 * is shown at work on one of them.
 */
private val JAPANESE_MOTTO: String by lazy { AboutPageModule.strings.tables["ja"]?.get("aboutDescription").orEmpty() }

/** From this width the terms of a licence stand in three columns. */
private val TERMS_SIDE_BY_SIDE = 560.dp

/** The widest a licence's text runs: about a hundred characters of the fixed width face, the longest line license files keep. */
private val DOCUMENT_WIDTH = 780.dp

/** The widest the panel grows on a wide window, so a line of a licence stays readable. */
private val PANEL_WIDTH = 1040.dp

/** The room the list takes beside the text. */
private val LIST_WIDTH = 300.dp

/** The launcher's licence as the repository holds it, copied into this module by its build. */
private suspend fun gplText(): String = withContext(Dispatchers.IO) {
    checkNotNull(AboutPageModule::class.java.getResourceAsStream(GPL_RESOURCE)) { "the build put no licence beside the page" }
        .use { it.readBytes().decodeToString() }
}

/** Where the build puts the repository's licence among this module's resources. */
internal const val GPL_RESOURCE = "/dev/hivens/about/page/LICENSE.txt"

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
    NxText(text = sentence, style = NxType.bodyMedium, color = NxInk.quiet)
}

/** What stands in the words for a library, to be found again in the sentence the words make: private use characters. */
private const val MARK_OPEN = '\uE000'
private const val MARK_CLOSE = '\uE001'
private val MARKED = Regex("$MARK_OPEN(\\d+)$MARK_CLOSE")
