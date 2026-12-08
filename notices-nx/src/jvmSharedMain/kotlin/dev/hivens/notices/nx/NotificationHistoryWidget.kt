package dev.hivens.notices.nx

import dev.hivens.notices.api.NoticesKeys
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.notices.api.PersistedNotification
import dev.hivens.notices.api.Severity
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status
import dev.hivens.scope.rememberAction
import dev.hivens.scope.rememberCommand
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberSource
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk

@Serializable
data class NotificationHistoryProps(
    // false: header on top, list opens downward. true: header at the bottom,
    // list opens upward (anchor the panel to the bottom of its footprint).
    @PropLabel("widget.notifications.history.expandUp") val expandUp: Boolean = false,
    // 12-hour clock with an am/pm marker instead of 24-hour.
    @PropLabel("widget.notifications.history.clock12h") val clock12h: Boolean = false,
    // Stack the timestamp vertically (hh / mm / ss|am) for narrow placements.
    @PropLabel("widget.notifications.history.verticalTime") val verticalTime: Boolean = false,
)

// Footprint of a header pill button (icon 16 + 6dp padding each side); reused as
// the placeholder width that keeps the chevron pinned left when the trailing
// action is absent.
private val PILL_BUTTON_SIZE = 28.dp

/**
 * Placeable message-history widget: the durable counterpart to the live
 * top-right toast stack. Reads the persisted [dev.hivens.notices.api.NoticesKeys.History] log
 * (survives auto-dismiss and restart).
 *
 * Self-contained outlined panel: collapsed it is a compact bar -- an expand
 * chevron pill and a "<N> messages" pill. Expanding animates the panel open with
 * the messages inside it; the clear (trash) pill appears only while expanded.
 * A single message is swiped to the right to dismiss it; the trash pill slides
 * the whole list out before wiping it. Consecutive identical entries fold into
 * one row with a count, mirroring the live stack's progress coalescing.
 */
// The ceiling is load-bearing: this scrolls its own list, and a scrolling
// component cannot be measured against an unbounded height. No preferred size
// until one is measured rather than guessed.
@Widget(
    id = "notifications.history",
    displayName = "widget.notifications.history",
    propsClass = NotificationHistoryProps::class,
    minWidth = 260, minHeight = 160,
    maxWidth = 720, maxHeight = 1200,
)
@Composable
fun NotificationHistoryWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 1f) {
    NotificationHistoryWidgetBody(instance)
}

@Composable
private fun NotificationHistoryWidgetBody(instance: WidgetInstance) {
    val props = instance.rememberProps<NotificationHistoryProps>()
    // Bound declaratively to the notifications source for the read and the clear
    // command for the write; the store is injected for per-message removal.
    val log by rememberSource(NoticesKeys.History)
    val clearLog = rememberAction(NoticesKeys.ClearHistory)
    // "Do not disturb" lives in the NotificationCenter; the widget reflects it on
    // the mute toggle and flips it through the command -- the live stack reads the
    // same flow to gate popups.
    val doNotDisturb by rememberSource(NoticesKeys.DoNotDisturb)
    val setDoNotDisturb = rememberCommand(NoticesKeys.SetDoNotDisturb)
    val dismiss = rememberCommand(NoticesKeys.DismissHistory)
    var expanded by remember { mutableStateOf(false) }
    val groups = remember(log) { groupHistory(log) }
    val outline = NxInk.line
    val scope = rememberCoroutineScope()

    // Clear slides the whole list out to the right, wipes it, then collapses the
    // panel -- once there is nothing to show, the expanded drawer is just an empty
    // box, so it folds shut on its own.
    val clearOffset = remember { Animatable(0f) }
    var panelWidthPx by remember { mutableFloatStateOf(1f) }
    val animatedClear: () -> Unit = {
        scope.launch {
            clearOffset.animateTo(panelWidthPx)
            clearLog()
            expanded = false
            clearOffset.snapTo(0f)
        }
    }
    // Dismissing the last remaining group empties the log; collapse with it so the
    // user is not left staring at an open, empty drawer.
    val onDismissGroup: (HistoryGroup) -> Unit = { group ->
        if (groups.size <= 1) expanded = false
        dismiss(group.members.toSet())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { panelWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .padding(8.dp),
    ) {
        if (props.expandUp) {
            NotificationDrawer(expanded, groups, log.isEmpty(), clearOffset.value, onDismissGroup, props.clock12h, props.verticalTime, fromTop = false)
            HistoryHeader(expanded, true, log.size, expanded && log.isNotEmpty(), doNotDisturb, outline, { expanded = !expanded }, animatedClear) { setDoNotDisturb(!doNotDisturb) }
        } else {
            HistoryHeader(expanded, false, log.size, expanded && log.isNotEmpty(), doNotDisturb, outline, { expanded = !expanded }, animatedClear) { setDoNotDisturb(!doNotDisturb) }
            NotificationDrawer(expanded, groups, log.isEmpty(), clearOffset.value, onDismissGroup, props.clock12h, props.verticalTime, fromTop = true)
        }
    }
}

@Composable
private fun HistoryHeader(
    expanded: Boolean,
    expandUp: Boolean,
    messageCount: Int,
    showTrash: Boolean,
    dndActive: Boolean,
    outline: Color,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    onToggleDnd: () -> Unit,
) {
    val strings = strings(NoticesNxModule.ID)
    // The chevron points toward where the list will go: down for a downward
    // drawer (and up to close it), inverted for an upward one.
    val pointsUp = if (expandUp) !expanded else expanded
    // Count pill centers over the edge row; the chevron pins to the start and the
    // contextual action to the end -- clear while expanded, "do not disturb" while
    // collapsed. The two trailing actions never coexist, so the count stays put.
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier              = Modifier.fillMaxWidth(),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PillButton(
                icon               = if (pointsUp) NxIcon.KeyboardArrowUp else NxIcon.KeyboardArrowDown,
                contentDescription = if (expanded) strings.text("notificationCollapseHistory") else strings.text("notificationExpandHistory"),
                outline            = outline,
                onClick            = onToggle,
            )
            if (expanded) {
                if (showTrash) {
                    PillButton(
                        icon               = NxIcon.Delete,
                        contentDescription = strings.text("notifHistoryClear"),
                        outline            = outline,
                        onClick            = onClear,
                    )
                } else {
                    // Keep the chevron pinned left when there is no trailing action.
                    Spacer(Modifier.size(PILL_BUTTON_SIZE))
                }
            } else {
                PillButton(
                    icon               = NxIcon.NotificationsOff,
                    contentDescription = strings.text("notifDoNotDisturb"),
                    outline            = outline,
                    active             = dndActive,
                    onClick            = onToggleDnd,
                )
            }
        }
        CountPill(
            text     = strings.text("notifCountTitle", messageCount),
            outline  = outline,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun PillButton(
    icon: IconKey,
    contentDescription: String,
    outline: Color,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    // Active = the toggle is engaged (mute on): tint + fill shift to the accent so
    // the state reads at a glance without a separate label.
    val fill = if (active) NxColor.wash(NxColor.lead(), 0.18f) else NxColor.wash(NxInk.quiet, 0.12f)
    val border = if (active) NxColor.wash(NxColor.lead(), 0.6f) else outline
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(fill)
            .border(1.dp, border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        OnFill(fill) {
            Symbol(icon = icon,
                contentDescription = contentDescription,
                tint               = if (active) NxColor.lead() else NxInk.quiet,
                modifier           = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun CountPill(text: String, outline: Color, modifier: Modifier = Modifier) {
    val fill = NxColor.wash(NxInk.quiet, 0.08f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(fill)
            .border(1.dp, outline, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        OnFill(fill) {
            NxText(
                text       = text,
                style      = NxType.labelMedium,
                color      = NxInk.quiet,
                fontWeight = FontWeight.Medium,
                maxLines   = 1,
            )
        }
    }
}

@Composable
private fun NotificationDrawer(
    expanded: Boolean,
    groups: List<HistoryGroup>,
    isEmpty: Boolean,
    clearOffsetPx: Float,
    onDismissGroup: (HistoryGroup) -> Unit,
    ampm: Boolean,
    verticalTime: Boolean,
    fromTop: Boolean,
) {
    val strings = strings(NoticesNxModule.ID)
    val edge = if (fromTop) Alignment.Top else Alignment.Bottom
    AnimatedVisibility(
        visible = expanded,
        enter   = expandVertically(expandFrom = edge) + fadeIn(),
        exit    = shrinkVertically(shrinkTowards = edge) + fadeOut(),
    ) {
        if (isEmpty) {
            Box(
                modifier         = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                NxText(
                    text  = strings.text("notifHistoryEmpty"),
                    style = NxType.bodySmall,
                    color = NxInk.quiet,
                )
            }
        } else {
            // Bounded so the inner scroll has a height to work with (the panel
            // wraps its content). The clear animation slides the whole list right.
            Column(
                modifier            = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState())
                    .offset { IntOffset(clearOffsetPx.roundToInt(), 0) }
                    .padding(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                groups.forEach { group ->
                    key(group.head.sourceKey, group.head.createdAtEpoch, group.head.title) {
                        SwipeableHistoryRow(
                            entry        = group.head,
                            count        = group.count,
                            ampm         = ampm,
                            verticalTime = verticalTime,
                            onDismiss    = { onDismissGroup(group) },
                        )
                    }
                }
            }
        }
    }
}

// Swipe a row to the right to dismiss it: the offset tracks the drag, snaps back
// if released early, or slides off and removes the group once past the threshold.
//
// The dismissal is read through rememberUpdatedState, as the live toast card reads
// its own. The gesture never restarts, and the callback closes over the groups the
// drawer had when the row appeared: swiping every group away left the drawer open
// on its empty box, because the last swipe still counted the ones already gone.
// A swipe cut short goes back to rest rather than staying half off the row.
@Composable
private fun SwipeableHistoryRow(
    entry: PersistedNotification,
    count: Int,
    ampm: Boolean,
    verticalTime: Boolean,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val dismiss by rememberUpdatedState(onDismiss)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        // Dismiss is a rightward swipe; clamp the left side at rest.
                        scope.launch { offsetX.snapTo((offsetX.value + delta).coerceAtLeast(0f)) }
                    },
                    onDragEnd = {
                        if (offsetX.value > widthPx * 0.4f) {
                            scope.launch { offsetX.animateTo(widthPx); dismiss() }
                        } else {
                            scope.launch { offsetX.animateTo(0f) }
                        }
                    },
                    onDragCancel = { scope.launch { offsetX.animateTo(0f) } },
                )
            }
            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
            .graphicsLayer { alpha = (1f - offsetX.value / widthPx).coerceIn(0f, 1f) },
    ) {
        HistoryRow(entry, count, ampm, verticalTime)
    }
}

private data class HistoryGroup(val head: PersistedNotification, val members: List<PersistedNotification>) {
    val count: Int get() = members.size
}

// Collapse runs of consecutive identical entries (same source + title +
// severity). The log is newest-first, so the kept head is the most recent of
// each run; only adjacent duplicates fold, so a re-occurrence after other
// activity stays a separate row. Each group keeps its members so a swipe removes
// exactly that run.
private fun groupHistory(log: List<PersistedNotification>): List<HistoryGroup> {
    val out = ArrayList<HistoryGroup>(log.size)
    val cur = ArrayList<PersistedNotification>()
    fun flush() {
        if (cur.isNotEmpty()) {
            out.add(HistoryGroup(cur.first(), cur.toList()))
            cur.clear()
        }
    }
    for (entry in log) {
        val head = cur.firstOrNull()
        if (head != null &&
            head.sourceKey == entry.sourceKey &&
            head.title == entry.title &&
            head.severity == entry.severity
        ) {
            cur.add(entry)
        } else {
            flush()
            cur.add(entry)
        }
    }
    flush()
    return out
}

@Composable
private fun HistoryRow(entry: PersistedNotification, count: Int, ampm: Boolean, verticalTime: Boolean) {
    val strings = strings(NoticesNxModule.ID)
    Row(
        modifier          = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NotificationAvatar(entry.iconUrl, entry.glyph, size = 26.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NxText(
                    text       = entry.title,
                    style      = NxType.bodyMedium,
                    color      = severityColor(entry.severity),
                    fontWeight = FontWeight.SemiBold,
                    maxLines   = 1,
                    overflow   = TextOverflow.Ellipsis,
                    modifier   = Modifier.weight(1f, fill = false),
                )
                if (count > 1) {
                    Spacer(Modifier.width(6.dp))
                    NxText(
                        text       = strings.text("notifGroupCount", count),
                        style      = NxType.labelSmall,
                        color      = NxColor.lead(),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            val body = entry.body
            if (!body.isNullOrBlank()) {
                NxText(
                    text     = body,
                    style    = NxType.bodySmall,
                    color    = NxInk.quiet,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        TimeStamp(
            epoch    = entry.createdAtEpoch,
            ampm     = ampm,
            vertical = verticalTime,
            color    = NxInk.quiet,
        )
    }
}

// Time-only stamp (the full date is noise in the history). Horizontal HH:MM:SS,
// or the parts stacked for narrow placements; 12-hour adds an am/pm marker.
@Composable
private fun TimeStamp(epoch: Long, ampm: Boolean, vertical: Boolean, color: Color) {
    val ldt = LocalDateTime.ofInstant(Instant.ofEpochSecond(epoch), ZoneId.systemDefault())
    val hour = if (ampm) ((ldt.hour + 11) % 12) + 1 else ldt.hour
    val hh = "%02d".format(hour)
    val mm = "%02d".format(ldt.minute)
    val ss = "%02d".format(ldt.second)
    // The marker in the launcher's language, as the clock widget writes it, rather
    // than an English am/pm in a Russian or Japanese interface.
    val locale = strings(NoticesNxModule.ID).locale
    val meridiemFormat = remember(locale) { DateTimeFormatter.ofPattern("a", locale) }
    val meridiem = meridiemFormat.format(ldt)
    val style = NxType.labelSmall
    if (vertical) {
        Column(horizontalAlignment = Alignment.End) {
            NxText(hh, style = style, color = color)
            NxText(mm, style = style, color = color)
            NxText(if (ampm) meridiem else ss, style = style, color = color)
        }
    } else {
        NxText(
            text     = if (ampm) "$hh:$mm:$ss $meridiem" else "$hh:$mm:$ss",
            style    = style,
            color    = color,
            maxLines = 1,
        )
    }
}

// Critical / Warn tint the title so failures stand out when scanning the log;
// Info / Success read as normal primary text.
@Composable
private fun severityColor(severity: Severity): Color = when (severity) {
    Severity.Critical -> NxColor.status(Status.Error)
    Severity.Warn     -> NxColor.status(Status.Warning)
    else              -> NxInk.main
}
