package dev.hivens.launch

import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStore

/** The launch's own settings, [LaunchDefaults] in `launch.json`. */
object LaunchSettingsDomain : SettingsDomain<LaunchDefaults>("launch", LaunchDefaults.serializer()) {
    override fun defaults(): LaunchDefaults = LaunchDefaults()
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
