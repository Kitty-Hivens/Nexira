package dev.hivens.background.page

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.IdleWallpaperIntake
import dev.hivens.background.api.WallpaperIntake
import dev.hivens.background.api.WallpaperTrouble
import dev.hivens.filepicker.api.FilePickerKeys
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.PublishSource
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

/** A wallpaper that is not drawn is explained where its file is chosen. */
@OptIn(HostApi::class)
@Tag("integration")
class WallpaperTroubleTextTest {

    @Test
    fun `the picker has the reason under the file while there is one, and no word more while there is none`() {
        WallpaperTrouble.entries.forEach { assertEquals(listOf(wordsOf(it)), textsOf(it).filter { text -> "Trouble" in text }) }
        assertEquals(emptyList(), textsOf(null).filter { "Trouble" in it })
    }

    /** What the picker shows with [trouble] published over it. The words are their keys, since nothing here answers for them. */
    private fun textsOf(trouble: WallpaperTrouble?): List<String> {
        val sources = SourceRegistry().apply {
            register(BackgroundKeys.Settings, flowSource(MutableStateFlow(BackgroundSettings(enabled = true, imagePath = "/films/sea.mp4"))))
            register(BackgroundKeys.Wallpaper, flowSource(MutableStateFlow<WallpaperIntake>(IdleWallpaperIntake)))
        }
        val commands = CommandRegistry().apply {
            register(BackgroundKeys.Update, command { })
            registerFactory(FilePickerKeys.Pick) { command { } }
        }
        val level = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window).child(ScopeLevel.Composition)
        val scene = TestScene(400, 300) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, LocalScope provides level) {
                    PublishSource(BackgroundKeys.Trouble, trouble)
                    BgImagePickerWidget()
                }
            }
        }
        return scene.use {
            val _ = it.settle(6)
            it.semantics { owners -> owners.flatMap { owner -> owner.unmergedRootSemanticsNode.all() }.flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } } }
        }
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }
}
