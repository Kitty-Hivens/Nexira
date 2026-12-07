package dev.hivens.auth.smartycraft

/**
 * Wire-protocol constants for SMARTYcraft. Recovered from the decompiled official launcher at
 * https://github.com/Kitty-Hivens/smrt-deco, which is the source of truth on protocol drift.
 *
 * Not project secrets: anyone with the upstream binary already has them.
 *
 * The version this launcher mimics is NOT here, although it is as much a wire value as these are. It is read by the
 * launch, which puts it on the game's command line, and by a page that offers to override it, neither of which may
 * name this provider. It stays in `dev.hivens.config.MimicVersion` until a module's own setting can carry it.
 */
internal object Protocol {
    /** Default server id for cold-start logins (no `profile.lastServerId`). */
    const val DEFAULT_SERVER_ID = "Industrial"

    /**
     * Initial value for the launcher-hash cache; MD5 of `smartycraft.jar` at the time this constant was last
     * validated. Upstream may reject with `status: "UPDATE"` and force a refresh.
     */
    const val DEFAULT_LAUNCHER_HASH = "0714d6ea824454d0af31a02373eef703"

    /** AES key derivation salt for the SmartyCraft session-token round-trip. */
    const val AUTH_SALT = "sdgsdfhgosd8dfrg"

    /** Cargo-cult field in auth payload: the server requires presence, content ignored. */
    const val DEFAULT_JAR = "smartycraft.jar"

    /** MD5 of empty string. The server requires `rtCheckSum` and does not validate it. */
    const val DEFAULT_CSUM = "d41d8cd98f00b204e9800998ecf8427e"
}
