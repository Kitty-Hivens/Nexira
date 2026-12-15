package dev.hivens.budget

/** What one jar of the launcher holds: how many classes it had loaded, and the bytes of its live objects. */
data class Share(val module: String, val classes: Int, val heap: Long)

private val LOADED = Regex("""\] (\S+) source: (.+)$""")
private val HISTOGRAM = Regex("""^\s*\d+:\s+\d+\s+(\d+)\s+(\S+)""")
private val ORDER_IN_LAYOUT = Regex("""^\d{3}-""")

const val JDK = "the JDK"
const val GENERATED = "made while running"
const val PRIMITIVES = "arrays of numbers and text"

/**
 * Splits the launcher among its jars.
 *
 * [loaded] is the JVM's own log of the classes it loaded, with where each came from. [histogram] is its count of live
 * objects by class. A lambda belongs to the class it was written in. An array of numbers belongs to nobody the JVM can
 * name, so it is a line of its own rather than a guess.
 */
fun shares(loaded: Sequence<String>, histogram: Sequence<String>): List<Share> {
    val home = HashMap<String, String>()
    for (line in loaded) {
        val (name, source) = LOADED.find(line)?.destructured ?: continue
        home[name] = when {
            source.startsWith("jrt:") || source.startsWith("shared objects file") -> JDK
            source.endsWith(".jar") -> source.substringAfterLast('/').replace(ORDER_IN_LAYOUT, "")
            else -> home[name.writtenIn()] ?: GENERATED
        }
    }
    val heap = HashMap<String, Long>()
    for (line in histogram) {
        val (bytes, type) = HISTOGRAM.find(line)?.destructured ?: continue
        val element = type.trimStart('[')
        val owner = when {
            type == element -> type
            element.startsWith("L") -> element.substring(1).removeSuffix(";")
            else -> null
        }
        val module = if (owner == null || owner == "java.lang.String") PRIMITIVES else home[owner] ?: home[owner.writtenIn()] ?: GENERATED
        heap.merge(module, bytes.toLong(), Long::plus)
    }
    val classes = home.values.groupingBy { it }.eachCount()
    return (classes.keys + heap.keys)
        .map { Share(it, classes[it] ?: 0, heap[it] ?: 0) }
        .sortedWith(compareByDescending<Share> { it.classes }.thenByDescending { it.heap })
}

private fun String.writtenIn(): String = substringBefore("$\$Lambda").substringBefore('/')
