package dev.hivens.pages.api

import dev.hivens.scope.CommandKey
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.serialization.json.JsonElement

/**
 * What opens a page, and what a composition shows of its pages, at the composition's level, so any widget of the
 * composition reads it: one in the frame around the pages host as well as one on a page.
 *
 * The pages module answers what is shown and the commands that change it. It keeps no stack: what was shown before is
 * the business of whatever keeps a history, which hears of every page opened through [Opened], brings an older one back
 * with [Present], says which pages it can still bring back through [Kept] and where a composition drawn anew goes on
 * from through [Resume].
 */
object PagesKeys {
    /**
     * Shows a screen, with the values to open its page with, and tells [Opened]. One the composition has no screen for
     * shows nothing new, and what is shown stays. Asked for the page shown already, it stays as it is, the values it
     * rewrote included.
     */
    val Show = CommandKey<Show>("nav.show", ScopeLevel.Composition)

    /**
     * Shows this entry as it is, the values it rewrote included, and tells nobody: for whatever keeps a history, bringing
     * back a page it already holds. One the composition has no screen for shows nothing new.
     */
    val Present = CommandKey<HistoryEntry>("pages.present", ScopeLevel.Composition)

    /** Rewrites values of the page shown, see [HistoryEntry.rewritten]. A null takes one out. */
    val Rewrite = CommandKey<Map<String, JsonElement?>>("pages.rewrite", ScopeLevel.Composition)

    /**
     * Told of every page [Show] opened, once it is shown, with what was shown before. Fired by the pages module and
     * answered by whatever keeps a history of what was shown, the history module. Nothing answers it where nothing keeps
     * one.
     */
    val Opened = CommandKey<Opening>("pages.opened", ScopeLevel.Composition)

    /**
     * The page shown now: the one [Resume] names or the screen the composition starts on, until another is shown, null
     * where the composition has no screen at all. A page whose screen is gone gives way to the start.
     */
    val Shown = SourceKey<HistoryEntry?>("pages.shown", ScopeLevel.Composition)

    /**
     * The page the composition stands on: [Shown], or the page left under it where that is a screen shown over the page
     * ([ScreenPresentation.Overlay]). What the frame around the pages is arranged by, so nothing in it moves as such a
     * screen opens. Null where the first page shown is one over, with nothing under it.
     */
    val Standing = SourceKey<HistoryEntry?>("pages.standing", ScopeLevel.Composition)

    /**
     * The page a composition drawn anew goes on from, as it stood when its level was made: answered by whatever keeps
     * where the composition stood, the history module, so an interface that starts over does not show its start
     * first. Read once by the pages module, which starts on the start where nothing answers it.
     */
    val Resume = SourceKey<HistoryEntry?>("pages.resume", ScopeLevel.Composition)

    /**
     * The pages something can still bring back, by [HistoryEntry.page]: each keeps what it made and saved while it is
     * among them, and lets go of it once it is not. Answered by whatever keeps a history, the history module. Where
     * nothing answers it, the page shown is the only one kept.
     */
    val Kept = SourceKey<Set<String>>("pages.kept", ScopeLevel.Composition)

    /** The screens the composition can show, those the modules brought, each once. */
    val Screens = SourceKey<List<ScreenView>>("pages.screens", ScopeLevel.Composition)

    /** The screen the composition starts on, null where it has none. */
    val Start = SourceKey<ScreenId?>("pages.start", ScopeLevel.Composition)
}

/** What every page answers for the widgets drawn in it. */
object PageKeys {
    /**
     * What the page is drawn for. Provided by whoever draws the page, to the page's level rather than over it, so the
     * factories of that level read it too.
     */
    val Entry = SourceKey<HistoryEntry>("page.entry", ScopeLevel.Page)

    /**
     * Says what this page is called, the pack it is about say, for whatever lists the pages a person went through. Kept
     * on the page's entry ([name]), so it is still there once the page is left. A page that is not the one shown says
     * nothing. One that never says is called what its screen is, [ScreenView.title].
     */
    val SetName = CommandKey<String>("page.name.set", ScopeLevel.Page)
}
