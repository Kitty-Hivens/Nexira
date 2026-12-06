package dev.hivens.ui.bootstrap

import dev.hivens.config.Storage
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.settings.SettingsDomainFiles
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.ui.widgets.modules.bootTakenContributions
import dev.hivens.ui.widgets.modules.kindsOf
import dev.hivens.ui.widgets.modules.onlyFixed
import dev.hivens.ui.widgets.modules.broughtIn
import dev.hivens.ui.widgets.modules.fixedTakenWords
import dev.hivens.ui.widgets.modules.launcherWords
import dev.hivens.module.api.BootContext
import dev.hivens.module.api.BootFiles
import dev.hivens.ui.host.HandedOver
import dev.hivens.ui.host.LauncherBootFiles
import dev.hivens.widget.api.BootValues
import dev.hivens.widget.api.CommandFactory
import dev.hivens.module.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.widget.api.SourceFactory
import dev.hivens.module.api.TakenContributions
import dev.hivens.widget.api.TakenWords
import dev.hivens.widget.api.boot
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.Document
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.SourceKey
import dev.hivens.widget.model.StandardDocument
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import kotlin.reflect.KClass

private val log = LoggerFactory.getLogger("BootAnswers")

/**
 * What the modules compiled into the build answer of their app sources before the host is up, from
 * what [dataDir] holds: the [CompiledModule.boot] of every module the document names ([named]) and of what
 * those require, in the build's order, the first answer of a key kept. The window the launcher boots in is drawn and worded
 * with these, and a module the document leaves out answers nothing, as its keys answer nothing once
 * the shell is up.
 *
 * A module answers only the app sources it declares, and reads only the settings domains it declares,
 * the rules its keys keep at runtime: an answer that names another key, or reads another module's
 * domain, is refused whole. A module whose words, declaration or answer fail answers nothing and is
 * logged, so it costs only its own values.
 */
fun bootValues(
    dataDir: Path,
    compiled: List<CompiledModule> = CompiledModules,
    named: Set<String> = documentModules(dataDir),
): BootValues {
    val words = fixedTakenWords(launcherWords(compiled))
    val brought = broughtIn(named, compiled)
    // Each contribution carries the boot context of the module that brought it, which is what it is opened with.
    lateinit var taken: TakenContributions
    val contexts = compiled.associate { module -> module.id to lazy { contextOf(module, dataDir, words, taken, compiled) } }
    taken = bootTakenContributions(brought, compiled) { id -> contexts[id]?.let { context -> LaterBootContext { context.value } } }
    return compiled.fold(BootValues.NONE) { gathered, module ->
        val answered = try {
            answerOf(module, brought, contexts.getValue(module.id).value)
        } catch (e: Throwable) {
            if (e is VirtualMachineError) throw e
            log.warn("The module '{}' could not answer before the boot, and its values are drawn with the fallbacks", runCatching { module.id }.getOrNull(), e)
            BootValues.NONE
        }
        gathered over answered
    }
}

/**
 * [answer], worked out on a thread of its own from now on, for a window that waits for it later, and
 * nothing where it fails all the same, so that window opens on its fallbacks rather than not at all.
 */
fun answeredLater(answer: () -> BootValues): CompletableFuture<BootValues> =
    CompletableFuture.supplyAsync(answer).exceptionally { e ->
        log.error("Nothing was answered before the boot, and the boot window is drawn with the fallbacks", e)
        BootValues.NONE
    }

/**
 * The document drawn, read off [dataDir] the way the store reads it, for what has to know it before the store exists:
 * the person's own document where it is one this build reads, the standard document otherwise. Nothing is written.
 */
fun documentOnDisk(dataDir: Path): Document =
    DocumentStore.peek(dataDir.resolve(Storage.INTERFACE_FILE)) { StandardDocument.load() }

/** The modules the document names, decided the way the shell decides it once it is up (see [documentOnDisk]). */
internal fun documentModules(dataDir: Path): Set<String> = documentOnDisk(dataDir).modules.toSet()

/** What [module] answers in [context], held to what it declares, or nothing where it is not in [brought] or it answers nothing. */
private fun answerOf(module: CompiledModule, brought: Set<String>, context: BootContext): BootValues {
    val id = module.id
    if (id !in brought) return BootValues.NONE
    val answers = module.boot ?: return BootValues.NONE
    val answered = answers.answer(context)
    val foreign = answered.ids - Owned.of(module.contributions).sources
    check(foreign.isEmpty()) { "the module '$id' answered ${foreign.joinToString()}, which it does not declare" }
    return answered
}

/** What the host hands [module] before it is up, the same for every module: see [HostBootContext]. */
private fun contextOf(module: CompiledModule, dataDir: Path, words: TakenWords, taken: TakenContributions, compiled: List<CompiledModule>): BootContext {
    val owned = Owned.of(module.contributions)
    // Only what the host hands over, as once it is up: a claim it would refuse then is none now.
    val files = LauncherBootFiles(dataDir, module.id, owned.files.filterTo(HashSet()) { it in HandedOver })
    return HostBootContext(module.id, dataDir, owned.domains, files, words, onlyFixed(taken, kindsOf(compiled, module.id)))
}

/** The app sources, the settings domains and the entries a module declares: the sources by id, the domains as declared. */
internal class Owned(val sources: Set<String>, val declared: List<SettingsDomain<*>>, val files: Set<String> = emptySet()) {
    /** The ids of [declared]. */
    val domains: Set<String> get() = declared.mapTo(HashSet()) { it.id }

    companion object {
        /** What [contributions] declare, as their key contributions declare it to the host. */
        fun of(contributions: List<ModuleContribution>): Owned {
            val recorder = Recorder()
            contributions.filterIsInstance<KeyContribution>().forEach { it.declare(recorder) }
            return Owned(recorder.sources, recorder.domains, recorder.files)
        }
    }
}

/** Keeps the app sources declared into it by id, the settings domains as declared and the entries claimed, and nothing else. */
private class Recorder : ModuleKeys {
    val sources = HashSet<String>()
    val domains = ArrayList<SettingsDomain<*>>()
    val files = HashSet<String>()

    override fun files(vararg names: String) {
        files += names
    }

    override fun <T> source(key: SourceKey<T>, sample: (() -> T)?, factory: SourceFactory<T>) {
        if (key.level == ScopeLevel.App) sources += key.id
    }

    override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) = Unit

    override fun <T> owned(key: SourceKey<T>, sample: (() -> T)?) = Unit

    override fun owned(key: CommandKey<*>) = Unit

    override fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>) {
        domains += domain
        if (source.level == ScopeLevel.App) sources += source.id
    }

    override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) = Unit
}

/**
 * What the host hands the module [module] before it is up: its [files], the settings domains it
 * declared, [domains], as the settings host opens them, read and not kept, the words the launcher and
 * every module compiled in ship, and what the modules compiled in carry of the kinds it takes, [taken],
 * each with its own module's context.
 */
private class HostBootContext(
    private val module: String,
    dataDir: Path,
    private val domains: Set<String>,
    override val files: BootFiles,
    private val words: TakenWords,
    private val taken: TakenContributions,
) : BootContext {
    private val settingsFiles = SettingsDomainFiles(
        dir        = dataDir.resolve(Storage.SETTINGS_DIR),
        legacyFile = dataDir.resolve(Storage.SETTINGS_FILE),
    )

    override fun <T : Any> settings(domain: SettingsDomain<T>): T {
        check(domain.id in domains) { "module '$module' did not declare the settings domain '${domain.id}'" }
        return settingsFiles.peek(domain)
    }

    override val services: LevelServices = FixedServices(mapOf(TakenWords::class to words, TakenContributions::class to taken))
}

/** The boot context [make] answers, made the first time it is read, once every module's context can be. */
private class LaterBootContext(make: () -> BootContext) : BootContext {
    private val inner by lazy(make)

    override val files: BootFiles get() = inner.files

    override fun <T : Any> settings(domain: SettingsDomain<T>): T = inner.settings(domain)

    override val services: LevelServices get() = inner.services
}

/** Services that are what [byType] holds and nothing else. */
private class FixedServices(private val byType: Map<KClass<*>, Any>) : LevelServices {
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> find(type: KClass<T>): T? = byType[type] as T?

    override fun <T : Any> get(type: KClass<T>): T = find(type) ?: throw NoSuchElementException("no ${type.qualifiedName} before the host is up")
}
