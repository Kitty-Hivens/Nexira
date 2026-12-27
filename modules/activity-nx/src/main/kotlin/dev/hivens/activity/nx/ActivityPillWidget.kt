package dev.hivens.activity.nx

import dev.hivens.activity.api.Selection
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberSource
import dev.hivens.scope.valueOrNull
import dev.hivens.scope.rememberCommand
import dev.hivens.activity.api.ActivityKeys
import dev.hivens.activity.api.ActivityKind
import dev.hivens.activity.api.SelectionRequest
import dev.hivens.activity.api.ActivityRequest
import dev.hivens.ui.nx.NxVerticalDivider
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityAction
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.PropRange
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.milliseconds
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.layers.Layer

/** How the measure is drawn. See the design review for what each costs. */
@Serializable
enum class PillProgress { Edge, Bar, Fill, Ring, None }

/** Which edge of the content column the pill grows from. */
@Serializable
enum class PillAnchor { Left, Center }

@Serializable
data class PillProps(
    @PropLabel("widget.activity.pill.progress") val progress: PillProgress = PillProgress.Edge,
    @PropLabel("widget.activity.pill.anchor") val anchor: PillAnchor = PillAnchor.Center,
    // Clear, which paired with the opaque body below is the plainest plane there
    // is: the tonal body, the hairline, the cast shadow, nothing else. The object
    // floats over arbitrary content so it cannot let anything read through, and
    // once it cannot, every coat above the body is either invisible or a second
    // fill shifting a tone the ladder already chose.
    @PropLabel("widget.activity.pill.heightDp") @PropRange(40.0, 76.0) val heightDp: Int = 56,
    @PropLabel("widget.activity.pill.collapsed") val collapsed: Boolean = false,
    @PropLabel("widget.activity.pill.showActions") val showActions: Boolean = true,
)

/**
 * The launcher's one account of what it is doing, as a floating object over the
 * content column.
 *
 * It is not a region in the shell's Column. A strip in the layout flow costs its
 * height for the whole session and reflows the body when it appears. Floating
 * costs nothing at rest and moves nothing when it arrives. That is also why the
 * anchor matters: the left edge is pinned to the subject icon, so a title that
 * changes length while a job runs moves the right edge, away from where the eye
 * is resting.
 *
 * The object is born once and then changes, rather than appearing per event. A
 * circle and a pill are the same shape at two widths, so the unfurl animates one
 * number and the content, laid out at full width and only clipped, reveals
 * itself in reading order with no timeline of its own.
 */
@Widget(
    id = "appshell.activity.pill",
    displayName = "widget.activity.pill",
    propsClass = PillProps::class,
)
@Composable
fun ActivityPillWidget(instance: WidgetInstance) {
    val props = instance.rememberProps<PillProps>()
    val selection = rememberScopedSource(ActivityKeys.Selection).valueOrNull()
    val act = rememberScopedCommand(ActivityKeys.ActOnSelection)
    val activities by rememberSource(ActivityKeys.Feed)

    // A pick survives a re-emission but not the job leaving: the stack is the
    // control, so choosing a face is how the user changes what is narrated. One
    // line stays one line: the alternative, growing into a list of rows, is the
    // toast stack this surface replaced, moored to a different corner.
    val picked = remember { mutableStateOf<String?>(null) }

    // Drawn over the window rather than in the slot it is placed in. The slot sits in
    // the content column, so the object centred on that column and rested on its
    // bottom edge with no air under it. Placed by the window, it centres on the
    // application and stands clear of the bottom. Not modal and never focusable, so it
    // takes the pointer only where it is drawn and everything under it goes on working.
    //
    // The layer outlives the object's own exit: dropped the moment nothing is
    // happening, it would cut the leaving animation off at its first frame.
    //
    // While something is selected the layer is closable, so Escape and back reach the
    // selection before the screen under it: the first press drops the selection and
    // only the next one leaves. Without a selection there is nothing here to close,
    // and Escape goes on to whatever is open beneath.
    val presence = remember { MutableTransitionState(false) }
    presence.targetState = activities.isNotEmpty() || selection != null
    Layer(
        visible = presence.currentState || presence.targetState,
        staysUsable = true,
        onDismissRequest = if (selection != null) act?.let { ask -> { ask(SelectionRequest.Clear) } } else null,
    ) {
        PillLayer(props, presence, picked)
    }
}

/**
 * What the pill's layer draws. It reads the feed and the selection itself rather than taking them from the widget
 * that opened the layer: drawn from values captured at the call site, the layer on Android kept the first state it
 * was opened with, and a failed install went on showing as running with a Cancel for work that was over.
 */
@Composable
private fun PillLayer(props: PillProps, presence: MutableTransitionState<Boolean>, picked: MutableState<String?>) {
    val perform = rememberCommand(ActivityKeys.Perform)
    val selection = rememberScopedSource(ActivityKeys.Selection).valueOrNull()
    val act = rememberScopedCommand(ActivityKeys.ActOnSelection)
    val activities by rememberSource(ActivityKeys.Feed)
    val s = strings(ActivityNxModule.ID)

    // One line, so one subject.
    val subject = remember(activities) { worthNaming(activities) }
    val subjectKey = picked.value?.takeIf { key -> activities.any { it.key == key } }
    val shown = subjectKey?.let { key -> activities.first { it.key == key } } ?: subject

    // The object must not outgrow the window it floats in: a long pack name on a
    // narrow window would otherwise push it past the edge, since the pill sizes to
    // its content. The cap turns that into an ellipsis instead.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cap = maxWidth * MAX_WIDTH_SHARE
        Box(
            Modifier
                .align(if (props.anchor == PillAnchor.Center) Alignment.BottomCenter else Alignment.BottomStart)
                .padding(horizontal = 20.dp)
                .padding(bottom = LIFT),
        ) {
            AnimatedVisibility(
                visibleState = presence,
                // Stage one: the object arrives as a ball, rising into place with
                // an overshoot. It is not yet a panel and does not pretend to be
                // one: there is nothing to read until it has drawn itself out.
                enter = slideInVertically(
                    animationSpec = Motion.emphasis.of(),
                    initialOffsetY = { it * 2 },
                ) + scaleIn(
                    animationSpec = Motion.emphasis.of(),
                    initialScale = 0.5f,
                ) + fadeIn(Motion.fade.of()),
                exit = scaleOut(
                    animationSpec = Motion.fade.of(),
                    targetScale = 0.96f,
                ) + fadeOut(Motion.fade.of()),
            ) {
                val hasBody = selection != null || subject != null
                if (hasBody) {
                    // Stage two: having landed, it opens. Width comes from the
                    // content and the corner travels from a circle to the panel's
                    // own radius, so one object becomes the other rather than a
                    // ball being swapped for a bar.
                    val birthKey = selection?.let { "selection" } ?: subject?.key
                    var open by remember(birthKey) { mutableStateOf(false) }
                    // Opens once the arrival has finished, so the two stages read
                    // as one object rather than overlapping. Read out here: a role
                    // needs composition, the effect body does not have it.
                    val arrivalMs = Motion.emphasis.durationMs.toLong()
                    LaunchedEffect(birthKey) {
                        delay(arrivalMs.milliseconds)
                        open = true
                    }
                    // Selection takes the body. What the launcher is doing on its
                    // own carries on underneath: its lead face stays at the left
                    // as a token so nothing is lost, and clicking it drops the
                    // selection and hands the body back.
                    val sel = selection
                    if (sel != null) {
                        SelectionPill(sel, { act?.invoke(it) }, shown, props, s, cap, open)
                    } else if (subject != null) {
                        Pill(shown ?: subject, activities, { picked.value = it.key }, props, perform, s, cap, open)
                    }
                }
            }
        }
    }
}

/**
 * The one of [activities] the pill names. A failure outranks the work that was running when it came, since it is the
 * only record the user gets, and gives way to what was begun after it: a second try is what they are waiting for. Of
 * what is running it is the largest, whichever began last, and of equals the newest. By its whole size and not by what
 * is left of it: two of a size would take the name from each other with every file.
 */
internal fun worthNaming(activities: List<Activity>): Activity? {
    val failure = activities.lastOrNull { it.phase is ActivityPhase.Failed } ?: return largest(activities)
    val since = activities.filter { it.phase is ActivityPhase.Running && it.startedAtMillis > failure.updatedAtMillis }
    return largest(since) ?: failure
}

private fun largest(activities: List<Activity>): Activity? =
    activities.asReversed().maxByOrNull { (it.phase as? ActivityPhase.Running)?.total ?: -1L }

/** Internal so a render sheet can exercise the presentation without the launcher's services. */
@Composable
internal fun Pill(
    activity: Activity,
    all: List<Activity> = listOf(activity),
    onPick: (Activity) -> Unit = {},
    props: PillProps,
    perform: (ActivityRequest) -> Unit,
    s: Strings,
    maxWidth: Dp,
    open: Boolean = true,
) {
    val height = props.heightDp.dp
    // A panel's corner, not a capsule's. A fully rounded object at this size
    // reads as a chip no matter what is in it. The radius is what makes it a
    // container. It comes from the panel token, so the pill keeps no radius of
    // its own to drift out of step.
    //
    // While the object is opening it travels from a circle to that radius, which
    // is the second half of the arrival: one shape becoming another.
    val corner by animateDpAsState(
        targetValue = if (open) 14.dp else height / 2,
        animationSpec = Motion.reveal.of(),
        label = "pillCorner",
    )
    val shape = RoundedCornerShape(corner)
    val fraction = activity.fraction()
    val failed = activity.phase as? ActivityPhase.Failed
    val status = if (failed != null) Status.Error else Status.Info

    NxSurface(
        // A notice is opaque: the object floats over arbitrary content, so the
        // legibility floor cannot depend on what happens to be behind it.
        kind = SurfaceKind.Notice,
        // The bound is required, not optional: the title takes a weight, and a
        // weight in a Row with unbounded width is undefined, which is how the
        // controls ended up drawn outside the body.
        modifier = Modifier
            // A floor the content is meant to meet, not exceed. Set above what the
            // row needs and the surplus becomes slack the arrangement spreads
            // around, which reads as everything inside sitting a few pixels off
            // from where it belongs.
            .heightIn(min = height)
            // A ceiling only. A floor forces the object wider than what is in it
            // and the surplus becomes a gap down the middle, which reads as two
            // unrelated clusters rather than one object.
            .widthIn(max = maxWidth)
            .animateContentSize(Motion.reveal.of())
            .clip(shape),
        shape = shape,
        // It floats over the page, so it casts, at the depth a floating panel is
        // given. Missing here while the selection body set it meant the same object
        // gained a shadow the moment a selection took over and lost it again
        // afterwards.
        shadowDp = 18f,
    ) {
        val accent = NxColor.status(status)
        // Rule 5: the measure is a property of the object, not a widget parked
        // inside it. Both overlays measure against the surface's OWN bounds via
        // this BoxScope: matching a wrapping Box put the stroke outside the
        // body, which the render probe caught.
        if (props.progress == PillProgress.Fill) {
            Box(
                Modifier.matchParentSize().clip(shape),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxSize(fraction ?: 0f).background(NxColor.wash(accent, 0.22f)))
            }
        }
        Row(
            modifier = Modifier
                .padding(start = if (props.collapsed) 11.dp else 10.dp, end = if (activity.offersControl(props)) 4.dp else 18.dp)
                .height(height),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            SubjectStack(activity, all, fraction, accent, props.progress, onPick)
            // Collapsed keeps the ball and nothing else: the object is still
            // present and still measures, it just stops narrating. The same
            // shape the unfurl starts from, so there is one drawing rather
            // than a separate compact variant.
            if (props.collapsed || !open) return@Row
            // One weighted lane holds the name and the measure and absorbs all the
            // free width, which is what pushes the controls to the far edge. Two
            // competing weights split the row instead, and the name elided with
            // half the object standing empty beside it.
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NxText(
                    text = activity.title,
                    style = NxType.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = NxInk.main,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    // The name yields first: the measure is the part a truncation
                    // would make useless.
                    modifier = Modifier.weight(1f, fill = false),
                )
                activity.measure(s)?.let {
                    NxText(
                        text = it,
                        style = NxType.labelSmall,
                        color = NxInk.quiet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (props.progress == PillProgress.Bar) {
                Box(Modifier.width(120.dp)) {
                    NxProgressBar(progress = fraction, color = accent)
                }
            }
            // An end that leaves by itself needs no way off. A failure does: it never
            // leaves by age, and that is deliberate.
            val controls = if (activity.phase is ActivityPhase.Failed) activity.actions + ActivityAction.Dismiss else activity.actions
            if (props.showActions && controls.isNotEmpty()) {
                // In a row of their own: a button carries its own inset, which on top
                // of the outer row's spacing stood them twice as far from the break as
                // the text on its other side.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NxVerticalDivider(Modifier.height(26.dp), color = NxInk.line)
                    controls.forEach { action ->
                        NxButton(
                            label = action.label(s),
                            onClick = { perform(ActivityRequest(activity.key, action)) },
                            style = NxButtonStyle.Tertiary,
                            icon = action.icon(),
                            compact = true,
                        )
                    }
                }
            }
        }
        // Drawn last so it sits over the body's own bevel.
        if (props.progress == PillProgress.Edge) {
            EdgeMeasure(fraction, accent, shape, Modifier.matchParentSize())
        }
    }
}

/**
 * The perimeter as the track. The bevel already runs the whole way round every
 * surface, so a measure drawn along it needs no element of its own, which also
 * means no stop indicator to explain and nothing that stays rounded when the
 * style squares.
 */
@Composable
private fun EdgeMeasure(
    fraction: Float?,
    color: Color,
    shape: androidx.compose.foundation.shape.RoundedCornerShape,
    modifier: Modifier,
) {
    val trackColor = NxColor.wash(NxInk.quiet, 0.22f)
    // A job whose size is not known yet still has to look alive. A static track
    // reads as stalled, which is what a launcher does for the first seconds of
    // every install, exactly when the user is watching hardest.
    val sweep = if (fraction == null) {
        rememberInfiniteTransition(label = "pillSweep").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = Motion.sweep.of(),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pillSweepValue",
        ).value
    } else {
        null
    }
    Canvas(modifier) {
        // Density-derived, not a raw pixel count: a 2px stroke is a hairline on a
        // 2x display and a heavy band on a 1x one. The render probe found this by
        // failing to see the measure at all at 2x.
        val strokeWidth = MEASURE_STROKE.toPx()
        val radius = shape.topStart.toPx(size, this)
        val outline = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(Offset.Zero, size).deflate(strokeWidth / 2f),
                    radiusX = radius,
                    radiusY = radius,
                ),
            )
        }
        drawPath(outline, trackColor, style = Stroke(width = strokeWidth))
        val measure = PathMeasure().apply { setPath(outline, false) }
        val total = measure.length
        val arc = Path()

        when {
            // Unknown size: a short arc travelling the perimeter. sweep is non-null
            // exactly when fraction is null, so this is the whole of that case.
            sweep != null -> {
                val span = total * INDETERMINATE_SPAN
                val head = total * sweep
                measure.getSegment(head, (head + span).coerceAtMost(total), arc, true)
                // Wrap the tail back to the start so the arc never vanishes at the seam.
                if (head + span > total) {
                    measure.getSegment(0f, head + span - total, arc, true)
                }
            }
            fraction == null || fraction <= 0f -> return@Canvas
            else -> measure.getSegment(0f, total * fraction.coerceIn(0f, 1f), arc, true)
        }
        drawPath(arc, color, style = Stroke(width = strokeWidth))
    }
}

/**
 * The subject zone. One face per activity, overlapping, newest in front, because
 * a single icon in front of a list of four says the launcher is doing one thing.
 * Past [STACK_MAX] the count in the row carries the remainder rather than the
 * stack growing into an unreadable smear.
 */
@Composable
private fun SubjectStack(
    lead: Activity,
    all: List<Activity>,
    fraction: Float?,
    accent: Color,
    mode: PillProgress,
    onPick: (Activity) -> Unit,
) {
    // Lead in front: it is the one the row is describing.
    val shown = (listOf(lead) + all.filter { it.key != lead.key }).take(STACK_MAX)
    Box(contentAlignment = Alignment.Center) {
        // Reversed order with a reversed arrangement: the lead is drawn last, so
        // it is on top, and lands leftmost. The overflow tile is the tail,
        // furthest right, furthest back: one more of the same object rather
        // than a note after the title.
        val hidden = all.size - shown.size
        Row(horizontalArrangement = Arrangement.spacedBy(-STACK_OVERLAP)) {
            shown.reversed().forEach { face ->
                StackFace(face.key, face.title, face.iconUrl) { onPick(face) }
            }
            if (hidden > 0) StackOverflow(hidden)
        }
        if (mode == PillProgress.Ring) {
            EdgeMeasure(fraction, accent, RoundedCornerShape(50), Modifier.size(36.dp))
        }
    }
}

/**
 * Null when the job's size is unknown, which the measure renders as busy.
 *
 * A job that ended badly measures nothing. It used to measure full, like a
 * success, so a failed install drew a complete ring in the error colour, which is
 * the shape of a finished download wearing the colour of a broken one. Zero rather
 * than null: null is the unknown size, and that draws the travelling arc, which
 * reads as still working.
 */
private fun Activity.fraction(): Float? = when (val p = phase) {
    is ActivityPhase.Running -> if (p.total > 0) (p.done.toFloat() / p.total) else null
    ActivityPhase.Succeeded -> 1f
    is ActivityPhase.Failed, ActivityPhase.Cancelled -> 0f
}

/**
 * The quantity, in one zone for every kind: how much of the work is done, or what
 * is being done where its size is not known.
 *
 * A failure says so in the launcher's own words. [ActivityPhase.Failed.reason] is
 * an exception message, which the contract says is machine text for the frontend
 * to speak in its own voice, and this zone used to print it as the sentence: a
 * player on a Russian interface read `neoforge for Minecraft 1.21.1 is installed
 * by its official installer, which this device cannot run`. The reason is still
 * carried by the notification, where a body under a translated title is the place
 * for machine detail, and by the log.
 */
internal fun Activity.measure(s: Strings): String? {
    val running = when (val at = phase) {
        is ActivityPhase.Failed -> return s.text("activityPillFailed")
        ActivityPhase.Cancelled -> return s.text("activityPillCancelled")
        ActivityPhase.Succeeded -> return s.text("activityPillDone")
        is ActivityPhase.Running -> at
    }
    // A job whose size is not known yet still has something to say: the file it is
    // on, or what is being done. Leaving the zone empty is what made the first
    // seconds of an install read as a bare name and nothing else.
    if (running.total <= 0) return running.detail?.takeIf { it.isNotBlank() } ?: kind.word()?.let(s::text)
    return s.text("activityPillMeasure", running.done, running.total)
}

/** Whether the row ends in a button, which brings an inset of its own. */
private fun Activity.offersControl(props: PillProps): Boolean =
    props.showActions && !props.collapsed && (phase is ActivityPhase.Failed || actions.isNotEmpty())

/** What is being done, as a key into the module's words, or null for work this module has no word for. */
private fun ActivityKind.word(): String? = when (this) {
    ActivityKind.Install -> "activityPillInstalling"
    ActivityKind.Update -> "activityPillUpdating"
    ActivityKind.Repair -> "activityPillRepairing"
    ActivityKind.Launch -> "activityPillStarting"
    ActivityKind.Other -> null
}

private fun ActivityAction.icon(): IconKey = when (this) {
    ActivityAction.Cancel -> NxIcon.Close
    ActivityAction.Dismiss -> NxIcon.Close
}

private fun ActivityAction.label(s: Strings): String = when (this) {
    ActivityAction.Cancel -> s.text("activityPillCancel")
    ActivityAction.Dismiss -> s.text("activityPillDismiss")
}

/** Weight of the perimeter measure. Reads at any density, see [EdgeMeasure]. */
private val MEASURE_STROKE = 2.dp

/** Share of the content column the pill may occupy before the title elides. */
private const val MAX_WIDTH_SHARE = 0.72f

/** How far the object stands off the window's bottom edge, so it reads as floating rather than docked. */
internal val LIFT = 28.dp

/** Share of the perimeter the indeterminate arc covers. */
private const val INDETERMINATE_SPAN = 0.22f

/** Faces the stack shows before the row's count takes over. */
private const val STACK_MAX = 3

/** How far each face hides behind the one in front of it. */
private val STACK_OVERLAP = 8.dp
