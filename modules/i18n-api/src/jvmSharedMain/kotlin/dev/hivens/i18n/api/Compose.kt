package dev.hivens.i18n.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * The translator a composition reads. Provided at the root of every composition and replaced when the language or a
 * translation changes. Without one every key is shown as itself.
 */
val LocalTranslator: ProvidableCompositionLocal<Translator> = staticCompositionLocalOf { Translator.KEYS }

/** The messages of [namespace] in the language of this part of the composition. */
@Composable
@ReadOnlyComposable
fun strings(namespace: String): Strings = LocalTranslator.current.strings(namespace)

/** Draws [content] in the language [tag]. A tag no installed language answers to leaves it in the surrounding one. */
@Composable
fun LanguageProvider(tag: String, content: @Composable () -> Unit) {
    val outer = LocalTranslator.current
    val inner = remember(outer, tag) { if (outer.language.tag == tag) outer else outer.inLanguage(tag) }
    CompositionLocalProvider(LocalTranslator provides inner, content = content)
}
