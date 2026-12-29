package dev.hivens.markup.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoEmbed
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.FRAME_NANOS
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.api.rememberProps
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

/** A video in a description plays in its place, however the author put it there, and its picture leads to its page without a player. */
@Tag("integration")
class DescriptionVideoTest {
    private val played = ArrayList<VideoEmbed>()
    private val left = ArrayList<String>()

    private val player = object : WidgetDescriptor {
        override val kind = MediaWidgets.Video
        override val displayName = "Video"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            val embed = instance.rememberProps<VideoEmbed>()
            if (embed !in played) played += embed
            Box(Modifier.fillMaxSize())
        }
    }

    private fun registry(player: WidgetDescriptor?) = object : WidgetRegistry {
        override fun all() = listOfNotNull(player).associateBy { it.kind }
        override fun get(kind: WidgetKind) = player?.takeIf { it.kind == kind }
    }

    /** Presses the middle of what [markdown] is drawn as. */
    private fun press(markdown: String, player: WidgetDescriptor? = this.player) {
        val scene = TestScene(640, 420, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalWidgetRegistry provides registry(player)) {
                    HtmlBody(markdownToHtml(markdown), Modifier.fillMaxWidth(), onLink = { left += it })
                }
            }
        }
        scene.use {
            var now = 0L
            fun frames() = repeat(6) { _ ->
                it.render(now).close()
                now += FRAME_NANOS
            }
            // The description is parsed behind the drawing, so the press is made until there is something under it.
            val deadline = System.nanoTime() + 10_000_000_000L
            while (played.isEmpty() && left.isEmpty() && System.nanoTime() < deadline) {
                frames()
                it.click(Offset(320f, 180f))
                frames()
                Thread.sleep(10)
            }
        }
    }

    @Test
    fun `a frame plays where it stands`() {
        press("""<iframe width="560" height="315" src="https://www.youtube.com/embed/xew0s2TwZ84"></iframe>""")
        assertEquals("https://www.youtube.com/watch?v=xew0s2TwZ84", played.single().url)
        assertEquals(emptyList(), left)
    }

    @Test
    fun `a still linked to its video is one as well`() {
        press("[![Video review](https://img.youtube.com/vi/bb8G9X5Q_4I/hqdefault.jpg)](https://www.youtube.com/watch?v=bb8G9X5Q_4I)")
        assertEquals("https://www.youtube.com/watch?v=bb8G9X5Q_4I", played.single().url)
        assertEquals(emptyList(), left)
    }

    @Test
    fun `without a player the press leads to the page of the video`() {
        press("""<iframe src="https://www.youtube.com/embed/xew0s2TwZ84"></iframe>""", player = null)
        assertEquals(listOf("https://www.youtube.com/watch?v=xew0s2TwZ84"), left)
    }
}
