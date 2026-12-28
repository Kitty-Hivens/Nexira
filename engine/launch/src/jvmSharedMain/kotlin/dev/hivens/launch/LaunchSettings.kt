package dev.hivens.launch

import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStore
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * The launch's own settings, [LaunchDefaults] in `launch.json`.
 *
 * Whether memory adapts was kept by the launcher in its one settings file, as `adaptiveMemoryEnabled`. A build from before
 * the move still reads it there, so the choice is written there too, and one such a build made there is taken back.
 */
object LaunchSettingsDomain : SettingsDomain<LaunchDefaults>("launch", LaunchDefaults.serializer()) {
    private const val ADAPTIVE = "adaptiveMemoryEnabled"

    /**
     * The retired master switch of experimental features. Switched off, it switched this off as well, whatever [ADAPTIVE]
     * stored. Mirrored as on, so an older build that switches it off is seen to have changed something.
     */
    private const val EXPERIMENTAL = "experimentalFeaturesEnabled"

    override fun defaults(): LaunchDefaults = LaunchDefaults()

    override fun imported(legacy: JsonObject, current: LaunchDefaults?): LaunchDefaults? {
        val adaptive = if (legacy.flag(EXPERIMENTAL) == false) false else legacy.flag(ADAPTIVE)
        return adaptive?.let { (current ?: defaults()).copy(adaptiveMemory = it) }
    }

    override fun mirrored(value: LaunchDefaults): Map<String, JsonElement> = mapOf(
        ADAPTIVE to JsonPrimitive(value.adaptiveMemory),
        EXPERIMENTAL to JsonPrimitive(true),
    )

    private fun JsonObject.flag(name: String): Boolean? = (this[name] as? JsonPrimitive)?.booleanOrNull
}

/** The defaults as they stand, for the launch itself, which reads them as a game is started and not before. */
class LaunchDefaultsNow(private val store: SettingsStore<LaunchDefaults>) {
    operator fun invoke(): LaunchDefaults = store.value.value
}

/** This runtime as a launch reads it: what the pack does not set itself is taken from [defaults]. */
fun InstanceRuntime.filledFrom(defaults: LaunchDefaults): InstanceRuntime {
    val memory = if (setsMemory) this else copy(memoryMb = defaults.memoryMb, fixedMemory = defaults.setsMemory)
    val window = if (setsWindow) memory else memory.copy(
        fullScreen = defaults.fullScreen,
        windowSizeOverride = defaults.hasWindowSize,
        windowWidth = defaults.windowWidth ?: windowWidth,
        windowHeight = defaults.windowHeight ?: windowHeight,
    )
    return window.copy(jvmArgs = jvmArgs ?: defaults.jvmArgs)
}
