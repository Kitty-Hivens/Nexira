package dev.hivens.app.information.api

import java.util.ServiceLoader

/**
 * Who this application is, as a person, the desktop and the systems under it know it.
 *
 * Each member is a different question with its own reader, which is why they are apart even where
 * today's answers coincide. Two that print the same word can still diverge in a fork, and a reader
 * that took the wrong one would be right on this build and wrong on the next.
 */
public interface AppInformation {

    /** What a person reads: a window's title, the launcher's own name in its pages, a row in a volume panel. */
    public val name: String

    /**
     * The reverse-DNS identifier, which outlives any rename because nothing a person reads carries it:
     * what a sound server files the application's streams under and what a store or a bus name uses.
     */
    public val id: String

    /**
     * What the windowing system matches a running window to its desktop entry by: Wayland's `app_id`
     * and X11's `WM_CLASS`. It has to equal the entry's `StartupWMClass`, or the window wears a
     * generic icon and sits apart from its own launcher entry in a dock.
     */
    public val windowClass: String

    /** The name the desktop finds the application's icon under in its icon theme. */
    public val icon: String

    /**
     * The desktop entry's own name, the file it is installed as without `.desktop`: what a media
     * session names so a desktop widget can show the application's entry beside what is playing.
     */
    public val desktopEntry: String

    /** This build's own version, as the build that made it stamped it. */
    public val version: String

    /**
     * When the commit this build was made from was made, in milliseconds since the epoch, as the build stamped it, or
     * null where it stamped none.
     *
     * The commit's time and not the moment of building, so two builds of one commit say the same and the answer moves
     * only when the source does. A default and not an abstract member, so a provider written before it keeps compiling
     * and simply says it does not know.
     */
    public val committedAt: Long? get() = null

    /**
     * The service this launcher is for and presents itself to the game as, in that service's own lower-case word
     * for itself.
     *
     * Two readers and one fact: the game is told it on its command line, as `minecraft.launcher.brand` and as the
     * launcher's name in a version's own arguments, and a page says the launcher is an unofficial one for it. Here
     * rather than beside the service's addresses, which are what it is reached AT: this is what the application
     * says it is, which is the question every other member here answers.
     *
     * A fork for another service changes it by answering this contract, which is the whole point of the contract.
     */
    public val upstream: String

    /**
     * Where this build's own source is, as `owner/repo`.
     *
     * The slug alone, not a URL: what a host makes of it is that host's shape, and the one reader builds a query
     * of its own on top of it. A fork states its own here instead of being reported against this one.
     */
    public val repository: String

    public companion object {
        /**
         * The provider's answer, found on the class path.
         *
         * The contract finds its implementation itself, so a reader names this API and nothing else,
         * and an assembly chooses who it is by putting a provider on the class path.
         *
         * It throws where there is none, rather than answering a stand-in. Every assembly has an
         * identity, so its absence is a build put together wrong, and a made-up name to fall back on
         * would be one more copy of the launcher's name in the one place meant to hold the only one.
         */
        public val found: AppInformation by lazy {
            ServiceLoader.load(AppInformation::class.java, AppInformation::class.java.classLoader).firstOrNull()
                ?: error(
                    "Nothing answers ${AppInformationApi.ID} on the class path: the assembly brought no provider " +
                        "of the application's information",
                )
        }
    }
}
