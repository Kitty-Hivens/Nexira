package hivens.ui.threshold

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.nio.file.Files
import hivens.i18n.api.Strings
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
import java.nio.file.Path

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
    dataDir: Path,
    logsDir: Path,
    onQuit: () -> Unit,
    onDone: () -> Unit,
    // Starts the launcher again, false where it could not (a dev run) and the person starts it.
    onRestart: () -> Boolean = { false },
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
            BootHead()
            if (failed == null) {
                Progress(
                    fraction = shownBar,
                    label = coming?.let { updateLabel(strings, it) } ?: sentence(stageLabel(strings, stage)),
                )
                coming?.let { view -> Coming(view, strings, onStartNow) }
            }
        }
        if (failed != null) {
            // What recovery offers, offered here: the switches and resets work on the files, and a restart applies them.
            RecoveryDesktop(
                strings = strings,
                words = RecoveryWords(
                    notice = sentence(strings.text("thresholdErrorTitle")),
                    noticeAccent = NxColor.status(Status.Error),
                    dialog = strings.text("thresholdWindowError"),
                    proceed = strings.text("thresholdRestart"),
                ),
                dataDir = dataDir,
                logsDir = logsDir,
                error = failed.error,
                onProceed = onRestart,
                onQuit = onQuit,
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
