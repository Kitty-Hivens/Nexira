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
 * Whether the memory follows the sessions and whether games start offline were fields of the launcher's one settings file,
 * where a build from before the move still reads them, so they are written there too, and a choice such a build made there
 * is taken back.
 */
object LaunchSettingsDomain : SettingsDomain<LaunchDefaults>("launch", LaunchDefaults.serializer()) {
    private const val FOLLOWS_SESSIONS = "adaptiveMemoryEnabled"
    private const val OFFLINE = "isOfflineMode"

    /** The retired master switch of experimental features. Switched off, it switched the memory's off as well. */
    private const val EXPERIMENTAL = "experimentalFeaturesEnabled"

    override fun defaults(): LaunchDefaults = LaunchDefaults()

    override fun imported(legacy: JsonObject, current: LaunchDefaults?): LaunchDefaults? {
        val follows = if (legacy.flag(EXPERIMENTAL) == false) false else legacy.flag(FOLLOWS_SESSIONS)
        val offline = legacy.flag(OFFLINE)
        if (follows == null && offline == null) return null
        val base = current ?: defaults()
        return base.copy(memoryFollowsSessions = follows ?: base.memoryFollowsSessions, offline = offline ?: base.offline)
    }

    override fun mirrored(value: LaunchDefaults): Map<String, JsonElement> =
        mapOf(FOLLOWS_SESSIONS to JsonPrimitive(value.memoryFollowsSessions), OFFLINE to JsonPrimitive(value.offline))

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
