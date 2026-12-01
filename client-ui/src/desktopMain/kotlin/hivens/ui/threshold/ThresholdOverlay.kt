package hivens.ui.threshold

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp
import hivens.look.icon.api.IconKey
import hivens.ui.icons.NxIcon
import hivens.ui.icons.Symbol
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import kotlin.math.roundToInt
import hivens.config.Branding
import hivens.i18n.api.Strings
import hivens.ui.generated.resources.Res
import hivens.ui.generated.resources.icon
import hivens.ui.nx.NxText
import hivens.ui.press.clickable
import hivens.ui.theme.NxColor
import hivens.ui.theme.NxInk
import hivens.ui.theme.NxType
import hivens.ui.theme.Status
import hivens.ui.theme.Motion
import hivens.update.api.LinkQuality
import hivens.update.api.UpdatePhase
import hivens.update.api.UpdateView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import java.awt.Desktop
import java.nio.file.Path
import kotlin.concurrent.thread

// The beat, all on the frame clock (no wall-clock delay anywhere, so an off-screen
// scene addresses any frame of it). The screen always shows: a warm boot plays a
// short fill instead of skipping, never a flicker. The exit is one motion: the
// content settles out and the page under it fades, revealing the shell drawn on
// the same page colour beneath, so nothing changes but what is on it.
private const val FLOOR_MS = 350f         // minimum screen time before the exit
private const val WARM_BOOT_MS = 400f     // Ready earlier than this = condensed hold
private const val HOLD_WARM_MS = 120f
private const val HOLD_COLD_MS = 180f
private const val EXIT_FADE_MS = 160
private const val VEIL_LIFT_MS = 260

/** How wide the progress line is drawn, and the column of text under it. */
private val TRACK_WIDTH = 300.dp
private val TRACK_HEIGHT = 3.dp

/** How tall the mark and the name are with the gap under them, where the failure's desktop begins. */
private val HEAD_HEIGHT = 56.dp + 18.dp + 32.dp + 32.dp

/**
 * Where the mark's top sits, as a share of the window's height. Fixed, and the column hangs from it, so the mark, the
 * name and the line stay where they are whatever is drawn beneath them: the download of an update, a failure.
 */
private const val HEAD_TOP = 0.30f

/**
 * The boot screen, composed OVER the (not-yet or just-mounted) shell inside the same
 * window: the launcher's mark, one thin line that fills as the boot goes, and what it
 * is doing in a word beneath. Opaque while boot runs, which also masks the shell's
 * expensive first composition, then the content settles out and the page fades,
 * revealing the live shell beneath on the same colour. Calls [onDone] when nothing is
 * left to draw, and the host removes it.
 *
 * Drawn in the look the boot window opens in, which the modules compiled in answered
 * before the boot: the theme's page, its inks and its lead colour, so the screen is
 * already the launcher the person chose rather than a stage before it. No launcher
 * services and no widget kernel. Strings arrive pre-resolved.
 *
 * While the launcher waits at start for a newer version of itself to come in
 * ([update]), the line is that version's download instead, with what the connection is
 * doing beneath it and a way to start the launcher at once ([onStartNow]), which leaves
 * the download going.
 */
@Composable
fun ThresholdOverlay(
    stageFlow: StateFlow<BootStage>,
    outcome: BootOutcome?,
    strings: Strings,
    logsDir: Path,
    onQuit: () -> Unit,
    onDone: () -> Unit,
    // Arms the next boot into recovery and restarts; false when no restart was
    // possible (a dev run), and recovery then waits for the next start.
    onRecovery: () -> Boolean = { false },
    update: StateFlow<UpdateView?> = MutableStateFlow(null),
    onStartNow: () -> Unit = {},
) {
    val stage by stageFlow.collectAsState()
    val coming by update.collectAsState()
    val currentComing by rememberUpdatedState(coming)
    val currentOutcome by rememberUpdatedState(outcome)
    val ready = outcome is BootOutcome.Ready
    val failed = outcome as? BootOutcome.Failed

    // The entry follows the person's motion setting: with motion reduced the screen is simply there.
    val entry = remember { Animatable(0f) }
    val entrySpec = Motion.tap.of<Float>()
    LaunchedEffect(Unit) { entry.animateTo(1f, entrySpec) }

    val motion = remember { BarMotion() }
    var bar by remember { mutableStateOf(0f) }
    // The update's own line: it starts from empty, and the boot's never goes back.
    val updateMotion = remember { BarMotion() }
    var updateBar by remember { mutableStateOf(0f) }
    var clockMs by remember { mutableStateOf(0f) }
    var readyAtMs by remember { mutableStateOf(-1f) }
    LaunchedEffect(Unit) {
        var first = -1L
        var last = -1L
        while (true) {
            // A failed boot is a still screen, and a clock left running repaints it at refresh rate for good.
            if (currentOutcome is BootOutcome.Failed) break
            withFrameNanos { now ->
                if (first < 0) first = now
                clockMs = (now - first) / 1e6f
                if (readyAtMs < 0 && currentOutcome is BootOutcome.Ready) readyAtMs = clockMs
                if (last >= 0) {
                    val dt = (now - last) / 1e6f
                    currentComing?.let { view ->
                        val fraction = updateFraction(view)
                        updateBar = updateMotion.tick(dt, target = fraction, ceiling = fraction)
                    }
                    bar = if (currentOutcome is BootOutcome.Ready) {
                        motion.tick(dt, target = 1f, ceiling = 1f, tauMs = 70f)
                    } else {
                        motion.tick(dt, target = stage.floor, ceiling = stage.ceiling)
                    }
                }
                last = now
            }
        }
    }

    val exitFade = remember { Animatable(1f) }
    val veil = remember { Animatable(1f) }
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        // A full line and the floor of screen time: a warm boot still shows a complete fill, never a flicker.
        snapshotFlow { bar >= 1f && clockMs >= FLOOR_MS }.first { it }
        val holdMs = if (readyAtMs in 0f..WARM_BOOT_MS) HOLD_WARM_MS else HOLD_COLD_MS
        var holdStart = -1L
        while (true) {
            val done = withFrameNanos { now ->
                if (holdStart < 0) holdStart = now
                (now - holdStart) / 1e6f >= holdMs
            }
            if (done) break
        }
        launch { exitFade.animateTo(0f, tween(EXIT_FADE_MS)) }
        veil.animateTo(0f, tween(VEIL_LIFT_MS, easing = LinearOutSlowInEasing))
        onDone()
    }

    val shownBar = if (coming != null) updateBar else bar
    val contentAlpha = entry.value * exitFade.value

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(NxColor.page.copy(alpha = veil.value)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(top = maxHeight * HEAD_TOP)
                .alpha(contentAlpha)
                // Rises the last few points into place as it fades in, and settles a little as it leaves.
                .graphicsLayer { translationY = (1f - entry.value) * 10.dp.toPx() - (1f - exitFade.value) * 6.dp.toPx() },
        ) {
            // The mark is line art in one colour, drawn in the ink so it reads on a dark page as on a light one.
            Image(painterResource(Res.drawable.icon), contentDescription = null, colorFilter = ColorFilter.tint(NxInk.main), modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(18.dp))
            NxText(Branding.TITLE, style = NxType.titleLarge, color = NxInk.main, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(32.dp))
            if (failed == null) {
                Progress(
                    fraction = shownBar,
                    label = coming?.let { updateLabel(strings, it) } ?: sentence(stageLabel(strings, stage)),
                )
                coming?.let { view -> Coming(view, strings, onStartNow) }
            }
        }
        if (failed != null) {
            FailureDesktop(
                error = failed.error,
                strings = strings,
                logsDir = logsDir,
                onQuit = onQuit,
                onRecovery = onRecovery,
                top = maxHeight * HEAD_TOP + HEAD_HEIGHT,
                alpha = contentAlpha,
            )
        }
    }
}

/** The line and what it stands for: the step under way at the start, how far along at the end. */
@Composable
private fun Progress(fraction: Float, label: String) {
    Column(Modifier.width(TRACK_WIDTH)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(TRACK_HEIGHT)
                .clip(RoundedCornerShape(50))
                .background(NxInk.line),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(NxColor.lead()),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            NxText(label, style = NxType.bodySmall, color = NxInk.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            NxText("${(fraction * 100).toInt()}%", style = NxType.bodySmall, color = NxInk.quiet, fontFamily = NxType.mono)
        }
    }
}

/** Beneath the line while a newer version comes in: one line of what the connection is doing, and starting now. */
@Composable
private fun Coming(view: UpdateView, strings: Strings, onStartNow: () -> Unit) {
    Column(Modifier.width(TRACK_WIDTH)) {
        Spacer(Modifier.height(6.dp))
        NxText(updateLine(strings, view), style = NxType.bodySmall, color = NxInk.quiet.copy(alpha = 0.7f), fontFamily = NxType.mono, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Spacer(Modifier.height(36.dp))
    QuietLink(sentence(strings.text("thresholdUpdateSkip")), onClick = onStartNow)
}

/**
 * A failed boot as a small desktop under the name: the exception, the end of the log, and the error dialog with what
 * can be done, each a window of its own, with the failure itself said once as a notification in the corner. A window
 * is moved by its title bar, comes to the front when touched, folds to its title bar and closes by the buttons on its
 * left, and the notification brings back the ones closed. Spread over windows the way a game lays out an interface as
 * a desktop, so no one of them carries everything.
 */
@Composable
private fun FailureDesktop(
    error: Throwable,
    strings: Strings,
    logsDir: Path,
    onQuit: () -> Unit,
    onRecovery: () -> Boolean,
    top: Dp,
    alpha: Float,
) {
    var recoveryArmed by remember { mutableStateOf(false) }
    // Front to back as the person last touched them, and the ones they closed.
    var order by remember { mutableStateOf(listOf(LOG, ERROR, ACTIONS)) }
    var closed by remember { mutableStateOf(emptySet<String>()) }
    val raise = { id: String -> order = order - id + id }
    var log by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(logsDir) { log = withContext(Dispatchers.IO) { lastLines(logsDir, LOG_LINES) } }
    val failure = NxColor.status(Status.Error)

    Notice(sentence(strings.text("thresholdErrorTitle")), failure, Modifier.fillMaxSize().padding(16.dp).alpha(alpha)) { closed = emptySet() }
    Box(Modifier.fillMaxSize().padding(top = top).alpha(alpha), contentAlignment = Alignment.TopCenter) {
        if (LOG !in closed) {
            BootWindow(strings.text("thresholdWindowLog"), NxIcon.Description, DpOffset(200.dp, 30.dp), 460.dp, order.indexOf(LOG), { raise(LOG) }, { closed = closed + LOG }) {
                Terminal(log)
            }
        }
        if (ERROR !in closed) {
            BootWindow(error::class.simpleName ?: "Error", NxIcon.BugReport, DpOffset((-200).dp, 0.dp), 360.dp, order.indexOf(ERROR), { raise(ERROR) }, { closed = closed + ERROR }) {
                NxText(error.message ?: error.toString(), style = NxType.bodySmall, color = NxInk.main, fontFamily = NxType.mono, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
        }
        if (ACTIONS !in closed) {
            // The dialog a system raises for a failure, holding the ways out.
            BootWindow(strings.text("thresholdWindowError"), NxIcon.Warning, DpOffset((-180).dp, 130.dp), 280.dp, order.indexOf(ACTIONS), { raise(ACTIONS) }, { closed = closed + ACTIONS }, accent = failure) {
                // Recovery is offered here because nothing else can offer it: the in-app way in belongs to a shell that
                // has started, and this one did not, so quitting and starting again met the same failure for ever.
                ActionRow(NxIcon.RestartAlt, sentence(if (recoveryArmed) strings.text("thresholdRecoveryArmed") else strings.text("thresholdRecovery")), lead = true) {
                    if (!onRecovery()) recoveryArmed = true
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
 * One window of the failure's desktop, with a title bar the way a Mac draws one: close, fold and zoom on the left, the
 * title with its [icon] in the middle. Dragged by the title bar, at [initial] from the middle of the desktop's top,
 * stacked at [depth]. Folded it keeps only its title bar, zoomed it is drawn wider.
 */
@Composable
private fun BootWindow(
    title: String,
    icon: IconKey,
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
            .border(1.dp, accent?.copy(alpha = 0.55f) ?: NxInk.line, shape)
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
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp)) {
                Symbol(icon, tint = accent ?: NxInk.quiet, size = 14.dp)
                Spacer(Modifier.width(6.dp))
                NxText(title, style = NxType.bodySmall, color = accent ?: NxInk.main, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!folded) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(NxInk.line))
            Column(Modifier.padding(12.dp)) { content() }
        }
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
                .border(1.dp, NxInk.line, shape)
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

/** An action of the failure's desktop: its icon and its name across the window, the way forward in the lead colour. */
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

/** The last [count] lines of the launcher's log in [logsDir], none where it cannot be read. */
private fun lastLines(logsDir: Path, count: Int): List<String> = runCatching {
    Files.readAllLines(logsDir.resolve(LOG_FILE)).takeLast(count).map { it.take(160) }
}.getOrDefault(emptyList())

private const val LOG = "log"
private const val ERROR = "error"
private const val ACTIONS = "actions"
private const val LOG_LINES = 10
private const val LOG_FILE = "launcher.log"

/** How much wider a zoomed window is drawn. */
private const val ZOOM = 1.4f

/** An action as quiet text, for a screen that should read as calm even when it asks something of the person. */
@Composable
private fun QuietLink(label: String, onClick: () -> Unit) {
    NxText(
        label,
        style = NxType.bodySmall,
        color = NxInk.main,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 4.dp),
    )
}

/** A quiet rounded button, filled with the lead colour where it is the way forward. */
@Composable
private fun BootButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val fill = if (primary) NxColor.lead() else Color.Transparent
    Box(
        modifier = Modifier
            .clip(shape)
            .background(fill)
            .border(1.dp, if (primary) fill else NxInk.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        NxText(label, style = NxType.bodyMedium, color = if (primary) NxColor.on(fill) else NxInk.main, fontWeight = FontWeight.Medium)
    }
}

/** [text] with its first letter raised: the words are kept lower case for a label that sits inside a sentence. */
private fun sentence(text: String): String = text.replaceFirstChar { it.titlecase() }

/** How far the update at start has come, as the line shows it. */
private fun updateFraction(view: UpdateView): Float = when (val phase = view.phase) {
    is UpdatePhase.Fetching -> if (phase.total > 0) (phase.done.toFloat() / phase.total).coerceIn(0f, 1f) else 0f
    UpdatePhase.Assembling, UpdatePhase.Ready -> 1f
    else -> 0f
}

private fun updateLabel(s: Strings, view: UpdateView): String = sentence(
    when (view.phase) {
        is UpdatePhase.Fetching -> s.text("thresholdStageUpdate", "v" + view.target.orEmpty())
        else -> s.text("thresholdStageUpdateCheck")
    },
)

/** The line under the progress while an update comes in: how much, how fast, how long, or why it is slow. */
private fun updateLine(s: Strings, view: UpdateView): String {
    val phase = view.phase as? UpdatePhase.Fetching ?: return s.text("updateAssembling")
    val link = view.link
    val mb = { bytes: Long -> "%.1f".format(bytes / 1024.0 / 1024.0) }
    val parts = buildList {
        add(if (phase.total > 0) "${mb(phase.done)} / ${mb(phase.total)} MB" else "${mb(phase.done)} MB")
        link?.takeIf { it.smoothedBytesPerSecond > 0 }?.let { add("%.2f MB/s".format(it.smoothedBytesPerSecond / 1024.0 / 1024.0)) }
        when (link?.quality) {
            LinkQuality.Unstable -> add(s.text("updateLinkUnstable"))
            LinkQuality.Slow -> add(s.text("updateLinkSlow"))
            else -> link?.etaSeconds?.let { add(if (it >= 90) s.text("thresholdEtaMinutes", (it + 30) / 60) else s.text("thresholdEtaSeconds", it)) }
        }
    }
    return parts.joinToString("  ·  ")
}

private fun stageLabel(s: Strings, stage: BootStage): String = when (stage) {
    BootStage.Files     -> s.text("thresholdStageFiles")
    BootStage.Network   -> s.text("thresholdStageNetwork")
    BootStage.Migration -> s.text("thresholdStageMigration")
    BootStage.Modules   -> s.text("thresholdStageModules")
    BootStage.Done      -> s.text("thresholdStageModules")
}
