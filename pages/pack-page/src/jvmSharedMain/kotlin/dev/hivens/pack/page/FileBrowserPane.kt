package dev.hivens.pack.page

import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxVerticalScrollbar
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.system.api.SystemKeys
import dev.hivens.scope.rememberScopedCommand
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status

/**
 * Two-pane file browser scoped to a single instance directory. Left
 * pane is a lazily-loaded folder tree; right pane previews the
 * currently-selected file. Paths are resolved against the provided
 * root and the preview pane refuses to read anything outside it --
 * defensive guard against a symlink that points up the tree.
 *
 * Supported preview types:
 *  - Text files (extension whitelist): rendered as monospace,
 *    truncated past [TEXT_PREVIEW_MAX_BYTES] so opening a multi-MB
 *    log doesn't stall the UI.
 *  - Images (png/jpg/gif/webp/bmp): rendered through Coil's
 *    [AsyncImage] which caches the bitmap.
 *  - Everything else: file info card with size + an "open externally"
 *    button that hands the file to the host to open.
 */
@Composable
fun FileBrowserPane(rootDir: Path, modifier: Modifier = Modifier) {
    val s = strings(PackPageModule.ID)

    if (!rootDir.isDirectory()) {
        Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            NxText(
                text  = s.text("fileBrowserNoRoot"),
                style = NxType.bodyMedium,
                color = NxInk.quiet,
            )
        }
        return
    }

    // Real path used as the safety boundary for selection. Resolving
    // symlinks here means a selection through a symlink that points
    // outside the instance gets rejected (the realPath comparison
    // below catches it).
    val rootReal = remember(rootDir) { runCatching { rootDir.toRealPath() }.getOrDefault(rootDir) }

    var selected by remember { mutableStateOf<Path?>(null) }
    // Per-path expansion as a SnapshotStateMap: granular reactivity, so a
    // single subfolder toggle invalidates only the rows that read that
    // specific path's expansion state. Earlier mutableStateOf<Set<Path>>
    // implementation didn't reliably re-render children for tester on
    // Hyprland builds; the state-map form removes the structural-equality
    // ambiguity by tracking per-key reads explicitly.
    val expanded = remember { mutableStateMapOf<Path, Boolean>().apply { put(rootDir, true) } }
    // The walk lists a directory per expanded node, so calling it straight from
    // the composable body put a synchronous filesystem crawl on the composition
    // thread -- and not once, but on every recomposition, including ones that had
    // nothing to do with the tree. Off the thread, and keyed on the expansion set
    // so it re-runs when a folder is toggled and not otherwise. `value` survives a
    // key change, so the previous rows stay up while the new walk lands.
    val expandedPaths = expanded.filterValues { it }.keys.toSet()
    val rows by produceState(initialValue = emptyList<TreeRow>(), rootDir, expandedPaths) {
        value = withContext(Dispatchers.IO) { flattenTree(rootDir, expandedPaths) }
    }

    Row(modifier = modifier.fillMaxSize().padding(8.dp)) {
        // Left: tree.
        val hover = remember { MutableInteractionSource() }
        val hovered by hover.collectIsHoveredAsState()
        // Cards, on the plane the tab host draws: two panels on a panel left the split
        // between the tree and what it shows reading as one flat plane.
        NxSurface(
            kind     = SurfaceKind.Card,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .hoverable(hover),
        ) {
            val listState = rememberLazyListState()
            LazyColumn(
                state               = listState,
                modifier            = Modifier.fillMaxSize().padding(8.dp),
                contentPadding      = PaddingValues(bottom = FloatingRoom),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(
                    items = rows,
                    key   = { it.path.toAbsolutePath().toString() },
                ) { node ->
                    FileTreeRow(
                        node          = node,
                        isSelected    = selected == node.path,
                        isExpanded    = expanded[node.path] == true,
                        onToggleExpand = {
                            expanded[node.path] = expanded[node.path] != true
                        },
                        onSelect = {
                            if (node.path.isRegularFile()) {
                                val real = runCatching { node.path.toRealPath() }.getOrNull()
                                if (real != null && real.startsWith(rootReal)) selected = node.path
                            }
                        },
                    )
                }
            }
            NxVerticalScrollbar(
                state    = listState,
                revealed = hovered || listState.isScrollInProgress,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            )
        }

        Spacer(Modifier.width(12.dp))

        // Right: preview.
        NxSurface(
            kind     = SurfaceKind.Card,
            modifier = Modifier
                .weight(2f)
                .fillMaxHeight(),
        ) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                val picked = selected
                if (picked == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        NxText(
                            text  = s.text("fileBrowserPickAFile"),
                            style = NxType.bodyMedium,
                            color = NxInk.quiet,
                        )
                    }
                } else {
                    FilePreview(file = picked)
                }
            }
        }
    }
}

// ── Tree flattening ────────────────────────────────────────────────────────

private val log = org.slf4j.LoggerFactory.getLogger("FileBrowserPane")

private data class TreeRow(val path: Path, val depth: Int, val isDir: Boolean, val isEmpty: Boolean = false)

/** Blocking: lists a directory per expanded node. Callers keep it off the composition thread. */
private fun flattenTree(root: Path, expanded: Set<Path>): List<TreeRow> {
    val out = mutableListOf<TreeRow>()
    addNode(root, 0, expanded, out)
    return out
}

private fun addNode(node: Path, depth: Int, expanded: Set<Path>, out: MutableList<TreeRow>) {
    val isDir = node.isDirectory()
    out += TreeRow(path = node, depth = depth, isDir = isDir)
    if (isDir && node in expanded) {
        val children = try {
            Files.list(node).use { stream ->
                stream.collect(Collectors.toList()).sortedWith(compareBy({ !it.isDirectory() }, { it.name.lowercase() }))
            }
        } catch (e: Exception) {
            // Most-common cause: filesystem permission on a system-junction
            // directory under Windows AppData. Without the log line a silent
            // "expand does nothing" was indistinguishable from the bug we
            // had before the SnapshotStateMap rewrite.
            log.warn("Failed to list children of {}: {}", node, e.message)
            emptyList()
        }
        if (children.isEmpty()) {
            // Sentinel row so the user sees the expansion took effect even
            // when the dir is genuinely empty -- otherwise the chevron
            // flipped silently and the row looked broken.
            out += TreeRow(path = node.resolve(".empty"), depth = depth + 1, isDir = false, isEmpty = true)
        } else {
            children.forEach { addNode(it, depth + 1, expanded, out) }
        }
    }
}

// ── Tree row composable ────────────────────────────────────────────────────

@Composable
private fun FileTreeRow(
    node: TreeRow,
    isSelected: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
) {
    val rowBg = if (isSelected) NxColor.wash(NxColor.lead(), 0.25f)
                else Color.Transparent

    val s = strings(PackPageModule.ID)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(NxShapes.card)
            .background(rowBg)
            .then(if (node.isEmpty) Modifier else Modifier.clickable(onClick = if (node.isDir) onToggleExpand else onSelect))
            .padding(start = (12 * node.depth).dp, top = 4.dp, bottom = 4.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnFill(rowBg) {
            when {
                node.isEmpty -> Spacer(Modifier.size(20.dp))
                node.isDir -> {
                    Symbol(icon = if (isExpanded) NxIcon.ExpandLess else NxIcon.ExpandMore,
                        contentDescription = null,
                        tint               = NxInk.quiet,
                        modifier           = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Symbol(icon = NxIcon.Folder,
                        contentDescription = null,
                        tint               = NxColor.lead(),
                        modifier           = Modifier.size(16.dp),
                    )
                }
                else -> {
                    Spacer(Modifier.size(20.dp))
                    Symbol(icon = fileIconFor(node.path),
                        contentDescription = null,
                        tint               = NxInk.quiet,
                        modifier           = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (node.isEmpty) {
                NxText(
                    text       = s.text("fileBrowserEmptyFolder"),
                    style      = NxType.bodySmall,
                    color      = NxInk.quiet,
                    fontStyle  = FontStyle.Italic,
                )
            } else {
                NxText(
                    text       = node.path.name,
                    style      = NxType.bodySmall,
                    color      = NxInk.main,
                    fontWeight = if (node.isDir) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

private fun fileIconFor(path: Path): IconKey {
    val ext = path.name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        in TEXT_EXTENSIONS -> NxIcon.Description
        in IMAGE_EXTENSIONS -> NxIcon.Image
        else -> NxIcon.FilePresent
    }
}

// ── Preview pane ───────────────────────────────────────────────────────────

@Composable
private fun FilePreview(file: Path) {
    val ext = file.name.substringAfterLast('.', "").lowercase()

    when (ext) {
        in TEXT_EXTENSIONS -> TextPreview(file)
        in IMAGE_EXTENSIONS -> ImagePreview(file)
        else -> BinaryPreview(file)
    }
}

@Composable
private fun TextPreview(file: Path) {
    val s = strings(PackPageModule.ID)
    val state = produceState<TextLoadResult?>(initialValue = null, key1 = file) {
        // Same reason the loading state exists: without this the preview shows the
        // previously opened file's text under the newly selected file's name.
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val size = file.fileSize()
                val limited = size > TEXT_PREVIEW_MAX_BYTES
                val bytes = if (limited) {
                    Files.newInputStream(file).use { stream ->
                        val buf = ByteArray(TEXT_PREVIEW_MAX_BYTES.toInt())
                        var read = 0
                        while (read < buf.size) {
                            val n = stream.read(buf, read, buf.size - read)
                            if (n < 0) break
                            read += n
                        }
                        buf.copyOf(read)
                    }
                } else {
                    Files.readAllBytes(file)
                }
                TextLoadResult(previewLines(String(bytes, Charsets.UTF_8)), truncated = limited, totalSize = size)
            }.getOrElse {
                TextLoadResult(listOf("[error: ${it.message}]"), truncated = false, totalSize = 0L)
            }
        }
    }.value

    if (state == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            NxSpinner(
                color       = NxColor.wash(NxColor.lead(), 0.6f),
                strokeWidth = 2.dp,
                modifier    = Modifier.size(24.dp),
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PreviewHeader(file = file, sizeLabel = file.fileSizeLabel())
        Spacer(Modifier.height(8.dp))
        if (state.truncated) {
            NxText(
                text  = s.text("fileBrowserTextTruncated", TEXT_PREVIEW_MAX_BYTES / 1024),
                style = NxType.labelSmall,
                color = NxColor.status(Status.Error),
            )
            Spacer(Modifier.height(6.dp))
        }
        // A row per line, laid out as it scrolls into view. One Text over the whole
        // read was a single layout pass over up to a quarter of a megabyte on the UI
        // thread each time a large log was opened.
        val mono = NxType.mono
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.lines) { line ->
                NxText(
                    text       = line,
                    style      = NxType.bodySmall,
                    color      = NxInk.main,
                    fontFamily = mono,
                )
            }
        }
    }
}

@Composable
private fun ImagePreview(file: Path) {
    Column(modifier = Modifier.fillMaxSize()) {
        PreviewHeader(file = file, sizeLabel = file.fileSizeLabel())
        Spacer(Modifier.height(8.dp))
        AsyncImage(
            model              = file.toFile(),
            contentDescription = null,
            modifier           = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun BinaryPreview(file: Path) {
    val s = strings(PackPageModule.ID)
    val openFile = rememberScopedCommand(SystemKeys.OpenFile)
    Column(
        modifier            = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PreviewHeader(file = file, sizeLabel = file.fileSizeLabel())
        Spacer(Modifier.height(8.dp))
        NxSurface(SurfaceKind.Panel, modifier = Modifier.fillMaxWidth().height(140.dp)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NxText(
                    text  = s.text("fileBrowserBinaryHint"),
                    style = NxType.bodySmall,
                    color = NxInk.quiet,
                )
            }
        }
        NxButton(
            label   = s.text("fileBrowserOpenExternally"),
            onClick = { openFile?.invoke(file.toString()) },
            icon    = NxIcon.OpenInNew,
            enabled = openFile != null,
        )
    }
}

@Composable
private fun PreviewHeader(file: Path, sizeLabel: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Symbol(fileIconFor(file), contentDescription = null, tint = NxColor.lead(), modifier = Modifier.size(18.dp))
        NxText(
            text       = file.name,
            style      = NxType.titleSmall,
            color      = NxInk.main,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(8.dp))
        NxText(
            text  = sizeLabel,
            style = NxType.labelSmall,
            color = NxInk.quiet,
        )
    }
}

// ── Helpers ────────────────────────────────────────────────────────────────

private data class TextLoadResult(val lines: List<String>, val truncated: Boolean, val totalSize: Long)

/**
 * [text] as the preview's rows: one per line, and a line longer than
 * [PREVIEW_LINE_CHUNK] in pieces of that length. A minified file is one line, and
 * as one row it would be the single huge layout the rows exist to avoid. The
 * pieces wrap like the line did, so the only visible seam is where one ends.
 */
internal fun previewLines(text: String): List<String> =
    text.lines().flatMap { line -> if (line.length <= PREVIEW_LINE_CHUNK) listOf(line) else line.chunked(PREVIEW_LINE_CHUNK) }

private fun Path.fileSizeLabel(): String = runCatching {
    when (val n = fileSize()) {
        in 0..1023L         -> "$n B"
        in 1024..1_048_575L -> "${n / 1024} KB"
        else                -> "${n / 1_048_576L} MB"
    }
}.getOrDefault("?")

private val TEXT_EXTENSIONS = setOf(
    "txt", "log", "json", "toml", "yml", "yaml", "xml",
    "cfg", "conf", "properties", "md", "ini", "gradle",
    "kt", "java", "kts", "csv", "tsv", "html", "css", "js",
)

private val IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")

private const val TEXT_PREVIEW_MAX_BYTES = 256L * 1024L

private const val PREVIEW_LINE_CHUNK = 4096
