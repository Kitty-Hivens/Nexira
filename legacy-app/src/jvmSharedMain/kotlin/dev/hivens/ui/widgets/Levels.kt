package dev.hivens.ui.widgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.rememberChildScope
import dev.hivens.widget.model.ScopeLevel

/**
 * Draws [content] inside [scope]: the widgets below read their sources from it, and the
 * host's shell reads the level's own services from it. With no scope the content is drawn
 * outside any level, which is where a screen rendered on its own in a test stands.
 */
@Composable
fun LevelHost(scope: WidgetScope?, content: @Composable () -> Unit) {
    if (scope == null) {
        content()
        return
    }
    CompositionLocalProvider(LocalScope provides scope, content = content)
}

/**
 * A level of kind [level] inside the nearest one above, alive for as long as this
 * call stays composed, for an owner whose lifetime is its place in the composition.
 * With no level above, [content] is drawn outside any.
 */
@Composable
fun ChildLevel(level: ScopeLevel, content: @Composable () -> Unit) {
    val parent = LocalScope.current
    LevelHost(parent?.let { rememberChildScope(it, level) }, content)
}
