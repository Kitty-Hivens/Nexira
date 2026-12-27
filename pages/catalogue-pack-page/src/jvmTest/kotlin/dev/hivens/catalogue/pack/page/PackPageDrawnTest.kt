package dev.hivens.catalogue.pack.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.catalogue.api.PackDetails
import dev.hivens.catalogue.api.PackPageStatus
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where things stand on the page once it is drawn. */
@Tag("integration")
class PackPageDrawnTest {
    private val build = ProjectBuild(id = "1", name = "1", versionNumber = "1", versionType = "release", gameVersions = emptyList(), loaders = emptyList(), datePublished = "")
    private val details = PackDetails(
        origin = "test", id = "pack", title = "Pack", tagline = "", versions = listOf(build),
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

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    private fun SemanticsNode.says(words: String): Boolean = config.getOrNull(SemanticsProperties.Text).orEmpty().any { words in it.text }

    private companion object {
        const val HEIGHT = 500
    }
}
