package com.d1inthechamber.blackjack

import org.junit.Assert.*
import org.junit.Test

class DealerLinesTest {
    private fun cards(vararg ranks: String) = ranks.map { Card(it, "♣") }
    private val dealer = cards("10", "8")
    private val win = PlayerHand(cards("9", "10"), 25, fromSplit = true)
    private val loss = PlayerHand(cards("9", "3", "5"), 50, doubled = true, fromSplit = true)
    private val push = PlayerHand(cards("9", "9"), 25, fromSplit = true)

    @Test fun splitReportsAllHandsAndTheActualChipChange() {
        val mixed = summarizeRound(listOf(win, loss), dealer)
        assertEquals("ROUND NET  -25 CHIPS", roundNetLabel(mixed))
        assertEquals("1 win · 1 loss", roundHeadline(mixed))
        val three = summarizeRound(listOf(win, loss, push), dealer)
        assertEquals("1 win · 1 loss · 1 push", roundHeadline(three))
        assertEquals("ROUND NET  -25 CHIPS", roundNetLabel(three))
        val even = summarizeRound(listOf(win, PlayerHand(cards("9", "7"), 25, fromSplit = true)), dealer)
        assertEquals("ROUND NET  0 CHIPS", roundNetLabel(even))
        assertEquals("1 win · 1 loss", roundHeadline(even))
        for (room in RoomStyle.entries) {
            assertEquals(dealerLine(room, summarizeRound(listOf(loss), dealer), 1), dealerLine(room, mixed, 1))
            assertEquals(dealerLine(room, summarizeRound(listOf(push), dealer), 1), dealerLine(room, even, 1))
        }
    }

    @Test fun naturalAndSplitTwentyOneHaveDifferentMessagesAndPayouts() {
        val natural = summarizeRound(listOf(PlayerHand(cards("A", "K"), 25)), dealer)
        val split = summarizeRound(listOf(PlayerHand(cards("A", "K"), 25, fromSplit = true)), dealer)
        assertEquals("BLACKJACK! 3:2 payout", roundHeadline(natural))
        assertEquals("ROUND NET  +37.5 CHIPS", roundNetLabel(natural))
        assertEquals("ROUND NET  +25 CHIPS", roundNetLabel(split))
        assertFalse(roundHeadline(split).contains("BLACKJACK"))
        for (room in RoomStyle.entries) assertNotEquals(dealerLine(room, natural, 1), dealerLine(room, split, 1))
    }

    @Test fun eachDealerHasTheirOwnVoiceAndUsesOnlyExistingFrames() {
        val results = listOf(
            summarizeRound(listOf(win), dealer),
            summarizeRound(listOf(loss), dealer),
            summarizeRound(listOf(push), dealer),
            summarizeRound(listOf(PlayerHand(cards("A", "K"), 25)), dealer),
            summarizeRound(listOf(win), cards("10", "6", "9")),
            summarizeRound(listOf(PlayerHand(cards("9", "6", "10"), 25)), dealer)
        )
        for (result in results) for (round in 1..2) {
            val lines = RoomStyle.entries.map { dealerLine(it, result, round) }
            assertEquals(RoomStyle.entries.size, lines.distinct().size)
            assertTrue(lines.all { it.isNotBlank() && it.length <= 32 })
        }
        for (room in RoomStyle.entries) for (mood in DealerMood.entries) {
            val reaction = dealerReaction(room, mood)
            assertTrue(reaction.poses.isNotEmpty())
            if (mood == DealerMood.IDLE) assertEquals(listOf(0), reaction.poses)
            else assertTrue(reaction.poses.all { it in 6..11 })
            assertTrue(reaction.beatMillis * reaction.poses.size in 1L..2000L)
        }
    }
}
