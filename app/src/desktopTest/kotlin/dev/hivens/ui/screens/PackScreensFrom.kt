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
import dev.hivens.ui.widgets.Sources
import dev.hivens.widget.api.CommandFactory
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.LevelContext
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.SourceFactory
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.WidgetCommand
import dev.hivens.widget.model.WidgetDataSource
import dev.hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.reflect.KClass

/** The modules the screens of packs are drawn with, whose own app sources a test answers from its graph. */
internal val PackScreenModules: List<CompiledModule> = listOf(PackUiKitModule, LibraryPageModule, PackVersionsPageModule, PackPageModule)

/**
 * [into] answering the screens of packs made from [application], a test's own graph of what the screen it draws takes,
 * the way the host answers them: through [Sources.PackScreens], and the app sources the modules the screens of packs
 * are drawn with declare, each made over the graph's services as the module's factory makes it.
 */
internal fun packScreensFrom(application: LauncherGraph, into: WidgetDataRegistry = WidgetDataRegistry()): WidgetDataRegistry =
    into.apply {
        // A registry a test shares across its scenes answers the screens of the first.
        if (declarationOf(Sources.PackScreens.id) == null) {
            register(Sources.PackScreens, flowSource(MutableStateFlow(PackScreens { application.app.hostServices.get(it) })))
            answerAppSources(PackScreenModules, application.app.hostServices, this)
        }
    }

/**
 * Registers into [into] the app sources [modules] declare, each made at once by its factory over [services]. For a
 * test that draws a module's widgets with no level around them: what the module declares at another level, its
 * commands and its services are left out.
 */
internal fun answerAppSources(modules: List<CompiledModule>, services: LevelServices, into: WidgetDataRegistry) {
    val context = object : LevelContext {
        override val level = ScopeLevel.App
        override val coroutineScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        override val services: LevelServices = services
        override fun <T> find(key: SourceKey<T>): WidgetDataSource<T>? = into.find(key)
        override fun <P> findCommand(key: CommandKey<P>): WidgetCommand<P>? = null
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
