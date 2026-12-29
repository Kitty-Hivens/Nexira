package dev.hivens.catalogue.kit

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.CandidateVerdict
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.InstallCandidate
import dev.hivens.catalogue.api.InstallChoiceView
import dev.hivens.catalogue.api.InstallOffer
import dev.hivens.catalogue.api.InstallSubject
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.catalogue.api.ProjectDetails
import dev.hivens.catalogue.api.ProjectPageView
import dev.hivens.catalogue.api.ProjectRef
import dev.hivens.catalogue.api.ProjectTarget
import dev.hivens.catalogue.api.ProjectTypes
import dev.hivens.i18n.I18nEngine
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.take
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.scope.CommandFactory
import dev.hivens.scope.CommandKey
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelScope
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceFactory
import dev.hivens.scope.SourceKey
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.services.NoServices
import dev.hivens.services.ScopeLevel
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.settle
import dev.hivens.ui.theme.NxThemed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Tag
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** An install that has to wait for the game of its pack says so before it is asked for. */
@Tag("integration")
@OptIn(HostApi::class)
class HeldUpInstallTest {
    private val sodium = ProjectRef("Test", "sodium")
    private val hint = "Can be installed once the game is closed"

    @Test
    fun `a project's page says that a mod waits for the game of its pack, and of no other`() {
        assertEquals(listOf(hint), notes(PackLaunch.Running, ProjectTypes.MOD))
        assertEquals(listOf(hint), notes(PackLaunch.Preparing, ProjectTypes.MOD))
        assertEquals(emptyList(), notes(PackLaunch.Running, ProjectTypes.RESOURCE_PACK))
        assertEquals(emptyList(), notes(PackLaunch.Failed, ProjectTypes.MOD))
        assertEquals(emptyList(), notes(PackLaunch.Running, ProjectTypes.MOD, played = "other"))
    }

    private fun notes(launch: PackLaunch, type: String, played: String = "pack"): List<String> = drawn(mapOf(played to launch)) {
        Column {
            InstallNotes(
                ProjectPageView(
                    target = ProjectTarget.Catalogue(sodium, "pack"),
                    visit = "visit",
                    loading = false,
                    project = ProjectDetails(source = "Test", id = "sodium", slug = "sodium", title = "Sodium", projectType = type),
                    install = InstallOffer.Install("Pack"),
                ),
            )
        }
    }

    @Test
    fun `the dialog that asks where says it of the pack that is played`() {
        val build = ProjectBuild(
            id = "1", name = "1", versionNumber = "1", versionType = "release", gameVersions = listOf("1.21.1"), loaders = listOf("fabric"), datePublished = "",
            content = setOf(BuildContent.Mod),
        )
        val subject = InstallSubject(sodium, "Sodium")
        val packs = listOf("played", "idle").map { InstallCandidate(it, it, "1.21.1", "fabric", CandidateVerdict.Fits) }
        val texts = drawn(mapOf("played" to PackLaunch.Running), InstallChoiceView(subject, packs, listing = listOf(build))) { InstallDialog(subject) {} }
        assertEquals(1, texts.count { it == hint }, "$texts")
        assertTrue("After the game" in texts, "$texts")
    }

    /** What is there to read once [content] is drawn while [launches] stand as they do. */
    private fun drawn(launches: Map<String, PackLaunch>, choice: InstallChoiceView? = null, content: @Composable () -> Unit): List<String> {
        val sources = SourceRegistry().apply {
            register(PackKeys.Launches, flowSource(MutableStateFlow(launches)))
            registerFactory(CatalogueKeys.InstallChoice) { flowSource(MutableStateFlow(choice)) }
            // What the pack kit draws the loaders of a new pack from.
            PackUiKitModule.contributions.filterIsInstance<KeyContribution>().forEach { it.declare(Taking(this)) }
        }
        val commands = CommandRegistry()
        val window = LevelScope.app(sources, NoServices, Dispatchers.Unconfined, commands).child(ScopeLevel.Window)
        val words = I18nEngine(null, "en").apply { take(CatalogueKitModule.ID, CatalogueKitModule.strings) }.current.value
        return TestScene(900, 700) {
            CompositionLocalProvider(
                LocalSourceRegistry provides sources, LocalCommandRegistry provides commands, LocalScope provides window, LocalTranslator provides words,
            ) {
                NxThemed(Themes.default, dark = true, content = content)
            }
        }.use { scene ->
            scene.settle(30)
            scene.semantics { owners -> owners.flatMap { it.unmergedRootSemanticsNode.all() }.flatMap { it.said() } }
        }
    }

    /** The sources a module declares, taken into [sources], and nothing else of it. */
    private class Taking(private val sources: SourceRegistry) : ModuleKeys {
        override fun <T> source(key: SourceKey<T>, sample: (() -> T)?, factory: SourceFactory<T>) = sources.registerFactory(key, factory)
        override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) = Unit
        override fun <T> owned(key: SourceKey<T>, sample: (() -> T)?) = Unit
        override fun owned(key: CommandKey<*>) = Unit
        override fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>) = Unit
        override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) = Unit
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    private fun SemanticsNode.said(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
}
