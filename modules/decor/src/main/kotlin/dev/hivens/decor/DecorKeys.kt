package dev.hivens.decor

import dev.hivens.decor.api.ScreenEffect
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.module.api.ofKind
import dev.hivens.scope.CommandKey
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.SourceKey
import dev.hivens.scope.flowSource
import dev.hivens.services.SettingsChange
import dev.hivens.services.SettingsDomain
import dev.hivens.services.find
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable

/**
 * What the person set for each effect, by [EffectId], in `settings/decor.json`: each value as [ModuleValues] encodes it,
 * under the key the effect declared, and whether it is on. Kept for a module that is off, which comes back as it was left.
 */
@Serializable
internal data class DecorSettings(val effects: Map<EffectId, Map<String, String>> = emptyMap()) {
    fun isOn(effect: EffectId): Boolean = effects[effect]?.get(ModuleSetting.RESERVED_ENABLED)?.toBooleanStrictOrNull() == true

    fun of(effect: EffectId): Map<String, String> = effects[effect].orEmpty()

    fun with(effect: EffectId, key: String, value: String): DecorSettings = copy(effects = effects + (effect to of(effect) + (key to value)))
}

/** An effect by its module and its own id, since two modules may use one id. */
internal typealias EffectId = String

internal val TakenContribution<ScreenEffect>.effectId: EffectId get() = "$moduleId/${item.id}"

internal object DecorSettingsDomain : SettingsDomain<DecorSettings>("decor", DecorSettings.serializer()) {
    override fun defaults(): DecorSettings = DecorSettings()
}

/** The module's own keys, in no API: what draws the effects and what sets them share them. */
internal object DecorKeys : KeyContribution {
    val Effects: SourceKey<List<TakenContribution<ScreenEffect>>> = SourceKey("decor.effects")
    val Settings: SourceKey<DecorSettings> = SourceKey("decor.settings")
    val UpdateSettings: CommandKey<SettingsChange<DecorSettings>> = CommandKey("decor.settings.update")

    override val id: String = "decor.keys"
    override val label: String = "Decor"

    override fun declare(keys: ModuleKeys) {
        keys.settings(DecorSettingsDomain, Settings, UpdateSettings)
        keys.source(Effects, sample = { emptyList() }) { app ->
            val taken = app.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            flowSource(taken.map { it.ofKind<ScreenEffect>() }.stateIn(app.coroutineScope, SharingStarted.Eagerly, taken.value.ofKind<ScreenEffect>()))
        }
    }
}
