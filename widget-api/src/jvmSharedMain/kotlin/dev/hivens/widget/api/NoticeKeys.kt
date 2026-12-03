package dev.hivens.widget.api

import dev.hivens.widget.model.CommandKey

/**
 * How the host and any module tell the person something without naming who shows it: a notice posted here goes to
 * whatever keeps the notices, the notices module where a document brings one in. Where nothing answers, the poster
 * says it in its log instead, so nothing it had to say is lost silently.
 */
object NoticeKeys {
    /** Posts [Notice], replacing what an earlier one of the same [Notice.sourceKey] said. */
    val Post = CommandKey<Notice>("kernel.notice.post")

    /** Takes down what the notice of this source key said, where it still stands. */
    val Withdraw = CommandKey<String>("kernel.notice.withdraw")
}

/**
 * One thing to tell the person, in plain words: [sourceKey] names what it is about, so a later notice of the same key
 * stands in its place and [NoticeKeys.Withdraw] takes it down. A [lasting] notice stays until it is taken down or put
 * away, any other one goes away by itself after a while.
 */
data class Notice(
    val sourceKey: String,
    val sender: String,
    val severity: NoticeSeverity,
    val title: String,
    val body: String? = null,
    val lasting: Boolean = false,
    val actions: List<NoticeAction> = emptyList(),
)

/** What a notice offers to do, a button with [label] that runs [run]. */
class NoticeAction(val label: String, val run: () -> Unit)

/** How much a notice matters. */
enum class NoticeSeverity { Info, Warning, Critical }
