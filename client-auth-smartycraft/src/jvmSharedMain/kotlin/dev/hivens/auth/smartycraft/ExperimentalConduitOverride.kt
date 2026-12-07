package dev.hivens.auth.smartycraft

/**
 * Opt-in marker for runtime overrides of the SmartyCraft channel
 * configuration (base URL, proxy host/port, launcher hash) via system
 * properties or config file. Bypasses build-time defaults; misconfigured
 * overrides fail fast at the first network call.
 *
 * Legitimate uses: Mirror development (`-Dnexira.conduit.baseurl=...`),
 * censored-region operator workarounds, test / staging environments.
 *
 * @see dev.hivens.config.ExperimentalProtocolOverride for the parallel knob over the version this launcher mimics.
 */
@RequiresOptIn(
    level = RequiresOptIn.Level.WARNING,
    message = "Conduit network configuration override -- bypasses build-time defaults. " +
            "Use only for Mirror development, censored-region operator workarounds, " +
            "or test/staging. See ServerProtocolConfig.",
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
annotation class ExperimentalConduitOverride
