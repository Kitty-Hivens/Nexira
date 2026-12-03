package dev.hivens.editor.props

import dev.hivens.editor.EditorModule
import dev.hivens.i18n.api.Strings
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ModuleWait
import java.text.MessageFormat
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Why a module waits is said in the person's words, in the editor's own, naming the module. */
class ModuleWaitWordsTest {

    private val s = object : Strings {
        private val table = EditorModule.strings.tables.getValue("en")
        override val namespace = EditorModule.ID
        override val language = "en"
        override val locale: Locale = Locale.ENGLISH
        override fun text(key: String, vararg args: Any?): String = table[key]?.let { MessageFormat(it, locale).format(args) } ?: key
        override fun has(key: String): Boolean = key in table
    }

    @Test
    fun `why a module waits is said in the person's words, naming the module`() {
        val name: (String) -> String = { "<$it>" }
        assertEquals("Needs wobble 1.0, which is not here.", words(s, ModuleWait.Missing("wobble", ApiVersion(1, 0)), name))
        assertEquals("Needs wobble 2.0, and 1.3 is here.", words(s, ModuleWait.OtherVersion("wobble", ApiVersion(2, 0), ApiVersion(1, 3), "base"), name))
        assertTrue("<base>" in words(s, ModuleWait.Off("wobble", "base"), name))
        assertTrue("<base>" in words(s, ModuleWait.Stopped("wobble", "base"), name))
        assertTrue("<a>, <b>" in words(s, ModuleWait.Cycle(listOf("a", "b")), name))
    }
}
