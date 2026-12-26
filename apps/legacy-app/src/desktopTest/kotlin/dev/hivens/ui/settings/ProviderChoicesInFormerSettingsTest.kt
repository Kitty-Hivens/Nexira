package dev.hivens.ui.settings

import dev.hivens.accounts.AuthProviderRegistry
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.http.HttpClientProvider
import dev.hivens.launcher.LegacySettingsThroughService
import dev.hivens.launcher.SettingsService
import dev.hivens.scope.LevelScope
import dev.hivens.services.LevelServicesHost
import dev.hivens.services.SettingsStores
import dev.hivens.settings.files.SettingsDomainFiles
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.HostKeys
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.ui.launcherServices
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.testGraph
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.ui.widgets.modules.HostTakenContributions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** What a person chose of SmartyCraft in a launcher from before its module kept it, up to what a game is started with. */
class ProviderChoicesInFormerSettingsTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir = Files.createTempDirectory("provider-choices-")
    private val former = dir.resolve(SettingsService.FILE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    /** One start of the launcher over [dir], with every module it ships. */
    private fun <T> started(block: (LevelScope, AuthProvider, SettingsService) -> T): T {
        val service = SettingsService(json, former)
        val none = ModuleAppLevel.noJars()
        lateinit var level: LevelServicesHost
        lateinit var keys: HostKeys
        val taken = HostTakenContributions(CompiledModules, MutableStateFlow(none), scope) { id -> keys.services.viewOf(level, id) }
        keys = HostKeys(uiDataRegistry(), uiCommandRegistry(), launcherServices(CompiledModules, dir) { id -> taken.forModule(id, scope) })
        moduleKeys(keys, compiled = CompiledModules, jars = emptyList())
        val app: LevelScope = testGraph { graph ->
            single<ISettingsService> { service }
            single<HttpClientProvider> { HttpClientProvider { error("no network in this test") } }
            single<SettingsStores> { SettingsDomainFiles(dir.resolve(SettingsDomainFiles.DIRECTORY), LegacySettingsThroughService(former, service, json)) }
            single {
                level = keys.services.host(graph.app, Dispatchers.Unconfined)
                LevelScope.app(keys.sources, keys.appServices(level), Dispatchers.Unconfined, keys.commands, access = LauncherHostAccess)
            }
        }.get()
        try {
            val registry = assertNotNull(LauncherHostAccess.servicesOf(app)?.find(AuthProviderRegistry::class))
            return block(app, assertNotNull(registry["smartycraft"]), service)
        } finally {
            keys.close()
        }
    }

    @Test
    fun `an agent switched off before the update stays off, start after start, until it is switched on`() {
        // The two fields as 2.5.2 writes them, among what else it holds.
        former.writeText("""{"locale":"de","useNetworkAgent":false,"experimentalReuseSession":true}""")

        repeat(2) {
            started { _, smartyCraft, service ->
                assertTrue(smartyCraft.gameTerms().agents.isEmpty())
                assertTrue(smartyCraft.gameTerms().joinRefused, "and the person is told what that does")
                assertTrue(smartyCraft.reusesSession)
                // Another setting saved by the launcher itself leaves the two where they are.
                service.updateSettings { it.copy(closeAfterStart = !it.closeAfterStart) }
            }
        }

        val section = CompiledModules.flatMap { it.contributions }.filterIsInstance<SettingsSectionContribution>().single { section -> section.settings.any { it.key == "agent" } }
        started { app, smartyCraft, _ ->
            assertEquals("false", assertNotNull(app.find(section.values)).state.value["agent"])
            assertNotNull(app.findCommand(section.change)).run(SettingValue("agent", "true"))
            assertEquals(1, smartyCraft.gameTerms().agents.size, "at the next launch, with no restart")
        }
        started { _, smartyCraft, _ ->
            assertEquals(1, smartyCraft.gameTerms().agents.size)
            assertTrue(smartyCraft.reusesSession, "the other choice came along")
        }
        assertEquals("true", json.parseToJsonElement(former.readText()).jsonObject.getValue("useNetworkAgent").jsonPrimitive.content, "for an older build")
    }
}
