package dev.hivens.projectbuild.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.hivens.pages.api.PageKeys
import dev.hivens.project.page.api.ProjectPage
import dev.hivens.projectbuild.page.api.ProjectBuildPage
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget

// One build of a project as the pages draw it, about the project the project page's value names and the build its own
// value names. Not removable, which keeps it out of the palette, and with no arrival of its own, since the page that
// holds it arrives.
@Widget(id = "screen.project.build", enter = "none", removable = false)
@Composable
fun BuildScreenWidget() {
    val target = rememberScopedSource(ProjectPage.Project.key).valueOrNull() ?: return
    val build = rememberScopedSource(ProjectBuildPage.Build.key).valueOrNull() ?: return
    val setName = rememberScopedCommand(PageKeys.SetName)
    LaunchedEffect(setName, build) { if (build.versionNumber.isNotBlank()) setName?.invoke(build.versionNumber) }
    ModVersionScreen(target = target, versionId = build.versionId)
}
