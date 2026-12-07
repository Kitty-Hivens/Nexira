package dev.hivens.launch.runtime.loader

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

    /** Every build published for [mcVersion], in the metadata's own order. */
    suspend fun builds(setup: LoaderSetup, mavenBase: String, mcVersion: String): List<String> {
        val url = "${mavenBase.trimEnd('/')}/net/minecraftforge/forge/maven-metadata.xml"
        val pattern = Regex("<version>${Regex.escape(mcVersion)}-([^<]+)</version>")
        return pattern.findAll(setup.fetch.text(url)).map { it.groupValues[1] }.toList()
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
            .map { LoaderVersionOption(it, recommended = it == recommended) }
    }

    /** Element-wise numeric compare of dotted Forge build strings (14.23.5.2864). */
    fun compareBuilds(a: String, b: String): Int {
        val ai = a.split('.')
        val bi = b.split('.')
        for (i in 0 until maxOf(ai.size, bi.size)) {
            val x = ai.getOrNull(i)?.toIntOrNull() ?: 0
            val y = bi.getOrNull(i)?.toIntOrNull() ?: 0
            if (x != y) return x - y
        }
        return 0
    }
}
