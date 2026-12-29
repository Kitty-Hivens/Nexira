package dev.hivens.background.api

/** Why nothing is drawn of the wallpaper the person chose. What it was in full is in the log. */
enum class WallpaperTrouble {
    /** The file is there and cannot be read: one in a cloud with no network, or one another program holds. */
    Unreadable,

    /** Nothing in this build reads what is in it. */
    Unknown,

    /** What reads it gave no picture, or stopped with an error. */
    Failed,
}
