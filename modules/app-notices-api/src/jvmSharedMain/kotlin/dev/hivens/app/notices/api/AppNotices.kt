package dev.hivens.app.notices.api

import java.util.ServiceLoader

/** What the running assembly ships from others and the licenses, as its build recorded them. */
public interface AppNotices {

    public val shipped: Shipped

    /** The license names of [expression]: alternatives joined by a slash, combined licenses by a plus. */
    public fun licenseName(expression: String): String

    /** The family of the first license in [expression]. */
    public fun family(expression: String): LicenseFamily

    /** The license text of [library]: its own file, else the standard text of the license. */
    public suspend fun text(library: Library): String?

    /** The license text of [component]: its own file, else the standard text of the license. */
    public suspend fun text(component: Component): String?

    /** The application's own license text. */
    public suspend fun ownLicense(): String

    public companion object {
        /** The provider on the class path, or null where the assembly brings none. A page then shows the application's license only. */
        public val found: AppNotices? by lazy {
            ServiceLoader.load(AppNotices::class.java, AppNotices::class.java.classLoader).firstOrNull()
        }
    }
}

/** The [libraries] on the class path, and the [components] modules carry in their own files. */
public data class Shipped(
    val libraries: List<Library> = emptyList(),
    val components: List<Component> = emptyList(),
)

/** A library, one entry for all its shipped artifacts. [license] is an SPDX-like expression. */
public data class Library(
    val name: String,
    val license: String,
    val url: String?,
    val versions: List<String>,
    val artifacts: List<String>,
)

/** Third-party material a module carries in its own files. [module] is the module's path. */
public data class Component(
    val kind: ComponentKind,
    val name: String,
    val license: String,
    val url: String?,
    val module: String?,
)

public enum class ComponentKind { Font, Icons, Native, Other }

/**
 * The kind of terms a license sets.
 *
 * - [Gpl]: changes and the whole program shared alike, with the source.
 * - [WeakCopyleft]: the library's own changes shared alike, a program linking it under any license (LGPL, EPL, MPL).
 * - [Font]: the font used and changed freely, a changed one not under its reserved name, never sold by itself (OFL).
 * - [Apache]: permissive, with a grant of the patents and changes stated.
 * - [Notice]: permissive, the notice kept (MIT, BSD, zlib).
 * - [Unknown]: one this application does not know the terms of.
 */
public enum class LicenseFamily {
    Gpl, WeakCopyleft, Font, Apache, Notice, Unknown;

    /** True when changes must be shared under the same terms. */
    public val copyleft: Boolean get() = this == Gpl || this == WeakCopyleft || this == Font
}
