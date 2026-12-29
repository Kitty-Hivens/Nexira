package dev.hivens.notices.nx

import dev.hivens.look.sound.api.SoundRole
import dev.hivens.look.sound.api.rememberSounds
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.nx.rememberWindowEdges
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.Notices
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.Motion
import kotlinx.coroutines.delay
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import dev.hivens.ui.theme.NxInk

/** The notices on [center], stacked and aged out. [muted] shows none of them and ages them all the same. [run] runs what a button holds. */
@Composable
fun NotificationStack(center: Notices, muted: Boolean, run: (NoticeCall) -> Unit) {
    val groups by center.groups.collectAsState()

    // Gate the 1Hz ticker on groups.isNotEmpty -- NotificationStack is
    // mounted in AppShell at all times, so a naive `LaunchedEffect(Unit)`
    // recomposes the subtree every second of idle even when nothing is
    // visible. Keying on the boolean restarts the ticker only when the
    // empty/non-empty transition happens.
    var clockTick by remember { mutableStateOf(Instant.now()) }
    val hasGroups = groups.isNotEmpty()
    LaunchedEffect(hasGroups) {
        if (!hasGroups) return@LaunchedEffect
        while (true) {
            delay(1_000L.milliseconds)
            clockTick = Instant.now()
        }
    }

    LaunchedEffect(clockTick, groups) {
        groups.forEach { group ->
            val window = group.kind.autoDismissAfter(group.severity) ?: return@forEach
            val age = java.time.Duration.between(group.latest.createdAt, clockTick)
            if (age.toMillis() >= window.inWholeMilliseconds) {
                center.dismiss(group.sourceKey)
            }
        }
    }

    // "Do not disturb" mutes the popups only -- the ticker + auto-dismiss
    // effects above still run, so the muted backlog ages out and lifting DnD
    // surfaces only what is still live, not a flood of stale toasts.
    //
    // An empty backlog keeps the stack MOUNTED (it just holds no items): an item
    // present in a list's first composition arrives without an appearance
    // animation, so unmounting on empty would cost every first toast its fade-in.
    // With no items the column measures to zero and overlays nothing.
    if (muted) return

    // Heard for a notice that was not there a moment ago, and not for those already up when the stack is first drawn.
    val sounds = rememberSounds()
    var heard by remember { mutableStateOf(groups.map { it.sourceKey }.toSet()) }
    LaunchedEffect(groups) {
        val up = groups.map { it.sourceKey }.toSet()
        if ((up - heard).isNotEmpty()) sounds.play(SoundRole.Notice)
        heard = up
    }

    val strings = strings(NoticesNxModule.ID)
    // Overflow expansion: click "+N more" to show every group instead of
    // just the first MAX_VISIBLE. Stays scoped to this composition --
    // dismissing past the cap rolls back to the collapsed view.
    var overflowExpanded by remember { mutableStateOf(false) }
    val overflow = (groups.size - MAX_VISIBLE).coerceAtLeast(0)
    if (overflow == 0 && overflowExpanded) overflowExpanded = false

    // Motion runs through the style token, so a slow/instant style scales the
    // toasts with everything else.
    val motionMs = Motion.fade.durationMs
    val motion = remember(motionMs) { tween<Float>(motionMs) }
    val placement = remember(motionMs) { tween<IntOffset>(motionMs) }

    val edge = rememberWindowEdges()
    Box(modifier = Modifier.fillMaxSize().padding(start = 16.dp + edge.start, top = 16.dp + edge.top, end = 16.dp + edge.end)) {
        // A LazyColumn (not a scrolling Column) is what carries the item
        // animations: keyed items fade in on arrival, fade out on dismissal --
        // which a plain Column cannot do, since a dismissed group is gone from
        // the center and its node leaves composition instantly -- and the cards
        // below slide up instead of jumping. It measures to its content, so the
        // heightIn cap only bounds an expanded backlog and no invisible
        // full-height column sits over the app eating clicks.
        LazyColumn(
            modifier            = Modifier
                .align(Alignment.TopEnd)
                .widthIn(max = 440.dp)
                .heightIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            val visible = if (overflowExpanded) groups else groups.take(MAX_VISIBLE)
            items(items = visible, key = { it.sourceKey }) { group ->
                NotificationCard(
                    group     = group,
                    now       = clockTick,
                    onDismiss = { center.dismiss(group.sourceKey) },
                    run       = run,
                    modifier  = Modifier.animateItem(
                        fadeInSpec    = motion,
                        placementSpec = placement,
                        fadeOutSpec   = motion,
                    ),
                )
            }
            if (overflow > 0) {
                item(key = OVERFLOW_KEY) {
                    val label =
                        if (overflowExpanded) strings.text("notificationCollapseHistory")
                        else strings.text("notificationShowMore", overflow)
                    NxText(
                        text       = label,
                        style      = NxType.labelSmall,
                        color      = NxInk.quiet,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline,
                        // Clipped and inset, so what answers the pointer is a rounded
                        // plate behind the words and not a control's rectangle on their
                        // glyph bounds.
                        modifier   = Modifier
                            .animateItem(fadeInSpec = motion, placementSpec = placement, fadeOutSpec = motion)
                            .padding(top = 4.dp)
                            .clip(NxShapes.control)
                            .clickable { overflowExpanded = !overflowExpanded }
                            .semantics {
                                role = Role.Button
                                contentDescription = label
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

private const val MAX_VISIBLE = 4

/** Stable key for the overflow row, so it is never confused with a group's sourceKey. */
private const val OVERFLOW_KEY = "\u0000overflow"
