package app.osprey.actions.visual

/**
 * True when a file that is [now] bytes can still be the one that was [seen]: it is still that size, or the size this
 * app left it at when it saved a turn into it ([saved], null when it saved none) (#181).
 */
internal fun isSameFile(seen: Long, now: Long, saved: Long?): Boolean = now == seen || now == saved
