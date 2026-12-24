package com.d1inthechamber.blackjack

internal fun smoothTravel(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Ease into the pull, move at a steady speed, then slow at the winner's edge. */
private fun pullDistance(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    val ramp = .14f
    return when {
        t < ramp -> t * t / (2f * ramp)
        t > 1f - ramp -> 1f - ramp - (1f - t) * (1f - t) / (2f * ramp)
        else -> t - ramp / 2f
    } / (1f - ramp)
}

/** Travel from the pot (0) to the winner's edge (1).
 * Bills remain still until the hand has reached and gripped them. */
internal fun collectionHandDistance(progress: Float): Float = when {
    progress < .20f -> 1f
    progress < .48f -> 1f - smoothTravel((progress - .20f) / .28f)
    progress < .60f -> 0f
    else -> pullDistance((progress - .60f) / .40f)
}

internal fun collectionBillDistance(progress: Float): Float =
    if (progress < .60f) 0f else collectionHandDistance(progress)

internal fun collectionDirection(winner: CrapsWinner): Float =
    if (winner == CrapsWinner.OPPONENT) -1f else 1f

internal data class DieFlight(val travel: Float, val lift: Float, val angle: Float)

/** Lift is relative to the first throw's apex. Each impact loses speed,
 * and the dice hit the pavement at slightly different times. */
internal fun dieFlight(progress: Float, die: Int): DieFlight {
    val t = progress.coerceIn(0f, 1f)
    val first = if (die == 0) .55f else .61f
    val second = if (die == 0) .83f else .86f
    fun arc(start: Float, end: Float): Float {
        val u = ((t - start) / (end - start)).coerceIn(0f, 1f)
        return 4f * u * (1f - u)
    }
    val lift = when {
        t < first -> arc(0f, first)
        t < second -> .23f * arc(first, second)
        else -> .045f * arc(second, 1f)
    }
    val travel = 1f - (1f - t) * (1f - t)
    val start = if (die == 0) 0f else 15f
    val end = if (die == 0) 707f else -703f
    return DieFlight(travel, lift, start + (end - start) * travel)
}
