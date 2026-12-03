package dev.hivens.catalogue.kit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.ProjectVisit
import dev.hivens.widget.api.rememberScopedCommand
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull

/**
 * This showing of the project page for [target], shown to the catalogue module as the
 * screen comes up, so the rail describes it, and hidden as it goes.
 */
@Composable
fun rememberProjectVisit(target: ProjectTarget): String {
    val show = rememberScopedCommand(CatalogueKeys.ShowProject)
    val hide = rememberScopedCommand(CatalogueKeys.HideProject)
    return rememberPageVisit(target, show?.let { cmd -> { v: String -> cmd(ProjectVisit(target, v)) } }, hide)
}

/**
 * The project page of [visit] as the catalogue module reads it. Where no catalogue
 * module answers, a page that has nothing to read and names the project by what it
 * was opened on.
 */
@Composable
fun rememberProjectPage(target: ProjectTarget, visit: String): ProjectPageView {
    val source = rememberScopedSource(CatalogueKeys.ProjectPage)
    return source.valueOrNull()?.takeIf { it.visit == visit }
        ?: remember(target, visit) { ProjectPageView(target = target, visit = visit, loading = false) }
}
