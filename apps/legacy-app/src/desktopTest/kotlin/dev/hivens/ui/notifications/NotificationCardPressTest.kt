package dev.hivens.ui.notifications

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.notices.NoticeBoard
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifAction
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.Severity
import dev.hivens.notices.nx.NotificationCard
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxThemed
import org.junit.jupiter.api.Tag
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/** A notice's button under a mouse that does not stand still, and the swipe over the same card. */
@Tag("integration")
class NotificationCardPressTest {

    private var pressed = 0
    private var dismissed = 0

    /** The card with one button, and [act] at the button's centre once the card is laid out. */
    private fun onButton(act: TestScene.(Offset) -> Unit) {
        val center = NoticeBoard()
        center.push("a", "A pack", null, Severity.Info, Kind.Sticky, "An update waits", actions = listOf(NotifAction("Open", NoticeCall("open"))))
        val scene = TestScene(500, 300, Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.width(400.dp)) { NotificationCard(center.groups.value.single(), Instant.now(), onDismiss = { dismissed++ }, run = { pressed++ }) }
            }
        }
        scene.use {
            var t = 0L
            repeat(10) { scene.render(t).close(); t += FRAME }
            val button = scene.semantics { owners -> owners.flatMap { it.rootSemanticsNode.all() }.filter { it.config.getOrNull(SemanticsActions.OnClick) != null }.maxBy { it.boundsInRoot.top }.boundsInRoot.center }
            scene.act(button)
            repeat(60) { scene.render(t).close(); t += FRAME }
        }
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    @Test
    fun `a button fires when the mouse moves a little between the press and the release`() {
        onButton { at ->
            sendPointerEvent(PointerEventType.Move, at)
            sendPointerEvent(PointerEventType.Press, at)
            sendPointerEvent(PointerEventType.Move, at + Offset(1f, 0f))
            sendPointerEvent(PointerEventType.Move, at + Offset(3f, 1f))
            sendPointerEvent(PointerEventType.Release, at + Offset(3f, 1f))
        }
        assertEquals(1, pressed)
    }

    @Test
    fun `a card dragged past its share is dismissed and its button does not fire, and one let go before it stays`() {
        fun drag(by: Int) = onButton { at ->
            sendPointerEvent(PointerEventType.Move, at)
            sendPointerEvent(PointerEventType.Press, at)
            for (x in 10..by step 10) sendPointerEvent(PointerEventType.Move, at + Offset(x.toFloat(), 0f))
            sendPointerEvent(PointerEventType.Release, at + Offset(by.toFloat(), 0f))
        }
        drag(60)
        assertEquals(0 to 0, pressed to dismissed)
        drag(300)
        assertEquals(0 to 1, pressed to dismissed)
    }

    private companion object {
        const val FRAME = 16_000_000L
    }
}
