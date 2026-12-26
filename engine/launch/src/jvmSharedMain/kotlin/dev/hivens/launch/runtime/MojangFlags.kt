package dev.hivens.launch.runtime

import dev.hivens.launch.JvmHeapArgs
import dev.hivens.launch.api.loader.MojangArguments
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The options Mojang starts a version of the game with where a person set none, for this machine and without the heap,
 * which the launcher sizes itself. They are chosen for Java [javaMajor], and another one may refuse to start with them.
 */
data class MojangFlags(val javaMajor: Int, val args: List<String>) {
    companion object {
        /**
         * The ones [arguments] name for a machine on [mojangOs] at [osVersion], or null where they name none.
         *
         * A version of the game carries more than one set, told apart by the version of Windows, and a JVM given the
         * collectors of two does not start. So a condition nothing here understands is not met, whatever it is.
         */
        fun of(arguments: MojangArguments, javaMajor: Int, mojangOs: String, osVersion: String): MojangFlags? {
            val args = arguments.defaultUserJvm
                .filter { (it as? JsonObject)?.get("rules")?.let { rules -> allows(rules, mojangOs, osVersion) } ?: true }
                .flatMap(::values)
                .filterNot(JvmHeapArgs::isHeapFlag)
            return if (args.isEmpty()) null else MojangFlags(javaMajor, args)
        }

        private fun values(entry: JsonElement): List<String> = when (entry) {
            is JsonPrimitive -> listOfNotNull(entry.text())
            is JsonObject -> when (val value = entry["value"]) {
                is JsonArray -> value.mapNotNull { it.text() }
                else -> listOfNotNull(value.text())
            }
            is JsonArray -> emptyList()
        }

        /** The last rule that matches decides, as everywhere in the format. */
        private fun allows(rules: JsonElement, mojangOs: String, osVersion: String): Boolean =
            (rules as? JsonArray)?.filterIsInstance<JsonObject>()?.lastOrNull { matches(it, mojangOs, osVersion) }?.get("action").text() == "allow"

        private fun matches(rule: JsonObject, mojangOs: String, osVersion: String): Boolean {
            if (!KNOWN_IN_RULE.containsAll(rule.keys)) return false
            val os = rule["os"] ?: return true
            if (os !is JsonObject || !KNOWN_IN_OS.containsAll(os.keys)) return false
            val range = os["versionRange"]
            return (os["name"] == null || os["name"].text() == mojangOs) && (range == null || (range is JsonObject && within(range, osVersion)))
        }

        /** From `min` on and below `max`, since the sets of a file meet at one version. */
        private fun within(range: JsonObject, osVersion: String): Boolean {
            val at = numbers(osVersion) ?: return false
            val min = range["min"]?.let { numbers(it.text()) ?: return false }
            val max = range["max"]?.let { numbers(it.text()) ?: return false }
            return (min == null || compare(at, min) >= 0) && (max == null || compare(at, max) < 0)
        }

        private fun numbers(version: String?): List<Int>? = version?.split('.')?.map { it.toIntOrNull() ?: return null }

        private fun compare(a: List<Int>, b: List<Int>): Int =
            (0 until maxOf(a.size, b.size)).firstNotNullOfOrNull { i -> a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 }).takeIf { it != 0 } } ?: 0

        private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

        private val KNOWN_IN_RULE = setOf("action", "os")
        private val KNOWN_IN_OS = setOf("name", "versionRange")
    }
}
