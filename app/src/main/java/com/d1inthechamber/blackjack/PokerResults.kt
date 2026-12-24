package com.d1inthechamber.blackjack

import java.util.Random

// Keep the saved PokerGame and PokerSeat shape unchanged. A completed hand's
// final log entries carry the summary until startHand() clears them.
internal data class PokerPot(val amount: Int, val winners: List<Int>)
internal data class PokerSettlement(val paid: List<Int>, val returned: List<Int>, val pots: List<PokerPot>)

internal fun settlePokerPots(
    contributions: List<Int>, folded: List<Boolean>, ranks: List<PokerRank>, button: Int
): PokerSettlement {
    val paid = MutableList(contributions.size) { 0 }
    val returned = MutableList(contributions.size) { 0 }
    val pots = mutableListOf<PokerPot>()
    var previous = 0
    var previousEligible = emptyList<Int>()
    for (level in contributions.filter { it > 0 }.distinct().sorted()) {
        val members = contributions.indices.filter { contributions[it] >= level }
        val amount = (level - previous) * members.size
        previous = level
        if (members.size == 1) {
            val seat = members.single()
            returned[seat] += amount
            paid[seat] += amount
            continue
        }
        val eligible = members.filterNot { folded[it] }
        require(eligible.isNotEmpty()) { "Pot has no eligible player" }
        val best = eligible.maxOf { ranks[it] }
        val winners = eligible.filter { ranks[it] == best }
            .sortedBy { (it - button - 1 + paid.size) % paid.size }
        // A folded player's smaller contribution doesn't create a new side
        // pot. Pool those layers before splitting, so odd chips go out once.
        if (eligible == previousEligible) {
            pots[pots.lastIndex] = PokerPot(pots.last().amount + amount, winners)
        } else {
            pots.add(PokerPot(amount, winners))
        }
        previousEligible = eligible
    }
    for ((amount, winners) in pots) {
        winners.forEachIndexed { i, seat ->
            paid[seat] += amount / winners.size + if (i < amount % winners.size) 1 else 0
        }
    }
    return PokerSettlement(paid, returned, pots)
}

internal fun Int.pokerDelta() = if (this > 0) "+$this" else toString()

internal fun PokerGame.settleHand(reveal: Boolean) {
    val ranks = seats.map {
        if (!reveal || it.folded) PokerRank(-1, "") else pokerRank(it.hole + board)
    }
    val result = settlePokerPots(seats.map { it.total }, seats.map { it.folded }, ranks, button)
    val net = seats.indices.map { result.paid[it] - seats[it].total }
    val details = mutableListOf<String>()
    result.pots.forEachIndexed { i, pot ->
        val label = if (i == 0) "Main pot" else "Side pot $i"
        val names = pot.winners.joinToString(" + ") { seats[it].name }
        val handName = if (reveal) ranks[pot.winners.first()].title else "Others folded"
        details.add("$label ${pot.amount}  ·  $names\n$handName")
    }
    seats.forEachIndexed { i, seat ->
        seat.stack += result.paid[i]
        seat.total = 0
        seat.streetBet = 0
        seat.lastAction = when {
            seat.folded -> "Folded"
            reveal -> ranks[i].title
            else -> "Won by folds"
        }
        seat.expression = when {
            net[i] > 0 -> 3
            net[i] < 0 -> 1
            else -> 0
        }
        if (result.returned[i] > 0) details.add("${seat.name}  ·  ${result.returned[i]} uncalled chips returned")
    }
    val main = result.pots.firstOrNull()?.winners.orEmpty()
    val mainSeat = main.firstOrNull() ?: seats.indexOfFirst { !it.folded }
    val split = result.pots.any { it.winners.size > 1 && 0 in it.winners }
    val heading = when {
        seats[0].folded -> "FOLDED"
        split -> "SPLIT"
        net[0] > 0 -> "WON"
        net[0] < 0 -> "LOST"
        else -> "EVEN"
    }
    val name = if (main.size > 1) "Split pot" else seats[mainSeat].name
    val win = if (reveal) ranks[mainSeat].title else "Others folded"
    message = "$name  ·  $win"
    log.add("Summary $heading")
    log.add("Main $mainSeat")
    log.add("Details " + details.joinToString("\n\n"))
    log.add("Net ${net[0]}")
    active = false
    showdown = reveal
    actor = -1
}

internal fun PokerGame.completedNet(): Int? =
    if (active || !seated) null else log.lastOrNull()?.removePrefix("Net ")?.toIntOrNull()

internal fun PokerGame.summaryField(label: String): String? =
    log.lastOrNull { it.startsWith("$label ") }?.substringAfter(' ')

// Show one exact five-card combination, even on a split or when the board plays.
internal fun PokerGame.winningFive(): Set<Card> {
    if (!showdown || active || board.size != 5) return emptySet()
    val seat = summaryField("Main")?.toIntOrNull()?.let { seats.getOrNull(it) } ?: return emptySet()
    if (seat.folded || seat.hole.size != 2) return emptySet()
    val cards = seat.hole + board
    val rank = pokerRank(cards)
    for (i in 0 until cards.lastIndex) for (j in i + 1..cards.lastIndex) {
        val five = cards.filterIndexed { index, _ -> index != i && index != j }
        if (pokerRank(five) == rank) return five.toSet()
    }
    return emptySet()
}

// Snapshot public information and the bot's own two cards before leaving the
// UI thread. Chips it can't match aren't part of the pot odds for its call.
internal fun PokerGame.planBot(tier: Int): () -> PokerDecision {
    val seat = seats[actor]
    val cap = seat.total + seat.stack
    val eligiblePot = seats.sumOf { minOf(it.total, cap) }
    val info = observation(actor).copy(pot = eligiblePot)
    val style = seat.personality
    val random = Random(rng.nextLong())
    return { decidePoker(info, style, random, tier) }
}

internal fun PokerGame.playBot(decision: PokerDecision) {
    if (!active || actor <= 0) return
    val seat = seats[actor]
    seat.tell = decision.tell
    seat.expression = decision.expression
    if (!act(decision.action, decision.target)) act(PokerAction.CALL)
}
