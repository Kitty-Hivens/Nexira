package dev.hivens.catalogue.pack.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import dev.hivens.catalogue.api.GalleryItem
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackPageStatus
import dev.hivens.media.api.MediaWidgets
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a tab of the page had on it is there again after another tab. */
@Tag("integration")
class PackPanesTest {
    private var players = 0

    private val player = object : WidgetDescriptor {
        override val kind = MediaWidgets.Video
        override val displayName = "video"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) = DisposableEffect(Unit) {
            players++
            onDispose { players-- }
        }
    }
    private val registry = object : WidgetRegistry {
        override fun all() = mapOf(player.kind to player)
        override fun get(kind: WidgetKind) = player.takeIf { it.kind == kind }
    }

    @Test
    fun `a video of the gallery is in its cell again after another tab`() {
        val video = "https://example.invalid/a.mp4"
        val details = PackDetails(origin = "test", id = "pack", title = "Pack", tagline = "", gallery = listOf(GalleryItem(video, video)))
        val tab = mutableStateOf(PackTab.Gallery)
        val page = CataloguePackPage(
            packId = "pack", listed = null, detail = PackPageStatus.Loaded(details), tab = tab, tabs = listOf(PackTab.Description, PackTab.Gallery),
            gameVersionTags = emptyList(), installingVersion = null, installError = null, onInstall = { _, _ -> }, onRetry = {},
        )
        TestScene(700, 400) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalWidgetRegistry provides registry, LocalSourceRegistry provides SourceRegistry(), LocalCommandRegistry provides CommandRegistry()) {
                    CataloguePackPageBody(page, Modifier.fillMaxSize())
                }
            }
        }.use { scene ->
            scene.settle(6)
            scene.click(Offset(180f, 90f))
            scene.settle(6)
            assertEquals(1, players)
            tab.value = PackTab.Description
            scene.settle(6)
            assertEquals(0, players)
            tab.value = PackTab.Gallery
            scene.settle(6)
            assertEquals(1, players)
        }
    }
}
