package dev.hivens.ui.threshold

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
import androidx.compose.foundation.layout.Box
import dev.hivens.boot.api.BootIdentity
import dev.hivens.boot.api.BootProgress
import dev.hivens.boot.api.BootScreen
import dev.hivens.recovery.api.Recovery
import dev.hivens.recovery.api.RecoveryIdentity
import dev.hivens.recovery.api.RecoveryReason
import dev.hivens.recovery.api.RecoverySurface
import dev.hivens.app.information.api.AppInformation
import dev.hivens.ui.generated.resources.Res
import dev.hivens.ui.generated.resources.icon
import org.jetbrains.compose.resources.painterResource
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import java.nio.file.Files
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxType
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.Motion
import dev.hivens.update.api.LinkQuality
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateView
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

/**
 * The boot, composed OVER the (not-yet or just-mounted) shell inside the same window: the page of the look the boot
 * opens in, and on it the boot screen a module answered before the boot ([screen], see `dev.hivens.boot.api`), handed how
 * far the boot has come. Opaque while boot runs, which also masks the shell's expensive first composition, then the
 * screen settles out and the page fades, revealing the live shell beneath on the same colour. Calls [onDone] when
 * nothing is left to draw, and the host removes it. A document that names no boot screen boots behind the page alone.
 *
 * The host keeps what a screen must not be able to lose: the timing of the exit, an update the start waits for
 * ([update], left at once by [onStartNow]), and a failed boot, which it draws itself as the recovery desktop whatever
 * screen was drawn before. No launcher services and no widget kernel. Strings arrive pre-resolved.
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
    // The screen a module answered before the boot, null where the document names none and the boot shows the page.
    screen: BootScreen? = null,
    // What a module answers for a boot that failed, null the same way, and then a failed boot shows the page alone.
    recovery: RecoverySurface? = null,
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

    val contentAlpha = entry.value * exitFade.value

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(NxColor.page.copy(alpha = veil.value)),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (failed == null && screen != null) {
            // Fades, and holds its place while it does. It used to rise the last points into place
            // as it came up and settle a little as it left, and the mark at the top is the first
            // thing anybody sees of the launcher, so what read was a logo sliding rather than a
            // screen arriving.
            Box(Modifier.fillMaxSize().alpha(contentAlpha)) {
                screen.Draw(
                    BootProgress(
                        fraction = bar,
                        step = sentence(stageLabel(strings, stage)),
                        update = coming,
                        updateFraction = updateBar,
                        startNow = onStartNow,
                    ),
                    BootIdentity(painterResource(Res.drawable.icon), AppInformation.found.name),
                )
            }
        }
        if (failed != null) {
            // What recovery offers, offered here: the same surface a module answers for a recovery the person asked
            // for, drawn with the reason that brought it. The switches and the resets work on the files, and a
            // restart applies them.
            Box(Modifier.fillMaxSize().alpha(contentAlpha)) {
                recovery?.Draw(
                    Recovery(
                        reason = RecoveryReason.BootFailed,
                        identity = RecoveryIdentity(painterResource(Res.drawable.icon), AppInformation.found.name),
                        crash = failed.error,
                        dataDir = dataDir,
                        logsDir = logsDir,
                        actions = LauncherRecoveryActions(
                            dataDir = dataDir,
                            strings = strings,
                            onProceed = onRestart,
                            onQuit = onQuit,
                        ),
                    ),
                )
            }
        }
    }
}

/** [text] with its first letter raised: the words are kept lower case for a label that sits inside a sentence. */
internal fun sentence(text: String): String = text.replaceFirstChar { it.titlecase() }

/** How far the update at start has come, as the line shows it. */
private fun updateFraction(view: UpdateView): Float = when (val phase = view.phase) {
    is UpdatePhase.Fetching -> if (phase.total > 0) (phase.done.toFloat() / phase.total).coerceIn(0f, 1f) else 0f
    UpdatePhase.Assembling, UpdatePhase.Ready -> 1f
    else -> 0f
}

private fun stageLabel(s: Strings, stage: BootStage): String = when (stage) {
    BootStage.Files     -> s.text("thresholdStageFiles")
    BootStage.Network   -> s.text("thresholdStageNetwork")
    BootStage.Migration -> s.text("thresholdStageMigration")
    BootStage.Modules   -> s.text("thresholdStageModules")
    BootStage.Done      -> s.text("thresholdStageModules")
}
