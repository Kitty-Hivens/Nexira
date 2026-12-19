package dev.hivens.app.notices.api

import java.util.ServiceLoader

/**
 * What this application ships from others and the licenses it is under, as the build of the assembly that is running
 * wrote it: nothing of what the repository holds and the assembly does not ship.
 */
public interface AppNotices {

    /** The libraries and what the modules carry in their own files, as the assembly ships them. */
    public val shipped: Shipped

    /** A license expression read out, each license by its name: alternatives parted by a slash, ones together by a plus. */
    public fun licenseName(expression: String): String

    /** What kind of terms the first license of an expression sets, which is what a reader is told it allows and asks. */
    public fun family(expression: String): LicenseFamily

    /** The text of [library]'s license, its own file where it has one and the license's standard text otherwise. */
    public suspend fun text(library: Library): String?

    /** The text of [component]'s license, its own file where it has one and the license's standard text otherwise. */
    public suspend fun text(component: Component): String?

    /** The license the application itself is under, as the repository holds it. */
    public suspend fun ownLicense(): String

    public companion object {
        /**
         * The provider's answer, found on the class path, or null where none is: an assembly that brings no provider
         * has nothing to say about what it ships, which a page shows by naming the application's own license alone.
         */
        public val found: AppNotices? by lazy {
            ServiceLoader.load(AppNotices::class.java, AppNotices::class.java.classLoader).firstOrNull()
        }
    }
}

/** The libraries of the class path, one a project, and what the modules carry in their own files. */
public data class Shipped(
    val libraries: List<Library> = emptyList(),
    val components: List<Component> = emptyList(),
)

/** A library, one however many of its artifacts ship: its name, license expression, address, versions and artifacts. */
public data class Library(
    val name: String,
    val license: String,
    val url: String?,
    val versions: List<String>,
    val artifacts: List<String>,
)

/** What a module carries in its own files: its kind, name, license expression, address, and the module by its path. */
public data class Component(
    val kind: ComponentKind,
    val name: String,
    val license: String,
    val url: String?,
    val module: String?,
)

/** What a module carries from others. */
public enum class ComponentKind { Font, Icons, Native, Other }

/**
 * The kind of terms a license sets: what it allows, what it asks in return. The words for each are a reader's own.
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

    /** Whether it asks for changes to be shared alike. */
    public val copyleft: Boolean get() = this == Gpl || this == WeakCopyleft || this == Font
}
