package dev.hivens.ui.screens

import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.library.page.LibraryPageModule
import dev.hivens.pack.page.PackPageModule
import dev.hivens.pack.ui.kit.PackUiKitModule
import dev.hivens.pack.versions.page.PackVersionsPageModule
import dev.hivens.services.LevelServices
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStore
import dev.hivens.services.SettingsStores
import dev.hivens.scope.CommandFactory
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceFactory
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.Command
import dev.hivens.scope.DataSource
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.reflect.KClass

/** The modules the screens of packs are drawn with, whose own app sources a test answers from its graph. */
internal val PackScreenModules: List<CompiledModule> = listOf(PackUiKitModule, LibraryPageModule, PackVersionsPageModule, PackPageModule)

/**
 * [into] answering the app sources the modules the screens of packs are drawn with declare, each made over the services
 * of [application], a test's own graph of what the screen it draws takes, as the module's factory makes it.
 */
internal fun packScreensFrom(application: LauncherGraph, into: SourceRegistry = SourceRegistry()): SourceRegistry =
    // What a registry shared across a test's scenes answers already stays the first scene's.
    into.apply { answerAppSources(PackScreenModules, application.app.hostServices, this) }

/**
 * Registers into [into] the app sources [modules] declare, each made at once by its factory over [services]. For a
 * test that draws a module's widgets with no level around them: what the module declares at another level, its
 * commands and its services are left out, and every settings domain is at its defaults.
 */
internal fun answerAppSources(modules: List<CompiledModule>, services: LevelServices, into: SourceRegistry) {
    val context = object : LevelContext {
        override val level = ScopeLevel.App
        override val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        override val services: LevelServices = WithDefaultSettings(services)
        override fun <T> find(key: SourceKey<T>): DataSource<T>? = into.find(key)
        override fun <P> findCommand(key: CommandKey<P>): Command<P>? = null
    }
    val keys = object : ModuleKeys {
        override fun <T> source(key: SourceKey<T>, sample: (() -> T)?, factory: SourceFactory<T>) {
            if (key.level == ScopeLevel.App && into.declarationOf(key.id) == null) into.register(key, factory(context))
        }
        override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) = Unit
        override fun <T> owned(key: SourceKey<T>, sample: (() -> T)?) = Unit
        override fun owned(key: CommandKey<*>) = Unit
        override fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>) = Unit
        override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) = Unit
    }
    modules.flatMap { it.contributions }.filterIsInstance<KeyContribution>().forEach { it.declare(keys) }
}

/** [behind] with a store for whatever settings domain is asked for, at the domain's defaults and written nowhere. */
private class WithDefaultSettings(private val behind: LevelServices) : LevelServices {
    private object Stores : SettingsStores {
        override fun <T : Any> of(domain: SettingsDomain<T>): SettingsStore<T> = object : SettingsStore<T> {
            override val value = MutableStateFlow(domain.defaults())
            override val readOnly = false
            override fun update(change: SettingsChange<T>) = value.update(change::apply)
        }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> find(type: KClass<T>): T? = if (type == SettingsStores::class) Stores as T else behind.find(type)

    override fun <T : Any> get(type: KClass<T>): T = find(type) ?: behind.get(type)
}
