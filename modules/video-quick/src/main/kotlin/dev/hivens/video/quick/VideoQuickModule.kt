package dev.hivens.video.quick

import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.ModuleValues
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.services.ScopeLevel
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStores
import dev.hivens.services.get
import dev.hivens.settings.page.api.SettingValue
import dev.hivens.settings.page.api.SettingsPageApi
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.video.api.VideoApi
import dev.hivens.video.api.VideoKeys
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable

/** Whether videos are drawn the quicker way, as the person set it. Off until then, since not every graphics card draws them so. */
object VideoQuickModule : CompiledModule {
    override val id: String = "nexira.video.quick"
    override val name: String = "video.quick.name"
    override val strings: ModuleStrings = ModuleStrings.resources(VideoQuickModule::class.java, id)
    override val uses: Map<String, ApiVersion> = mapOf(VideoApi.ID to VideoApi.VERSION, SettingsPageApi.ID to SettingsPageApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(Keys, Section)

    /** `settings/video.quick.json`. */
    @Serializable
    internal data class Chosen(val quick: Boolean = false)

    internal object Domain : SettingsDomain<Chosen>("video.quick", Chosen.serializer()) {
        override fun defaults(): Chosen = Chosen()
    }

    internal object Section : SettingsSectionContribution {
        private const val QUICK = "quick"
        override val id: String = "video.quick.section"
        override val label: String = "video.quick.section"
        override val icon: String = "movie"
        override val settings: List<ModuleSetting> = listOf(ModuleSetting.Toggle(QUICK, "video.quick.switch", hint = "video.quick.hint"))
        override val values: SourceKey<Map<String, String>> = SourceKey("video.quick.values")
        override val change: CommandKey<SettingValue> = CommandKey("video.quick.change")

        fun valuesOf(chosen: Chosen): Map<String, String> = mapOf(QUICK to ModuleValues.encode(chosen.quick))

        fun changed(chosen: Chosen, set: SettingValue): Chosen = chosen.copy(quick = ModuleValues(settings, mapOf(set.key to set.value)).toggle(QUICK))
    }

    private object Keys : KeyContribution {
        private val Settings: SourceKey<Chosen> = SourceKey("video.quick.settings", ScopeLevel.App)
        private val Update: CommandKey<SettingsChange<Chosen>> = CommandKey("video.quick.settings.update", ScopeLevel.App)

        override val id: String = "video.quick.keys"
        override val label: String = "Video drawing"

        override fun declare(keys: ModuleKeys) {
            keys.settings(Domain, Settings, Update)
            keys.source(VideoKeys.Quick, sample = { false }) { app ->
                val chosen = app.services.get<SettingsStores>().of(Domain).value
                flowSource(chosen.map { it.quick }.stateIn(app.coroutineScope, SharingStarted.Eagerly, chosen.value.quick))
            }
            keys.command(VideoKeys.SetQuick) { app ->
                val store = app.services.get<SettingsStores>().of(Domain)
                command { on -> store.update { it.copy(quick = on) } }
            }
            keys.source(Section.values, sample = { emptyMap() }) { app ->
                val chosen = app.services.get<SettingsStores>().of(Domain).value
                flowSource(chosen.map(Section::valuesOf).stateIn(app.coroutineScope, SharingStarted.Eagerly, Section.valuesOf(chosen.value)))
            }
            keys.command(Section.change) { app ->
                val store = app.services.get<SettingsStores>().of(Domain)
                command { set -> store.update { Section.changed(it, set) } }
            }
        }
    }
}
