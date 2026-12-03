package dev.hivens.notices.nx

import dev.hivens.i18n.api.Strings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

private val absoluteTimeFormats = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

/**
 * [instant] as the notification tooltip writes it, in this language's pattern and the system's zone.
 * The pattern is a word like any other, so one missing or mistyped in a person's own table falls back
 * to the English one rather than taking the tooltip down.
 */
internal fun Strings.notificationAbsoluteTime(instant: Instant): String {
    val pattern = if (has(TIME_PATTERN)) text(TIME_PATTERN) else FALLBACK_TIME_PATTERN
    val format = absoluteTimeFormats.computeIfAbsent(pattern to locale) { (p, l) ->
        runCatching { DateTimeFormatter.ofPattern(p, l) }.getOrElse { DateTimeFormatter.ofPattern(FALLBACK_TIME_PATTERN, l) }
            .withZone(ZoneId.systemDefault())
    }
    return format.format(instant)
}

private const val TIME_PATTERN = "notificationAbsoluteTimePattern"
private const val FALLBACK_TIME_PATTERN = "d MMM yyyy, HH:mm:ss"
