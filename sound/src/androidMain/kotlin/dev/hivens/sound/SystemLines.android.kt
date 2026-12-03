package dev.hivens.sound

// No line until libsound answers Android, so the mixer drops every sound there.
actual fun systemLines(): PcmLineOpener = PcmLineOpener { null }
