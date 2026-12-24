package com.d1inthechamber.blackjack

/** A split can have a winning hand and a negative net, especially after a double. */
internal fun roundHeadline(summary: RoundSummary): String {
    val hands = summary.hands
    if (hands.size > 1) {
        val losses = hands.count { it.result == HandResult.LOSE }
        val pushes = hands.count { it.result == HandResult.PUSH }
        val wins = hands.size - losses - pushes
        return listOfNotNull(
            if (wins == 1) "1 win" else if (wins > 1) "$wins wins" else null,
            if (losses == 1) "1 loss" else if (losses > 1) "$losses losses" else null,
            if (pushes == 1) "1 push" else if (pushes > 1) "$pushes pushes" else null
        ).joinToString(" · ")
    }
    val hand = hands.first()
    return when (hand.result) {
        HandResult.BLACKJACK -> "BLACKJACK! 3:2 payout"
        HandResult.WIN -> if (score(summary.dealer) > 21) "DEALER BUSTS — YOU WIN!" else "You win!"
        HandResult.PUSH -> "Push — bet returned"
        HandResult.LOSE -> when {
            score(hand.cards) > 21 -> "Player busts"
            blackjack(summary.dealer) -> "Dealer blackjack"
            else -> "Dealer wins"
        }
    }
}

internal fun roundNetLabel(summary: RoundSummary): String {
    val net = summary.net
    return "ROUND NET  ${if (net > 0) "+" else ""}${formatChips(net)} CHIPS"
}

private class DealerScript(
    val natural: String,
    val dealerBust: String,
    val playerBust: String,
    val even: String,
    val playerWins: List<String>,
    val houseWins: List<String>
)

private val scripts = mapOf(
    RoomStyle.VEGAS to DealerScript(
        natural = "Two cards. That’s class.",
        dealerBust = "There goes my tip.",
        playerBust = "One card too many, pal.",
        even = "Call it a wash.",
        playerWins = listOf("You read me like a menu.", "Don’t tell my boss."),
        houseWins = listOf("I’ve still got it.", "The suit pays for itself.")
    ),
    RoomStyle.CARNIVAL to DealerScript(
        natural = "A natural! Cue the brass!",
        dealerBust = "There goes my tightrope act.",
        playerBust = "Over the edge you go!",
        even = "A dead heat, folks!",
        playerWins = listOf("Take a bow, superstar!", "You stole my spotlight!"),
        houseWins = listOf("And for my final trick…", "Hear that crowd roar!")
    ),
    RoomStyle.EGYPT to DealerScript(
        natural = "Carve that hand in stone.",
        dealerBust = "My kingdom for a smaller card.",
        playerBust = "You flew too near the sun.",
        even = "The scales are level.",
        playerWins = listOf("The treasury is yours.", "A royal hand, indeed."),
        houseWins = listOf("The crown stays here.", "So it is written.")
    ),
    RoomStyle.IRON to DealerScript(
        natural = "Two cards. Perfect fit.",
        dealerBust = "Blew the boiler again.",
        playerBust = "Too much pressure.",
        even = "Balanced to the ounce.",
        playerWins = listOf("Clean work.", "You found a loose rivet."),
        houseWins = listOf("Right on schedule.", "Back to the ledger.")
    ),
    RoomStyle.WEST to DealerScript(
        natural = "Twenty-one on the first take.",
        dealerBust = "I missed my exit.",
        playerBust = "Ran that last red light.",
        even = "We’re on the same beat.",
        playerWins = listOf("Smooth as the coast road.", "That’s your track."),
        houseWins = listOf("Still in the groove.", "That’s my side of the tape.")
    ),
    RoomStyle.PUNK to DealerScript(
        natural = "Two chords. Whole song.",
        dealerBust = "I blew the amp.",
        playerBust = "You snapped a string.",
        even = "Same noise, different band.",
        playerWins = listOf("Fine. You headline.", "That riff was filthy."),
        houseWins = listOf("My mic, my stage.", "That woke the neighbours.")
    ),
    RoomStyle.GREEN to DealerScript(
        natural = "First round knockout!",
        dealerBust = "I swung too wide.",
        playerBust = "Way past the ropes.",
        even = "The judges call it even.",
        playerWins = listOf("That one rattled me.", "You earned that belt."),
        houseWins = listOf("Still the champ.", "I saw that opening.")
    )
)

/** Cosmetic only. Reopening a saved result never consumes any of the game's random draws. */
internal fun dealerLine(room: RoomStyle, summary: RoundSummary, round: Int): String {
    val script = scripts.getValue(room)
    val single = summary.hands.singleOrNull()
    return when {
        summary.net == 0.0 -> script.even
        single?.result == HandResult.BLACKJACK -> script.natural
        single != null && score(single.cards) > 21 -> script.playerBust
        single != null && score(summary.dealer) > 21 -> script.dealerBust
        summary.net > 0 -> script.playerWins[round and 1]
        else -> script.houseWins[round and 1]
    }
}
