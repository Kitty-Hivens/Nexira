package dev.hivens.ui.widgets.sample

import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.activity.api.Activity
import dev.hivens.activity.api.ActivityKeys
import dev.hivens.activity.api.ActivityPhase
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.nx.NxProgressBar
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberSource
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk

@Serializable
data class ProgressProps(
    // Blank defaults resolve to the localized text at render; a non-blank
    // value is the user's own override (single language, by choice).
    @PropLabel("widget.home.new.progress.title") val title: String = "",
    @PropLabel("widget.home.new.progress.idleText") val idleText: String = "",
)

// Compact background-activity card. Names whatever the launcher is working on
// right now -- an install, a pack update, a batch of content updates -- and
// collapses to a calm "idle" message when there is nothing in flight.
@Widget(
    id = "home.new.progress",
    displayName = "widget.home.new.progress",
    propsClass = ProgressProps::class,
)
@Composable
fun ProgressWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Panel, borderWidthDp = 0f) {
    ProgressWidgetBody(instance)
}

@Composable
private fun ProgressWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<ProgressProps>()
    val s = nexiraStrings()
    // Bound declaratively to the activity source -- the widget no longer knows
    // which service backs it (the SourceKey is wired in Sources + Main DI).
    val activities by rememberSource(ActivityKeys.Feed)
    // The oldest one still running. A card this size can name one thing, and the
    // one that has been waiting longest is the one a reader is wondering about;
    // the activity pill is where the whole list lives.
    val running = activities.firstOrNull { it.phase is ActivityPhase.Running }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        NxText(
            text       = p.title.ifBlank { s.text("widgetProgressTitle") },
            style      = NxType.labelLarge,
            color      = NxInk.quiet,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))

        if (running != null) {
            InProgressBody(running)
        } else {
            IdleBody(p.idleText.ifBlank { s.text("widgetProgressIdle") })
        }
    }
}

@Composable
private fun InProgressBody(activity: Activity) {
    val phase = activity.phase as? ActivityPhase.Running ?: return
    // Below zero means the size is not known yet, which the bar shows as an
    // indeterminate sweep rather than as nothing having happened.
    val measured = phase.total > 0L
    val fraction = if (measured) {
        (phase.done.toFloat() / phase.total.toFloat()).coerceIn(0f, 1f)
    } else null
    Row(
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier              = Modifier.fillMaxWidth(),
    ) {
        NxText(
            text       = activity.title,
            style      = NxType.bodyMedium,
            color      = NxInk.main,
            fontWeight = FontWeight.SemiBold,
        )
        if (measured) {
            NxText(
                text  = "${phase.done}/${phase.total}",
                style = NxType.bodySmall,
                color = NxInk.quiet,
            )
        }
    }
    phase.detail?.takeIf { it.isNotBlank() }?.let { detail ->
        Spacer(Modifier.height(4.dp))
        NxText(
            text     = detail,
            style    = NxType.bodySmall,
            color    = NxInk.quiet.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(Modifier.height(6.dp))
    NxProgressBar(fraction, height = 3.dp)
}

@Composable
private fun IdleBody(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        NxText(
            text  = text,
            style = NxType.bodyMedium,
            color = NxInk.quiet,
        )
    }
}
