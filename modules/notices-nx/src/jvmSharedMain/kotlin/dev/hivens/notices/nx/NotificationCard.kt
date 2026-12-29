package dev.hivens.notices.nx

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.NotificationEvent
import dev.hivens.notices.api.NotificationGroup
import dev.hivens.notices.api.Severity
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.TextButton
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Status
import java.time.Duration
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.launch
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor

@Composable
fun NotificationCard(
    group: NotificationGroup,
    now: Instant,
    onDismiss: () -> Unit,
    run: (NoticeCall) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Include count in the key so dismiss-then-re-push under the same
    // sourceKey resets the expanded affordance; otherwise a freshly-
    // pushed Critical inherits the user's prior expanded=true and
    // appears already opened into stale history.
    var expanded by remember(group.sourceKey, group.count) { mutableStateOf(false) }
    // Read here, not inside the drag coroutine: a role needs composition.
    val swipeSpec = Motion.dismiss.of<Float>()
    val accentStatus = severityStatus(group.severity, group.kind)
    // Critical pulses; everything else holds a steady accent. A State, read only in
    // the stripe's draw below, as NxSurface and NxRow hold theirs: read here it
    // recomposed the whole card every frame for as long as a critical toast, which
    // stays until it is dismissed, was on screen.
    val accentAlpha: State<Float> = if (group.severity == Severity.Critical) criticalPulse() else rememberUpdatedState(1f)

    val scope = rememberCoroutineScope()
    val offsetX = remember(group.sourceKey) { Animatable(0f) }
    // The gesture outlives a recomposition, so it reads the latest dismiss rather
    // than the one in hand when the card first appeared.
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val cardShape = NxShapes.card
    val density = LocalDensity.current
    // Fade the card as it is dragged toward the edge; the slide-off + the
    // stack's exit fade finish the gesture on release.
    val swipeFrac = (abs(offsetX.value) / with(density) { 380.dp.toPx() }).coerceIn(0f, 1f)

    // Toasts are transient alerts read against the live wallpaper: even a few
    // percent of translucency tints them off-colour and reads as a glitch, so they
    // are a notice, which is fully opaque.
    NxSurface(
        kind = SurfaceKind.Notice,
        modifier = modifier
            .widthIn(min = 320.dp, max = 420.dp)
            .offset { IntOffset(offsetX.value.toInt(), 0) }
            .alpha(1f - 0.55f * swipeFrac)
            // Swipe-to-dismiss: drag horizontally; past ~40% of the card width it
            // slides off and dismisses, otherwise it springs back. The close
            // button stays the keyboard / screen-reader path.
            .pointerInput(group.sourceKey) {
                val threshold = size.width * 0.4f
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // A finger's distance for a mouse as well. Compose takes a mouse for dragging after a fraction of a
                    // dp, so a press that moved by a pixel became a swipe and the button under it never fired.
                    val slop = viewConfiguration.touchSlop
                    var travelled = 0f
                    var x = offsetX.value
                    var swiping = false
                    var released = false
                    while (!released) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            continue
                        }
                        // Another gesture took it.
                        if (change.isConsumed) break
                        val delta = change.positionChange().x
                        travelled += delta
                        if (!swiping && abs(travelled) < slop) continue
                        swiping = true
                        change.consume()
                        x += delta
                        val to = x
                        scope.launch { offsetX.snapTo(to) }
                    }
                    if (!swiping) return@awaitEachGesture
                    // One that ends without a release, taken by another gesture or lost with the pointer, is no swipe:
                    // the card goes back instead of staying parked half off screen.
                    if (released && abs(x) >= threshold) {
                        val target = if (x > 0) size.width.toFloat() else -size.width.toFloat()
                        scope.launch {
                            offsetX.animateTo(target, swipeSpec)
                            currentOnDismiss()
                        }
                    } else {
                        scope.launch { offsetX.animateTo(0f, swipeSpec) }
                    }
                }
            },
        shape = cardShape,
        // Lifted on a soft shadow, a little higher than a notice's own.
        shadowDp = 8f,
    ) {
        val accentColor = accentStatus?.let { NxColor.status(it) } ?: Color.Transparent
        // The two ends of the wash, taken in composition where the plane is known; the
        // draw mixes between them, which is the same colour wash gives at that amount.
        val accentGround = NxColor.wash(accentColor, 0f)
        val accentFull = NxColor.wash(accentColor, 1f)
        Row(modifier = Modifier.fillMaxWidth()) {
            if (accentColor != Color.Transparent) {
                Box(
                    modifier = Modifier
                        .width(if (group.severity == Severity.Critical) 4.dp else 3.dp)
                        .fillMaxHeight()
                        .drawBehind { drawRect(lerp(accentGround, accentFull, accentAlpha.value)) }
                )
            }

            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                HeaderRow(
                    group       = group,
                    now         = now,
                    expanded    = expanded,
                    onToggle    = { if (group.count > 1) expanded = !expanded },
                    onDismiss   = onDismiss,
                )

                Spacer(Modifier.height(6.dp))

                EventBody(event = group.latest, accentColor = accentColor)

                if (group.latest.actions.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    ActionsRow(actions = group.latest.actions, onDismiss = onDismiss, run = run)
                }

                AnimatedVisibility(
                    visible = expanded,
                    enter   = expandVertically(),
                    exit    = shrinkVertically(),
                ) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        group.events.drop(1).forEach { event ->
                            HistoryRow(event = event, now = now)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeaderRow(
    group: NotificationGroup,
    now: Instant,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = strings(NoticesNxModule.ID)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        NotificationAvatar(group.iconUrl, group.glyph)
        Spacer(Modifier.width(10.dp))
        NxText(
            text       = group.sender,
            style      = NxType.labelLarge,
            color      = NxInk.quiet,
            fontWeight = FontWeight.Medium,
            modifier   = Modifier.weight(1f),
        )
        // Hover-tooltip with absolute date; the inline label stays relative
        // ("Now" / "5s" / "1d") so the card reads quickly. A 1d label loses
        // the exact "yesterday at HH:mm" detail; the tooltip recovers it.
        NxTooltip(text = strings.notificationAbsoluteTime(group.latest.createdAt)) {
            NxText(
                text  = relativeTime(group.latest.createdAt, now, strings),
                style = NxType.labelSmall,
                color = NxColor.wash(NxInk.quiet, 0.6f),
            )
        }
        // Chevron is conditional on count; close is unconditional. Sticky
        // kinds (Sticky, ActionRequired) never auto-dismiss, so grouped
        // cards without a close leave the user trapped -- the action
        // buttons all have side effects, none of them just "close this".
        if (group.count > 1) {
            Spacer(Modifier.width(6.dp))
            // IconButton wraps the row so screen readers / keyboards see a
            // single focusable target with a stable contentDescription; the
            // expanded label flips so screen-reader output reflects state.
            IconButton(onClick = onToggle, modifier = Modifier.size(28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NxText(
                        text  = group.count.toString(),
                        style = NxType.labelSmall,
                        color = NxInk.quiet,
                    )
                    Symbol(icon = if (expanded) NxIcon.ExpandLess else NxIcon.ExpandMore,
                        contentDescription = if (expanded) strings.text("notificationCollapseHistory")
                                             else strings.text("notificationExpandHistory"),
                        modifier          = Modifier.size(16.dp),
                        tint              = NxInk.quiet,
                    )
                }
            }
        }
        Spacer(Modifier.width(2.dp))
        IconButton(onClick = onDismiss, modifier = Modifier.size(20.dp)) {
            Symbol(icon = NxIcon.Close,
                contentDescription = strings.text("notificationDismiss"),
                modifier          = Modifier.size(14.dp),
                tint              = NxColor.wash(NxInk.quiet, 0.6f),
            )
        }
    }
}

@Composable
private fun EventBody(event: NotificationEvent, accentColor: Color) {
    NxText(
        text       = event.title,
        style      = NxType.bodyMedium,
        color      = NxInk.main,
        fontWeight = FontWeight.SemiBold,
    )
    val body = event.body
    if (!body.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        NxText(
            text  = body,
            style = NxType.bodySmall,
            color = NxInk.quiet,
        )
    }
    val progress = event.progress
    if (progress != null) {
        Spacer(Modifier.height(8.dp))
        // NaN is a job whose size is not known, which the bar sweeps for.
        NxProgressBar(progress, height = 3.dp, color = accentColor)
    }
}

@Composable
private fun ActionsRow(actions: List<NotifAction>, onDismiss: () -> Unit, run: (NoticeCall) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        actions.forEach { action ->
            TextButton(
                onClick = {
                    action.call?.let(run)
                    onDismiss()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                NxText(
                    text  = action.label,
                    style = NxType.labelMedium,
                    color = NxColor.lead(),
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(event: NotificationEvent, now: Instant) {
    val strings = strings(NoticesNxModule.ID)
    Row(
        modifier          = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NxText(
            text     = event.title,
            style    = NxType.labelMedium,
            color    = NxInk.quiet,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        NxText(
            text  = relativeTime(event.createdAt, now, strings),
            style = NxType.labelSmall,
            color = NxColor.wash(NxInk.quiet, 0.55f),
        )
    }
}

@Composable
private fun criticalPulse(): State<Float> {
    val pulseRhythm = Motion.ambient(CRITICAL_PULSE_MS)
    val transition = rememberInfiniteTransition(label = "critical-pulse")
    return transition.animateFloat(
        initialValue = 0.55f,
        targetValue  = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = pulseRhythm.of(),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "critical-pulse-alpha",
    )
}

// Routes (Severity, Kind) onto a status. Severity drives the color band.
// Kind.Progress promotes Info to the info status so the card visibly tracks
// in-flight work. Info+non-Progress has no stripe (the caller elides the
// side-bar), so null becomes the Color.Transparent sentinel at the call site.
private fun severityStatus(severity: Severity, kind: Kind): Status? = when (severity) {
    Severity.Info     -> if (kind == Kind.Progress) Status.Info else null
    Severity.Success  -> Status.Success
    Severity.Warn     -> Status.Warning
    Severity.Critical -> Status.Error
}

private fun relativeTime(created: Instant, now: Instant, strings: Strings): String {
    val seconds = Duration.between(created, now).seconds
    return when {
        seconds < 5      -> strings.text("notifTimeNow")
        seconds < 60     -> strings.text("notifTimeSeconds", seconds)
        seconds < 3600   -> strings.text("notifTimeMinutes", seconds / 60)
        seconds < 86_400 -> strings.text("notifTimeHours", seconds / 3600)
        else             -> strings.text("notifTimeDays", seconds / 86_400)
    }
}

/** How fast a critical card pulses. */
private const val CRITICAL_PULSE_MS = 900
