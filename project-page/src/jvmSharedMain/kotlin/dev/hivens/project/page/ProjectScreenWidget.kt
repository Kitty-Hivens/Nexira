package dev.hivens.project.page

import androidx.compose.runtime.Composable
import dev.hivens.pages.api.PagesKeys
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Widget
import dev.hivens.widget.model.WidgetInstance

// A project's page as the pages draw it, a container whose slots hold the header and the tabs, and the pane under them,
// about the project its page value names. It hands the widgets in its slots the page they are drawn for. Not removable,
// which keeps it out of the palette, and with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.project", enter = "none", removable = false, slots = ["header", "body"], hands = ["project.page"])
@Composable
fun ProjectScreenWidget(instance: WidgetInstance) {
    val target = rememberScopedSource(ProjectPage.Project.key).valueOrNull() ?: return
    val show = rememberScopedCommand(PagesKeys.Show) ?: {}
    ModDetailScreen(instance, target = target, onOpenVersion = { id, number -> show(ProjectBuildPage.show(target, id, number)) })
}
