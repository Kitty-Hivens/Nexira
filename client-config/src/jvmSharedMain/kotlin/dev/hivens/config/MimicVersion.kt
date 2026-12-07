package dev.hivens.config

/**
 * The version of the official SmartyCraft launcher this one presents itself as. Sent in the dashboard handshake and
 * the HTTP `User-Agent`, and put on the game's command line as `-Dminecraft.launcher.version`.
 *
 * It is a provider's wire value and it is not kept with that provider, which is worth saying rather than leaving as a
 * puzzle. Two things outside the provider read it: the launch, which puts it on a command line, and a page that offers
 * to override it. Neither may name a provider, and there is nowhere else for a value like this to be answered from
 * until a module can declare a setting of its own and have the launcher's settings show it. That is #747, and this
 * moves to the provider with it.
 */
object MimicVersion {
    /**
     * What to present. Resolved on every read: [SYSTEM_PROPERTY] wins where it is set, else [DEFAULT]. A direct
     * `System.setProperty` or a `-Dsmrt.mimic.version=...` on the command line bypasses the [ALLOWED_CHARS]
     * validation, and [set] is the sanitizing path for a persisted override.
     */
    val CURRENT: String
        @OptIn(ExperimentalProtocolOverride::class)
        get() = System.getProperty(SYSTEM_PROPERTY)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT

    /** The shipped known-good version, last validated against upstream. */
    const val DEFAULT = "3.6.5"

    /** JVM property name for the runtime override (`-Dsmrt.mimic.version=X.Y.Z`). */
    @ExperimentalProtocolOverride
    const val SYSTEM_PROPERTY = "smrt.mimic.version"

    /**
     * ASCII charset permitted in an override. The value reaches an RFC 7230 `User-Agent` token, a JVM property and a
     * child process's argv, and a non-ASCII one (Cyrillic input, hidden Unicode) breaks OkHttp's header validation
     * with `IllegalArgumentException: Unexpected char 0xNNN`. Filter at the boundary.
     */
    @ExperimentalProtocolOverride
    val ALLOWED_CHARS: Set<Char> =
        ('A'..'Z').toSet() + ('a'..'z').toSet() + ('0'..'9').toSet() + setOf('.', '-', '_')

    /**
     * Sets or clears the override. A value holding characters outside [ALLOWED_CHARS] clears it and falls back to
     * [DEFAULT], which defends against a hand-edited persistence file. What a person types is filtered separately.
     */
    @ExperimentalProtocolOverride
    fun set(version: String?) {
        val safe = version?.takeIf { it.isNotBlank() && it.all { c -> c in ALLOWED_CHARS } }
        if (safe == null) {
            System.clearProperty(SYSTEM_PROPERTY)
        } else {
            System.setProperty(SYSTEM_PROPERTY, safe)
        }
    }
}
