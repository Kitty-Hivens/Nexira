package dev.hivens.accounts.provider.api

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

    /** What was kept to renew a session with is not taken any more, so the person signs in again. */
    RENEWAL_REFUSED,

    /** The person declined the sign-in on the provider's own page. */
    DECLINED,

    /** The code to enter on the provider's page ran out before it was entered. */
    DEVICE_CODE_EXPIRED,

    /** The account is good and does not own the game. */
    NO_GAME,

    /** The Microsoft account has no Xbox profile, which the game's services ask for. */
    NO_XBOX_PROFILE,

    /** The provider does not serve the account's region. */
    REGION,

    /** A child's account, which plays only as a member of a family group. */
    CHILD_ACCOUNT,
}
