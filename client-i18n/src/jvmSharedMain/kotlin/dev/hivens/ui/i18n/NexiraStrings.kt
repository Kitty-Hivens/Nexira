package dev.hivens.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.PropertiesFiles
import dev.hivens.i18n.ShippedLanguages
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.i18n.api.strings
import dev.hivens.widget.api.ModuleStrings
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap

/**
 * The launcher's own words: the namespace they live under in the language module, and the tables
 * it ships for them, one `i18n/nexira/<tag>.properties` per shipped language.
 *
 * Keys are the names the words had as properties of the interface they replaced, so a call site
 * reads `s.text("loginButton")` where it read `s.loginButton`. The widget names and property labels
 * keep their dotted keys.
 */
object NexiraStrings {
    const val NAMESPACE: String = "nexira"

    private const val ROOT = "i18n/$NAMESPACE"

    /** The tables shipped, by language tag. A language with no file is left out and reads in English. */
    fun tables(): Map<String, Map<String, String>> = ShippedLanguages.tags.mapNotNull { tag ->
        NexiraStrings::class.java.getResourceAsStream("/$ROOT/$tag.properties")?.use { tag to PropertiesFiles.read(it) }
    }.toMap()

    /** [tables] as what the language module takes from an owner: its namespace to its tables. */
    fun contribution(): Map<String, Map<String, Map<String, String>>> = mapOf(NAMESPACE to tables())

    /** [tables] as the words the launcher ships under [NAMESPACE], the way a module ships its own. */
    fun words(): ModuleStrings = ModuleStrings(tables = tables())

    /** The language tags the launcher's own words ship a table in, without reading any of them. */
    val languages: Set<String>
        get() = ShippedLanguages.tags.filterTo(LinkedHashSet()) { NexiraStrings::class.java.getResource("/$ROOT/$it.properties") != null }

    /** An engine with the launcher's own words in it and a person's files from [userDir], speaking [language]. */
    fun engine(userDir: Path?, language: String): I18nEngine =
        I18nEngine(userDir, language).apply { contribute(NAMESPACE, contribution()) }

    private val shippedTranslators = ConcurrentHashMap<String, Translator>()

    /** The shipped words alone, in the language [tag]: for a probe, a test or a preview that has no engine. */
    fun translator(tag: String): Translator = shippedTranslators.computeIfAbsent(tag) { engine(null, it).current.value }

    /** The launcher's own shipped words in the language [tag]. See [translator]. */
    fun shipped(tag: String): Strings = translator(tag).strings(NAMESPACE)
}

/**
 * Draws [content] in the shipped words of the language [tag], whatever is around it: for a probe,
 * a test or a preview that has no engine. The launcher itself provides its engine's words instead.
 */
@Composable
fun ShippedLanguageProvider(tag: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTranslator provides NexiraStrings.translator(tag), content = content)
}

/** The launcher's own words in the language this part of the composition is drawn in. */
@Composable
@ReadOnlyComposable
fun nexiraStrings(): Strings = strings(NexiraStrings.NAMESPACE)
