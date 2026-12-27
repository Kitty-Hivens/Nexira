package dev.hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalPlatformWindowInsets
import androidx.compose.ui.platform.PlatformInsets
import androidx.compose.ui.platform.PlatformWindowInsets
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import dev.hivens.ui.layers.DismissOnBack
import dev.hivens.ui.layers.Layer
import dev.hivens.ui.layers.LayerHost
import dev.hivens.ui.layers.WindowLayers
import androidx.compose.runtime.collectAsState
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.ui.theme.OnFill
import dev.hivens.ui.theme.Status
import dev.hivens.ui.theme.TestTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.Bitmap
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * The library's popups and dialogs as layers of one window: what draws above what,
 * what takes the pointer and the keyboard, and what Escape closes in which order.
 */
@Tag("integration")
class NxLayersTest {

    @Test
    fun `a menu opened from inside a modal dialog draws above it and takes input`() = run {
        var picked = 0
        LayersWindow {
            NxDialog(onDismissRequest = {}) {
                Box(Modifier.size(300.dp).background(DIALOG_INK)) {
                    Box(Modifier.align(Alignment.Center).size(20.dp)) {
                        NxContextMenu(expanded = true, onDismissRequest = {}) {
                            Box(Modifier.size(60.dp).background(MENU_INK).clickable { picked++ })
                        }
                    }
                }
            }
        }.use { window ->
            window.settle(frames = 40)
            val menu = window.inkBounds(MENU_INK)
            assertTrue(menu.count > 1000, "the menu is drawn over the dialog it was opened from, saw ${menu.count} pixels")
            window.click(menu.centre)
            assertEquals(1, picked, "and the press lands on the menu, not on the dialog under it")
        }
    }

    @Test
    fun `a press beside an overlay closes it, and one inside does not`() = run {
        var closed = 0
        LayersWindow(side = 1000) {
            NxOverlay(title = "Settings", onDismissRequest = { closed++ }, closeDescription = "Close") {
                Box(Modifier.fillMaxSize())
            }
        }.use { window ->
            window.settle(frames = 40)
            window.click(Offset(500f, 500f))
            assertEquals(0, closed, "the panel is under this press")
            window.click(Offset(10f, 500f))
            assertEquals(1, closed, "and the scrim under this one")
        }
    }

    /** Some themes bring the hues of the two answers close together, and in plain text the hue was all that told them apart. */
    @Test
    fun `an answer that cannot be undone is a filled button, and the way out beside it is plain text`() = run {
        var danger = Color.Unspecified
        var lead = Color.Unspecified
        var confirmed = 0
        var closed = 0
        LayersWindow(side = 600) {
            danger = NxColor.status(Status.Error)
            lead = NxColor.lead()
            DestructiveConfirmDialog("Delete the pack?", "Its worlds go with it.", "Delete", "Cancel", onConfirm = { confirmed++ }, onDismiss = { closed++ })
        }.use { window ->
            window.settle(frames = 40)
            val fill = window.inkBounds(danger)
            assertTrue(fill.count > 1500, "the action stands on a fill, saw ${fill.count} pixels")
            assertTrue(window.inkBounds(lead).count < 500, "and the way out does not")
            window.click(fill.centre)
            assertEquals(1 to 1, confirmed to closed)
        }
    }

    @Test
    fun `an overlay that takes the whole window has nothing beside it to press`() = run {
        var closed = 0
        LayersWindow {
            NxOverlay(title = "Settings", onDismissRequest = { closed++ }, closeDescription = "Close") {
                Box(Modifier.fillMaxSize())
            }
        }.use { window ->
            window.settle(frames = 40)
            window.click(Offset(3f, 200f))
            assertEquals(0, closed)
        }
    }

    // A phone on its side: the status bar along the top, the camera's cutout down the left.
    @OptIn(InternalComposeUiApi::class)
    @Test
    fun `an overlay that takes the whole window runs under the cutout and keeps its title clear of the bar`() = run {
        val phone = object : PlatformWindowInsets {
            override val systemBars = PlatformInsets(top = 48)
            override val displayCutout = PlatformInsets(left = 60)
        }
        LayersWindow {
            CompositionLocalProvider(LocalPlatformWindowInsets provides phone) {
                Box(Modifier.fillMaxSize().background(MENU_INK))
                NxOverlay(title = "Settings", onDismissRequest = {}, closeDescription = "Close") {
                    Box(Modifier.fillMaxSize())
                }
            }
        }.use { window ->
            window.settle(frames = 40)
            assertEquals(0, window.inkBounds(DIALOG_SCRIM.compositeOver(MENU_INK)).count, "no band of scrim along an edge")
            assertTrue(window.topOf("Settings") >= 48f, "the title is under the status bar")
        }
    }

    @Test
    fun `Escape closes the topmost popup, then the dialog, then what was open behind them`() = run {
        val closed = mutableListOf<String>()
        var dialogOpen by mutableStateOf(true)
        var menuOpen by mutableStateOf(true)
        LayersWindow {
            DismissOnBack { closed += "entry" }
            if (dialogOpen) {
                NxDialog(onDismissRequest = { closed += "dialog"; dialogOpen = false }) {
                    Box(Modifier.size(200.dp)) {
                        NxContextMenu(expanded = menuOpen, onDismissRequest = { closed += "menu"; menuOpen = false }) {
                            NxMenuItem(label = "Item") {}
                        }
                    }
                }
            }
        }.use { window ->
            window.settle(frames = 30)
            window.pressEscape()
            window.settle(frames = 20)
            assertEquals(listOf("menu"), closed)
            window.pressEscape()
            assertEquals(listOf("menu", "dialog"), closed)
            window.pressEscape()
            assertEquals(listOf("menu", "dialog", "entry"), closed)
        }
    }

    @Test
    fun `the select still walks its list from the keyboard and Escape closes it`() = run {
        var chosen: String? = null
        LayersWindow {
            Box(Modifier.size(220.dp, 40.dp)) {
                NxSelect(
                    options  = listOf("Alpha", "Beta", "Gamma"),
                    selected = "Alpha",
                    onSelect = { chosen = it },
                    label    = { it },
                    modifier = Modifier.size(220.dp, 40.dp),
                )
            }
        }.use { window ->
            window.settle()
            window.click(Offset(100f, 20f))
            window.settle(frames = 20)
            assertTrue(window.layers.dismiss.canDismiss, "the list is open")
            window.press(Key.DirectionDown)
            window.press(Key.DirectionDown)
            window.press(Key.Enter)
            window.settle(frames = 20)
            assertEquals("Gamma", chosen, "two steps down from the answer in force")

            window.click(Offset(100f, 20f))
            window.settle(frames = 20)
            assertTrue(window.layers.dismiss.canDismiss)
            window.pressEscape()
            window.settle(frames = 20)
            assertFalse(window.layers.dismiss.canDismiss, "Escape reached the list through the window's stack")
            assertEquals("Gamma", chosen)
        }
    }

    // The create-pack dialog's version list: it hangs off the field that filters it,
    // and the field has to keep the keyboard while the list is up.
    @Test
    fun `a choice list that yields to its field leaves it the keyboard and closes on Escape first`() = run {
        val field = FocusRequester()
        var fieldFocused = false
        var open by mutableStateOf(false)
        LayersWindow {
            Box {
                Field(Modifier.focusRequester(field).onFocusChanged { fieldFocused = it.isFocused })
                NxChoiceMenu(expanded = open, onDismissRequest = { open = false }, yieldsToField = true) {
                    NxChoiceItem(label = "1.21.1", selected = false) {}
                }
            }
        }.use { window ->
            window.settle()
            window.focus(field)
            window.settle()
            open = true
            window.settle(frames = 20)
            assertTrue(fieldFocused, "typing goes on into the field under the list")
            window.pressEscape()
            window.settle(frames = 20)
            assertFalse(open, "Escape closes the list first")
            assertTrue(fieldFocused, "and the field still has the keyboard")
        }
    }

    @Test
    fun `a context menu over a focused field takes the keyboard and gives it back`() = run {
        val field = FocusRequester()
        var fieldFocused = false
        var open by mutableStateOf(false)
        LayersWindow {
            Box {
                Field(Modifier.focusRequester(field).onFocusChanged { fieldFocused = it.isFocused })
                NxContextMenu(expanded = open, onDismissRequest = { open = false }) {
                    NxMenuItem(label = "Item") {}
                }
            }
        }.use { window ->
            window.settle()
            window.focus(field)
            window.settle()
            open = true
            window.settle(frames = 20)
            assertFalse(fieldFocused, "typing does not reach a field behind a menu")
            window.pressEscape()
            window.settle(frames = 20)
            assertTrue(fieldFocused)
        }
    }

    @Test
    fun `the select gives the keyboard back to its trigger after a pick`() = run {
        var triggerHasFocus = false
        LayersWindow {
            Box(Modifier.size(220.dp, 40.dp).onFocusChanged { triggerHasFocus = it.hasFocus }) {
                NxSelect(
                    options  = listOf("Alpha", "Beta"),
                    selected = "Alpha",
                    onSelect = {},
                    label    = { it },
                    modifier = Modifier.size(220.dp, 40.dp),
                )
            }
        }.use { window ->
            window.settle()
            window.click(Offset(100f, 20f))
            window.settle(frames = 20)
            assertFalse(triggerHasFocus, "the open list holds the keyboard")
            window.press(Key.DirectionDown)
            window.press(Key.Enter)
            window.settle(frames = 20)
            assertTrue(triggerHasFocus, "and hands it back to the field it hangs off")
        }
    }

    @Test
    fun `a field asked for from inside a dialog's content gets the keyboard as the dialog opens`() = run {
        var fieldFocused = false
        LayersWindow {
            NxDialog(onDismissRequest = {}) {
                val focus = remember { FocusRequester() }
                Field(Modifier.focusRequester(focus).onFocusChanged { fieldFocused = it.isFocused })
                LaunchedEffect(Unit) { focus.requestFocus() }
            }
        }.use { window ->
            window.settle(frames = 10)
            assertTrue(fieldFocused)
            assertTrue(window.layers.dismiss.fieldFocused, "with a text session open, the caret and the soft keyboard follow")
        }
    }

    @Test
    fun `a dialog outside any layer host still covers the window and blocks what is under it`() = run {
        var behind = 0
        val scene = TestScene(width = 400, height = 400, density = Density(1f)) {
            NxThemed(TestTheme, dark = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    Box(Modifier.size(80.dp).clickable { behind++ })
                    NxDialog(onDismissRequest = null) { Box(Modifier.size(100.dp).background(DIALOG_INK)) }
                }
            }
        }
        var time = 0L
        var frame: Bitmap? = null
        fun settle() = repeat(20) {
            time += 16_000_000L
            frame = Bitmap.makeFromImage(scene.render(time))
        }
        settle()
        scene.sendPointerEvent(PointerEventType.Press, Offset(40f, 40f), buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, Offset(40f, 40f), buttons = PointerButtons(), button = PointerButton.Primary)
        settle()
        val bmp = checkNotNull(frame)
        var ink = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (near(bmp.getColor(x, y), DIALOG_INK.argb())) ink++
        scene.close()
        assertTrue(ink > 5000, "the dialog is drawn at its size, centred in the window, saw $ink pixels")
        assertEquals(0, behind, "and the window under it is out of reach")
    }

    // A confirmation opened from a settings sheet that shows "comparing" until the
    // comparison it asked for answers.
    @Test
    fun `an alert dialog opened from inside a layer shows what its call site has now`() = run {
        var answer by mutableStateOf("comparing")
        var drawn: String? = null
        LayersWindow {
            Layer(visible = true) {
                Asking({ answer }) { drawn = it }
            }
        }.use { window ->
            window.settle(frames = 20)
            assertEquals("comparing", drawn)
            answer = "ready"
            window.settle(frames = 20)
            assertEquals("ready", drawn)
        }
    }

    // The pack settings sheet: sections in an AnimatedContent, the confirmation in one.
    @Test
    fun `an alert dialog opened from a side sheet section shows what its call site has now`() = run {
        var answer by mutableStateOf("comparing")
        var drawn: String? = null
        LayersWindow {
            NxSideSheet(onDismissRequest = {}) {
                AnimatedContent(targetState = 0, label = "section") { _ ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Asking({ answer }) { drawn = it }
                    }
                }
            }
        }.use { window ->
            window.settle(frames = 20)
            assertEquals("comparing", drawn)
            answer = "ready"
            window.settle(frames = 20)
            assertEquals("ready", drawn)
        }
    }

    // The reattach confirmation as it is written: its answer collected from a flow,
    // and the dialog drawn on a fill of its own.
    @Test
    fun `an alert dialog on a fill shows what a collected flow answers after it opened`() = run {
        val answers = MutableStateFlow("comparing")
        var drawn: String? = null
        LayersWindow {
            NxSideSheet(onDismissRequest = {}) {
                AnimatedContent(targetState = 0, label = "section") { _ ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        AskingOnFill(answers) { drawn = it }
                    }
                }
            }
        }.use { window ->
            window.settle(frames = 20)
            assertEquals("comparing", drawn)
            answers.value = "ready"
            window.settle(frames = 20)
            assertEquals("ready", drawn)
        }
    }

    // The same with the answer of a type the Compose compiler cannot call stable, as
    // the packs API's views are to it: it was this that the dialog never redrew.
    @Test
    fun `an alert dialog shows an unstable answer that arrives after it opened`() = run {
        val answers = MutableStateFlow<Answer>(Answer.Comparing)
        var drawn: Answer? = null
        LayersWindow {
            NxSideSheet(onDismissRequest = {}) {
                AnimatedContent(targetState = 0, label = "section") { _ ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        AskingUnstable(answers) { drawn = it }
                    }
                }
            }
        }.use { window ->
            window.settle(frames = 20)
            assertEquals(Answer.Comparing, drawn)
            answers.value = Answer.Ready(mutableListOf("mods/a.jar"))
            window.settle(frames = 20)
            assertTrue(drawn is Answer.Ready, "the dialog drew the answer, saw $drawn")
        }
    }

    // The frame the dialog's content is first composed in is among these: an answer that came in it was lost for good.
    @Test
    fun `an alert dialog shows an answer that comes as it opens`() {
        for (late in 0..3) {
            val answers = MutableStateFlow<Answer>(Answer.Comparing)
            var open by mutableStateOf(false)
            var drawn: Answer? = null
            LayersWindow {
                NxSideSheet(onDismissRequest = {}) {
                    BoxWithConstraints { if (open) AskingUnstable(answers) { drawn = it } }
                }
            }.use { window ->
                window.settle()
                open = true
                window.settle(late)
                answers.value = Answer.Ready(mutableListOf("mods/a.jar"))
                window.settle(frames = 20)
                assertTrue(drawn is Answer.Ready, "it came $late frames after the dialog was asked for, saw $drawn")
            }
        }
    }

    @Test
    fun `a tooltip never takes Escape`() = run {
        var closed = 0
        LayersWindow {
            DismissOnBack { closed++ }
            NxTooltip(
                tooltip   = { Box(Modifier.size(40.dp).background(MENU_INK)) },
                behaviour = NxTooltipBehaviour.Label.copy(delayMillis = 0),
            ) {
                Box(Modifier.size(60.dp).background(DIALOG_INK))
            }
        }.use { window ->
            window.settle()
            window.hover(Offset(30f, 30f))
            window.settle(frames = 20)
            assertTrue(window.inkBounds(MENU_INK).count > 100, "the tooltip is up")
            window.pressEscape()
            assertEquals(1, closed, "Escape went past the tooltip to what was open behind it")
        }
    }

    // A double click on a row that opens nothing (copy, open folder, a toggle): the
    // first click closes the menu, and the second landed on it while it faded out.
    @Test
    fun `a menu row pressed again while the menu fades out does nothing more`() = run {
        var picked = 0
        var open by mutableStateOf(true)
        LayersWindow {
            Box(Modifier.size(20.dp)) {
                NxContextMenu(expanded = open, onDismissRequest = { open = false }) {
                    Box(Modifier.size(60.dp).background(MENU_INK).clickable { picked++; open = false })
                }
            }
        }.use { window ->
            window.settle(frames = 30)
            val row = window.inkBounds(MENU_INK).centre
            window.click(row, frames = 1)
            assertFalse(open)
            window.click(row, frames = 1)
            window.settle(frames = 20)
            assertEquals(1, picked)
        }
    }

    // A keyboard user tabs to a control deep in the page and opens a dialog from it.
    // Closing the dialog has to put the keyboard back on that control, not on the
    // first control of the window.
    @Test
    fun `the keyboard goes back to the button a dialog was opened from`() = run {
        val opener = FocusRequester()
        var open by mutableStateOf(false)
        var openerFocused = false
        var firstFocused = false
        LayersWindow {
            Column(Modifier.focusGroup()) {
                NxButton(label = "First", onClick = {}, modifier = Modifier.onFocusChanged { firstFocused = it.hasFocus })
                Box(Modifier.focusGroup()) {
                    NxIconButton(
                        icon               = NxIcon.MoreVert,
                        contentDescription = "More",
                        onClick            = {},
                        modifier           = Modifier.onFocusChanged { openerFocused = it.hasFocus }.focusRequester(opener),
                    )
                }
            }
            if (open) NxDialog(onDismissRequest = { open = false }) { Box(Modifier.size(100.dp)) }
        }.use { window ->
            window.settle()
            window.focus(opener)
            window.settle()
            assertTrue(openerFocused)
            open = true
            window.settle(frames = 20)
            assertFalse(openerFocused, "the dialog took the keyboard")

            window.pressEscape()
            window.settle(frames = 20)
            assertFalse(open)
            assertTrue(openerFocused, "and gave it back to the button")
            assertFalse(firstFocused)
        }
    }

    @Test
    fun `a press outside closes a menu`() = run {
        var open by mutableStateOf(true)
        LayersWindow {
            Box(Modifier.size(20.dp)) {
                NxContextMenu(expanded = open, onDismissRequest = { open = false }) {
                    NxMenuItem(label = "Item") {}
                }
            }
        }.use { window ->
            window.settle(frames = 30)
            window.click(Offset(350f, 350f))
            assertFalse(open)
        }
    }

    @Test
    fun `a press outside a modal dialog with no dismiss request closes nothing and reaches nothing`() = run {
        var behind = 0
        LayersWindow {
            Box(Modifier.size(80.dp).clickable { behind++ })
            NxDialog(onDismissRequest = null) { Box(Modifier.size(100.dp).background(DIALOG_INK)) }
        }.use { window ->
            window.settle(frames = 30)
            window.click(Offset(40f, 40f))
            window.settle(frames = 10)
            assertEquals(0, behind, "the window under the dialog is out of reach")
            assertTrue(window.inkBounds(DIALOG_INK).count > 5000, "and the dialog is still up")
            window.pressEscape()
            assertTrue(window.layers.dismiss.handlesBack, "nor does back go behind it")
            assertTrue(window.inkBounds(DIALOG_INK).count > 5000)
        }
    }

    @Test
    fun `composition locals of the call site reach the content of every kind of layer`() = run {
        val callSite = compositionLocalOf { "the window" }
        var inMenu: String? = null
        var inDialog: String? = null
        var inTooltip: String? = null
        LayersWindow {
            CompositionLocalProvider(callSite provides "the screen") {
                Box(Modifier.size(20.dp)) {
                    NxContextMenu(expanded = true, onDismissRequest = {}) { inMenu = callSite.current }
                }
                NxDialog(onDismissRequest = {}) {
                    inDialog = callSite.current
                    // Inside the dialog, the only place the pointer reaches while it is up.
                    NxTooltip(
                        tooltip   = { inTooltip = callSite.current },
                        behaviour = NxTooltipBehaviour.Label.copy(delayMillis = 0),
                    ) { Box(Modifier.size(100.dp)) }
                }
            }
        }.use { window ->
            window.settle(frames = 20)
            window.hover(Offset(200f, 200f))
            window.settle(frames = 20)
            assertEquals("the screen", inMenu)
            assertEquals("the screen", inDialog)
            assertEquals("the screen", inTooltip)
        }
    }
}

/** A call site that reads [answer] in its own restart scope and shows it in an [NxAlertDialog]'s text. */
@Composable
private fun Asking(answer: () -> String, drawn: (String) -> Unit) {
    val now = answer()
    NxAlertDialog(
        onDismissRequest = {},
        confirmButton    = { NxButton("Confirm", onClick = {}) },
        title            = { NxText("Reattach") },
        text             = { drawn(now) },
    )
}

/** [Asking], with the answer collected from [answers] and the dialog on a fill, as the reattach confirmation is. */
@Composable
private fun AskingOnFill(answers: StateFlow<String>, drawn: (String) -> Unit) {
    val now by answers.collectAsState()
    val container = NxColor.depth(NxColor.floating)
    OnFill(container) {
        NxAlertDialog(
            onDismissRequest = {},
            confirmButton    = { NxButton("Confirm", onClick = {}) },
            title            = { NxText("Reattach") },
            text             = { drawn(now) },
            containerColor   = container,
        )
    }
}

/** An answer the Compose compiler cannot prove stable: it holds a mutable list. */
private sealed interface Answer {
    data object Comparing : Answer
    data class Ready(val removed: MutableList<String>) : Answer
}

/** [AskingOnFill] with an [Answer], captured by the text slot the way the reattach confirmation captured its state. */
@Composable
private fun AskingUnstable(answers: StateFlow<Answer>, drawn: (Answer) -> Unit) {
    val now by answers.collectAsState()
    val container = NxColor.depth(NxColor.floating)
    val answer = now
    OnFill(container) {
        NxAlertDialog(
            onDismissRequest = {},
            confirmButton    = { NxButton("Confirm", onClick = {}) },
            title            = { NxText("Reattach") },
            text             = { drawn(answer) },
            containerColor   = container,
        )
    }
}

@Composable
private fun Field(modifier: Modifier = Modifier) {
    BasicTextField(rememberTextFieldState(), modifier.size(120.dp, 30.dp))
}

private val DIALOG_INK = Color(0xFF3355FF)
private val MENU_INK = Color(0xFFFF2200)


/**
 * An off-screen window of 400 by 400 at density 1, with its layers at the root the
 * way the shell mounts them.
 *
 * A key goes the way the window sends it: the window's preview hook, whatever holds
 * the focus, the window's key hook, and an Escape nothing used becomes back. With no
 * Compose popup or dialog in the window, back goes to the stack alone, so it is asked
 * directly where the window's back input would ask it.
 */
@OptIn(ExperimentalComposeUiApi::class)
private class LayersWindow(side: Int = 400, content: @Composable () -> Unit) : AutoCloseable {
    val layers = WindowLayers()
    private val scene = TestScene(width = side, height = side, density = Density(1f)) {
        NxThemed(TestTheme, dark = true) {
            LayerHost(layers, Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
            }
        }
    }
    private var time = 0L
    private var last: Bitmap? = null

    fun settle(frames: Int = 6) {
        repeat(frames) {
            time += 16_000_000L
            last = Bitmap.makeFromImage(scene.render(time))
        }
    }

    fun hover(at: Offset) {
        scene.sendPointerEvent(PointerEventType.Enter, at)
        scene.sendPointerEvent(PointerEventType.Move, at)
        settle()
    }

    /** A press and release at [at], with [frames] frames drawn after each. */
    fun click(at: Offset, frames: Int = 6) {
        scene.sendPointerEvent(PointerEventType.Move, at)
        scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        settle(frames)
        scene.sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons(), button = PointerButton.Primary)
        settle(frames)
    }

    fun press(key: Key) {
        send(key, KeyEventType.KeyDown)
        send(key, KeyEventType.KeyUp)
    }

    fun pressEscape() = press(Key.Escape)

    /** Gives [requester] the focus, on the scene's thread. */
    fun focus(requester: FocusRequester) = scene.onSceneThread { requester.requestFocus() }

    private fun send(key: Key, type: KeyEventType) {
        val event = keyEvent(key, type)
        scene.onSceneThread {
            layers.dismiss.onPreviewKeyEvent(event)
            val used = scene.sendKeyEvent(event) || layers.dismiss.onKeyEvent(event)
            if (!used && key == Key.Escape && type == KeyEventType.KeyDown && layers.dismiss.handlesBack) {
                layers.dismiss.dismissTop()
            }
        }
        settle()
    }

    /** Where the text [label] begins, down from the window's top edge. */
    fun topOf(label: String): Float = scene.semantics { owners ->
        fun within(node: SemanticsNode): Sequence<SemanticsNode> = sequenceOf(node) + node.children.asSequence().flatMap { within(it) }
        owners.asSequence().flatMap { within(it.unmergedRootSemanticsNode) }
            .first { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == label } }
            .positionInRoot.y
    }

    /** Where [ink] is in the last frame: how many pixels, and the middle of them. */
    fun inkBounds(ink: Color): Ink {
        val bmp = last ?: return Ink(0, Offset.Zero)
        val want = ink.argb()
        var count = 0
        var sx = 0L
        var sy = 0L
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                if (near(bmp.getColor(x, y), want)) {
                    count++
                    sx += x
                    sy += y
                }
            }
        }
        return Ink(count, if (count == 0) Offset.Zero else Offset(sx.toFloat() / count, sy.toFloat() / count))
    }

    override fun close() = scene.close()
}

private class Ink(val count: Int, val centre: Offset)

private fun Color.argb(): Int =
    (0xFF shl 24) or ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

private fun near(a: Int, b: Int): Boolean {
    fun ch(v: Int, s: Int) = (v shr s) and 0xFF
    return abs(ch(a, 16) - ch(b, 16)) < 12 && abs(ch(a, 8) - ch(b, 8)) < 12 && abs(ch(a, 0) - ch(b, 0)) < 12
}

// A test has no window to deliver an AWT event through, and this factory is the one
// way to make a key event without one.
@OptIn(InternalComposeUiApi::class)
private fun keyEvent(key: Key, type: KeyEventType): KeyEvent = KeyEvent(key, type)
