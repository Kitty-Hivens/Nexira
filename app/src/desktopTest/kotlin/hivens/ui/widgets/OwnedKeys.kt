package hivens.ui.widgets

import hivens.services.ServiceContext
import hivens.services.SettingsChange
import hivens.services.SettingsDomain
import hivens.widget.api.CommandFactory
import hivens.widget.api.CompiledModule
import hivens.widget.api.KeyContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.SourceFactory
import hivens.widget.api.WidgetDataRegistry
import hivens.widget.model.CommandKey
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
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
