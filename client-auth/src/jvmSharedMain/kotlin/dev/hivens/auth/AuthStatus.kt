package dev.hivens.auth

/**
 * How a sign-in ended, as the launcher reads it: the one value every provider answers in and every screen
 * decides its words by.
 *
 * Not a wire value. A provider maps whatever its own protocol says onto this, and a status it does not
 * recognise becomes [INTERNAL_ERROR] rather than a silence, so a screen always has something to say.
 */
enum class AuthStatus {
    OK,
    ACTIVE,
    BAD_LOGIN,
    NEED_2FA,

    /** The second factor was answered with the wrong code, and the screen asks again. */
    WRONG_CODE,

    /** The sign-in that asked for a second factor expired before the code arrived, so it starts over. */
    TWO_FACTOR_EXPIRED,
    INTERNAL_ERROR,
    PASSWORD,
}
