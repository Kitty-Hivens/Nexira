package dev.hivens.mottie

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import dev.hivens.catalogue.api.BrowseView
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.CatalogueTags
import dev.hivens.catalogue.api.CategoryTag
import dev.hivens.catalogue.api.GameVersionTag
import dev.hivens.catalogue.api.LoaderTag
import dev.hivens.catalogue.api.ProjectHit
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.catalogue.api.SourceView
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/** The catalogue as a whole page over one that is made up, watched from one frame to the next. */
@Tag("integration")
@OptIn(HostApi::class)
class PageTest {
    private val catalogue = object : CompiledModule {
        override val id = "made.up.catalogue"
        override val name = id
        override val contributions: List<ModuleContribution> = listOf(
            object : KeyContribution {
                override val id = "made.up.keys"
                override val label = id
                override fun declare(keys: ModuleKeys) {
                    val view = BrowseView(sources = listOf("Mirror", "Modrinth").map { SourceView(it, it, it, packType = "modpack") })
                    val packs = List(9) { ProjectHit("$it", title = "Pack $it", description = "What it is about", author = "Somebody", downloads = 1_200) }
                    val tags = CatalogueTags(listOf(GameVersionTag("1.20.1", GameVersionTag.RELEASE)), listOf(CategoryTag("magic", "modpack", "categories")), listOf(LoaderTag("fabric", listOf("modpack"))))
                    keys.source(CatalogueKeys.Browse, sample = { view }) { flowSource(MutableStateFlow(view)) }
                    keys.source(CatalogueKeys.Tags, sample = { tags }) { flowSource(MutableStateFlow<CatalogueTags?>(tags)) }
                    keys.source(CatalogueKeys.Results, sample = { SearchResults() }) { flowSource(MutableStateFlow(SearchResults(status = SearchStatus.Loaded, projects = packs, endReached = true))) }
                }
            },
        )
    }
    private val modules = BroughtUp(listOf(catalogue), Files.createTempDirectory("mottie"))

    private lateinit var light: MutableState<Boolean>
    private val typing = Typing()
    private val scene = onComposeThread { ImageComposeScene(1400, 900, density = Density(1f)) {
        modules.Provide { MottieTheme(startLight = false) {
            light = LocalLight.current
            CompositionLocalProvider(LocalTyping provides typing) {
                Box(Modifier.fillMaxSize().letsGoOfTyping()) { Row { Rail("browse", leaving = false, onLeave = null) {}; BrowseScreen(Modifier.fillMaxSize()) } }
            }
        } }
    } }
    private var time = 0L

    private fun frame(): Image { time += 16_000_000L; return onComposeThread { scene.render(time) } }
    private fun settle(): Image { repeat(90) { frame() }; return frame() }

    @AfterTest
    fun close() {
        onComposeThread { scene.close() }
        modules.close()
    }

    @Test
    fun `the whole page changes its scheme in one frame`() {
        settle()
        light.value = true
        val first = frame().also { save("scheme-first", it) }
        val last = settle().also { save("scheme-last", it) }
        val a = Bitmap.makeFromImage(first); val b = Bitmap.makeFromImage(last)
        var behind = 0
        for (y in 0 until a.height step 2) for (x in 0 until a.width step 2) {
            val p = a.getColor(x, y); val q = b.getColor(x, y)
            if (listOf(16, 8, 0).any { abs((p shr it and 255) - (q shr it and 255)) > 8 }) behind++
        }
        assertEquals(0, behind, "points still on their way to the new scheme")
    }

    @Test
    fun `a press beside a field lets go of it`() {
        settle()
        fun press(x: Float, y: Float) {
            onComposeThread {
                scene.sendPointerEvent(PointerEventType.Move, Offset(x, y))
                scene.sendPointerEvent(PointerEventType.Press, Offset(x, y), button = PointerButton.Primary)
                scene.sendPointerEvent(PointerEventType.Release, Offset(x, y), button = PointerButton.Primary)
            }
            repeat(5) { frame() }
        }
        press(700f, 110f)
        assertTrue(typing.into != null, "the search took no focus")
        press(700f, 110f)
        assertTrue(typing.into != null, "a press on the field itself let go of it")
        press(900f, 860f)
        assertEquals(null, typing.into)
    }

    private fun save(name: String, image: Image) =
        File("build/render").apply { mkdirs() }.resolve("$name.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
}
