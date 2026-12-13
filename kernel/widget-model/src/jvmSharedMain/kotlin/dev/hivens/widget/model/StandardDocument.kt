package dev.hivens.widget.model

private const val STANDARD_DOCUMENT_RESOURCE = "/widget/standard-document.json"

/**
 * The document the launcher ships: the interface of whoever has none of their own. Part of the jar, so one that cannot
 * be read is a broken build and throws.
 *
 * It says what each composition asks of its window, what each config holds and, in the pages host, what each screen
 * holds.
 *
 * The launcher ships a second one while the new interface is being built, the sky over the village
 * (`/widget/sky-document.json`), which a run starts from where the system property [CHOICE] says `sky`.
 */
object StandardDocument {
    /** The system property naming the standard document a run starts from, the launcher's own where it is not set. */
    const val CHOICE: String = "nexira.interface"

    /** The standard document [CHOICE] names, the launcher's own where it names none or none of that name. */
    fun load(): Document = load(System.getProperty(CHOICE))

    /** The standard document of [name], `sky` for the new interface, the launcher's own for anything else. */
    fun load(name: String?): Document {
        val resource = if (name?.trim() == SKY) SKY_DOCUMENT_RESOURCE else STANDARD_DOCUMENT_RESOURCE
        val stream = checkNotNull(StandardDocument::class.java.getResourceAsStream(resource)) {
            "The standard document is not on the classpath at $resource"
        }
        val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return when (val read = DocumentCodec.read(text)) {
            is DocumentRead.Whole -> read.document
            is DocumentRead.Newer -> error("The standard document is schema ${read.schema}, this build reads $DOCUMENT_SCHEMA")
            is DocumentRead.Outdated -> error("The standard document is schema ${read.schema}, this build reads $DOCUMENT_SCHEMA")
            is DocumentRead.Broken -> error("The standard document cannot be read: ${read.reason}")
        }
    }

    private const val SKY = "sky"
    private const val SKY_DOCUMENT_RESOURCE = "/widget/sky-document.json"
}
