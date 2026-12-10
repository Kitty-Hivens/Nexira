package dev.hivens.ui.threshold

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.hivens.app.information.api.AppInformation
import dev.hivens.core.data.ModuleId
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.bootstrap.RecoveryIo
import dev.hivens.ui.generated.resources.Res
import dev.hivens.ui.generated.resources.icon
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import java.awt.Desktop
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * Where the mark's top sits, as a share of the window's height. Fixed, and the column hangs from it, so the mark, the
 * name and the line stay where they are whatever is drawn beneath them: the download of an update, a failure.
 */
internal const val HEAD_TOP = 0.38f

/** The launcher's mark, tinted in the ink so the line art reads on a dark page as on a light one, and its name. */
@Composable
internal fun BootHead() {
    Image(painterResource(Res.drawable.icon), contentDescription = null, colorFilter = ColorFilter.tint(NxInk.main), modifier = Modifier.size(56.dp))
    Spacer(Modifier.height(18.dp))
    NxText(AppInformation.found.name, style = NxType.titleLarge, color = NxInk.main, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(32.dp))
}

/** What a recovery desktop says in its corner and what its dialog is called and offers first. */
internal class RecoveryWords(
    val notice: String,
    val noticeAccent: Color,
    val dialog: String,
    val proceed: String,
)

/**
 * Recovery as a small desktop under the name, drawn where the boot failed, where the person asked for recovery, and
 * where the interface crashed until it stopped trying. Each part is a window of its own: the exception where there is
 * one, the end of the log, the dialog with the way on, the system modules to switch off, and the resets. The state is
 * said once as a notification in the corner, which also brings back the windows closed.
 *
 * Works on the files alone ([RecoveryIo]), no service, so it stands whatever failed. A switch is written at once, a
 * reset deletes on its second press, and either takes effect from the next start, which [onProceed] makes: false where
 * the launcher could not start itself again, and the person is told to.
 */
@Composable
internal fun RecoveryDesktop(
    strings: Strings,
    words: RecoveryWords,
    dataDir: Path,
    logsDir: Path,
    error: Throwable?,
    onProceed: () -> Boolean,
    onQuit: () -> Unit,
    alpha: Float = 1f,
) {
    var order by remember { mutableStateOf(listOf(RESETS, MODULES, LOG, ERROR, DIALOG)) }
    var closed by remember { mutableStateOf(emptySet<String>()) }
    val raise = { id: String -> order = order - id + id }
    var log by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(logsDir) { log = withContext(Dispatchers.IO) { lastLines(logsDir, LOG_LINES) } }
    var relaunchFailed by remember { mutableStateOf(false) }

    Notice(words.notice, words.noticeAccent, Modifier.fillMaxSize().padding(16.dp).alpha(alpha)) { closed = emptySet() }
    BoxWithConstraints(Modifier.fillMaxSize().alpha(alpha)) {
        // Spread over the whole window around the mark, each at a share of its width from the middle and of its height
        // from the top, so the desktop keeps its arrangement at any window size.
        @Composable
        fun window(id: String, title: String, across: Float, down: Float, width: Dp, accent: Color? = null, content: @Composable () -> Unit) {
            val at = DpOffset(maxWidth / 2 + maxWidth * across - width / 2, maxHeight * down)
            if (id !in closed) BootWindow(title, at, width, order.indexOf(id), { raise(id) }, { closed = closed + id }, accent, content)
        }
        error?.let {
            window(ERROR, it::class.simpleName ?: "Error", -0.27f, 0.17f, 340.dp) {
                NxText(it.message ?: it.toString(), style = NxType.bodySmall, color = NxInk.main, fontFamily = NxType.mono, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        }
        window(LOG, strings.text("thresholdWindowLog"), 0.26f, 0.15f, 420.dp) { Terminal(log) }
        window(MODULES, strings.text("recoveryModulesHeading"), 0f, 0.56f, 300.dp) { Modules(strings, dataDir) }
        window(RESETS, strings.text("recoveryResetsHeading"), 0.28f, 0.54f, 340.dp) { Resets(strings, dataDir) }
        window(DIALOG, words.dialog, -0.29f, 0.52f, 260.dp, accent = words.noticeAccent) {
            ActionRow(NxIcon.RestartAlt, words.proceed, lead = true) { relaunchFailed = !onProceed() }
            if (relaunchFailed) {
                NxText(strings.text("recoveryRelaunchFailed"), style = NxType.bodySmall, color = NxColor.status(Status.Error), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
            ActionRow(NxIcon.FolderOpen, sentence(strings.text("thresholdOpenLogs"))) {
                thread(isDaemon = true) {
                    val _ = runCatching { Desktop.getDesktop().open(logsDir.toFile()) }
                }
            }
            ActionRow(NxIcon.ExitToApp, sentence(strings.text("thresholdQuit")), onClick = onQuit)
        }
    }
}

/** The system modules a desktop may break, each with a switch that turns it off from the next start. */
@Composable
private fun Modules(strings: Strings, dataDir: Path) {
    var disabled by remember { mutableStateOf(RecoveryIo.readDisabledModules(dataDir)) }
    ModuleId.entries.forEach { module ->
        val (icon, label) = when (module) {
            ModuleId.Tray -> NxIcon.MoveToInbox to strings.text("recoveryModuleTray")
            ModuleId.Notify -> NxIcon.Campaign to strings.text("recoveryModuleNotify")
            ModuleId.Skinema -> NxIcon.Wallpaper to strings.text("recoveryModuleSkinema")
            ModuleId.Keyring -> NxIcon.VpnKey to strings.text("recoveryModuleKeyring")
        }
        val off = module.id in disabled
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable {
                    disabled = if (off) disabled - module.id else disabled + module.id
                    RecoveryIo.writeDisabledModules(dataDir, disabled)
                }
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Symbol(icon, tint = NxInk.quiet, size = 18.dp)
            Spacer(Modifier.width(10.dp))
            NxText(label, style = NxType.bodyMedium, color = NxInk.main, modifier = Modifier.weight(1f))
            Toggle(off)
        }
    }
}

/**
 * The resets, each deleting a file with no undo: the first press says what it deletes and asks, the second deletes.
 * A reset done is marked and not offered again.
 */
@Composable
private fun Resets(strings: Strings, dataDir: Path) {
    val resets = remember(strings) {
        listOf(
            Reset(NxIcon.ViewQuilt, strings.text("recoveryResetLayout"), strings.text("recoveryResetLayoutBody")) { RecoveryIo.resetLayout(dataDir) },
            Reset(NxIcon.Palette, strings.text("recoveryResetCustomization"), strings.text("recoveryResetCustomizationBody")) { RecoveryIo.resetCustomization(dataDir) },
            Reset(NxIcon.Widgets, strings.text("recoveryResetWidgetState"), strings.text("recoveryResetWidgetStateBody")) { RecoveryIo.resetWidgetState(dataDir) },
            Reset(NxIcon.Settings, strings.text("recoveryResetSettings"), strings.text("recoveryResetSettingsBody")) { RecoveryIo.resetSettings(dataDir) },
        )
    }
    var asking by remember { mutableStateOf<Reset?>(null) }
    var done by remember { mutableStateOf(emptySet<String>()) }
    val failure = NxColor.status(Status.Error)
    resets.forEach { reset ->
        val finished = reset.label in done
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .then(if (finished) Modifier else Modifier.clickable { asking = if (asking == reset) null else reset })
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            Symbol(reset.icon, tint = NxInk.quiet, size = 18.dp)
            Spacer(Modifier.width(10.dp))
            NxText(reset.label, style = NxType.bodyMedium, color = if (finished) NxInk.quiet else NxInk.main, modifier = Modifier.weight(1f))
            if (finished) Symbol(NxIcon.Check, tint = NxColor.status(Status.Success), size = 18.dp)
        }
        if (asking == reset) {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
                NxText(reset.body, style = NxType.bodySmall, color = NxInk.quiet, modifier = Modifier.padding(start = 28.dp))
                Spacer(Modifier.height(10.dp))
                // The way back on the left, the deletion on the right in the error colour.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.End)) {
                    SmallButton(strings.text("editorCancel"), fill = null) { asking = null }
                    SmallButton(strings.text("recoveryResetConfirm"), fill = failure) {
                        reset.run()
                        done = done + reset.label
                        asking = null
                    }
                }
            }
        }
    }
}

/** A reset: its icon, what it is called, what it deletes, and the call that does it, kept together so one never goes without the others. */
private class Reset(val icon: IconKey, val label: String, val body: String, val run: () -> Unit)

/** A switch drawn small: on in the lead colour. */
@Composable
private fun Toggle(on: Boolean) {
    val track = if (on) NxColor.lead() else NxInk.line
    Box(
        Modifier.size(width = 30.dp, height = 18.dp).clip(RoundedCornerShape(50)).background(track).padding(2.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(if (on) NxColor.on(track) else NxInk.quiet))
    }
}

/** A compact button: filled with [fill], or quiet where there is none. */
@Composable
private fun SmallButton(label: String, fill: Color?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    NxText(
        label,
        style = NxType.bodySmall,
        color = fill?.let { NxColor.on(it) } ?: NxInk.main,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(shape)
            .then(if (fill != null) Modifier.background(fill) else Modifier.border(Dp.Hairline, NxInk.line, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** The end of the log as a terminal shows it: a darker field, one record a line, errors and warnings in their colours. */
@Composable
private fun Terminal(lines: List<String>) {
    val error = NxColor.status(Status.Error)
    val warning = NxColor.status(Status.Warning)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(lerp(NxColor.page, Color.Black, 0.35f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        lines.ifEmpty { listOf("...") }.forEach { line ->
            val colour = when {
                " ERROR " in line -> error
                " WARN " in line -> warning
                else -> NxInk.quiet
            }
            NxText(line, style = NxType.labelSmall, color = colour, fontFamily = NxType.mono, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * One window of a desktop, with a title bar the way a Mac draws one: close, fold and zoom on the left, the title in the
 * middle. Dragged by the title bar, at [initial] from the desktop's top left, stacked at [depth]. Folded it keeps only
 * its title bar, zoomed it is drawn wider.
 */
@Composable
private fun BootWindow(
    title: String,
    initial: DpOffset,
    width: Dp,
    depth: Int,
    onRaise: () -> Unit,
    onClose: () -> Unit,
    accent: Color? = null,
    content: @Composable () -> Unit,
) {
    var moved by remember { mutableStateOf(Offset.Zero) }
    var folded by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier
            .zIndex(depth.toFloat())
            .offset { IntOffset((initial.x.roundToPx() + moved.x).roundToInt(), (initial.y.roundToPx() + moved.y).roundToInt()) }
            .width(if (zoomed) width * ZOOM else width)
            .shadow(24.dp, shape, clip = false)
            .clip(shape)
            .background(NxColor.depth(1))
            .border(Dp.Hairline, NxInk.line.copy(alpha = 0.6f), shape)
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(pass = PointerEventPass.Initial); onRaise() } },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(NxColor.depth(2))
                .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); moved += drag } }
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.align(Alignment.CenterStart)) {
                TitleButton(NxColor.status(Status.Error), onClose)
                TitleButton(NxColor.status(Status.Warning)) { folded = !folded }
                TitleButton(NxColor.status(Status.Success)) { zoomed = !zoomed }
            }
            NxText(
                title,
                style = NxType.bodySmall,
                color = accent ?: NxInk.main,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp),
            )
        }
        if (!folded) Column(Modifier.padding(12.dp)) { content() }
    }
}

/** One of the three round buttons of a title bar. */
@Composable
private fun TitleButton(colour: Color, onClick: () -> Unit) {
    Box(Modifier.size(12.dp).clip(RoundedCornerShape(50)).background(colour).clickable(onClick = onClick))
}

/** A notification in the top right corner of [modifier]'s area: a stripe and a mark in [accent], and [text]. Pressed, [onClick]. */
@Composable
private fun Notice(text: String, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier, contentAlignment = Alignment.TopEnd) {
        val shape = RoundedCornerShape(8.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .shadow(12.dp, shape, clip = false)
                .clip(shape)
                .background(NxColor.depth(2))
                .border(Dp.Hairline, NxInk.line, shape)
                .clickable(onClick = onClick),
        ) {
            Box(Modifier.width(3.dp).height(40.dp).background(accent))
            Box(Modifier.padding(start = 12.dp).size(18.dp).clip(RoundedCornerShape(50)).background(accent), contentAlignment = Alignment.Center) {
                NxText("!", style = NxType.labelSmall, color = NxColor.on(accent), fontWeight = FontWeight.Bold)
            }
            NxText(text, style = NxType.bodySmall, color = NxInk.main, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 10.dp, end = 16.dp))
        }
    }
}

/** An action of a desktop's dialog: its icon and its name across the window, the way forward in the lead colour. */
@Composable
private fun ActionRow(icon: IconKey, label: String, lead: Boolean = false, onClick: () -> Unit) {
    val colour = if (lead) NxColor.lead() else NxInk.main
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Symbol(icon, tint = colour, size = 18.dp)
        Spacer(Modifier.width(10.dp))
        NxText(label, style = NxType.bodyMedium, color = colour, fontWeight = FontWeight.Medium)
    }
}

/** [text] with its first letter raised: the words are kept lower case for a label that sits inside a sentence. */
internal fun sentence(text: String): String = text.replaceFirstChar { it.titlecase() }

/** The last [count] lines of the launcher's log in [logsDir], none where it cannot be read. */
private fun lastLines(logsDir: Path, count: Int): List<String> = runCatching {
    Files.readAllLines(logsDir.resolve(LOG_FILE)).takeLast(count).map { it.take(160) }
}.getOrDefault(emptyList())

private const val LOG = "log"
private const val ERROR = "error"
private const val DIALOG = "dialog"
private const val MODULES = "modules"
private const val RESETS = "resets"
private const val LOG_LINES = 10
private const val LOG_FILE = "launcher.log"

/** How much wider a zoomed window is drawn. */
private const val ZOOM = 1.4f
