package dev.hivens.catalogue.pack.page

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.catalogue.api.GalleryItem
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackPageStatus
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Where things stand on the page once it is drawn. */
@Tag("integration")
class PackPageDrawnTest {
    private val build = ProjectBuild(id = "1", name = "1", versionNumber = "1", versionType = "release", gameVersions = emptyList(), loaders = emptyList(), datePublished = "")
    private val details = PackDetails(
        origin = "test", id = "pack", title = "Pack", tagline = "", versions = listOf(build),
        bodyMarkdown = (1..80).joinToString("\n\n") { "Paragraph $it" },
        gallery = List(24) { GalleryItem("https://example.invalid/$it.png", "https://example.invalid/$it.png", "Shot ${it + 1}") },
    )

    private fun page(tab: PackTab = PackTab.Description, installing: String? = null) = CataloguePackPage(
        packId = "pack", listed = null, detail = PackPageStatus.Loaded(details), tab = mutableStateOf(tab), tabs = PackTab.entries,
        gameVersionTags = emptyList(), installingVersion = installing, installError = null, onInstall = { _, _ -> }, onRetry = {},
    )

    private fun <T> drawn(content: @Composable () -> Unit, read: TestScene.() -> T): T = TestScene(700, HEIGHT) {
        NxThemed(Themes.default, dark = true) {
            CompositionLocalProvider(LocalSourceRegistry provides SourceRegistry(), LocalCommandRegistry provides CommandRegistry(), content = content)
        }
    }.use { scene ->
        scene.settle(20, sleepMs = 5)
        scene.read()
    }

    @Test
    fun `the install keeps its place while its words change`() {
        val (offered, under) = listOf(null, build.id).map { installing ->
            drawn({ CataloguePackPageHeader(page(installing = installing)) }) {
                semantics { owners -> owners.flatMap { it.rootSemanticsNode.all() }.single { SemanticsActions.OnClick in it.config && it.says("nstall") }.boundsInRoot }
            }
        }
        assertEquals(offered, under)
    }

    @Test
    fun `a description and a gallery scroll clear of what floats over the foot of the window`() {
        for ((tab, last) in listOf(PackTab.Description to "Paragraph 80", PackTab.Gallery to "Shot 24")) {
            val foot = drawn({ CataloguePackPageBody(page(tab), Modifier.fillMaxSize()) }) {
                // The description is parsed on another thread and has no list until then.
                var scrolled = 0
                for (attempt in 1..200) {
                    val there = semantics { owners ->
                        owners.flatMap { it.unmergedRootSemanticsNode.all() }.mapNotNull { it.config.getOrNull(SemanticsActions.ScrollBy)?.action }.firstOrNull()?.invoke(0f, 5_000f) == true
                    }
                    settle(20, sleepMs = if (there) 0 else 5)
                    if (there && ++scrolled == 10) break
                }
                semantics { owners -> owners.flatMap { it.unmergedRootSemanticsNode.all() }.single { it.says(last) }.boundsInRoot.bottom }
            }
            assertTrue(foot > 0f && foot <= HEIGHT - FloatingRoom.value, "$last ends at $foot")
        }
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    private fun SemanticsNode.says(words: String): Boolean = config.getOrNull(SemanticsProperties.Text).orEmpty().any { words in it.text }

    private companion object {
        const val HEIGHT = 500
    }
}
