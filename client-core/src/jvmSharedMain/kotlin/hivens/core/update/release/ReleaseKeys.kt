package hivens.core.update.release

/**
 * The keys a release index of the launcher is trusted from. Empty until the release key exists: with no key trusted no
 * index opens, so the launcher runs what it was installed as and takes no update from the data directory, which is the
 * safe way for this to be unfinished.
 */
object ReleaseKeys {
    val trusted: List<TrustedKey> = emptyList()
}
