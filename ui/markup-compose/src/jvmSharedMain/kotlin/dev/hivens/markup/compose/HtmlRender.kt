package dev.hivens.markup.compose

import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.system.api.isWebAddress
import dev.hivens.ui.nx.NxDivider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import dev.hivens.ui.press.clickable
import java.util.Locale
import org.slf4j.LoggerFactory
import androidx.compose.foundation.hoverable
import dev.hivens.ui.nx.NxVerticalScrollbar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil3.size.Size as CoilSize
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoEmbed
import dev.hivens.media.api.isPlayableVideoUrl
import dev.hivens.media.api.videoWidget
import dev.hivens.widget.api.LocalWidgetRegistry
import androidx.compose.ui.text.style.TextOverflow
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Entities
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.net.URI
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxMedia

/**
 * In-launcher HTML renderer, the velocipede before the standalone lib extraction.
 * jsoup parses, a recursive tag-map paints a known subset to Compose composables,
 * and Compose owns text layout. Unknown markup degrades to its text content, never
 * a misleading guess.
 *
 * Deliberately block-flow only: no CSS box model, flex or grid (those land in the
 * extracted Compose-MP engine). Honoured CSS is the inline subset that maps 1:1 to
 * Compose params: `color` on spans, `text-align` and `align` on blocks, and
 * `width` on images and table cells. A percentage is a share of the column or the
 * row. Pixels are a ceiling on an image and a fixed width on a table column.
 * Everything else is ignored, not faked.
 */

/** Convert GitHub-flavoured markdown to an HTML string for [HtmlBody]. */
fun markdownToHtml(markdown: String): String = runCatching { parseMarkdown(markdown) }
    .getOrElse { failure ->
        // A description nested deeply enough overflows the parser's stack, and an
        // error thrown out of the parse leaves the body permanently blank with
        // nothing said about it. The source is shown as text instead: unformatted
        // is a poor reading of a document, but it is a reading.
        LoggerFactory.getLogger("HtmlRender").warn("Could not parse a description; showing it as text", failure)
        "<pre>" + Entities.escape(markdown) + "</pre>"
    }

private fun parseMarkdown(markdown: String): String {
    val flavour = GFMFlavourDescriptor()
    // The explicit CancellationToken and the CharSequence-typed input select the
    // non-deprecated MarkdownParser API; the bare-flavour constructor and the
    // String buildMarkdownTreeFromString overload are deprecated. NonCancellable
    // is the constructor default -- passed only to reach the primary constructor.
    val text = readable(markdown)
    val source: CharSequence = text
    val tree = MarkdownParser(flavour, cancellationToken = CancellationToken.NonCancellable)
        .buildMarkdownTreeFromString(source)
    return HtmlGenerator(text, tree, flavour).generateHtml()
}

/**
 * [markdown] without two things the parser loses link references by. It finds no definition between line ends of
 * Windows. One whose address is a page long, as a badge with its picture inside is, it does not take for a definition,
 * and with it none of those that follow in the same block, so such a one stands in a block of its own.
 */
private fun readable(markdown: String): String =
    markdown.replace("\r\n", "\n").replace(LONG_DEFINITION) { "\n${it.value}\n" }

private val LONG_DEFINITION = Regex("(?m)^ {0,3}\\[[^\\]\\n]+]:[ \\t]*\\S{900,}.*$")

/**
 * True when [url] is safe for the page to fetch by itself.
 *
 * The same http/https restriction [isWebAddress] applies to a link, plus the
 * `data:` form, which carries its own bytes and reaches nothing. An image source
 * differs from a link in that nobody clicks it -- the fetch happens because the
 * description said so -- which is the argument for the gate, not against it.
 */
fun isFetchableUrl(url: String): Boolean =
    isWebAddress(url) || url.startsWith("data:", ignoreCase = true)

/**
 * Markdown -> HTML -> [HtmlBody], one path (Modrinth bodies are md with embedded
 * HTML).
 *
 * Both parses happen off the composition. A `remember` calculation runs inside
 * composition, which here is the UI thread, and a hundred-kilobyte description
 * pays a markdown tree build, an HTML generation and a second full HTML parse
 * there before the first frame of the page can be drawn.
 */
@Composable
fun MarkdownHtml(
    markdown: String,
    modifier: Modifier = Modifier,
    onLink: (String) -> Unit = rememberScopedCommand(SystemKeys.OpenUrl) ?: { _: String -> },
) {
    // Carried with the source it was parsed from. produceState keeps its last
    // value across a key change, so switching packs left the previous pack's
    // description on screen for as long as the new one took to parse.
    val parsed by produceState<Pair<String, String>?>(null, markdown) {
        value = markdown to withContext(Dispatchers.Default) { markdownToHtml(markdown) }
    }
    parsed?.takeIf { it.first == markdown }?.let { HtmlBody(it.second, modifier, onLink = onLink) }
}

/**
 * A description as a page of its own: it scrolls itself, and composes only the blocks that
 * are on screen.
 *
 * [MarkdownHtml] builds the whole body in the frame its parse lands in, which is what a
 * reader feels as the page sticking: a twenty-seven kilobyte description is thirteen hundred
 * nodes, and all of them are composed and measured before that frame can be drawn. Measured
 * on one machine it is about a fifth of a millisecond per node, so the cost of opening a page
 * was the length of its description.
 *
 * Here the top level of the document is a list, so the cost is the screenful in front of the
 * reader however long the description runs.
 *
 * What a list gives it takes: a block that leaves the screen is disposed, and reaching it again
 * composes it again. Scrolling therefore pays for every block that arrives, in either direction,
 * which is a few blocks per frame against the whole document in one. The numbers for both are in
 * `DescriptionCostProbe`.
 *
 * It takes the scroll, so whatever holds it must not: this is the whole of the pane it is
 * drawn in. A description that sits among other things on a scrolling page is [MarkdownHtml],
 * which cannot scroll itself and must not.
 */
@Composable
fun MarkdownPage(
    markdown: String,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    baseColor: Color = NxInk.main,
    state: LazyListState = rememberLazyListState(),
    onLink: (String) -> Unit = rememberScopedCommand(SystemKeys.OpenUrl) ?: { _: String -> },
) {
    // Both parses and the split into blocks off the composition, for the reason the other
    // two paths do it: all three walk the whole document.
    val parsed by produceState<Pair<String, List<Frag>>?>(null, markdown) {
        value = markdown to withContext(Dispatchers.Default) { group(Jsoup.parse(markdownToHtml(markdown)).body()) }
    }
    val frags = parsed?.takeIf { it.first == markdown }?.second ?: return
    val ctx = InlineCtx(
        linkColor = linkColor(baseColor),
        baseColor = baseColor,
        codeBg = NxColor.wash(NxInk.quiet, CODE_WASH),
    )
    // The page scrolls itself, so it draws its own bar: a long description is read by dragging it as well as by the
    // wheel, and the bar says how far in the reader is.
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(modifier.hoverable(hover)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(BLOCK_GAP),
        ) {
            items(frags) { frag ->
                // A column of one, so a block is drawn by the same code that draws it inside a
                // document. Nothing here reads its scope for anything but that.
                Column { fragment(frag, ctx, onLink, center = false, depth = 0) }
            }
        }
        NxVerticalScrollbar(
            state = state,
            revealed = hovered || state.isScrollInProgress,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
}

@Composable
fun HtmlBody(
    html: String,
    modifier: Modifier = Modifier,
    baseColor: Color = NxInk.main,
    onLink: (String) -> Unit = rememberScopedCommand(SystemKeys.OpenUrl) ?: { _: String -> },
) {
    val parsed by produceState<Pair<String, Element>?>(null, html) {
        value = html to withContext(Dispatchers.Default) { Jsoup.parse(html).body() }
    }
    val body = parsed?.takeIf { it.first == html }?.second ?: return
    val ctx = InlineCtx(
        linkColor = linkColor(baseColor),
        baseColor = baseColor,
        codeBg = NxColor.wash(NxInk.quiet, CODE_WASH),
    )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(BLOCK_GAP)) {
        blocks(body, ctx, onLink)
    }
}

private data class InlineCtx(
    val linkColor: Color,
    val baseColor: Color,
    val codeBg: Color,
    /** Every run of text is bold, as in a table's header cells. */
    val bold: Boolean = false,
)

/**
 * What a link in a description is drawn in.
 *
 * Deliberately not the theme's accent. A description is not part of the app's
 * chrome and its links are not app controls: on the default palette the accent
 * is violet, which is the colour a browser has meant "you have already been
 * there" for thirty years, so every link in every pack read as visited. Blue is
 * what a link is, and it stays blue whatever the palette is set to -- the one
 * thing here that has to be recognisable before it is read.
 *
 * The two shades are for the ground it sits on, not for the theme.
 */
private fun linkColor(onBase: Color): Color =
    if (onBase.luminance() > 0.5f) LINK_ON_DARK else LINK_ON_LIGHT

private val LINK_ON_DARK = Color(0xFF63A9FF)
private val LINK_ON_LIGHT = Color(0xFF1A62CC)

/** How far inline code is tinted toward the quiet ink, so it stands apart on whatever plane holds the text. */
private const val CODE_WASH = 0.12f

/** A highlighter's yellow, thin enough that text in either theme stays readable over it. */
private val MARK_BG = Color(0x66FFD54F)

/**
 * Air between two blocks of prose. A description is paragraphs, lists and code
 * with headings over them, and at the old eight it read as one column of text
 * with the headings floating in it rather than as sections.
 */
private val BLOCK_GAP = 14.dp

/** Prose leading. Compose's default is tight for a body of running text. */
private val PROSE_LINE_HEIGHT = 1.5.em

/** Width of the quote bar, in pixels because it is drawn rather than measured. */
private const val QUOTE_BAR_PX = 3f

/**
 * How deep the walk will follow a document before it stops.
 *
 * Nesting in a description is a handful of levels; anything past that is either a
 * mistake or someone finding out what happens. What happens, without this, is
 * that the walk recurses as deep as the markup goes and takes the thread that
 * draws with it.
 */
private const val MAX_BLOCK_DEPTH = 32

private val BLOCK_TAGS = setOf(
    "p", "div", "section", "article", "header", "footer", "main", "aside", "figure", "center",
    "iframe",
    "h1", "h2", "h3", "h4", "h5", "h6",
    "ul", "ol", "li", "blockquote", "pre", "hr", "table", "thead", "tbody", "tr", "details", "summary",
)

private sealed interface Frag
private class InlineRun(val nodes: List<Node>) : Frag
private class BlockEl(val el: Element) : Frag

/**
 * How many bare `<br>` a run consists of, or zero when it holds anything else.
 *
 * Only a run that is NOTHING but breaks and whitespace counts: a `<br>` inside a
 * sentence is a line break and is already handled where the text is built.
 */
private fun breakRun(nodes: List<Node>): Int {
    var count = 0
    for (n in nodes) {
        when {
            n is TextNode && n.text().isBlank() -> {}
            n is Element && n.tagName().equals("br", true) -> count++
            else -> return 0
        }
    }
    return count
}

/** Vertical air one spacer `<br>` buys, which is a line of prose and no more. */
private val BREAK_HEIGHT = 10.dp

/** Split a parent's children into block elements and runs of inline nodes (pure -- no composition). */
private fun group(parent: Element): List<Frag> {
    val out = ArrayList<Frag>()
    val inline = ArrayList<Node>()
    fun flush() { if (inline.isNotEmpty()) { out.add(InlineRun(inline.toList())); inline.clear() } }
    for (n in parent.childNodes()) {
        val tag = (n as? Element)?.tagName()?.lowercase()
        if (tag != null && (tag in BLOCK_TAGS || (tag == "img" && !isInlineIcon(n)))) {
            flush(); out.add(BlockEl(n))
        } else {
            inline.add(n)
        }
    }
    flush()
    return out
}

@Composable
private fun ColumnScope.blocks(
    parent: Element,
    ctx: InlineCtx,
    onLink: (String) -> Unit,
    center: Boolean = false,
    depth: Int = 0,
) {
    // Past the floor, the document is rendered as the text it contains rather
    // than descended into. Every block here recurses, and a few of them measure
    // their subtree as well as laying it out, so a document nested deeply enough
    // does not merely render badly -- it does not return.
    if (depth >= MAX_BLOCK_DEPTH) {
        val text = parent.wholeText().trim()
        if (text.isNotEmpty()) NxText(text, style = TextStyle(color = ctx.baseColor, lineHeight = PROSE_LINE_HEIGHT))
        return
    }
    for (frag in remember(parent) { group(parent) }) {
        fragment(frag, ctx, onLink, center, depth)
    }
}

/**
 * One piece of a document: a block element, or the run of inline nodes between two of them.
 *
 * Apart from [blocks] because a description's top level is also drawn one piece at a time by
 * [MarkdownPage], which composes only the pieces on screen.
 */
@Composable
private fun ColumnScope.fragment(
    frag: Frag,
    ctx: InlineCtx,
    onLink: (String) -> Unit,
    center: Boolean,
    depth: Int,
) {
    when (frag) {
        is InlineRun -> {
            // A link wrapping a picture is inline markup, so a run of them
            // reaches here rather than the paragraph branch -- and only the
            // paragraph branch used to look for pictures, which is why
            // `<div align="center"><a><img></a></div>`, the ordinary banner,
            // came out as its alt text.
            val imgs = imageRunOfNodes(frag.nodes)
            val ann = if (imgs == null) buildInline(frag.nodes, ctx, onLink) else null
            val spacers = if (imgs == null) breakRun(frag.nodes) else 0
            if (imgs != null) ImageRunBlock(imgs, onLink, center = center)
            // A run of bare `<br>` between two blocks is how a description
            // spaces itself out -- Essential's uses thirty-nine of them, four
            // at a time. They carry no text, so the blank-text guard below
            // dropped every one of them and the page came out with its
            // pictures stacked flush against each other. The author asked for
            // air; this is the air.
            else if (spacers > 0) Spacer(Modifier.height(BREAK_HEIGHT * spacers))
            else if (ann != null && ann.text.isNotBlank()) HtmlText(
                ann,
                style    = TextStyle(
                    color = ctx.baseColor,
                    lineHeight = PROSE_LINE_HEIGHT,
                    textAlign = if (center) TextAlign.Center else TextAlign.Unspecified,
                ),
                modifier = if (center) Modifier.fillMaxWidth() else Modifier,
            )
        }
        is BlockEl -> block(frag.el, ctx, onLink, center, depth)
    }
}

@Composable
private fun ColumnScope.block(
    el: Element,
    ctx: InlineCtx,
    onLink: (String) -> Unit,
    center: Boolean = false,
    depth: Int = 0,
) {
    val align = cssTextAlign(el).let { if (it == TextAlign.Unspecified && center) TextAlign.Center else it }
    // An element's own alignment, folded with the one it inherited, read once. It
    // used to be worked out inside the paragraph branch alone, so a div, a
    // section, a heading, a quote and a list each dropped it on the floor.
    val centred = align == TextAlign.Center
    when (el.tagName().lowercase()) {
        // <center> (and align=center containers): center BOTH text and images.
        // A centered image-only run (a banner wrapped in center>a>img) renders as
        // a real image, not its empty alt.
        "center" -> {
            val imgs = imageRunOf(el)
            if (imgs != null) ImageRunBlock(imgs, onLink, center = true)
            else Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { blocks(el, ctx, onLink, center = true, depth = depth + 1) }
        }
        "h1", "h2", "h3", "h4", "h5", "h6" -> {
            val tag = el.tagName().lowercase()
            val base = when (tag) {
                "h1" -> NxType.headlineMedium
                "h2" -> NxType.headlineSmall
                "h3" -> NxType.titleLarge
                "h4" -> NxType.titleMedium
                else -> NxType.titleSmall
            }
            // Extra air above a heading so sections read as sections, not one wall.
            val top = if (tag == "h1" || tag == "h2") 10.dp else 4.dp
            val ruled = tag == "h1" || tag == "h2"
            Column(Modifier.padding(top = top)) {
                HtmlText(
                    buildInline(el.childNodes(), ctx, onLink),
                    style    = base.copy(color = ctx.baseColor, textAlign = align, fontWeight = FontWeight.Bold),
                    modifier = if (centred) Modifier.fillMaxWidth() else Modifier,
                )
                // A rule under the top two levels. Bold alone does not separate a
                // section from the paragraph above it once a description runs long
                // enough to have sections at all.
                if (ruled) NxDivider(
                    color = NxInk.line,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
        }
        "p", "figure" -> {
            // Image-only paragraph (badges / a banner / a video thumbnail, however
            // wrapped) -> clickable images. A paragraph that (invalidly, but as
            // Modrinth emits) holds block children -> flow them. Otherwise inline text.
            //
            // The element's OWN alignment counts, not just the one it inherited.
            // `<p align="center">` around a row of badges is how a description
            // centres them, and reading only the inherited flag left every one of
            // those rows hard against the left edge.
            val imgs = imageRunOf(el)
            when {
                imgs != null -> ImageRunBlock(imgs, onLink, center = centred)
                el.children().any {
                    it.tagName().lowercase() in BLOCK_TAGS || (it.tagName().equals("img", true) && !isInlineIcon(it))
                } -> blocks(el, ctx, onLink, centred, depth + 1)
                else -> {
                    // An empty paragraph is markup, not content. Drawn anyway it
                    // took a full line plus the gap between blocks, and a run of
                    // them -- which is how some descriptions space themselves --
                    // opened holes down the page.
                    val ann = buildInline(el.childNodes(), ctx, onLink)
                    if (ann.text.isNotBlank()) HtmlText(
                        ann,
                        style    = TextStyle(color = ctx.baseColor, lineHeight = PROSE_LINE_HEIGHT, textAlign = align),
                        modifier = if (centred) Modifier.fillMaxWidth() else Modifier,
                    )
                }
            }
        }
        "ul", "ol" -> ListBlock(el, ctx, onLink, ordered = el.tagName().equals("ol", true), center = centred, depth = depth)
        // A bar and indentation, no fill. A filled box reads as a callout -- a thing
        // the author marked as important -- and a quote is not that; it is the same
        // prose, set aside. The fill also stacked with a code block or a table
        // inside the quote, putting a surface on a surface.
        //
        // The bar is DRAWN, not laid out. As a sibling stretched to the row's
        // height it forced an intrinsic measurement of the quote's whole subtree
        // on top of the real one, and quotes nest: each level multiplied the work
        // of the level inside it by about three, so sixteen levels -- thirty-six
        // characters of markdown -- took over a minute to lay out one line, on the
        // thread that draws. Drawing it behind the content costs one rectangle.
        "blockquote" -> {
            val bar = NxColor.wash(NxColor.lead(), 0.55f)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind { drawRect(color = bar, size = Size(QUOTE_BAR_PX, size.height)) }
                    .padding(start = 17.dp),
                verticalArrangement = Arrangement.spacedBy(BLOCK_GAP),
            ) { blocks(el, ctx, onLink, centred, depth + 1) }
        }
        // Scrolls sideways rather than wrapping. Wrapped code is code with its
        // structure taken out, and a line long enough to wrap is usually the one
        // being copied.
        "pre" -> NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxWidth(), shape = NxShapes.control) {
            Box(
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                NxText(
                    el.wholeText().trimEnd(),
                    style = TextStyle(color = ctx.baseColor, fontFamily = FontFamily.Monospace),
                )
            }
        }
        "hr" -> NxDivider(
            color = NxInk.line,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        "img" -> ImageBlock(el, align)
        "iframe" -> EmbedBlock(el, onLink)
        "table" -> TableBlock(el, ctx, onLink, depth)
        "details" -> DetailsBlock(el, ctx, onLink, depth)
        // div / section / li / summary / details / unknown container -> flow children (propagating center).
        else -> blocks(el, ctx, onLink, centred, depth + 1)
    }
}

@Composable
private fun ListBlock(el: Element, ctx: InlineCtx, onLink: (String) -> Unit, ordered: Boolean, center: Boolean, depth: Int) {
    val items = el.children().filter { it.tagName().equals("li", true) }
    // Text that is not in an item is still text. Rendering only the items dropped
    // it silently, which is the one thing this renderer is not supposed to do.
    val stray = remember(el) {
        el.childNodes().filterNot { it is Element && it.tagName().equals("li", true) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val loose = buildInline(stray, ctx, onLink)
        if (loose.text.isNotBlank()) {
            HtmlText(loose, style = TextStyle(color = ctx.baseColor, lineHeight = PROSE_LINE_HEIGHT))
        }
        items.forEachIndexed { i, li ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NxText(if (ordered) "${i + 1}." else "•", style = TextStyle(color = ctx.baseColor))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    blocks(li, ctx, onLink, center, depth + 1)
                }
            }
        }
    }
}

@Composable
private fun TableBlock(el: Element, ctx: InlineCtx, onLink: (String) -> Unit, depth: Int) {
    // Bare Text-in-columns read as loose text. What makes a grid legible is the
    // grid: an outer edge that says where the table ends, a header that is not
    // just bold text, banded rows so the eye holds a line across, and a rule
    // between columns -- without that last one two short cells beside each other
    // are indistinguishable from one cell with a space in it.
    // The rows of THIS table. A descendant query hoists a nested table's rows
    // into the outer one, where they are drawn as extra rows and again inside the
    // cell that holds the nested table -- the same content twice, in two shapes.
    val rows = remember(el) { el.select("tr").filter { row -> owningTable(row) === el } }
    val cellsByRow = remember(el) {
        rows.map { tr -> tr.children().filter { it.tagName().equals("td", true) || it.tagName().equals("th", true) } }
    }
    // One set of columns for the whole table, not one per row. Widths are usually
    // declared once, on the header or the first row, and every row below is meant
    // to line up under it.
    val columns = remember(el) { tableColumns(cellsByRow) }
    NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxWidth(), shape = NxShapes.control) {
        val line = NxInk.line
        val banded = NxColor.wash(NxInk.main, BANDED_ROW_WASH)
        val headerBg = NxColor.wash(NxInk.main, HEADER_ROW_WASH)
        Column(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { rowIdx, tr ->
                val cells = cellsByRow[rowIdx]
                val slots = remember(tr) { rowSlots(cells, columns) }
                val header = cells.any { it.tagName().equals("th", true) }
                TableRow(
                    slots = slots,
                    line = line,
                    modifier = when {
                        header -> Modifier.background(headerBg)
                        rowIdx % 2 == 0 -> Modifier
                        else -> Modifier.background(banded)
                    },
                ) {
                    cells.forEach { cell -> TableCell(cell, header, ctx, onLink, depth) }
                }
                if (rowIdx < rows.size - 1) NxDivider(color = line)
            }
        }
    }
}

/** How far a banded row and a header row are tinted toward the main ink. */
private const val BANDED_ROW_WASH = 0.05f
private const val HEADER_ROW_WASH = 0.10f

/** The nearest table above [el], so a nested table's rows are not taken for the outer one's. */
private fun owningTable(el: Element): Element? {
    var p = el.parent()
    while (p != null && !p.tagName().equals("table", true)) p = p.parent()
    return p
}

/**
 * One row, laid out by hand.
 *
 * Each cell is measured at exactly the width its slot works out to, the row takes
 * the height of its tallest cell, and the rules between columns are drawn at the
 * boundaries that measurement produced. A Row with weights cannot mix fixed and
 * shared widths the way a table does, and stretching a rule to the row's height
 * needs the row's intrinsic height, which nests: once a cell can hold a table of
 * its own, every level measured the level inside it again.
 *
 * Fixed widths are held to most of the row, so a table declared wider than the
 * column still leaves its shared columns something to draw in.
 */
@Composable
private fun TableRow(
    slots: List<ColumnSpan>,
    line: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val rules = remember { RuleXs() }
    Layout(
        content = content,
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val w = 1.dp.toPx()
                for (x in rules.xs) drawRect(line, topLeft = Offset(x.toFloat(), 0f), size = Size(w, size.height))
            },
    ) { measurables, constraints ->
        val fixed = slots.map { it.fixedPx.dp.roundToPx().toFloat() }
        val shareTotal = slots.sumOf { it.share.toDouble() }.toFloat()
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat()
                    else fixed.sum() + slots.count { it.share > 0f } * UNBOUNDED_SHARE.roundToPx()
        val fixedSum = fixed.sum()
        val scale = if (fixedSum > width * MAX_FIXED_FRACTION) width * MAX_FIXED_FRACTION / fixedSum else 1f
        val remaining = (width - fixedSum * scale).coerceAtLeast(0f)
        // Boundaries from a running sum, rounded once each, so the rounding never
        // opens a gap or an overlap between two cells.
        val edges = IntArray(slots.size + 1)
        var acc = 0f
        slots.forEachIndexed { i, s ->
            val shared = if (shareTotal > 0f) remaining * s.share / shareTotal
                         else if (i == slots.lastIndex) remaining else 0f
            acc += fixed[i] * scale + shared
            edges[i + 1] = acc.roundToInt().coerceAtMost(width.roundToInt())
        }
        val placeables = measurables.mapIndexed { i, m ->
            val w = (edges[i + 1] - edges[i]).coerceAtLeast(0)
            m.measure(Constraints(minWidth = w, maxWidth = w))
        }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        rules.xs = IntArray((slots.size - 1).coerceAtLeast(0)) { edges[it + 1] }
        layout(width.roundToInt(), height) {
            placeables.forEachIndexed { i, p -> p.placeRelative(edges[i], 0) }
        }
    }
}

/** Where the last measurement put the rules; read by the draw that follows it. */
private class RuleXs(var xs: IntArray = IntArray(0))

/** What a shared column is given when nothing above says how wide the row is. */
private val UNBOUNDED_SHARE = 200.dp

/** The most of a row that fixed-width columns may claim before they are scaled down. */
private const val MAX_FIXED_FRACTION = 0.7f

/**
 * One cell. Text is a line of text, and anything more is laid out like the page.
 *
 * Descriptions use a table as a layout grid far more often than as a table: a
 * picture in one cell and a heading with its paragraph in the other, row after
 * row. Drawn as one run of text, the picture was reduced to its alt text, usually
 * nothing, and the heading ran into its paragraph as the same sentence.
 */
@Composable
private fun TableCell(
    cell: Element,
    header: Boolean,
    ctx: InlineCtx,
    onLink: (String) -> Unit,
    depth: Int,
) {
    val align = cssTextAlign(cell)
    // A cell is never itself a match: `td` and `th` are not in the query.
    val rich = remember(cell) { cell.selectFirst(RICH_CELL_QUERY) != null }
    // A header cell is bold however much it holds, which is what a browser does
    // with a `th`. Carried in the context so every run of text inside it agrees.
    val cellCtx = if (header) ctx.copy(bold = true) else ctx
    if (rich) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = CELL_PAD_V),
            horizontalAlignment = when (align) {
                TextAlign.Center -> Alignment.CenterHorizontally
                TextAlign.End, TextAlign.Right -> Alignment.End
                else -> Alignment.Start
            },
            verticalArrangement = Arrangement.spacedBy(BLOCK_GAP),
        ) { blocks(cell, cellCtx, onLink, center = align == TextAlign.Center, depth = depth + 1) }
    } else {
        HtmlText(
            buildInline(cell.childNodes(), cellCtx, onLink),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = CELL_PAD_V),
            style = TextStyle(color = ctx.baseColor, lineHeight = PROSE_LINE_HEIGHT, textAlign = align),
        )
    }
}

private val CELL_PAD_V = 8.dp

/** What makes a cell more than a line of text. */
private val RICH_CELL_QUERY = (BLOCK_TAGS + "img").joinToString(", ")

/**
 * How much of a row one cell or one column takes: a share of what the fixed
 * columns leave, plus a fixed width in CSS pixels. A single column has one or the
 * other. A cell spanning several has the sum of theirs.
 */
internal data class ColumnSpan(val share: Float, val fixedPx: Float)

/**
 * The columns of a table, from the widths its cells declare.
 *
 * A column's width is the first one declared by a cell that sits in that column
 * alone, from whichever row declares it. Percentages are shares, and shares that
 * fall short of a hundred are scaled up to fill the row, which is what a browser
 * does with a table spanning its column. Pixel widths are fixed when something
 * else in the table is not, and proportions when every column is in pixels,
 * since a fixed table wider than the column has nowhere to go. A column that
 * declares nothing shares what the others left, and never less than a floor,
 * because `width="100%"` beside an undeclared cell means "take the rest", not
 * "leave the other one nothing".
 */
internal fun tableColumns(rows: List<List<Element>>): List<ColumnSpan> {
    val declared = ArrayList<CssWidth?>()
    var count = 0
    for (cells in rows) {
        var col = 0
        for (cell in cells) {
            val span = colspan(cell)
            while (declared.size < col + span) declared.add(null)
            if (span == 1 && declared[col] == null) declared[col] = declaredWidth(cell)
            col += span
        }
        count = maxOf(count, col)
    }
    if (count == 0) return emptyList()
    while (declared.size < count) declared.add(null)
    val percentSum = declared.sumOf { ((it as? CssWidth.Percent)?.value ?: 0f).toDouble() }.toFloat()
    val anyPercent = declared.any { it is CssWidth.Percent }
    val undeclared = declared.count { it == null }
    val allPx = declared.all { it is CssWidth.Px }
    val leftover = if (undeclared > 0) maxOf((100f - percentSum) / undeclared, MIN_UNDECLARED_SHARE) else 0f
    return declared.map { w ->
        when (w) {
            is CssWidth.Percent -> ColumnSpan(share = w.value, fixedPx = 0f)
            is CssWidth.Px -> if (allPx) ColumnSpan(share = w.value, fixedPx = 0f) else ColumnSpan(share = 0f, fixedPx = w.value)
            null -> ColumnSpan(share = if (anyPercent) leftover else 1f, fixedPx = 0f)
        }
    }
}

/**
 * What each cell of one row takes, in order, followed by one empty slot for any
 * columns the row does not reach, so a short row still lines up with the rest.
 */
internal fun rowSlots(cells: List<Element>, columns: List<ColumnSpan>): List<ColumnSpan> {
    val out = ArrayList<ColumnSpan>()
    var col = 0
    for (cell in cells) {
        val span = colspan(cell)
        val covered = columns.subList(col.coerceAtMost(columns.size), (col + span).coerceAtMost(columns.size))
        out.add(ColumnSpan(covered.sumOf { it.share.toDouble() }.toFloat(), covered.sumOf { it.fixedPx.toDouble() }.toFloat()))
        col += span
    }
    if (col < columns.size) {
        val rest = columns.subList(col, columns.size)
        out.add(ColumnSpan(rest.sumOf { it.share.toDouble() }.toFloat(), rest.sumOf { it.fixedPx.toDouble() }.toFloat()))
    }
    return out
}

private fun colspan(cell: Element): Int = (cell.attr("colspan").trim().toIntOrNull() ?: 1).coerceIn(1, MAX_COLSPAN)

private const val MAX_COLSPAN = 64

/** The least share, out of a hundred, that a column declaring nothing is left with. */
private const val MIN_UNDECLARED_SHARE = 15f

/** A width as an element declares it, in the attribute or in its style. */
internal sealed interface CssWidth {
    data class Percent(val value: Float) : CssWidth
    data class Px(val value: Float) : CssWidth
}

/**
 * The width [el] declares, or null when it declares none that can be read.
 * The style wins over the attribute, as it does in a browser.
 */
internal fun declaredWidth(el: Element): CssWidth? {
    val fromStyle = STYLE_WIDTH.find(el.attr("style"))?.groupValues?.getOrNull(1)?.trim()
    val raw = (fromStyle ?: el.attr("width")).trim().lowercase(Locale.ROOT)
    if (raw.isEmpty()) return null
    // Finite and bounded before anything adds them up: `1e40` parses, as infinity,
    // and a row whose share is infinite hands every cell a pixel.
    return when {
        raw.endsWith("%") -> raw.dropLast(1).trim().toFloatOrNull()
            ?.takeIf { it.isFinite() && it > 0f }?.let { CssWidth.Percent(it.coerceAtMost(100f)) }
        else -> raw.removeSuffix("px").trim().toFloatOrNull()
            ?.takeIf { it.isFinite() && it > 0f }?.let { CssWidth.Px(it.coerceAtMost(MAX_DECLARED_PX)) }
    }
}

/** Wider than any column a description is shown in, and small enough to add up safely. */
private const val MAX_DECLARED_PX = 4096f

/** A declared percentage width as a share of the column, capped at all of it. */
private fun widthFraction(el: Element): Float? =
    (declaredWidth(el) as? CssWidth.Percent)?.value?.let { (it / 100f).coerceIn(0.01f, 1f) }

/**
 * A `<details>` that actually folds.
 *
 * Both halves of it were rendered unconditionally before: the summary came out as
 * a stray line of text and the body it was meant to hide sat open underneath, so
 * a description that put its long tables and its spoilers behind a fold showed
 * all of them at once and the fold's label read as a heading nobody had styled.
 */
@Composable
private fun DetailsBlock(el: Element, ctx: InlineCtx, onLink: (String) -> Unit, depth: Int) {
    val summary = remember(el) { el.children().firstOrNull { it.tagName().equals("summary", true) } }
    // The summary is the control, so it must not also be rendered as content. A
    // detached copy keeps the parse tree untouched for anything else reading it.
    //
    // Its OWN summary, not every summary beneath it: a fold inside a fold is
    // ordinary in a description, and a descendant query strips the inner one's
    // label too, leaving it with a blank header.
    val inner = remember(el) {
        el.clone().also { copy ->
            copy.children().filter { it.tagName().equals("summary", true) }.forEach { it.remove() }
        }
    }
    // Saveable, not remembered: a list disposes a block that leaves the screen, and a fold
    // the reader opened has to come back open rather than shut under their hand.
    var open by rememberSaveable(el) { mutableStateOf(el.hasAttr("open")) }
    val shape = NxShapes.control
    val line = NxInk.line
    Column(
        Modifier.fillMaxWidth().clip(shape).border(1.dp, line, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(NxColor.wash(NxInk.main, HEADER_ROW_WASH))
                .clickable { open = !open }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Symbol(
                if (open) NxIcon.ExpandMore else NxIcon.ChevronRight,
                contentDescription = null,
                tint = ctx.baseColor,
                modifier = Modifier.size(18.dp),
            )
            HtmlText(
                summary?.let { buildInline(it.childNodes(), ctx, onLink) } ?: InlineText(AnnotatedString(""), emptyMap()),
                style = TextStyle(color = ctx.baseColor, fontWeight = FontWeight.Bold),
            )
        }
        if (open) {
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(BLOCK_GAP),
            ) { blocks(inner, ctx, onLink, depth = depth + 1) }
        }
    }
}

/**
 * A block image. The column bounds its width; nothing bounds its height.
 *
 * That is `height: auto`, and it is the only arrangement that agrees with the
 * source. A ceiling on the height silently decides the width too, and for
 * anything wider than it is tall that decision is a large reduction: against a
 * 560 ceiling a panel meant to fill the column was drawn two thirds of it, and
 * against the badge-row ceiling of 220 a 1920x977 screenshot was drawn 432 wide.
 *
 * [maxHeight] is left for the one case that genuinely wants it: a row of badges
 * stays a row only if no member of it can set the height of the rest.
 */
@Composable
private fun SizedImage(
    src: String,
    alt: String?,
    maxHeight: Dp?,
    maxWidth: Dp? = null,
    // A percentage width is a demand, not a ceiling: `width="80%"` means the
    // picture spans four fifths of what holds it, scaled up if it has to be,
    // which is what a browser draws.
    fraction: Float? = null,
    modifier: Modifier = Modifier,
) {
    // Trimmed first. A description is hand-written HTML and authors leave a space
    // inside the quotes; `URI()` throws on one, the gate below then read the
    // address as unfetchable, and a perfectly good banner was dropped with
    // nothing anywhere saying why.
    val url = src.trim()
    // A picture that is not drawn leaves its alt text, as a browser does. Without
    // it a cell holding nothing but an unreachable logo came out empty.
    var failed by remember(url) { mutableStateOf(false) }
    // Same gate the links get, for the same reason: a description is written by a
    // third party, and an image source is a fetch the page performs on its own.
    // A `file:` source would make remote text drive a local read.
    if (!isFetchableUrl(url) || failed) {
        if (!alt.isNullOrBlank()) NxText(alt, style = TextStyle(color = NxInk.quiet), modifier = modifier)
        return
    }
    // The picture's own proportions, once it has arrived. A width the column sets
    // is not enough on its own: inside a scrolling page the height is unbounded,
    // the loader then keeps the picture at its natural size, and a small image at
    // `width="100%"` sat in the middle of a wide empty box. With the ratio the box
    // has a height, and Fit scales the picture up to fill it.
    var ratio by remember(url) { mutableStateOf<Float?>(null) }
    AsyncImage(
        model              = url,
        contentDescription = alt,
        contentScale       = ContentScale.Fit,
        onSuccess          = { state ->
            if (fraction != null) {
                val size = state.painter.intrinsicSize
                if (size.isSpecified && size.width > 0f && size.height > 0f) ratio = size.width / size.height
            }
        },
        onError            = { failed = true },
        modifier           = modifier
            .then(if (fraction != null) Modifier.fillMaxWidth(fraction) else Modifier)
            .then(if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier)
            .then(ratio?.let { Modifier.aspectRatio(it) } ?: Modifier)
            .then(if (maxHeight != null) Modifier.heightIn(max = maxHeight) else Modifier)
            .clip(NxShapes.control),
    )
}

/**
 * An embedded video, as far as a native window can honour one.
 *
 * A description is HTML and authors put a YouTube player at the top of it. There
 * is no web view here to run one in, and the previous answer was to drop the
 * element entirely -- so the page opened on a paragraph about a mod whose whole
 * pitch was the trailer above it.
 *
 * Drawn as the still and a play mark, which is what a player looks like before
 * anybody presses it. That still is fetched from Google, so opening a mod page
 * reaches Google whenever the description embeds a video -- a deliberate choice,
 * taken because the alternative was a page visibly poorer than the one it is a
 * native answer to. Everything else on the page already fetches from wherever the
 * author pointed it.
 */
@Composable
private fun EmbedBlock(el: Element, onLink: (String) -> Unit) {
    val id = youtubeId(el.attr("src").trim().ifBlank { el.attr("data-src").trim() }) ?: return
    VideoFigure(id, el.attr("title").trim().ifBlank { null }, onLink)
}

/**
 * The video [id] over the width of the column: its still, and after a press the player in the same place, whose own sign
 * leads to the full screen. Where the build has no player the press goes to [onLink] with the page of the video.
 */
@Composable
private fun VideoFigure(id: String, title: String?, onLink: (String) -> Unit) {
    val watch = "https://www.youtube.com/watch?v=$id"
    val player = LocalWidgetRegistry.current[MediaWidgets.Video]
    // Kept over a scroll away and back, where the player goes on from where it was left.
    var playing by rememberSaveable(id) { mutableStateOf(false) }
    // The sharp frame where the upload has one, the one every video has where
    // it does not. maxres is absent on older and lower-resolution uploads, and
    // a missing still would leave a black rectangle with a button on it.
    var sharp by rememberSaveable(id) { mutableStateOf(true) }
    val still = "$THUMB_BASE/$id/${if (sharp) "maxresdefault" else "hqdefault"}.jpg"
    Box(
        modifier = Modifier
            .padding(vertical = 8.dp)
            // Over the whole column of a wide window it would be taller than the page.
            .widthIn(max = VIDEO_MAX_WIDTH)
            .fillMaxWidth()
            // The shape of the thing rather than the size of the frame: an author
            // writing width="560" height="315" is describing 16:9, and the column
            // decides how much of it there is room for.
            .aspectRatio(16f / 9f)
            .clip(NxShapes.control)
            .background(Color.Black)
            .layerTrigger()
            // The player takes its own presses.
            .then(if (playing) Modifier else Modifier.clickable { if (player != null) playing = true else onLink(watch) }),
        contentAlignment = Alignment.Center,
    ) {
        if (playing && player != null) {
            player.Render(remember(id) { videoWidget("description.video", VideoEmbed(watch, posterUrl = still)) })
            return@Box
        }
        AsyncImage(
            model = still,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onError = { sharp = false },
        )
        // Ours, not theirs: a neutral plate and a plain triangle is the universal
        // mark for this, and wearing another product's badge would be claiming to
        // BE their player rather than to link to it.
        Box(
            Modifier.size(width = 64.dp, height = 46.dp)
                .clip(NxShapes.control)
                .background(NxMedia.scrim.copy(alpha = 0.62f)),
            contentAlignment = Alignment.Center,
        ) {
            Symbol(NxIcon.PlayArrow, contentDescription = null, tint = NxMedia.ink, size = 30.dp)
        }
    }
}

/**
 * The video a picture stands for: a still of the service's own, linked to the page of that video. It is what an author writes
 * where a frame is not taken, `[![Review](still)](page)`, so it is drawn as one. Null for a picture of the author's own.
 */
internal fun videoOfStill(src: String, href: String): String? {
    if (!isWebAddress(src)) return null
    val host = runCatching { URI(src).host }.getOrNull()?.lowercase() ?: return null
    val stills = host == "img.youtube.com" || host == "ytimg.com" || host.endsWith(".ytimg.com")
    return youtubeId(href).takeIf { stills }
}

private val VIDEO_MAX_WIDTH = 960.dp

/** Where a video's still frames live. */
private const val THUMB_BASE = "https://i.ytimg.com/vi"

/**
 * The video an embed stands for, or null when the source is not one we can name.
 *
 * An unknown frame is left undrawn rather than turned into a link nobody can
 * judge: a description is third-party HTML, and an iframe is where an advert
 * would be.
 */
private fun youtubeId(src: String): String? {
    if (!isWebAddress(src)) return null
    val host = runCatching { URI(src).host }.getOrNull()?.removePrefix("www.")?.lowercase() ?: return null
    val id = when (host) {
        "youtube.com", "youtube-nocookie.com" ->
            src.substringAfter("/embed/", "").substringBefore('?').substringBefore('/')
                .ifBlank { Regex("[?&]v=([^&]+)").find(src)?.groupValues?.getOrNull(1).orEmpty() }
        "youtu.be" -> URI(src).path.orEmpty().trim('/').substringBefore('/')
        else -> return null
    }
    // A video id is opaque but bounded; anything else came from a URL we misread.
    return id.takeIf { it.isNotBlank() && it.length <= 24 && it.all { c -> c.isLetterOrDigit() || c == '-' || c == '_' } }
}

/** A row of badges stays a row; a tall one in it would set the height of the rest. */
private val BADGE_MAX_HEIGHT = 220.dp

@Composable
private fun ImageBlock(el: Element, align: TextAlign) {
    val src = el.attr("src").ifBlank { el.attr("data-src") }
    if (src.isBlank()) return
    // A declared size is a CEILING here, never a demand. Ignoring it altogether
    // was the previous answer and it drew a 250-wide Patreon badge at its natural
    // 1100, which is the same defect the other way round: an author who says 250
    // is saying "no larger than", and clamping to the column means honouring that
    // can no longer overflow the way a fixed width did.
    // A picture is a block here and not a letter on a line, so where the line stands has to be asked for apart. One the
    // author floats to the right stands there with the text under it, since nothing here flows round a picture.
    Box(
        modifier = if (align == TextAlign.Center || align == TextAlign.End) Modifier.fillMaxWidth() else Modifier,
        contentAlignment = when (align) {
            TextAlign.Center -> Alignment.TopCenter
            TextAlign.End -> Alignment.TopEnd
            else -> Alignment.TopStart
        },
    ) {
        SizedImage(
            src = src,
            alt = el.attr("alt").ifBlank { null },
            maxHeight = declaredPx(el, "height"),
            maxWidth = declaredPx(el, "width"),
            fraction = widthFraction(el),
        )
    }
}

/**
 * A size the author declared, in CSS pixels, from the attribute or the style.
 *
 * Read as dp, which is only true at one scale, and that is fine for a ceiling:
 * too generous on a dense display is a picture at its natural size, which is
 * what the page did everywhere before.
 */
private fun declaredPx(el: Element, axis: String): Dp? {
    val fromAttr = el.attr(axis).trim()
    val fromStyle = STYLE_PX.getValue(axis).find(el.attr("style"))?.groupValues?.getOrNull(1)
    val raw = (fromStyle ?: fromAttr).removeSuffix("px").trim()
    val value = raw.toFloatOrNull() ?: return null
    return value.takeIf { it > 0f }?.dp
}

/**
 * A still image and its optional wrapping link, with the size its tag declared:
 * pixel ceilings and a percentage share of the column, read once here so a
 * picture in a run is sized by the same rules as one on its own.
 */
private data class ImgItem(
    val src: String,
    val alt: String,
    val href: String?,
    val maxWidth: Dp? = null,
    val maxHeight: Dp? = null,
    val fraction: Float? = null,
)

private fun imgItem(img: Element, href: String?) = ImgItem(
    src = imgSrc(img),
    // A link whose picture is not drawn has to leave something to press.
    alt = img.attr("alt").ifBlank { href?.let(::siteOf).orEmpty() },
    href = href,
    maxWidth = declaredPx(img, "width"),
    maxHeight = declaredPx(img, "height"),
    fraction = widthFraction(img),
)

/** The site [href] leads to, or null for a place in the page itself. */
private fun siteOf(href: String): String? = runCatching { URI(href.trim()).host }.getOrNull()?.removePrefix("www.")

/**
 * The images of a paragraph whose only significant content is images (bare or
 * link-wrapped) -- the badge / video-thumbnail rows markdown emits as
 * `[![alt](img)](href)`. Returns null when the paragraph carries real text too,
 * so prose paragraphs keep their normal inline rendering.
 */
private fun imageRunOf(el: Element): List<ImgItem>? = imageRunOfNodes(el.childNodes())

/** The same question asked of a run of sibling nodes rather than of an element. */
private fun imageRunOfNodes(nodes: List<Node>): List<ImgItem>? {
    val items = ArrayList<ImgItem>()
    // Walk the subtree; bail (null) the moment real text shows up, so a prose
    // paragraph keeps normal rendering. Descends through the inline / alignment
    // wrappers Modrinth stacks around banners -- `center > a > img`, `p > span >
    // img`, etc. -- which the old flat scan treated as "not an image run" and
    // dropped to empty alt text.
    fun walk(node: Node, href: String?): Boolean {
        when (node) {
            is TextNode -> if (node.text().isNotBlank()) return false
            is Element -> when (node.tagName().lowercase()) {
                "img" -> items.add(imgItem(node, href))
                "br" -> {}
                "a" -> {
                    val h = node.attr("href").ifBlank { null } ?: href
                    for (c in node.childNodes()) if (!walk(c, h)) return false
                }
                "center", "span", "font", "p", "div", "picture", "b", "strong", "em", "i" ->
                    for (c in node.childNodes()) if (!walk(c, href)) return false
                else -> return false
            }
        }
        return true
    }
    for (c in nodes) if (!walk(c, null)) return null
    return items.takeIf { it.isNotEmpty() }
}

private fun imgSrc(img: Element): String = img.attr("src").ifBlank { img.attr("data-src") }

/**
 * A row of images (badges, video thumbnails). Each opens its link via [onLink];
 * a video link gets a play badge and is routed to the in-app player upstream.
 *
 * A run of ONE is not a row -- it is a figure, and it is what a description means
 * by `![a screenshot](url)` on a line of its own. Held to the same height as a
 * strip of badges, every screenshot in a description came out a few hundred
 * pixels wide however large it really was, which is the only reason this
 * distinction exists.
 */
@Composable
private fun ImageRunBlock(items: List<ImgItem>, onLink: (String) -> Unit, center: Boolean = false) {
    val lone = items.singleOrNull()
    if (lone != null) {
        val href = lone.href
        href?.let { videoOfStill(lone.src, it) }?.let { return VideoFigure(it, lone.alt.ifBlank { null }, onLink) }
        val shape = NxShapes.control
        // Hover belongs to the picture, not to the line it sits on. Centred, the
        // clickable was stretched across the full width, so the cursor lit the
        // link up while nowhere near the image and the image itself never
        // answered. The inner box wraps its content, so it is exactly the photo.
        val interaction = remember { MutableInteractionSource() }
        val hovered by interaction.collectIsHoveredAsState()
        val ring by animateColorAsState(
            targetValue = if (hovered && href != null) NxColor.lead() else Color.Transparent,
            animationSpec = Motion.tap.of(),
            label = "figure-hover",
        )
        Box(
            modifier         = if (center) Modifier.fillMaxWidth() else Modifier,
            contentAlignment = if (center) Alignment.TopCenter else Alignment.TopStart,
        ) {
            Box(
                modifier = Modifier
                    .clip(shape)
                    .border(2.dp, ring, shape)
                    .then(
                        if (href != null) Modifier
                            .hoverable(interaction)
                            .layerTrigger()
                            .clickable(interactionSource = interaction, indication = null) { onLink(href) }
                        else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                SizedImage(
                    lone.src,
                    lone.alt.ifBlank { null },
                    maxHeight = lone.maxHeight,
                    maxWidth = lone.maxWidth,
                    fraction = lone.fraction,
                )
                if (href != null && isPlayableVideoUrl(href)) {
                    Box(
                        modifier         = Modifier.size(48.dp).clip(CircleShape)
                            .background(NxMedia.scrim.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Symbol(NxIcon.PlayArrow, contentDescription = null, tint = NxMedia.ink, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
        return
    }
    FlowRow(
        modifier              = if (center) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = if (center) Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                                else Arrangement.spacedBy(8.dp),
        verticalArrangement   = Arrangement.spacedBy(8.dp),
    ) {
        for (item in items) {
            val href = item.href
            Box(
                modifier         = if (href != null) Modifier.layerTrigger().clickable { onLink(href) } else Modifier,
                contentAlignment = Alignment.Center,
            ) {
                // Through the same gate a lone image goes through. Reached
                // directly, this branch fetched whatever a description named --
                // one image was refused and two were not.
                // The badge ceiling keeps a row of badges a row. A picture that
                // declares its share of the line is not a badge and is sized by
                // that share, so the ceiling does not apply to it.
                SizedImage(
                    item.src,
                    item.alt.ifBlank { null },
                    maxHeight = if (item.fraction != null) item.maxHeight
                                else item.maxHeight?.let { minOf(it, BADGE_MAX_HEIGHT) } ?: BADGE_MAX_HEIGHT,
                    maxWidth = item.maxWidth,
                    fraction = item.fraction,
                )
                if (href != null && isPlayableVideoUrl(href)) {
                    Box(
                        modifier         = Modifier.size(48.dp).clip(CircleShape).background(NxMedia.scrim.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Symbol(NxIcon.PlayArrow, contentDescription = null, tint = NxMedia.ink, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}

/**
 * Where the run is, for the one whitespace rule that needs to know.
 *
 * HTML drops whitespace at the start of a line: a source that writes a hard break
 * as a backslash and a newline leaves that newline in the markup, and a browser
 * renders nothing for it. Jsoup's `text()` collapses a run of whitespace to one
 * space but does not remove it, so without this every line after a break began
 * with a space and sat a few pixels right of the one above it. Two lines of prose
 * under a heading is where it shows, and it showed on every description written
 * that way.
 */
private class InlineFlow(
    var atLineStart: Boolean = true,
    val icons: MutableMap<String, InlineTextContent> = LinkedHashMap(),
)

/** A run of text and the small pictures that sit on its lines. */
private class InlineText(val text: AnnotatedString, val icons: Map<String, InlineTextContent>)

private fun buildInline(nodes: List<Node>, ctx: InlineCtx, onLink: (String) -> Unit): InlineText {
    val flow = InlineFlow()
    val text = buildAnnotatedString {
        if (ctx.bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { nodes.forEach { appendInline(it, ctx, flow, onLink) } }
        else nodes.forEach { appendInline(it, ctx, flow, onLink) }
    }
    return InlineText(text, flow.icons)
}

@Composable
private fun HtmlText(content: InlineText, style: TextStyle, modifier: Modifier = Modifier) {
    NxText(content.text, modifier = modifier, style = style, inlineContent = content.icons)
}

/**
 * The size of a picture small enough to sit on a line of text, or null for one
 * that is not.
 *
 * A mod's icon beside its name, a key glyph in a controls table, a flag beside a
 * language: always a few pixels square, and always with the size written on the
 * tag. Drawn as a block of its own, the icon took a line and pushed its label to
 * the next one. Only a declared size qualifies, since a line has to be laid out
 * before anything is downloaded and an undeclared picture could be any size.
 */
private fun inlineIconSize(img: Element): Pair<Float, Float>? {
    if (!img.tagName().equals("img", true) || !isFetchableUrl(imgSrc(img).trim())) return null
    val w = declaredPx(img, "width")?.value
    val h = declaredPx(img, "height")?.value
    if (w == null && h == null) return null
    if ((w ?: 0f) > INLINE_ICON_MAX || (h ?: 0f) > INLINE_ICON_MAX) return null
    return (w ?: h!!) to (h ?: w!!)
}

private fun isInlineIcon(node: Node): Boolean = node is Element && inlineIconSize(node) != null

/** The largest declared size that still reads as an icon on a line rather than a figure. */
private const val INLINE_ICON_MAX = 48f

private fun AnnotatedString.Builder.appendInline(
    node: Node,
    ctx: InlineCtx,
    flow: InlineFlow,
    onLink: (String) -> Unit,
) {
    when (node) {
        is TextNode -> {
            val text = if (flow.atLineStart) node.text().trimStart() else node.text()
            if (text.isNotEmpty()) {
                append(text)
                flow.atLineStart = false
            }
        }
        is Element -> {
            fun kids() = node.childNodes().forEach { appendInline(it, ctx, flow, onLink) }
            when (node.tagName().lowercase()) {
                "br" -> {
                    append("\n")
                    flow.atLineStart = true
                }
                "b", "strong" -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { kids() }
                "i", "em" -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { kids() }
                "u", "ins" -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { kids() }
                "s", "del", "strike" -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { kids() }
                "code" -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = ctx.codeBg)) { kids() }
                // Key names in a keybind table, which is most of what a mod's
                // controls section is: set apart the way code is, since that is
                // what a browser does with them too.
                "kbd", "samp", "tt" -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = ctx.codeBg)) { kids() }
                "sup" -> withStyle(SpanStyle(fontSize = 0.75.em, baselineShift = BaselineShift.Superscript)) { kids() }
                "sub" -> withStyle(SpanStyle(fontSize = 0.75.em, baselineShift = BaselineShift.Subscript)) { kids() }
                "small" -> withStyle(SpanStyle(fontSize = 0.85.em)) { kids() }
                "big" -> withStyle(SpanStyle(fontSize = 1.2.em)) { kids() }
                "mark" -> withStyle(SpanStyle(background = MARK_BG)) { kids() }
                "a" -> {
                    val href = node.attr("href")
                    // Underlined on hover, not at rest. A page of prose whose every
                    // link is permanently ruled reads as a page of corrections, and
                    // the underline is worth more as the answer to "is this the thing
                    // under my cursor" than as decoration that is always on.
                    if (href.isBlank()) kids() else withLink(
                        LinkAnnotation.Clickable(
                            tag = href,
                            styles = TextLinkStyles(
                                style = SpanStyle(color = ctx.linkColor),
                                focusedStyle = SpanStyle(color = ctx.linkColor, textDecoration = TextDecoration.Underline),
                                hoveredStyle = SpanStyle(color = ctx.linkColor, textDecoration = TextDecoration.Underline),
                                pressedStyle = SpanStyle(color = ctx.linkColor.copy(alpha = 0.75f), textDecoration = TextDecoration.Underline),
                            ),
                        ) { onLink(href) },
                    ) { kids() }
                }
                "span", "font" -> {
                    val c = cssColor(node)
                    if (c == null) kids() else withStyle(SpanStyle(color = c)) { kids() }
                }
                // A small picture sits on the line at the size it declares. Any other
                // picture that reaches a line falls back to its alt text, which is
                // ink on the line like any other, so the line has started.
                "img" -> {
                    val icon = inlineIconSize(node)
                    val alt = node.attr("alt")
                    if (icon != null) {
                        val id = "icon${flow.icons.size}"
                        val src = imgSrc(node).trim()
                        flow.icons[id] = InlineTextContent(
                            Placeholder(icon.first.sp, icon.second.sp, PlaceholderVerticalAlign.TextCenter),
                        ) {
                            AsyncImage(
                                model = src,
                                contentDescription = alt.ifBlank { null },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        appendInlineContent(id, alt.ifBlank { " " })
                        flow.atLineStart = false
                    } else if (alt.isNotBlank()) {
                        append(alt)
                        flow.atLineStart = false
                    }
                }
                // Unknown inline element -> its content, never the raw tag.
                else -> kids()
            }
        }
    }
}

/**
 * The inline-style readers' patterns, built once.
 *
 * Alignment is asked of every block, a width of every cell and every picture, a colour of every
 * span: a pattern compiled inside those functions was compiled thousands of times over one
 * description, on the thread composing it.
 */
private val STYLE_TEXT_ALIGN = Regex("(?:^|;)\\s*text-align\\s*:\\s*([^;]+)", RegexOption.IGNORE_CASE)
private val STYLE_WIDTH = Regex("(?:^|;)\\s*width\\s*:\\s*([^;]+)", RegexOption.IGNORE_CASE)
private val STYLE_COLOR = Regex("(?:^|;)\\s*color\\s*:\\s*([^;]+)", RegexOption.IGNORE_CASE)
private val STYLE_PX = listOf("width", "height").associateWith {
    Regex("(?:^|;)\\s*$it\\s*:\\s*([0-9.]+)\\s*px", RegexOption.IGNORE_CASE)
}

/** `text-align` / legacy `align` -> Compose [TextAlign]; [TextAlign.Unspecified] when unset. */
private fun cssTextAlign(el: Element): TextAlign {
    val v = el.attr("align").lowercase().ifBlank {
        STYLE_TEXT_ALIGN.find(el.attr("style"))?.groupValues?.getOrNull(1)?.trim()?.lowercase().orEmpty()
    }
    return when (v) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.End
        "justify" -> TextAlign.Justify
        "left" -> TextAlign.Start
        else -> TextAlign.Unspecified
    }
}

/** Inline `style="color: ..."` or legacy `color=` -> Compose [Color]; hex (#rgb/#rrggbb) + a few names. */
private fun cssColor(el: Element): Color? {
    val raw = STYLE_COLOR.find(el.attr("style"))?.groupValues?.getOrNull(1)?.trim()
        ?: el.attr("color").ifBlank { null }
        ?: return null
    return parseColor(raw)
}

private fun parseColor(raw: String): Color? {
    val v = raw.trim()
    if (v.startsWith("#")) {
        val hex = v.drop(1)
        val rrggbb = when (hex.length) {
            3 -> hex.map { "$it$it" }.joinToString("")
            6 -> hex
            else -> return null
        }
        val n = rrggbb.toLongOrNull(16) ?: return null
        return Color(0xFF000000L or n)
    }
    return NAMED_COLORS[v.lowercase()]
}

private val NAMED_COLORS = mapOf(
    "black" to Color.Black, "white" to Color.White, "red" to Color.Red, "green" to Color.Green,
    "blue" to Color.Blue, "gray" to Color.Gray, "grey" to Color.Gray, "yellow" to Color.Yellow,
    "cyan" to Color.Cyan, "magenta" to Color.Magenta,
)
