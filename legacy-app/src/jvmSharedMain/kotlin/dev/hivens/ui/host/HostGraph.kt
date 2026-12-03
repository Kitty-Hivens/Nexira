package dev.hivens.ui.host

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.widget.api.LocalScope

/** The launcher's services, which the host draws its windows inside. Read by the host's own shell alone, never a widget. */
internal val LocalHostGraph = staticCompositionLocalOf<LauncherGraph> { error("the launcher's services are drawn where the host provides none") }

/**
 * Draws [content] inside the launcher's services, [graph]: what the host's shell reads its own services from. The
 * launcher keeps its services in no global, so this is the one way the shell reaches them, and a widget reaches none
 * of them, only the keys.
 */
@Composable
fun HostGraph(graph: LauncherGraph, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalHostGraph provides graph, content = content)
}

/** The host's own service of [T], for the shell. */
@Composable
internal inline fun <reified T : Any> hostService(): T {
    val graph = LocalHostGraph.current
    return remember(graph) { graph.get<T>() }
}

/** The host's own service of [T], or null where it declares none. */
@Composable
internal inline fun <reified T : Any> hostServiceOrNull(): T? {
    val graph = LocalHostGraph.current
    return remember(graph) { graph.find<T>() }
}

/** The service of [T] the nearest level made for itself, a window's own say, as the host sees it. */
@Composable
internal inline fun <reified T : Any> levelService(): T {
    val level = checkNotNull(LocalScope.current) { "a level's own service is read outside any level" }
    return remember(level) { level.launcherServices.get(T::class) }
}
