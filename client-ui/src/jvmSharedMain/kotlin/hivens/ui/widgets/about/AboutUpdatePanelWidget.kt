package hivens.ui.widgets.about

import hivens.ui.nx.NxText
import hivens.ui.theme.NxType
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
import hivens.core.data.ReleaseChannel
import hivens.ui.components.channelColor
import hivens.ui.i18n.nexiraStrings
import hivens.ui.icons.NxIcon
import hivens.ui.icons.Symbol
import hivens.ui.nx.NxButton
import hivens.ui.nx.NxButtonStyle
import hivens.widget.api.rememberProps
import hivens.widget.api.rememberScopedAction
import hivens.ui.widgets.Commands
import hivens.update.api.UpdateKeys
import hivens.update.api.UpdatePhase
import hivens.update.api.UpdateUrgency
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.PropLabel
import hivens.widget.model.Widget
import hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable
import hivens.ui.theme.NxInk
import hivens.ui.theme.NxColor
import hivens.ui.theme.Status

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
    surface = """{"fill":"card","border":{"widthDp":1.0}}""",
    needs = ["update.state", "update.details"],
)
@Composable
fun AboutUpdatePanelWidget(instance: WidgetInstance) {
    val p = instance.rememberProps<AboutUpdateProps>()
    val view = rememberScopedSource(UpdateKeys.State).valueOrNull() ?: return
    val openDialog = rememberScopedAction(Commands.ShowLauncherUpdate) ?: return
    val s = nexiraStrings()

    val versionText = remember(view.running) { "v${view.running}" }
    val accent = channelColor(remember(view.running) { ReleaseChannel.classify(view.running) })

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
        val critical = view.urgency != UpdateUrgency.Normal
        val targetAccent = if (critical) NxColor.status(Status.Error) else channelColor(ReleaseChannel.classify(target))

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
