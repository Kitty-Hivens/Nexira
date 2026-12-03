package dev.hivens.launcher.di

import dev.hivens.config.ExperimentalProtocolOverride
import dev.hivens.config.Protocol
import dev.hivens.core.api.interfaces.ISettingsService
import org.slf4j.LoggerFactory

/**
 * At start, pushes persisted user preferences from [ISettingsService]
 * into the global state holders that consume them from places no service reaches.
 *
 * One such holder today: [Protocol.setMimicLauncherVersion], backed by a JVM
 * system property that `Protocol.MIMIC_LAUNCHER_VERSION` re-reads on every
 * access.
 *
 * Declared eager in [app], so it is made while the services start and the
 * `init {}` side-effects land before the first network call.
 *
 * Side-effects are wrapped in `runCatching` so a corrupt settings file
 * never prevents the start: warn and continue, a launcher that does not
 * start over an override is worse than one that runs without it.
 */
class SettingsRestoreHook(
    settingsService: ISettingsService,
) {
    init {
        runCatching {
            val settings = settingsService.getSettings()
            @OptIn(ExperimentalProtocolOverride::class)
            Protocol.setMimicLauncherVersion(settings.mimicVersionOverride)
        }.onFailure {
            LoggerFactory.getLogger("SettingsRestoreHook")
                .warn("Failed to restore persisted experimental overrides at startup", it)
        }
    }
}
