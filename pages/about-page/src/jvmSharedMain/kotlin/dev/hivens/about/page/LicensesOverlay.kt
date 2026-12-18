package dev.hivens.about.page

import androidx.compose.animation.AnimatedContent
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
import dev.hivens.ui.nx.NxDialog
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
import org.jetbrains.compose.resources.ExperimentalResourceApi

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

/** Everything that has a licence to show, grouped, with the one shown marked. */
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
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .clip(NxShapes.control)
                    .background(if (on) NxColor.lead().copy(alpha = 0.12f) else NxInk.line.copy(alpha = 0f))
                    .clickable { choose(index) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                NxText(entry.name, style = NxType.bodyMedium, fontWeight = FontWeight.Medium, color = if (on) NxColor.lead() else NxInk.main)
                NxText(entry.licence, style = NxType.bodySmall, color = NxInk.quiet)
            }
        }
    }
}

/** What is chosen: its name and licence, the lines that say what the licence means where there are some, and its text. */
@Composable
private fun Detail(entry: Entry, s: Strings, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 22.dp)) {
        NxText(entry.name, style = NxType.titleLarge, fontWeight = FontWeight.Bold, color = NxInk.main)
        Spacer(Modifier.height(2.dp))
        NxText(entry.licence, style = NxType.bodyMedium, color = NxInk.quiet)
        entry.about?.let { about ->
            Spacer(Modifier.height(14.dp))
            about()
        }
        entry.text?.let { read ->
            Spacer(Modifier.height(18.dp))
            val text by produceState<String?>(null, entry) { value = runCatching { read() }.getOrNull() }
            NxText(text.orEmpty(), style = NxType.bodySmall, fontFamily = NxType.mono, color = NxInk.quiet)
        }
    }
}

/** One thing among the licences: the group it stands in, its name, its licence, words about it, and the licence's text. */
private class Entry(
    val group: String,
    val name: String,
    val licence: String,
    val about: (@Composable () -> Unit)? = null,
    val text: (suspend () -> String)? = null,
)

private fun entries(s: Strings): List<Entry> {
    val name = AppInformation.found.name
    val launcher = s.text("licensesGroupLauncher")
    return listOf(
        Entry(launcher, name, "GNU General Public License v3.0", about = {
            NxText(s.text("licensesGplSummary", name), style = NxType.bodyMedium, color = NxInk.main)
        }, text = ::gplText),
        Entry(launcher, s.text("licensesSectionBuiltWith"), s.text("licensesBuiltWithLicence"), about = { BuiltWithSentence(s) }),
    ) + FONTS.map { font -> Entry(s.text("licensesSectionFonts"), font.name, font.licence, text = { ownFile(font.licenceFile) }) }
}

/** The widest the panel grows on a wide window, so a line of a licence stays readable. */
private val PANEL_WIDTH = 1040.dp

/** The room the list takes beside the text. */
private val LIST_WIDTH = 260.dp

/** A font this module carries, the licence it is under and the file the licence's text is in. */
internal data class CarriedFont(val name: String, val licence: String, val licenceFile: String)

internal val FONTS = listOf(
    CarriedFont("Marck Script", "SIL Open Font License 1.1", "files/OFL-MarckScript.txt"),
    CarriedFont("Yuji Syuku", "SIL Open Font License 1.1", "files/OFL-YujiSyuku.txt"),
)

/** The launcher's licence as the repository holds it, copied into this module by its build. */
private suspend fun gplText(): String = withContext(Dispatchers.IO) {
    checkNotNull(AboutPageModule::class.java.getResourceAsStream(GPL_RESOURCE)) { "the build put no licence beside the page" }
        .use { it.readBytes().decodeToString() }
}

@OptIn(ExperimentalResourceApi::class)
private suspend fun ownFile(path: String): String = Res.readBytes(path).decodeToString()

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
