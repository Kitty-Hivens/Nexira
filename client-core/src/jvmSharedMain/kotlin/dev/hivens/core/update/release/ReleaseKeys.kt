package dev.hivens.core.update.release

/**
 * The keys a release index of the launcher is trusted from. With no key trusted no index opens, so the launcher runs
 * what it was installed as and takes no update from the data directory.
 *
 * A key is replaced by adding the new one here, releasing with it while the old one is still trusted, and dropping the
 * old one a release later, so a launcher that skipped a release still opens the next index.
 */
object ReleaseKeys {
    val trusted: List<TrustedKey> = listOf(
        TrustedKey(
            "release-1",
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE6iayLXsUUKuoVhxIiiLOZuWSI+xeKxrs0BPDpYoPB5EKUrXyGLjzvHdlhAt+w4kCecoGeywRZHaX6EDPDhR/4w==",
        ),
    )
}
