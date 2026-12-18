package dev.hivens.app.notices

import dev.hivens.app.notices.api.AppNotices
import dev.hivens.app.notices.api.Component
import dev.hivens.app.notices.api.ComponentKind
import dev.hivens.app.notices.api.Library
import dev.hivens.app.notices.api.LicenseFamily
import dev.hivens.app.notices.api.Shipped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the assembly ships from others, read off [RESOURCE] among its resources, which the build of every assembly writes
 * from its own runtime class path (`ThirdPartyTask` in buildSrc). Where it is not there, a launcher run without its
 * assembly's resources, nothing is shipped and the application's own license is all there is to say.
 *
 * Found by the contract through its registration as a service of [AppNotices], which is why it is a class with no
 * arguments: the loader makes it, and nothing hands it anything.
 */
public class ClasspathNotices : AppNotices {

    /** What was read, kept beside the answer for the texts of the libraries and components it names. */
    private val read: Read by lazy { readShipped(javaClass.getResourceAsStream(RESOURCE)?.use { it.readBytes().decodeToString() }) }

    override val shipped: Shipped get() = read.shipped

    override fun licenseName(expression: String): String = nameOf(expression)

    override fun family(expression: String): LicenseFamily = familyOf(expression)

    override suspend fun text(library: Library): String? =
        read.libraryTexts[library]?.let { classpathText(it) } ?: standardText(library.license)

    override suspend fun text(component: Component): String? =
        read.componentTexts[component]?.let { classpathText(it) } ?: standardText(component.license)

    override suspend fun ownLicense(): String =
        checkNotNull(classpathText(OWN_LICENSE)) { "the build put no license beside the notices" }

    internal companion object {
        /** Where the assembly's build writes what it ships from others. */
        const val RESOURCE: String = "/META-INF/nexira/third-party.json"

        /** Where this module's build puts the repository's LICENSE. */
        const val OWN_LICENSE: String = "/dev/hivens/app/notices/LICENSE.txt"
    }
}

/** What was read: the answer, and where the own text of each library and component stands on the class path. */
internal class Read(val shipped: Shipped, val libraryTexts: Map<Library, String>, val componentTexts: Map<Component, String>)

@Serializable
private data class Written(val libraries: List<WrittenLibrary> = emptyList(), val components: List<WrittenComponent> = emptyList())

@Serializable
private data class WrittenLibrary(
    val name: String,
    val license: String,
    val url: String? = null,
    val versions: List<String> = emptyList(),
    val artifacts: List<String> = emptyList(),
    val text: String? = null,
)

@Serializable
private data class WrittenComponent(
    val kind: String,
    val name: String,
    val license: String,
    val url: String? = null,
    val text: String? = null,
    val module: String? = null,
)

private val json = Json { ignoreUnknownKeys = true }

/** [text] as the build wrote it, or nothing shipped where there is none. */
internal fun readShipped(text: String?): Read {
    if (text == null) return Read(Shipped(), emptyMap(), emptyMap())
    val written = json.decodeFromString<Written>(text)
    val libraries = written.libraries.map { it to Library(it.name, it.license, it.url, it.versions, it.artifacts) }
    val components = written.components.map { it to Component(kindOf(it.kind), it.name, it.license, it.url, it.module) }
    return Read(
        shipped = Shipped(libraries.map { it.second }, components.map { it.second }),
        libraryTexts = libraries.mapNotNull { (w, l) -> w.text?.let { l to it } }.toMap(),
        componentTexts = components.mapNotNull { (w, c) -> w.text?.let { c to it } }.toMap(),
    )
}

private fun kindOf(kind: String): ComponentKind = when (kind) {
    "font" -> ComponentKind.Font
    "icons" -> ComponentKind.Icons
    "native" -> ComponentKind.Native
    else -> ComponentKind.Other
}

/** The licenses an SPDX expression names, the way the catalogue writes them: joined by `OR` and `AND`. */
internal fun licenseIds(expression: String): List<String> =
    expression.split(" OR ", " AND ").map { it.trim().removePrefix("(").removeSuffix(")") }.filter { it.isNotEmpty() }

internal fun nameOf(expression: String): String =
    expression.split(" OR ").joinToString(" / ") { alternative -> alternative.split(" AND ").joinToString(" + ") { NAMES[it.trim()] ?: it.trim() } }

internal fun familyOf(expression: String): LicenseFamily {
    val id = licenseIds(expression).firstOrNull() ?: return LicenseFamily.Unknown
    return when {
        id.startsWith("GPL") -> LicenseFamily.Gpl
        id.startsWith("LGPL") || id.startsWith("EPL") || id.startsWith("MPL") -> LicenseFamily.WeakCopyleft
        id.startsWith("OFL") -> LicenseFamily.Font
        id == "Apache-2.0" -> LicenseFamily.Apache
        id == "MIT" || id.startsWith("BSD") || id == "Zlib" || id == "Bitstream-Vera" -> LicenseFamily.Notice
        else -> LicenseFamily.Unknown
    }
}

private val NAMES = mapOf(
    "Apache-2.0" to "Apache License 2.0",
    "MIT" to "MIT License",
    "BSD-2-Clause" to "BSD 2-Clause License",
    "BSD-3-Clause" to "BSD 3-Clause License",
    "EPL-2.0" to "Eclipse Public License 2.0",
    "LGPL-2.1-only" to "GNU LGPL 2.1",
    "LGPL-2.1-or-later" to "GNU LGPL 2.1 or later",
    "LGPL-3.0-only" to "GNU LGPL 3.0",
    "GPL-3.0-only" to "GNU General Public License v3.0",
    "OFL-1.1" to "SIL Open Font License 1.1",
    "Zlib" to "zlib License",
    "Bitstream-Vera" to "Bitstream Vera Fonts License",
)

/** The file under `licenses/` a license's standard text is in, or null for one this module carries no text of. */
private fun standardFile(id: String): String? = when {
    id.startsWith("LGPL-2.1") -> "LGPL-2.1"
    id.startsWith("LGPL-3.0") -> "LGPL-3.0"
    id.startsWith("GPL-2.0") -> "GPL-2.0"
    id in setOf("Apache-2.0", "MIT", "BSD-2-Clause", "BSD-3-Clause", "EPL-2.0", "Zlib") -> id
    else -> null
}

/** The standard text of every license an expression names, each under its name, or null where there is none. */
internal suspend fun standardText(expression: String): String? {
    val texts = licenseIds(expression).mapNotNull { id ->
        standardFile(id)?.let { classpathText("/dev/hivens/app/notices/licenses/$it.txt") }?.let { text -> nameOf(id).uppercase() + "\n\n" + text }
    }
    return texts.takeIf { it.isNotEmpty() }?.joinToString("\n\n\n")
}

/** A text resource of the class path, read where it does not hold up the interface. */
internal suspend fun classpathText(path: String): String? = withContext(Dispatchers.IO) {
    ClasspathNotices::class.java.getResourceAsStream(path)?.use { it.readBytes().decodeToString() }
}
