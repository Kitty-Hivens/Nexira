package dev.hivens.widget.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import dev.hivens.widget.model.WidgetKind

/**
 * What a widget's name and its props' labels read as in the person's language, for whatever shows them: an editor's
 * palette and panels say. A widget names itself and its props by keys into the words its module ships, and the host
 * knows which module brought which kind and what language the person reads, so it answers here.
 */
interface WidgetWords {
    /** [key], a widget's name or a prop's label, as the widget of [kind] says it. */
    @Composable
    fun label(kind: WidgetKind, key: String): String

    /** The option [option] of the choice labelled [key], as the widget of [kind] says it, or the option itself. */
    @Composable
    fun option(kind: WidgetKind, key: String, option: String): String

    companion object {
        /** Knows no words: every key and option shows as itself. */
        val Keys: WidgetWords = object : WidgetWords {
            @Composable
            override fun label(kind: WidgetKind, key: String): String = key

            @Composable
            override fun option(kind: WidgetKind, key: String, option: String): String = option
        }
    }
}

/** The words of the widgets, which the host provides. */
val LocalWidgetWords: ProvidableCompositionLocal<WidgetWords> = staticCompositionLocalOf { WidgetWords.Keys }

/** The words for [key], a widget name or a property label, as the widget of [kind] says it. */
@Composable
fun widgetLabel(kind: WidgetKind, key: String): String = LocalWidgetWords.current.label(kind, key)

/** The words for the option [option] of the choice labelled [key], as the widget of [kind] says it. */
@Composable
fun widgetOptionLabel(kind: WidgetKind, key: String, option: String): String = LocalWidgetWords.current.option(kind, key, option)
