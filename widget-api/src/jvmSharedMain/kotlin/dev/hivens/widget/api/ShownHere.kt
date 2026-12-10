package dev.hivens.widget.api

import androidx.compose.runtime.Composable
import dev.hivens.scope.conditionHolds
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.WidgetInstance

/**
 * Whether this widget is shown where the caller stands: it names no show condition, or its condition
 * holds ([conditionHolds]). See [WidgetDescriptor.shownWhen].
 */
@Composable
fun WidgetDescriptor.shownHere(): Boolean {
    val condition = shownWhen ?: return true
    return conditionHolds(condition)
}

/**
 * Whether this instance is shown where its composition stands ([WidgetInstance.shownOn],
 * [CompositionKeys.Where]). One that names no place, or one drawn where no composition says where it
 * stands, is shown.
 */
@Composable
fun WidgetInstance.shownHere(): Boolean {
    if (!conditional) return true
    val places = rememberScopedSource(CompositionKeys.Where).valueOrNull() ?: return true
    return shownAt(places)
}
