package hivens.projectbuild.page

import androidx.compose.runtime.Composable
import hivens.project.page.api.ProjectPage
import hivens.projectbuild.page.api.ProjectBuildPage
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import hivens.widget.model.Widget

// One build of a project as the pages draw it, about the project the project page's value names and the build its own
// value names. Not removable, which keeps it out of the palette, and with no arrival of its own, since the page that
// holds it arrives.
@Widget(id = "screen.project.build", enter = "none", removable = false)
@Composable
fun BuildScreenWidget() {
    val target = rememberScopedSource(ProjectPage.Project.key).valueOrNull() ?: return
    val build = rememberScopedSource(ProjectBuildPage.Build.key).valueOrNull() ?: return
    ModVersionScreen(target = target, versionId = build.versionId)
}
