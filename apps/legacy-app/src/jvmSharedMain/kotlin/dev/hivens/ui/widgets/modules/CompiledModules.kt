package dev.hivens.ui.widgets.modules

import dev.hivens.launcher.di.HOST_ID as LAUNCHER_HOST_ID
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleList
import dev.hivens.system.api.SystemApi
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.widget.api.KernelContributions
import dev.hivens.window.input.api.WindowInputApi

/**
 * The modules this build is made of, which is whatever the build put on the class path: each names itself in [DECLARED], and
 * all of them run. An application that wants another set is another build. A document arranges what their widgets draw and
 * names no module.
 *
 * By their ids, since a class path promises no order. A contribution whose place among others is seen says the place itself.
 */
val CompiledModules: List<CompiledModule> by lazy { modulesDeclaredTo(checkNotNull(CompiledModule::class.java.classLoader)) }

/** The file a module compiled in names its [CompiledModule] object in, one to a line. Not a service of a `ServiceLoader`, which makes no object. */
internal const val DECLARED: String = "META-INF/nexira/compiled-module"

/** Every module [loader] sees the declaration of. One that is declared and cannot be made stops the start by its name. */
internal fun modulesDeclaredTo(loader: ClassLoader): List<CompiledModule> =
    loader.getResources(DECLARED).asSequence()
        .flatMap { file -> file.openStream().bufferedReader().use { it.readLines() } }
        .map(String::trim).filter(String::isNotEmpty).distinct()
        .map { name -> Class.forName(name, true, loader).getField("INSTANCE").get(null) as CompiledModule }
        .sortedBy { it.id }
        .toList()

/**
 * The kinds of contribution read out of every jar: the ones the widget kernel declares and
 * the ones the APIs of [modules] add (see [CompiledModule.contributionKinds]).
 */
fun offeredContributionKinds(modules: List<CompiledModule> = CompiledModules): List<Class<out ModuleContribution>> =
    (KernelContributions.kinds + modules.flatMap { it.contributionKinds }).distinct()

/**
 * What a jar can require beside [modules]: the APIs they publish, which a jar may have been compiled against, their ids
 * where they state a version, and the kernel's own APIs the host offers, whose classes every jar sees already.
 */
fun offeredApis(modules: List<CompiledModule> = CompiledModules): Map<String, ApiVersion> =
    modules.fold(KernelApis + HostDomainApis.associate { it.id to it.version }) { all, module -> all + offersOf(module) }

/** The kernel's APIs the host offers under, by id: what a module depends on to be handed the document or the module list. */
internal val KernelApis: Map<String, ApiVersion> = mapOf(InterfaceDocument.API to InterfaceDocument.VERSION, ModuleList.API to ModuleList.VERSION)

/**
 * An API of a domain whose keys the host answers itself, the system's say: by [id] at [version], its classes in
 * [packageName], which a jar that names it is shown. The host offers it in the module graph.
 */
internal class HostDomainApi(val id: String, val version: ApiVersion, val packageName: String)

/** The domain APIs the host answers. */
internal val HostDomainApis: List<HostDomainApi> = listOf(
    HostDomainApi(SystemApi.ID, SystemApi.VERSION, SystemApi::class.java.name.substringBeforeLast('.')),
    HostDomainApi(WindowInputApi.ID, WindowInputApi.VERSION, WindowInputApi::class.java.name.substringBeforeLast('.')),
)

/** The host's id in the module graph, which no module takes. */
internal const val HOST_ID = LAUNCHER_HOST_ID

/** What [module] is required by: the APIs it provides, and its id where it states a version. */
internal fun offersOf(module: CompiledModule): Map<String, ApiVersion> =
    module.version?.let { mapOf(module.id to it) }.orEmpty() + module.provides

/**
 * What the module [moduleId] declared it depends on, by the names it asks for it by: a module of [compiled] by its
 * requirements and what it uses, a jar of [jars] by what its manifest requires. Nothing for an id that is neither.
 */
internal fun dependsOn(compiled: List<CompiledModule>, jars: WidgetModules.Snapshot, moduleId: String): Set<String> =
    compiled.firstOrNull { it.id == moduleId }?.let { it.requires.keys + it.uses.keys }
        ?: jars.dependsOn[moduleId]
        ?: emptySet()

/** The module that answers [name], by an API it provides or its id: one of [compiled] first, then a jar of [jars]. */
internal fun providerOf(compiled: List<CompiledModule>, jars: WidgetModules.Snapshot, name: String): String? =
    compiled.firstOrNull { name in it.provides || it.id == name }?.id ?: jars.graph.providerOf(name)
