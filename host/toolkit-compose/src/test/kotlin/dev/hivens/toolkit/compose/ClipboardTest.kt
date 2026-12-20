package dev.hivens.toolkit.compose

import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuRepresentation
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import dev.hivens.clipboard.api.Clipboard
import dev.hivens.platform.api.PlatformEvent
import dev.hivens.platform.api.PointerButton
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The clipboard as Compose reads it. A text field's context menu asks synchronously whether there is anything to
 * paste, and Compose's own default for that question throws, so a right press on a field took the interface down.
 */
@Tag("integration")
class ClipboardTest {

    private class Held(var value: String? = null) : Clipboard {
        override fun text(): String? = value
        override fun put(text: String) {
            value = text
        }
        override fun hasText(): Boolean = value != null
    }

    /** Draws [content] with [held] as the assembly's clipboard, feeds it [events] between frames, and closes it. */
    private fun run(held: Held?, vararg events: PlatformEvent, content: @Composable () -> Unit) {
        val root = ComposeToolkit(FakePlatform(), null, held).open(FakeWindow(200, 200), RasterTarget(200, 200), ComposeUi(content))
        var frame = 0L
        fun settle() = repeat(4) { root.draw(frame++ * 16_000_000L) }
        settle()
        events.forEach { root.deliver(it); settle() }
        root.close()
    }

    private fun rightPress(x: Float, y: Float) = arrayOf(
        PlatformEvent.PointerMoved(FakeWindow.HANDLE, x, y),
        PlatformEvent.PointerButtonChanged(FakeWindow.HANDLE, PointerButton.Secondary, down = true, x, y),
        PlatformEvent.PointerButtonChanged(FakeWindow.HANDLE, PointerButton.Secondary, down = false, x, y),
    )

    /** What a field's menu offers once it opens, as the representation is handed it. */
    private fun menuOf(held: Held?): List<ContextMenuItem> {
        var offered: List<ContextMenuItem>? = null
        val capture = object : ContextMenuRepresentation {
            @Composable
            override fun Representation(state: ContextMenuState, items: () -> List<ContextMenuItem>) {
                if (state.status is ContextMenuState.Status.Open) offered = items()
            }
        }
        run(held, *rightPress(20f, 10f)) {
            CompositionLocalProvider(LocalContextMenuRepresentation provides capture) {
                BasicTextField(rememberTextFieldState("words"), Modifier.size(120.dp, 40.dp))
            }
        }
        return assertNotNull(offered, "a right press on the field opened no menu")
    }

    @Test
    fun `a right press on a field offers to paste what the clipboard holds`() {
        val paste = menuOf(Held("copied")).single { it.label == "Paste" }
        assertTrue(paste.enabled)
    }

    @Test
    fun `with nothing copied the field's menu offers no paste`() {
        assertFalse(menuOf(Held()).single { it.label == "Paste" }.enabled)
    }

    @Test
    fun `an assembly with no clipboard opens the field's menu and offers no paste`() {
        assertFalse(menuOf(null).single { it.label == "Paste" }.enabled)
    }

    @Test
    fun `a popup's tree is given the same clipboard as the window's`() {
        var window: androidx.compose.ui.platform.Clipboard? = null
        var popup: androidx.compose.ui.platform.Clipboard? = null
        run(Held("copied")) {
            window = LocalClipboard.current
            Popup { popup = LocalClipboard.current }
        }
        assertSame(assertNotNull(window), assertNotNull(popup))
    }
}
