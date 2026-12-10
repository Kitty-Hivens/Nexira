package dev.hivens.widget.loader

import java.net.URL
import java.util.Enumeration

/**
 * What a widget module's jar sees of the application it is loaded into: the parent of
 * its class loader.
 *
 * It sees all of it. A module compiled into the launcher sits on the launcher's own class path and
 * reads every class there, declared or not, so a jar shown a curated subset was a second class of
 * citizen in a scheme whose own rule is that every module has the same rights, compiled in or a jar.
 * The gate also bought less than it looked: what breaks a jar is a change to the API it was built
 * against, which happens whether or not a package was hidden, and reflection reaches past any of it.
 *
 * [host] is answered first, which is load-bearing rather than tidy: a widget is a composable, and a
 * composable compiled against a second copy of compose-runtime would hand the wrong Composer type
 * across every call. Parent-first means a jar that bundles its own copy of anything the launcher
 * carries gets the launcher's, every time, the way a mod runs on its loader's libraries.
 *
 * What another module publishes comes after, from that module's own loader ([others]): the packages
 * of an API the jar names. That is a different axis from this one, since those classes are another
 * jar's and not the launcher's, and a name the launcher has is still the launcher's.
 *
 * This is not a sandbox and never was: a jar runs with whatever access the JVM has.
 */
internal class ModuleClassView(
    name: String,
    host: ClassLoader,
    private val others: List<Published> = emptyList(),
) : ClassLoader(name, host) {

    override fun findClass(name: String): Class<*> =
        publisherOfClass(name)?.loader?.loadClass(name) ?: throw ClassNotFoundException(name)

    override fun findResource(name: String): URL? = publisherOfResource(name)?.loader?.getResource(name)

    override fun findResources(name: String): Enumeration<URL> =
        publisherOfResource(name)?.loader?.getResources(name) ?: java.util.Collections.emptyEnumeration()

    private fun publisherOfClass(name: String): Published? =
        name.substringBeforeLast('.', missingDelimiterValue = "").let { pkg -> others.firstOrNull { it.holds(pkg) } }

    private fun publisherOfResource(path: String): Published? =
        path.trimStart('/').substringBeforeLast('/', missingDelimiterValue = "").replace('/', '.')
            .let { pkg -> others.firstOrNull { it.holds(pkg) } }
}

/** What another module publishes: its [packages] and everything below them, read through its own [loader]. */
internal class Published(private val packages: Set<String>, val loader: ClassLoader) {
    fun holds(pkg: String): Boolean = packages.any { it.covers(pkg) }
}

/** Whether [pkg] is this package or lies below it. */
internal fun String.covers(pkg: String): Boolean = pkg == this || pkg.startsWith("$this.")
