package dev.hivens.auth.smartycraft

/**
 * Opt-in marker for pointing the launcher at a bridge other than the one it ships with, through
 * `<dataDir>/server-config.json` or the system property beside it.
 *
 * Reading a resolved address is opt-in-free. Only the override path is guarded, because an override
 * bypasses what was validated at build time and a misconfigured one fails at the first call.
 *
 * Legitimate uses: developing the bridge against a second machine, a staging one, and an operator in
 * a region that blocks ours running their own.
 */
@RequiresOptIn(
    level = RequiresOptIn.Level.WARNING,
    message = "Points the launcher at another bridge, bypassing the address it ships with. " +
        "Use only for developing the bridge, a staging machine, or an operator's own.",
)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
annotation class ExperimentalConduitOverride
