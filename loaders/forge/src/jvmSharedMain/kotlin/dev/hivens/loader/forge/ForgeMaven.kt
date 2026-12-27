package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderVersionOption
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * What Forge's own maven says it has published, which both eras of Forge read: the metadata lists every build of
 * every Minecraft version, launchwrapper-era and modern alike, and the promotions name the build Forge itself
 * recommends for a Minecraft version.
 *
 * Read by whoever offers Forge builds to a person, never by a launch: a pack names its build, and a pack that
 * names none takes the promoted one.
 */
internal object ForgeMaven {

    const val MAVEN: String = "https://maven.minecraftforge.net"
    const val PROMOTIONS: String = "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"

    /** The builds for Minecraft 1.6.1 and 1.6.4 that were published with no installer. */
    private val WITHOUT_INSTALLER = setOf("8.9.0.749", "8.9.0.751", "9.11.1.960", "9.11.1.961", "9.11.1.963", "9.11.1.964")

    /** Every build published for [mcVersion] with an installer, in the metadata's own order. */
    suspend fun builds(setup: LoaderSetup, mavenBase: String, mcVersion: String): List<String> {
        val url = "${mavenBase.trimEnd('/')}/net/minecraftforge/forge/maven-metadata.xml"
        val pattern = Regex("<version>${Regex.escape(mcVersion)}-([^<]+)</version>")
        return pattern.findAll(setup.fetch.text(url)).map { it.groupValues[1] }.filter { it !in WITHOUT_INSTALLER }.toList()
    }

    /** Every build published for [mcVersion], newest first, the promoted one marked. */
    suspend fun versions(setup: LoaderSetup, mavenBase: String, mcVersion: String): List<LoaderVersionOption> {
        // A listing is worth having without the promotions, which are served from another host.
        val promos = runCatching {
            setup.json.parseToJsonElement(setup.fetch.text(PROMOTIONS)).jsonObject["promos"]?.jsonObject
        }.getOrNull()
        val recommended = promos?.get("$mcVersion-recommended")?.jsonPrimitive?.contentOrNull
        return builds(setup, mavenBase, mcVersion)
            .sortedWith { a, b -> compareBuilds(b, a) }
            .map { LoaderVersionOption(it, recommended = number(it) == recommended) }
    }

    /** The number of [build], without the branch the maven names behind it (`10.13.4.1614-1.7.10`). The promotions and other launchers leave the branch out. */
    fun number(build: String): String = build.substringBefore('-')

    /** Element-wise numeric compare of dotted Forge build strings (14.23.5.2864). */
    fun compareBuilds(a: String, b: String): Int {
        val ai = number(a).split('.')
        val bi = number(b).split('.')
        for (i in 0 until maxOf(ai.size, bi.size)) {
            val x = ai.getOrNull(i)?.toIntOrNull() ?: 0
            val y = bi.getOrNull(i)?.toIntOrNull() ?: 0
            if (x != y) return x - y
        }
        return 0
    }
}
