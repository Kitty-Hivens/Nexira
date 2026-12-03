package dev.hivens.ui.widgets.modules

import androidx.compose.runtime.Composable
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Translator
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.widget.api.WidgetWords
import dev.hivens.widget.model.WidgetKind

/**
 * Turns a widget's name or a property's label into words.
 *
 * A built-in widget names itself by a key into the launcher's own words. A module's widget names
 * itself by a key into the words its module ships, which this looks at first, under the module's id
 * as their namespace, and a key the module has no entry for falls through to the launcher's words and
 * then shows as itself. So a module in one language can write its names in plain text and ship nothing.
 */
class WidgetLabels(private val moduleOf: (WidgetKind) -> String?) {

    /** [key] as the widget of [kind] says it, in the language of [words]. */
    fun of(kind: WidgetKind, key: String, words: Translator): String {
        moduleOf(kind)?.let { module ->
            val own = words.strings(module)
            if (own.has(key)) return own.text(key)
        }
        return words.strings(NexiraStrings.NAMESPACE).text(key)
    }

    /**
     * The option [option] of the choice labelled [key], as the widget of [kind] says it: the words under `key.option`,
     * looked up like [of], or the option itself where neither the module nor the launcher has any.
     */
    fun option(kind: WidgetKind, key: String, option: String, words: Translator): String {
        val optionKey = "$key.$option"
        moduleOf(kind)?.let { module ->
            val own = words.strings(module)
            if (own.has(optionKey)) return own.text(optionKey)
        }
        val launcher = words.strings(NexiraStrings.NAMESPACE)
        return if (launcher.has(optionKey)) launcher.text(optionKey) else option
    }

    companion object {
        /** Knows no module: every key is the launcher's own. */
        val BUILT_IN = WidgetLabels { null }
    }
}

/** [labels] as the kernel's widget words, in the language the person reads where they are asked. */
fun widgetWordsOf(labels: WidgetLabels): WidgetWords = object : WidgetWords {
    @Composable
    override fun label(kind: WidgetKind, key: String): String = labels.of(kind, key, LocalTranslator.current)

    @Composable
    override fun option(kind: WidgetKind, key: String, option: String): String = labels.option(kind, key, option, LocalTranslator.current)
}
