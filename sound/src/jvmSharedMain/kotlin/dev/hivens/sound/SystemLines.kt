package dev.hivens.sound

/** The line this platform plays the mixer through: the sound server on the desktop, none yet on Android. */
expect fun systemLines(): PcmLineOpener
