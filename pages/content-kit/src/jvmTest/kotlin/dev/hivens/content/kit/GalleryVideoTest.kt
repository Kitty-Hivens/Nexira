package dev.hivens.content.kit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.hivens.media.api.MediaKeys
import dev.hivens.media.api.MediaWidgets
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalScope
import dev.hivens.scope.SourceRegistry
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A shot that is a video plays where it stands, one at a time. */
@OptIn(HostApi::class)
@Tag("integration")
class GalleryVideoTest {
    private val playing = ArrayList<String>()

    private val player = object : WidgetDescriptor {
        override val kind = MediaWidgets.Video
        override val displayName = "video"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) {
            val url = instance.props.getValue("url").jsonPrimitive.content
            DisposableEffect(url) {
                playing += url
                onDispose { playing -= url }
            }
        }
    }
    private val registry = object : WidgetRegistry {
        override fun all() = mapOf(player.kind to player)
        override fun get(kind: WidgetKind) = player.takeIf { it.kind == kind }
    }

    @Test
    fun `a press plays the shot in its cell, and another takes its place`() {
        val media = listOf("a", "b").map { GalleryMedia.Video(thumb = null, url = "https://example.invalid/$it.mp4") }
        TestScene(700, 300) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalWidgetRegistry provides registry) { ImageGallery(media, Modifier.fillMaxSize().padding(20.dp)) }
            }
        }.use { scene ->
            scene.settle(6)
            assertEquals(emptyList(), playing, "nothing is fetched before it is asked for")
            for ((x, name) in listOf(180f to "a", 520f to "b")) {
                scene.click(Offset(x, 90f))
                scene.settle(6)
                assertEquals(listOf("https://example.invalid/$name.mp4"), playing)
            }
        }
    }

    @Test
    fun `a page that is come back to has the player in the cell it was started in`() {
        val media = listOf("a", "b").map { GalleryMedia.Video(thumb = null, url = "https://example.invalid/$it.mp4") }
        var there by mutableStateOf(true)
        TestScene(700, 300) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalWidgetRegistry provides registry) {
                    val pages = rememberSaveableStateHolder()
                    if (there) pages.SaveableStateProvider("page") { ImageGallery(media, Modifier.fillMaxSize().padding(20.dp)) }
                }
            }
        }.use { scene ->
            scene.settle(6)
            scene.click(Offset(520f, 90f))
            scene.settle(6)
            there = false
            scene.settle(6)
            assertEquals(emptyList(), playing)
            there = true
            scene.settle(6)
            assertEquals(listOf("https://example.invalid/b.mp4"), playing)
        }
    }

    /** One page fades out while the next is there already, so its gallery goes after the other has come. */
    @Test
    fun `a gallery that goes takes its own videos and not those of the one that came`() {
        val window = LevelScope.app(SourceRegistry(), NoServices, Dispatchers.Unconfined, CommandRegistry()).child(ScopeLevel.Window)
        fun told() = window.find(MediaKeys.Playlist)?.state?.value?.map { it.url }
        fun page(name: String) = listOf(GalleryMedia.Video(thumb = null, url = "https://example.invalid/$name.mp4"))
        var old by mutableStateOf(true)
        var new by mutableStateOf(false)
        TestScene(700, 600) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalWidgetRegistry provides registry, LocalScope provides window) {
                    Column {
                        if (old) ImageGallery(page("old"))
                        if (new) ImageGallery(page("new"))
                    }
                }
            }
        }.use { scene ->
            scene.settle(6)
            assertEquals(listOf("https://example.invalid/old.mp4"), told())
            new = true
            scene.settle(6)
            assertEquals(listOf("https://example.invalid/new.mp4"), told())
            old = false
            scene.settle(6)
            assertEquals(listOf("https://example.invalid/new.mp4"), told())
            new = false
            scene.settle(6)
            assertNull(told())
        }
    }
}
