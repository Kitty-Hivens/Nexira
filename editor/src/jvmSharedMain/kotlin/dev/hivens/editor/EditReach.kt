package dev.hivens.editor

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Translator
import dev.hivens.pages.api.PagesHost
import dev.hivens.pages.api.PagesKeys
import dev.hivens.pages.api.ScreenView
import dev.hivens.widget.api.rememberScopedSource
import dev.hivens.widget.api.valueOrNull
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.contentAt
import dev.hivens.widget.model.holdsOwn
import dev.hivens.widget.model.isSingleSlot

/** Which screens an edit made in one place changes. */
enum class EditReach {
    /** Every screen: the place is the frame around the pages, or a record the composition keeps once. */
    EveryScreen,

    /** Only the screen shown: the place is in the pages host's slot for it. */
    ThisScreen,
}

/**
 * Whom an edit of [widget], standing in the slot at [path], reaches. A widget the composition has once is one record
 * for every screen. Anything else reaches only the screen shown where a slot of the pages host is above it, nearer than
 * any slot shared through such a record. Everything else is the frame, drawn around whichever screen shows.
 */
fun Document.reachOf(path: NodePath, widget: WidgetInstance? = null): EditReach {
    val composition = compositions[path.composition]
    if (widget != null && composition?.singles?.containsKey(widget.kind) == true) return EditReach.EveryScreen
    for (depth in path.nested.size downTo 1) {
        val slot = path.copy(nested = path.nested.take(depth))
        if (isSingleSlot(slot) && !holdsOwn(slot)) return EditReach.EveryScreen
        if (containerOf(slot)?.kind == PagesHost.KIND) return EditReach.ThisScreen
    }
    return EditReach.EveryScreen
}

/** Whether [path] is inside a slot of the pages host: a place one screen holds. */
fun Document.onPage(path: NodePath): Boolean =
    (1..path.nested.size).any { depth -> containerOf(path.copy(nested = path.nested.take(depth)))?.kind == PagesHost.KIND }

/** The widget whose slot [path] names, or null for a root or a path that leads nowhere. */
private fun Document.containerOf(path: NodePath): WidgetInstance? {
    val parent = path.parentPath ?: return null
    val step = path.nested.last()
    return contentAt(parent)?.widgets?.firstOrNull { it.instanceId == step.parentInstanceId }
}

/**
 * What the screen [id] is called where a widget says where it shows: the title the module that brought it gives it
 * among [screens], in [words]. An id no screen has is shown as itself.
 */
fun placeLabel(id: String, screens: List<ScreenView>, words: Translator): String =
    screens.firstOrNull { it.id.value == id }?.let { words.strings(it.owner).text(it.title) }?.takeIf { it.isNotBlank() } ?: id

/** [placeLabel] over the screens the composition's pages list, in the person's language. */
@Composable
fun rememberPlaceLabels(): (String) -> String {
    val screens = rememberScopedSource(PagesKeys.Screens).valueOrNull().orEmpty()
    val words = LocalTranslator.current
    return { id -> placeLabel(id, screens, words) }
}
