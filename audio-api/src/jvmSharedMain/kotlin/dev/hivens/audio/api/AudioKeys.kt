package dev.hivens.audio.api

import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/**
 * What a module reads to reach the output.
 *
 * At the application's level, because the connection behind it is the process's: one for the
 * launcher however many things decode at once, which is what makes the mixer show one row rather
 * than one per player.
 */
public object AudioKeys {
    /**
     * Where decoded sound leaves, or [AudioOutput.None] where no provider answers.
     *
     * Never null, so a reader has nothing to branch on: an output that opens nothing answers null
     * to [AudioOutput.open], and a decoder handed that opens its own line exactly as it would have
     * with no output at all. The branch belongs at the one place that knows what to do without a
     * stream, which is the decoder, not at every call site.
     */
    public val Output: SourceKey<AudioOutput> = SourceKey("audio.output", ScopeLevel.App)
}
