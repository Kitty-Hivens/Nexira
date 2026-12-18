package dev.hivens.about.page

import dev.hivens.i18n.api.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the assembly ships from others, as its build wrote it to [RESOURCE]: the libraries of its runtime class path, and
 * what the modules of it carry in their own files. Empty where the launcher runs without the assembly's resources, a
 * test of this module alone, say, and then the page names the launcher's own licence and nothing else.
 */
@Serializable
internal data class ShippedThirdParty(
    val libraries: List<ShippedLibrary> = emptyList(),
    val components: List<ShippedComponent> = emptyList(),
)

/**
 * A library, one row however many of its artifacts ship: its name, license expression, address, versions, artifacts,
 * and the class path resource of its own license file where its license asks for its holders' notice.
 */
@Serializable
internal data class ShippedLibrary(
    val name: String,
    val license: String,
    val url: String? = null,
    val versions: List<String> = emptyList(),
    val artifacts: List<String> = emptyList(),
    val text: String? = null,
)

/**
 * What a module carries in its own files: a font, a set of icons, a native library. [text] is the class path resource
 * its license's own text is in, where it has one of its own, as a font's OFL does with its holders in it.
 */
@Serializable
internal data class ShippedComponent(
    val kind: String,
    val name: String,
    val license: String,
    val url: String? = null,
    val text: String? = null,
    val module: String? = null,
)

/** Where the assembly's build writes what it ships from others. */
internal const val RESOURCE: String = "/META-INF/nexira/third-party.json"

private val json = Json { ignoreUnknownKeys = true }

internal fun shippedThirdParty(): ShippedThirdParty =
    AboutPageModule::class.java.getResourceAsStream(RESOURCE)?.use { json.decodeFromString<ShippedThirdParty>(it.readBytes().decodeToString()) }
        ?: ShippedThirdParty()

/** The licenses an SPDX expression names, the way the catalogue writes them: joined by `OR` and `AND`. */
internal fun licenceIds(expression: String): List<String> =
    expression.split(" OR ", " AND ").map { it.trim().removePrefix("(").removeSuffix(")") }.filter { it.isNotEmpty() }

/** An expression read out: each license by its name, the alternatives parted by a slash and the ones together by a plus. */
internal fun licenceName(expression: String): String =
    expression.split(" OR ").joinToString(" / ") { alternative -> alternative.split(" AND ").joinToString(" + ") { LICENCE_NAMES[it.trim()] ?: it.trim() } }

/** Whether a license asks for changes to be shared alike, which the page marks in the lead colour. */
internal fun copyleft(expression: String): Boolean = licenceIds(expression).any { id -> COPYLEFT.any { id.startsWith(it) } }

private val COPYLEFT = listOf("GPL", "LGPL", "EPL", "MPL", "OFL")

private val LICENCE_NAMES = mapOf(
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

/** The file under `licenses/` a license's standard text is in, or null for one this page carries no text of. */
private fun standardFile(id: String): String? = when {
    id.startsWith("LGPL-2.1") -> "LGPL-2.1"
    id.startsWith("LGPL-3.0") -> "LGPL-3.0"
    id.startsWith("GPL-2.0") -> "GPL-2.0"
    id in setOf("Apache-2.0", "MIT", "BSD-2-Clause", "BSD-3-Clause", "EPL-2.0", "Zlib") -> id
    else -> null
}

/** The standard text of every license an expression names, each under its name, or null where the page has none. */
internal suspend fun standardText(expression: String): String? {
    val texts = licenceIds(expression).mapNotNull { id ->
        standardFile(id)?.let { classpathText("/dev/hivens/about/page/licenses/$it.txt") }?.let { text -> licenceName(id).uppercase() + "\n\n" + text }
    }
    return texts.takeIf { it.isNotEmpty() }?.joinToString("\n\n\n")
}

/** A text resource of the class path, read where it does not hold up the interface. */
internal suspend fun classpathText(path: String): String? = withContext(Dispatchers.IO) {
    AboutPageModule::class.java.getResourceAsStream(path)?.use { it.readBytes().decodeToString() }
}

/** What a license allows, asks in return and where it stops, for the licenses the page knows, in [s]'s words. */
internal fun termsOf(expression: String, s: Strings): Terms? {
    val id = licenceIds(expression).firstOrNull() ?: return null
    fun words(vararg keys: String) = keys.map(s::text)
    return when {
        id.startsWith("GPL-3.0") -> Terms(
            can = words("licensesCanCommercial", "licensesCanModify", "licensesCanShare", "licensesCanPatents"),
            must = words("licensesMustSource", "licensesMustNotice", "licensesMustSameLicense", "licensesMustStateChanges"),
            limits = words("licensesNoWarranty", "licensesNoLiability"),
        )
        id.startsWith("LGPL") || id.startsWith("EPL") -> Terms(
            can = words("licensesCanCommercial", "licensesCanLink", "licensesCanModify", "licensesCanShare"),
            must = words("licensesMustLibrarySource", "licensesMustLibrarySameLicense", "licensesMustNotice"),
            limits = words("licensesNoWarranty", "licensesNoLiability"),
        )
        id == "OFL-1.1" -> Terms(
            can = words("licensesCanUseFont", "licensesCanModify", "licensesCanShare"),
            must = words("licensesMustNotice", "licensesMustOflForChanges", "licensesMustReservedName"),
            limits = words("licensesNoSellAlone", "licensesNoWarranty"),
        )
        id == "Apache-2.0" -> Terms(
            can = words("licensesCanCommercial", "licensesCanModify", "licensesCanShare", "licensesCanPatents"),
            must = words("licensesMustNotice", "licensesMustStateChanges"),
            limits = words("licensesNoWarranty", "licensesNoLiability", "licensesNoTrademark"),
        )
        id == "MIT" || id.startsWith("BSD") || id == "Zlib" || id == "Bitstream-Vera" -> Terms(
            can = words("licensesCanCommercial", "licensesCanModify", "licensesCanShare"),
            must = words("licensesMustNotice"),
            limits = words("licensesNoWarranty", "licensesNoLiability"),
        )
        else -> null
    }
}

/** What a licence allows, asks and leaves out, each in the launcher's words. */
internal class Terms(val can: List<String>, val must: List<String>, val limits: List<String>)
