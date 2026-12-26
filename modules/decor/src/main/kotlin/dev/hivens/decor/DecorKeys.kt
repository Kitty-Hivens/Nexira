package dev.hivens.decor

import dev.hivens.decor.api.ScreenEffect
import dev.hivens.module.api.HostFiles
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
import dev.hivens.services.SettingsStore
import dev.hivens.services.SettingsStores
import dev.hivens.services.find
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

/**
 * What the person set for each effect, by [EffectId], in `settings/decor.json`: each value as [ModuleValues] encodes it,
 * under the key the effect declared, and whether it is on. Kept for a module that is off, which comes back as it was left.
 * Null until something is set here, and then what a build from before this module kept is carried over ([carryOver]).
 */
@Serializable
internal data class DecorSettings(val effects: Map<EffectId, Map<String, String>>? = null) {
    fun isOn(effect: EffectId): Boolean = of(effect)[ModuleSetting.RESERVED_ENABLED]?.toBooleanStrictOrNull() == true

    fun of(effect: EffectId): Map<String, String> = effects?.get(effect).orEmpty()

    fun with(effect: EffectId, key: String, value: String): DecorSettings = copy(effects = effects.orEmpty() + (effect to of(effect) + (key to value)))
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
            app.services.find<SettingsStores>()?.let { carryOver(it.of(DecorSettingsDomain), app.services.find<HostFiles>()?.carried(CARRIED_FILE)) }
            val taken = app.services.find<TakenContributions>()?.all ?: MutableStateFlow(emptyList())
            flowSource(taken.map { it.ofKind<ScreenEffect>() }.stateIn(app.coroutineScope, SharingStarted.Eagerly, taken.value.ofKind<ScreenEffect>()))
        }
    }
}

/** Where a build from before this module kept what was set for the effects, under the same names. */
internal const val CARRIED_FILE = "widget-modules.json"

@Serializable
private data class CarriedModules(val settings: Map<EffectId, Map<String, String>> = emptyMap())

private val carriedJson = Json { ignoreUnknownKeys = true }

/** Writes what [file], the host's [CARRIED_FILE], holds of the effects into [store], where nothing was set in it yet. */
internal fun carryOver(store: SettingsStore<DecorSettings>, file: Path?) {
    if (store.value.value.effects != null || file == null || !Files.isRegularFile(file)) return
    val kept = try {
        carriedJson.decodeFromString(CarriedModules.serializer(), file.readText()).settings
    } catch (e: Exception) {
        log.warn("What was set for the effects could not be read from {}, so each starts as its module declares it", file, e)
        return
    }
    if (kept.isNotEmpty()) store.update { now -> if (now.effects == null) DecorSettings(kept) else now }
}

private val log = LoggerFactory.getLogger("dev.hivens.decor.Module")
