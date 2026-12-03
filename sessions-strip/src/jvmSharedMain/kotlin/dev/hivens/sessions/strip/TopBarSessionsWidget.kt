package dev.hivens.sessions.strip

import dev.hivens.console.api.ConsoleKeys
import dev.hivens.packs.api.PackKeys
import dev.hivens.sessions.api.SessionKeys
import dev.hivens.sessions.api.SessionView
import dev.hivens.widget.api.rememberCommand
import dev.hivens.widget.api.rememberSource
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxShapes
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.IconKey
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.press.clickable
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.Status
import dev.hivens.widget.api.LocalArranging
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.delay
import java.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The games that are running, one compact entry each, for the title bar: the pack,
 * how long it has been up, and the two things a running game is asked for, its
 * console and a stop. Read from the sessions module, stopped through the packs
 * module and shown in the console the host answers.
 *
 * Nothing at all while no game runs, so a bar that carries it looks no different
 * the rest of the time. While arranging it shows its title instead, or it would
 * take no room and there would be nothing to pick up.
 */
@Widget(id = "appshell.topbar.sessions", displayName = "widget.appshell.topbar.sessions")
@Composable
fun TopBarSessionsWidget() {
    val active by rememberSource(SessionKeys.Active)
    val stop = rememberCommand(PackKeys.StopPack)
    val setConsoleVisible = rememberCommand(ConsoleKeys.SetVisible)
    val s = strings(SessionsStripModule.ID)
    if (active.isEmpty()) {
        if (LocalArranging.current) {
            NxText(
                text = s.text("sessionsActiveTitle"),
                style = NxType.labelMedium,
                color = NxInk.quiet,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        active.values.forEach { session ->
            SessionEntry(session, showConsole = { setConsoleVisible(true) }, stop = { stop(session.packId) })
        }
    }
}

@Composable
private fun SessionEntry(session: SessionView, showConsole: () -> Unit, stop: () -> Unit) {
    val uptime by produceState(uptimeOf(session), session.startedAtEpochMillis) {
        while (true) {
            value = uptimeOf(session)
            delay(1.seconds)
        }
    }
    val s = strings(SessionsStripModule.ID)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(NxShapes.control)
            .clickable(onClick = showConsole)
            .padding(start = 8.dp, end = 2.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(NxColor.status(Status.Success)))
        Spacer(Modifier.width(6.dp))
        NxText(
            text = session.name,
            style = NxType.labelMedium,
            fontWeight = FontWeight.Medium,
            color = NxInk.main,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = NAME_MAX),
        )
        Spacer(Modifier.width(6.dp))
        NxText(
            text = formatUptime(uptime),
            style = NxType.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = NxInk.quiet,
        )
        Spacer(Modifier.width(2.dp))
        BarAction(NxIcon.MenuOpen, s.text("notifActionShowConsole"), NxInk.quiet, showConsole)
        BarAction(NxIcon.Stop, s.text("notifActionStop"), NxColor.status(Status.Error), stop)
    }
}

/** A 28dp action, the size the bar's height leaves room for. */
@Composable
private fun BarAction(icon: IconKey, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Symbol(icon = icon, contentDescription = label, tint = tint, size = 16.dp)
    }
}

/** A pack name past this gives way to an ellipsis, so two sessions do not push the bar's other lanes off. */
private val NAME_MAX: Dp = 160.dp

/** How long [session] has been up now, never less than nothing on a clock set back. */
private fun uptimeOf(session: SessionView): Duration =
    Duration.ofMillis((System.currentTimeMillis() - session.startedAtEpochMillis).coerceAtLeast(0))

internal fun formatUptime(d: Duration): String {
    val totalSeconds = d.seconds
    if (totalSeconds < 60) return "${totalSeconds}s"
    if (totalSeconds < 3600) return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return "%d:%02d:%02d".format(h, m, s)
}
