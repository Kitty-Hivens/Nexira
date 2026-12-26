package dev.hivens.accounts.provider.api

import java.io.InputStream

/**
 * What a game played as an account of a provider is started with beside the session, for that session to be accepted where
 * the game plays. The provider names it and the launch applies it, whoever it is from.
 */
data class GameTerms(
    /** Options of the game's JVM, each a word of its own. */
    val jvmArgs: List<String> = emptyList(),
    /** Agents the game's JVM starts with where the session has a token to join by. */
    val agents: List<GameAgent> = emptyList(),
    /** What the game is told its launcher is called, or null for the launcher's own name. */
    val launcherName: String? = null,
    /** Why a join is going to fail as things are set, told to the person before the game starts, or null. */
    val warning: String? = null,
)

/** A Java agent a provider brings: the [name] it is unpacked under, the [options] it starts with, and its jar, null where the build carries none. */
class GameAgent(val name: String, val options: String, val open: () -> InputStream?)
