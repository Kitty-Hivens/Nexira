package dev.hivens.look.sound.api

import androidx.compose.runtime.Immutable
import dev.hivens.sound.api.SoundClip

/** What happened under the person's hand, which decides the sound a widget makes. */
enum class SoundRole {
    /** The pointer came onto something that can be pressed. */
    Hover,

    /** Something was pressed, picked or switched. */
    Press,

    /** Something opened: a window, a book, a panel, a place. */
    Open,

    /** Something closed or went away. */
    Close,

    /** One page, tab or step gave way to the next. */
    Turn,

    /** A letter of text appeared, one of many typed out in a row. */
    Letter,

    /** A value moved one step, one of many in a row: a slider dragged, a number held down to count. */
    Step,

    /** What was asked cannot be done now. */
    Refused,

    /** Something wants the person's attention: a notice, a finished download. */
    Notice,
}

/**
 * One answer of the sound axis: the [clip] to play, at [gain], its pitch moved at random by up to [pitchSpread] either
 * way each time, so a sound heard many times in a row, a letter typed say, does not repeat itself exactly.
 */
@Immutable
class SoundCue(
    val clip: SoundClip,
    val gain: Float = 1f,
    val pitchSpread: Float = 0f,
) {
    init {
        require(gain >= 0f) { "a cue's gain is never negative, was $gain" }
        require(pitchSpread in 0f..0.5f) { "a cue's pitch spread is between 0 and a half, was $pitchSpread" }
    }

    override fun toString(): String = "SoundCue($clip, gain=$gain, pitchSpread=$pitchSpread)"
}

/**
 * Every answer of the sound axis. A widget plays them through [rememberSounds]. A provider fills them in with [build].
 *
 * Null leaves a role alone, and nothing is heard for it. A rule a provider leaves unfilled keeps that of the answers
 * it is built over, the base ones unless it says others. [BASE] is the sound axis when no provider is chosen for it:
 * nothing is heard, as an interface without sounds sounds.
 *
 * Answers are never changed: a provider hands new ones whenever one of its rules changes.
 */
@Immutable
class SoundAnswers private constructor(filled: Builder, over: SoundAnswers?) {

    private val cueRule: (SoundRole) -> SoundCue? = filled.cue ?: over?.cueRule ?: { null }

    /** The sound of [role], null where the look makes none. */
    fun cue(role: SoundRole): SoundCue? = cueRule(role)

    /**
     * Where a provider fills in the rules it answers, every one empty at first. Each is asked as the person acts, so it
     * makes nothing slowly, and answers the same cue, the same instance, for one ask.
     */
    class Builder internal constructor() {
        /** See [SoundAnswers.cue]. */
        var cue: ((role: SoundRole) -> SoundCue?)? = null
    }

    companion object {
        /** The sound axis when no provider is chosen for it. */
        val BASE: SoundAnswers = SoundAnswers(Builder(), null)

        /** The answers [block] fills in, every rule it leaves alone as in [over]. */
        fun build(over: SoundAnswers = BASE, block: Builder.() -> Unit): SoundAnswers = SoundAnswers(Builder().apply(block), over)
    }
}
