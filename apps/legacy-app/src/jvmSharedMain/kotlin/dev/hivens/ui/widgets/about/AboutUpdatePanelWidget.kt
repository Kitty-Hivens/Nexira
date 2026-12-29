package dev.hivens.ui.widgets.about

import dev.hivens.about.page.SectionLabel
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.update.api.ReleaseChannel
import dev.hivens.pack.ui.kit.ChannelHeat
import dev.hivens.pack.ui.kit.channelColor
import dev.hivens.catalogue.api.VersionChannel
import androidx.compose.ui.graphics.Color
import dev.hivens.ui.i18n.nexiraStrings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.widget.api.rememberProps
import dev.hivens.scope.rememberScopedAction
import dev.hivens.update.api.UpdateKeys
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

@Serializable
data class AboutUpdateProps(
    @PropLabel("widget.about.update.panel.title") val title: String = "",
)

// Update panel: the version that runs, channel-coloured, and the newer one the
// launcher's own update knows of, with the one action that moves it on. The
// update checks by itself, so there is no manual check here and no "up to date"
// line. Anything more, the notes and the progress, is the update's dialog.
@Widget(
    id = "about.update.panel",
    displayName = "widget.about.update.panel",
    propsClass = AboutUpdateProps::class,
    needs = ["update.state", "update.details"],
)
@Composable
fun AboutUpdatePanelWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    AboutUpdatePanelWidgetBody(instance)
}

@Composable
private fun AboutUpdatePanelWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<AboutUpdateProps>()
    val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
    val openDialog = rememberScopedAction(UpdateKeys.ShowDetails) ?: return
    val s = nexiraStrings()

    val versionText = remember(view.running) { "v${view.running}" }
    val accent = launcherChannelColor(remember(view.running) { ReleaseChannel.classify(view.running) })

    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        SectionLabel(p.title.ifBlank { s.text("aboutSectionUpdates") })
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NxText(s.text("aboutCurrentVersion"), color = NxInk.quiet, style = NxType.bodyMedium)
            Spacer(Modifier.width(12.dp))
            NxText(
                text       = versionText,
                color      = accent,
                style      = NxType.bodyMedium,
                fontWeight = FontWeight.Medium,
                fontFamily = NxType.mono,
                textAlign  = TextAlign.End,
                maxLines   = 1,
                overflow   = TextOverflow.Ellipsis,
                modifier   = Modifier.weight(1f),
            )
        }

        val target = view.target ?: return@Column
        if (view.phase is UpdatePhase.UpToDate || view.phase is UpdatePhase.Unavailable) return@Column
        if (view.phase == UpdatePhase.NotBuiltHere) {
            Spacer(Modifier.height(16.dp))
            NxText(s.text("updateNotBuiltHere", "v$target"), color = NxInk.quiet, style = NxType.bodyMedium)
            return@Column
        }
        val critical = view.urgency != UpdateUrgency.Normal
        val targetAccent = if (critical) NxColor.status(Status.Error) else launcherChannelColor(ReleaseChannel.classify(target))

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Symbol(NxIcon.FiberNew, null, tint = targetAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            NxText(text = "v$target", color = targetAccent, fontWeight = FontWeight.Bold, fontFamily = NxType.mono)
        }
        Spacer(Modifier.height(12.dp))
        NxButton(
            label = when {
                view.phase == UpdatePhase.Ready -> s.text("updateInstall")
                view.phase == UpdatePhase.Available && critical -> s.text("updateDownloadNow")
                view.phase == UpdatePhase.Available -> s.text("updateDownload")
                else -> s.text("updateDetails")
            },
            onClick = openDialog,
            modifier = Modifier.fillMaxWidth(),
            style = if (critical) NxButtonStyle.Destructive else NxButtonStyle.Secondary,
        )
    }
}

/**
 * A launcher version's channel on the scale a pack build's channel is drawn on: the three words both have take the
 * pack's three colours, and the tiers only a launcher build has take the hotter ones past them. A build from source
 * is plain text, since it is no tier of release at all.
 */
@Composable
internal fun launcherChannelColor(channel: ReleaseChannel): Color = when (channel) {
    ReleaseChannel.Release -> channelColor(VersionChannel.Release)
    ReleaseChannel.Beta    -> channelColor(VersionChannel.Beta)
    ReleaseChannel.Alpha   -> channelColor(VersionChannel.Alpha)
    ReleaseChannel.Git     -> ChannelHeat.Git
    ReleaseChannel.Dev     -> NxInk.main
    ReleaseChannel.Nightly -> ChannelHeat.Nightly
}
