package dev.hivens.launcher.content

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * The moment [date] names, which is what builds are ordered by. As text `10:00:00Z` sorts above `10:00:00.5Z`, and an
 * offset breaks the order altogether. Null where it does not read as RFC 3339, which sorts below every moment.
 */
internal fun publishedAt(date: String?): Instant? = try {
    date?.let { OffsetDateTime.parse(it).toInstant() }
} catch (_: DateTimeParseException) {
    null
}

/** Where a build of the date [a] stands to one of the date [b], see [publishedAt]. */
internal fun comparePublished(a: String?, b: String?): Int = compareValues(publishedAt(a), publishedAt(b))
