package dev.hivens.ui.widgets

import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.widget.api.CommandFactory
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.SourceFactory
import dev.hivens.widget.api.WidgetDataRegistry
import dev.hivens.widget.model.CommandKey
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.SourceKey
import kotlin.reflect.KClass

/**
 * Declares into this registry what [module] says its pages hand their own widgets, each with its sample: for a test
 * that draws a page's screen or widgets with no module level around them. What the module answers itself is left out.
 */
internal fun WidgetDataRegistry.declareOwned(module: CompiledModule) {
    val keys = object : ModuleKeys {
        override fun <T> source(key: SourceKey<T>, sample: (() -> T)?, factory: SourceFactory<T>) = Unit
        override fun <P> command(key: CommandKey<P>, factory: CommandFactory<P>) = Unit
        override fun <T> owned(key: SourceKey<T>, sample: (() -> T)?) = declare(key, checkNotNull(sample) { "${key.id} has no sample" })
        override fun owned(key: CommandKey<*>) = Unit
        override fun <T : Any> settings(domain: SettingsDomain<T>, source: SourceKey<T>, update: CommandKey<SettingsChange<T>>) = Unit
        override fun <T : Any> service(level: ScopeLevel, type: KClass<T>, make: (ServiceContext) -> T) = Unit
    }
    module.contributions.filterIsInstance<KeyContribution>().forEach { it.declare(keys) }
}
