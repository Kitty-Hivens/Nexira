package dev.hivens.app.information.api

import java.util.ServiceLoader

/** Application identity. Members that print the same today are separate, since a fork may change one and not another. */
public interface AppInformation {

    /** The display name: window title, the name in pages, the volume mixer row. */
    public val name: String

    /** The reverse-DNS id, used by the sound server, stores and D-Bus names. It survives a rename. */
    public val id: String

    /**
     * Wayland `app_id` and X11 `WM_CLASS`. Must equal the desktop entry's `StartupWMClass`, or the window gets a generic
     * icon and is not grouped with its entry in a dock.
     */
    public val windowClass: String

    /** The icon name in the desktop's icon theme. */
    public val icon: String

    /** The desktop entry file name without `.desktop`. The media session names it. */
    public val desktopEntry: String

    /** The build version. */
    public val version: String

    /**
     * The commit time of the source this build was made from, in epoch milliseconds, or null where the build did not
     * record it. The commit time, not the build time, so two builds of one commit agree.
     */
    public val committedAt: Long? get() = null

    /**
     * The service the launcher is made for, in that service's lower-case name. Passed to the game as
     * `minecraft.launcher.brand` and as the launcher name in version arguments, and shown in pages.
     */
    public val upstream: String

    /** The source repository as `owner/repo`, not a URL. */
    public val repository: String

    public companion object {
        /** The provider on the class path. Throws where the assembly brings none. */
        public val found: AppInformation by lazy {
            ServiceLoader.load(AppInformation::class.java, AppInformation::class.java.classLoader).firstOrNull()
                ?: error(
                    "Nothing answers ${AppInformationApi.ID} on the class path: the assembly brought no provider " +
                        "of the application's information",
                )
        }
    }
}
