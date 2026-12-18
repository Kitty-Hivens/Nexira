package dev.hivens.about.page

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import dev.hivens.ui.press.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.hivens.about.page.generated.resources.Res
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * The page of the licences: the launcher's own, said in two lines with the whole text a press away, and those of what
 * this module carries, each with its own text a press away. Opened from the foot of the about page.
 *
 * What other modules carry is theirs to name and is not listed here yet: a module has no way to say it so far.
 */
@Widget(
    id = "screen.licenses",
    enter = "none",
    removable = false,
    minWidth = 360, minHeight = 320,
    prefWidth = 960, prefHeight = 900,
    maxWidth = 2400, maxHeight = 2400,
)
@Composable
fun LicensesScreenWidget() {
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        NxSurface(SurfaceKind.Card, modifier = Modifier.fillMaxSize(), borderWidthDp = 1f) {
            Licenses()
        }
    }
}

@Composable
private fun Licenses() {
    val s = strings(AboutPageModule.ID)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = PAGE_WIDTH).fillMaxWidth()) {
            SectionLabel(AppInformation.found.name)
            Spacer(Modifier.height(10.dp))
            NxText("GNU General Public License v3.0", style = NxType.titleMedium, fontWeight = FontWeight.Medium, color = NxInk.main)
            Spacer(Modifier.height(6.dp))
            NxText(s.text("licensesGplSummary", AppInformation.found.name), style = NxType.bodyMedium, color = NxInk.quiet)
            Spacer(Modifier.height(10.dp))
            LicenseText(s) { gplText() }

            Spacer(Modifier.height(36.dp))
            SectionLabel(s.text("licensesSectionBuiltWith"))
            Spacer(Modifier.height(10.dp))
            BuiltWithSentence(s)

            Spacer(Modifier.height(36.dp))
            SectionLabel(s.text("licensesSectionFonts"))
            Spacer(Modifier.height(10.dp))
            FONTS.forEach { font ->
                Component(font.name, font.licence, s) { ownFile(font.licenceFile) }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

/** A component and the licence it is under, with the licence's text a press away. */
@Composable
private fun Component(name: String, licence: String, s: Strings, text: suspend () -> String) {
    Row(verticalAlignment = Alignment.Bottom) {
        NxText(name, style = NxType.bodyLarge, fontWeight = FontWeight.Medium, color = NxInk.main)
        Spacer(Modifier.width(10.dp))
        NxText(licence, style = NxType.bodySmall, color = NxInk.quiet)
    }
    Spacer(Modifier.height(4.dp))
    LicenseText(s, text)
}

/**
 * A licence's whole text behind a line that opens it, read the first time it is opened rather than when the page is,
 * since nobody reads most of them.
 */
@Composable
private fun LicenseText(s: Strings, read: suspend () -> String) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, animationSpec = Motion.reveal.of())
    Row(
        modifier = Modifier.clip(NxShapes.control).clickable { open = !open }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NxText(s.text(if (open) "licensesHideText" else "licensesShowText"), style = NxType.labelLarge, color = NxInk.quiet)
        Spacer(Modifier.width(4.dp))
        Symbol(NxIcon.ExpandMore, null, tint = NxInk.quiet, modifier = Modifier.size(16.dp).rotate(turn))
    }
    AnimatedVisibility(visible = open, enter = Motion.reveal.enter, exit = Motion.reveal.exit) {
        val text by produceState<String?>(null) { value = runCatching { read() }.getOrNull() }
        NxText(
            text     = text.orEmpty(),
            style    = NxType.bodySmall,
            fontFamily = NxType.mono,
            color    = NxInk.quiet,
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .clip(NxShapes.card)
                .background(NxInk.line.copy(alpha = 0.06f))
                .border(1.dp, NxInk.line.copy(alpha = 0.15f), NxShapes.card)
                .padding(16.dp),
        )
    }
}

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

/** The widest the page's text runs. */
private val PAGE_WIDTH = 820.dp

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
