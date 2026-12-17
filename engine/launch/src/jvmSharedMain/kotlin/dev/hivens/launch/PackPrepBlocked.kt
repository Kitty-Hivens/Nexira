package dev.hivens.launch

import dev.hivens.launch.LaunchError

/**
 * Thrown from the pack launch service when a launch cannot go on for a reason that
 * has a name: a game with no natives for this machine, say. Carries the
 * semantic [error] so the controller maps it to the right [LaunchError] surface
 * instead of the generic [LaunchError.Internal].
 */
class PackPrepBlocked(val error: LaunchError) : Exception()
