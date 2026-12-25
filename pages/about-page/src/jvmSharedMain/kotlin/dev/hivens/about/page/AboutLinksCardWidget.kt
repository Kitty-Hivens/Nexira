package dev.hivens.about.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.app.information.api.AppInformation
import dev.hivens.i18n.api.strings
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.PropLabel
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance
import kotlinx.serialization.Serializable

@Serializable
data class AboutLinksProps(
    @PropLabel("widget.about.links.card.title") val title: String = "",
)

// External links: repo + issue tracker + releases, of the repository the
// application says it is built from. Per-button atomization would be the same shape as
// system rows -- one card per button or floating buttons. Single
// card matches the legacy visual.
@Widget(
    id = "about.links.card",
    displayName = "widget.about.links.card",
    propsClass = AboutLinksProps::class,
    needs = ["system.open.url"],
)
@Composable
fun AboutLinksCardWidget(instance: WidgetInstance) = NxSurface(SurfaceKind.Card, borderWidthDp = 1f) {
    AboutLinksCardWidgetBody(instance)
}

@Composable
private fun AboutLinksCardWidgetBody(instance: WidgetInstance) {
    val p = instance.rememberProps<AboutLinksProps>()
    val s = strings(AboutPageModule.ID)

    // No inner scroll: the surface already scrolls the right slot in narrow
    // layouts, and nesting a second scroll crashes (unbounded height).
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        SectionLabel(p.title.ifBlank { s.text("aboutSectionLinks") })
        Spacer(Modifier.height(12.dp))
        val repository = "https://github.com/" + AppInformation.found.repository
        LinkButton(s.text("aboutLinkGithub"),    repository,               NxIcon.Code)
        Spacer(Modifier.height(8.dp))
        LinkButton(s.text("aboutLinkBugReport"), "$repository/issues",   NxIcon.BugReport)
        Spacer(Modifier.height(8.dp))
        LinkButton(s.text("aboutLinkReleases"),  "$repository/releases", NxIcon.Download)
    }
}
