package dev.hivens.browse.page

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.catalogue.api.BrowseSort
import dev.hivens.catalogue.api.ProjectHit
import dev.hivens.catalogue.api.ProjectKind
import dev.hivens.catalogue.api.SearchQuestion
import dev.hivens.catalogue.api.SearchResults
import dev.hivens.catalogue.api.SearchStatus
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the button of a result offers while the game of the pack it installs into runs. */
@Tag("integration")
@OptIn(HostApi::class)
class HeldUpCardTest {

    @Test
    fun `a mod is offered for after the game, a resource pack at once, and a mod again once the game is over`() {
        val launches = MutableStateFlow<Map<String, PackLaunch>>(mapOf("pack" to PackLaunch.Running))
        assertEquals("After the game", offered(ProjectKind.Mod, launches))
        assertEquals("Install", offered(ProjectKind.ResourcePack, launches))
        launches.value = emptyMap()
        assertEquals("Install", offered(ProjectKind.Mod, launches))
    }

    private fun offered(kind: ProjectKind, launches: MutableStateFlow<Map<String, PackLaunch>>): String {
        val results = SearchResults(
            question = SearchQuestion(kind, "", kind.projectType, "", BrowseSort.entries.first(), emptySet(), "pack", hiding = false),
            projectSource = "Test",
            status = SearchStatus.Loaded,
            projects = listOf(ProjectHit(projectId = "a", title = "A", description = "", author = "", downloads = 0, follows = 0)),
            endReached = true,
        )
        val sources = SourceRegistry().apply { register(PackKeys.Launches, flowSource(launches)) }
        return TestScene(900, 300) {
            CompositionLocalProvider(LocalSourceRegistry provides sources, LocalCommandRegistry provides CommandRegistry(), LocalTranslator provides translator("en")) {
                NxThemed(Themes.default, dark = true) { ProjectResults(results, kind, onOpenProject = {}, onOpenPack = {}) }
            }
        }.use { scene ->
            scene.settle(20)
            // Merged, where the words the button only keeps room for are not said.
            scene.semantics { owners -> owners.flatMap { it.rootSemanticsNode.all() }.flatMap { it.said() } }.single { it == "Install" || it == "After the game" }
        }
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    private fun SemanticsNode.said(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
}
