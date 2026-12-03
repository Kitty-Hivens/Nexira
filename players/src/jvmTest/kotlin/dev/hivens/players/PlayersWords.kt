package dev.hivens.players

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.i18n.take

/** The players' own words in the language [tag], as the language module serves them, for a test with no engine around. */
internal fun playersTranslator(tag: String): Translator =
    I18nEngine(null, tag).apply { take(PlayersModule.ID, PlayersModule.strings) }.current.value

/** The players' own words in the language [tag]. See [playersTranslator]. */
internal fun playersStrings(tag: String): Strings = playersTranslator(tag).strings(PlayersModule.ID)

/** Draws [content] in the players' own words in the language [tag], for a probe that draws a player's card. */
@Composable
internal fun PlayersWords(tag: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTranslator provides playersTranslator(tag), content = content)
}
