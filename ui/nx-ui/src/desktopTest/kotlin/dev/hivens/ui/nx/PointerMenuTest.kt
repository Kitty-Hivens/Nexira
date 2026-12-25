package dev.hivens.ui.nx

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.i18n.api.LanguageInfo
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.i18n.api.Translator
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.TestTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A right click opens the library's menu: where the pointer is, over a text field without taking the
 * keyboard or the selection from it, and over anything else as a menu does.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class PointerMenuTest {

    @Test
    fun `copying from a field's menu copies what was selected, and the field keeps the keyboard`() = run {
        var focused = false
        val field = FocusRequester()
        Scene {
            NxBasicTextField("selected words", {}, Modifier.offset(40.dp, 60.dp).width(200.dp).focusRequester(field).onFocusChanged { focused = it.isFocused }, singleLine = true)
        }.use { scene ->
            scene.settle()
            scene.onScene { field.requestFocus() }
            scene.settle()
            scene.press(Key.A, ctrl = !onMac, meta = onMac)
            scene.rightClick(Offset(60f, 68f))
            assertTrue(focused, "the field holds the keyboard under the menu")
            scene.click(assertNotNull(scene.row(COPY), "the menu offers the copy").center)
            scene.settleUntil { scene.clipboard.text != null }
            assertEquals("selected words", scene.clipboard.text)
            assertNull(scene.row(COPY), "and is gone once something in it was chosen")
            assertTrue(focused, "the field still has the keyboard")
        }
    }

    @Test
    fun `Escape closes the menu and leaves the field its keyboard`() = run {
        var focused = false
        val field = FocusRequester()
        Scene {
            NxBasicTextField("selected words", {}, Modifier.width(200.dp).focusRequester(field).onFocusChanged { focused = it.isFocused }, singleLine = true)
        }.use { scene ->
            scene.settle()
            scene.onScene { field.requestFocus() }
            scene.settle()
            scene.press(Key.A, ctrl = !onMac, meta = onMac)
            scene.rightClick(Offset(20f, 8f))
            assertNotNull(scene.row(COPY))
            scene.press(Key.Escape)
            assertNull(scene.row(COPY))
            assertTrue(focused)
        }
    }

    @Test
    fun `the menu opens at the pointer, takes the keyboard from what is no field and gives it back`() = run {
        var focused = false
        var ran = 0
        val area = FocusRequester()
        Scene {
            Box(Modifier.offset(50.dp, 40.dp)) {
                NxContextMenuArea({ listOf(ContextMenuItem("Act") { ran++ }) }) {
                    Box(Modifier.size(200.dp).focusRequester(area).onFocusChanged { focused = it.isFocused }.focusable())
                }
            }
        }.use { scene ->
            scene.settle()
            scene.onScene { area.requestFocus() }
            scene.settle()
            scene.rightClick(Offset(120f, 90f))
            assertTrue(!focused, "a menu has the keyboard while it is up")
            val row = assertNotNull(scene.row("Act"))
            assertTrue(row.left in 120f..150f && row.top in 90f..120f, "hung off the pointer and not off the window's corner, was $row")
            scene.click(row.center)
            assertEquals(1, ran)
            assertNull(scene.row("Act"))
            assertTrue(focused, "and the keyboard went back")
        }
    }

    @Test
    fun `a press outside closes it, and a menu with nothing in it stands in nobody's way`() = run {
        var ran = 0
        var items by mutableStateOf(emptyList<ContextMenuItem>())
        Scene {
            NxContextMenuArea({ items }) { Box(Modifier.size(300.dp)) }
        }.use { scene ->
            scene.settle()
            scene.rightClick(Offset(40f, 40f))
            items = listOf(ContextMenuItem("Act") { ran++ })
            scene.settle()
            assertNull(scene.row("Act"), "the empty menu was closed and does not fill up later")
            scene.rightClick(Offset(40f, 40f))
            assertNotNull(scene.row("Act"), "and the next right click opens one again")
            scene.click(Offset(290f, 290f))
            assertNull(scene.row("Act"))
            assertEquals(0, ran)
        }
    }

    @Test
    fun `an item there is nothing to do with is drawn as such and does nothing`(): Unit = run {
        val field = FocusRequester()
        Scene {
            NxBasicTextField("", {}, Modifier.offset(40.dp, 60.dp).width(200.dp).focusRequester(field), singleLine = true)
        }.use { scene ->
            scene.settle()
            scene.onScene { field.requestFocus() }
            scene.settle()
            scene.rightClick(Offset(60f, 68f))
            assertEquals(false, scene.enabled(COPY), "nothing is selected in an empty field")
            scene.click(assertNotNull(scene.row(COPY)).center)
            assertNotNull(scene.row(COPY), "a press on it is not a choice, so the menu stays")
        }
    }

    @Test
    fun `an item of a caller's own is off where the caller says so`(): Unit = run {
        var ran = 0
        Scene {
            NxContextMenuArea({ listOf(ContextMenuItem("Off", enabled = false) { ran++ }, ContextMenuItem("On") { ran += 10 }) }) { Box(Modifier.size(300.dp)) }
        }.use { scene ->
            scene.settle()
            scene.rightClick(Offset(40f, 40f))
            assertEquals(listOf<Boolean?>(false, true), listOf(scene.enabled("Off"), scene.enabled("On")))
            scene.click(assertNotNull(scene.row("Off")).center)
            assertEquals(0, ran)
            scene.click(assertNotNull(scene.row("On")).center)
            assertEquals(10, ran)
        }
    }

    @Test
    fun `the menu of a field is in the language of the interface`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val table = NxUiModule.strings.tables.getValue(language)
            Scene(language) {
                NxBasicTextField("words", {}, Modifier.offset(40.dp, 60.dp).width(200.dp), singleLine = true)
            }.use { scene ->
                scene.settle()
                scene.rightClick(Offset(60f, 68f))
                for (key in listOf("fieldMenuCut", COPY, "fieldMenuPaste", "fieldMenuSelectAll")) {
                    assertNotNull(scene.row(assertNotNull(table[key], "$language has no $key")), "$key in $language")
                }
            }
        }
    }

    /** The module's own words in the language [tag]. */
    private class Words(tag: String) : Translator {
        override val language = LanguageInfo(tag, tag, "one-other")

        override fun strings(namespace: String): Strings = object : Strings {
            override val namespace = namespace
            override val language = this@Words.language.tag
            override val locale: Locale = Locale.forLanguageTag(this@Words.language.tag)
            private val table = NxUiModule.strings.tables.getValue(this@Words.language.tag).takeIf { namespace == NxUi.ID }.orEmpty()
            override fun text(key: String, vararg args: Any?): String = table[key] ?: key
            override fun has(key: String): Boolean = key in table
        }

        override fun inLanguage(tag: String): Translator = Words(tag)
    }

    private class Scene(language: String? = null, content: @Composable () -> Unit) : AutoCloseable {
        val clipboard = TestClipboard()
        private val layers = WindowLayers()
        private var time = 0L
        private val scene = TestScene(400, 400, Density(1f)) {
            CompositionLocalProvider(LocalClipboard provides clipboard, LocalTranslator provides (language?.let(::Words) ?: Translator.KEYS)) {
                NxThemed(TestTheme, dark = true, reduceMotion = true) {
                    LayerHost(layers, Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) { content() } }
                }
            }
        }

        fun settle(frames: Int = 40) = repeat(frames) {
            time += 16_000_000L
            scene.render(time).close()
        }

        fun settleUntil(done: () -> Boolean) {
            repeat(100) {
                if (done()) return settle()
                Thread.sleep(10)
                settle(1)
            }
            throw AssertionError("it never happened")
        }

        fun click(at: Offset) = press(at, PointerButton.Primary, PointerButtons(isPrimaryPressed = true))

        fun rightClick(at: Offset) = press(at, PointerButton.Secondary, PointerButtons(isSecondaryPressed = true))

        private fun press(at: Offset, button: PointerButton, held: PointerButtons) {
            scene.sendPointerEvent(PointerEventType.Move, at)
            settle(2)
            scene.sendPointerEvent(PointerEventType.Press, at, buttons = held, button = button)
            settle(2)
            scene.sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons(), button = button)
            settle()
        }

        /** Runs [block] on the scene's thread, where the window's key hooks and the focus are touched. */
        fun <T> onScene(block: () -> T): T = scene.onSceneThread(block)

        fun press(key: Key, ctrl: Boolean = false, meta: Boolean = false) {
            for (type in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) {
                val event = KeyEvent(key, type, isCtrlPressed = ctrl, isMetaPressed = meta)
                onScene {
                    layers.dismiss.onPreviewKeyEvent(event)
                    val used = scene.sendKeyEvent(event) || layers.dismiss.onKeyEvent(event)
                    if (!used && key == Key.Escape && type == KeyEventType.KeyDown && layers.dismiss.handlesBack) layers.dismiss.dismissTop()
                }
            }
            settle()
        }

        /** Where the row saying [label] is, null where none is shown. */
        fun row(label: String): Rect? = scene.semantics { owners ->
            owners.flatMap { it.rootSemanticsNode.all() }
                .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
                ?.boundsInRoot
        }

        /** Whether the row saying [label] can be pressed, null where none is shown. */
        fun enabled(label: String): Boolean? = scene.semantics { owners ->
            owners.flatMap { it.rootSemanticsNode.all() }
                .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
                ?.let { SemanticsProperties.Disabled !in it.config }
        }

        private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

        override fun close() = scene.close()
    }

    private companion object {
        /** With no language around the scene an item is its key. */
        const val COPY = "fieldMenuCopy"
    }
}
