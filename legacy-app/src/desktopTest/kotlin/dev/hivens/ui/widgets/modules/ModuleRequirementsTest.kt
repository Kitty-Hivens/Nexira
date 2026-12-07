package dev.hivens.ui.widgets.modules

import dev.hivens.ui.layers.UiLayersApi
import dev.hivens.widget.model.StandardDocument
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.catalogue.api.CatalogueApi
import dev.hivens.i18n.api.I18nApi
import dev.hivens.launch.api.LaunchApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.nx.MotionNxModule
import dev.hivens.packs.api.PacksApi
import dev.hivens.themes.api.ThemesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleList
import dev.hivens.widget.api.WidgetStates
import dev.hivens.module.ApiVersion
import java.lang.classfile.ClassFile
import java.lang.classfile.constantpool.Utf8Entry
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.readBytes
import kotlin.test.Test
import dev.hivens.system.api.SystemApi
import dev.hivens.system.info.SystemInfoModule
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import dev.hivens.ui.screens.LauncherScreensModule

/**
 * What the modules compiled into the build say of each other is what their classes do: every API of
 * another module a module's code names is one it requires or uses, and it declares no other. All of them
 * run, and what one requires comes in with it.
 */
class ModuleRequirementsTest {

    private val packagesOf: Map<String, Set<String>> = offeredApiPackages().filterValues { it.isNotEmpty() }

    @Test
    fun `every module compiled in runs, with no circle and nothing missing`() {
        val graph = moduleGraph()
        assertEquals(emptyMap(), graph.waiting)
        assertEquals(CompiledModules.map { it.id }.toSet() + HOST_ID, graph.order.toSet(), "every module, and the host, which offers its APIs")
    }

    // A module the launcher carries in its own classes, its own screens say, is read off classes that are the whole
    // host's, which name every API there is: the host is not a module, and what its module names is the host's.
    @Test
    fun `a module declares the APIs its classes name, and no other`() {
        val wrong = CompiledModules.filter { it.javaClass.protectionDomain.codeSource != HOST }.mapNotNull { module ->
            val named = apisNamedBy(module) - module.provides.keys
            val declared = (module.requires.keys + module.uses.keys).filter { packagesOf[it] != null }.toSet()
            if (named == declared) null else "${module.id} names ${(named - declared)} undeclared and declares ${(declared - named)} for nothing"
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun `a module does not both require and use one thing, and names only what is offered`() {
        CompiledModules.forEach { module ->
            assertEquals(emptySet(), module.requires.keys intersect module.uses.keys, module.id)
            assertEquals(emptySet(), (module.requires.keys + module.uses.keys) - offeredApis().keys - HostApiOffers.keys, module.id)
        }
    }

    @Test
    fun `what a named module requires is brought in with it, and what it uses is not`() {
        assertEquals(setOf("nexira.source.mirror", CatalogueApi.ID), broughtIn(setOf("nexira.source.mirror"), CompiledModules))
        assertEquals(
            setOf(PacksApi.ID, LaunchApi.ID), broughtIn(setOf(PacksApi.ID), CompiledModules),
            "the packs require the launch and use the catalogue, so only the first comes with them",
        )
        assertEquals(setOf(ThemesApi.ID), broughtIn(setOf(ThemesApi.ID), CompiledModules))
        assertEquals(emptySet(), broughtIn(emptySet(), CompiledModules), "a document that names nothing brings in nothing")
        assertEquals(setOf("someone.else"), broughtIn(setOf("someone.else"), CompiledModules), "a name nothing carries stays as it is")
    }

    @Test
    fun `a module is required by its id where it states a version`() {
        val brought = broughtIn(setOf("nexira.look.motion.nx.controls"), CompiledModules)
        assertEquals(setOf("nexira.look.motion.nx.controls", MotionNxModule.ID, LookApi.ID), brought)
    }

    @Test
    fun `what the jars require is brought in, by the API or the id they ask for it by, and what no module here offers is left to the jars`() {
        val brought = broughtIn(setOf(I18nApi.ID), CompiledModules, jarsRequire = setOf(AccountsApi.ID, "wobble"))
        assertEquals(setOf(I18nApi.ID, AccountsApi.ID), brought)
    }

    // A document that names no module gets none: the widgets compiled into the launcher force nothing on it, so an
    // interface made of other modules draws none of the launcher's pages.
    @Test
    fun `a document that names no module brings none in`() {
        assertEquals(emptySet(), broughtIn(emptySet(), CompiledModules))
    }

    @Test
    fun `the standard document names the launcher's screens`() {
        assertTrue(LauncherScreensModule.ID in StandardDocument.load().modules)
    }

    @Test
    fun `the standard document names what its modules require, but for what comes in by itself`() {
        val named = StandardDocument.load().modules.toSet()
        // The motion provider is opened by the look manager, the layers are a library nine of the named
        // modules call, and the launch is what starts a pack's game: none of the three is a thing a person
        // places, so none belongs in a document, and the requirement is what brings it.
        assertEquals(
            setOf(MotionNxModule.ID, LaunchApi.ID, UiLayersApi.ID),
            broughtIn(named, CompiledModules) - named,
        )
    }

    @Test
    fun `a module of an API it publishes and a version it states is offered by both`() {
        val module = object : CompiledModule {
            override val id = "test.base"
            override val name = id
            override val version = ApiVersion(1, 3)
            override val provides = mapOf("test.base.api" to ApiVersion(2, 0))
            override val contributions: List<ModuleContribution> = emptyList()
        }
        assertEquals(mapOf("test.base" to ApiVersion(1, 3), "test.base.api" to ApiVersion(2, 0)), offeredApis(listOf(module)) - KernelApis.keys - HostDomainApis.map { it.id }.toSet())
        assertEquals(emptySet(), offeredApiPackages(listOf(module)).getValue("test.base"), "a module offered by its id shares no classes for it")
    }

    @Test
    fun `a jar may require the kernel's module list, whose classes it sees already, and the host offers it`() {
        assertEquals(ModuleList.VERSION, offeredApis(emptyList())[ModuleList.API])
        assertEquals(emptySet(), offeredApiPackages(emptyList()).getValue(ModuleList.API))
        assertEquals(HOST_ID, moduleGraph(emptyList()).providerOf(ModuleList.API))
        assertEquals(ModuleList.VERSION, moduleGraph(emptyList()).versionOf(ModuleList.API))
        assertEquals(listOf(ModuleList::class), HostApiOffers[ModuleList.API])
    }

    @Test
    fun `a jar may require the kernel's document, whose classes it sees already, and the host offers it`() {
        assertEquals(InterfaceDocument.VERSION, offeredApis(emptyList())[InterfaceDocument.API])
        assertEquals(emptySet(), offeredApiPackages(emptyList()).getValue(InterfaceDocument.API))
        assertEquals(HOST_ID, moduleGraph(emptyList()).providerOf(InterfaceDocument.API), "the host answers it in the graph")
        assertEquals(InterfaceDocument.VERSION, moduleGraph(emptyList()).versionOf(InterfaceDocument.API))
        assertEquals(listOf(InterfaceDocument::class, WidgetStates::class), HostApiOffers[InterfaceDocument.API], "and hands the document and its widgets' state to the modules depending on it")
    }

    /** The APIs whose packages the classes [module] is built of name, its own contract's classes left out. */
    private fun apisNamedBy(module: CompiledModule): Set<String> {
        val root = Paths.get(module.javaClass.protectionDomain.codeSource.location.toURI())
        val names = if (root.isDirectory()) namesIn(root) else FileSystems.newFileSystem(root).use { namesIn(it.getPath("/")) }
        assertTrue(names.isNotEmpty(), "${module.id} has no classes at $root")
        return packagesOf.filterValues { packages -> packages.any { pkg -> names.any { it.startsWith(pkg.replace('.', '/') + "/") } } }.keys
    }

    /** Every class any class file under [root] names, in its descriptors as well. */
    private fun namesIn(root: Path): Set<String> = Files.walk(root).use { paths -> paths.filter { it.extension == "class" }.toList() }
        .flatMap { file ->
            ClassFile.of().parse(file.readBytes()).constantPool().filterIsInstance<Utf8Entry>()
                .flatMap { entry -> NAME.findAll(entry.stringValue()).map { it.value }.toList() }
        }
        .toSet()

    private companion object {
        val NAME = Regex("""dev/hivens(/[A-Za-z0-9_$]+)+""")

        /** Where the host's own classes come from, read off a module that is one of them. */
        val HOST = LauncherScreensModule::class.java.protectionDomain.codeSource
    }

    @Test
    fun `a domain API the host answers is offered by the host, with the package a jar naming it is shown`() {
        val system = HostDomainApis.single { it.id == SystemApi.ID }
        assertEquals(SystemApi.VERSION, offeredApis(emptyList())[SystemApi.ID])
        assertEquals(setOf(system.packageName), offeredApiPackages(emptyList())[SystemApi.ID])
        assertEquals(setOf(SystemInfoModule.ID), broughtIn(setOf(SystemInfoModule.ID), CompiledModules), "a module requiring it needs nothing but the host")
    }
}
