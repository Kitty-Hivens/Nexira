package dev.hivens.backgrounds

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import dev.hivens.background.api.BackgroundKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.background.api.WallpaperMedia
import dev.hivens.background.api.WallpaperScene
import dev.hivens.background.api.WallpaperTrouble
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.toolkit.compose.TestScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a composition is told of a wallpaper that is not drawn. */
@OptIn(HostApi::class)
@Tag("integration")
class WallpaperTroubleTest {
    private val file: Path = Files.createTempFile("wallpaper-trouble", ".mp4")
    private var plays by mutableStateOf(false)
    private var takes = true

    private val media = object : WallpaperMedia {
        override val id = "media"
        override val label = "media"
        override fun reads(file: Path) = takes

        @Composable
        override fun rememberPainter(scene: WallpaperScene): Painter? {
            if (plays) return ColorPainter(Color.Red)
            LaunchedEffect(Unit) { scene.failed() }
            return null
        }
    }

    @AfterTest
    fun cleanup() {
        val _ = Files.deleteIfExists(file)
    }

    private fun drawn(test: (told: () -> WallpaperTrouble?, frames: () -> Unit, wall: (Boolean) -> Unit) -> Unit) {
        val sources = SourceRegistry()
        val composition = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, CommandRegistry()).child(ScopeLevel.Window).child(ScopeLevel.Composition)
        val parts = WallpaperParts(null, MutableStateFlow(listOf(media)), MutableStateFlow(emptyList()))
        var there by mutableStateOf(true)
        TestScene(64, 64) {
            CompositionLocalProvider(LocalSourceRegistry provides sources, LocalScope provides composition) {
                if (there) WallpaperPicture(BackgroundSettings(enabled = true, imagePath = file.toString()), parts, seen = true, pointer = { Offset.Zero }, tell = {}, keepVolume = {})
            }
        }.use { scene ->
            var now = 0L
            test({ composition.find(BackgroundKeys.Trouble)?.state?.value }, { repeat(20) { scene.render(now).close(); now += 16_000_000L; Thread.sleep(3) } }, { there = it })
        }
    }

    @Test
    fun `a file that does not play is told of until it plays, and no longer than it is on the wall`() = drawn { told, frames, wall ->
        frames()
        assertEquals(WallpaperTrouble.Failed, told())
        plays = true
        frames()
        assertNull(told())
        plays = false
        frames()
        assertEquals(WallpaperTrouble.Failed, told())
        wall(false)
        frames()
        assertNull(told())
    }

    @Test
    fun `a file nothing reads is told of as that`() {
        takes = false
        drawn { told, frames, _ ->
            frames()
            assertEquals(WallpaperTrouble.Unknown, told())
        }
    }
}
