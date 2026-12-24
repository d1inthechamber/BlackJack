package com.d1inthechamber.blackjack

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.util.Random

class Poker38Test {
    private fun cards(names: String) = names.split(" ").map { Card(it.dropLast(1), it.takeLast(1)) }

    private fun headsUp(boardCards: String, contribution: Int): PokerGame = PokerGame(Random(8)).apply {
        sit(500, 0)
        startHand()
        board = cards(boardCards).toMutableList()
        seats[0].hole = cards("2♣ 3♥")
        seats[1].hole = cards("A♠ A♣")
        seats[0].total = 500
        seats[1].total = contribution
        seats[0].stack = 0
        seats[1].stack = 0
        seats[2].folded = true
        seats[3].folded = true
    }

    @Test fun uncalledReturnIsNotAWin() {
        val g = headsUp("4♦ 7♣ 8♠ 10♣ K♦", 100)
        g.settleHand(true)
        assertEquals(400, g.seats[0].stack)
        assertEquals(215, g.seats[1].stack)
        assertEquals(-100, g.completedNet()!!)
        assertEquals("LOST", g.summaryField("Summary"))
        assertTrue(g.summaryField("Details")!!.contains("400 uncalled chips returned"))
        assertEquals(cards("A♠ A♣ K♦ 10♣ 8♠").toSet(), g.winningFive())
        assertEquals(1, g.seats[0].expression)
        assertEquals(0, g.pot)
    }

    @Test fun boardSplitRestoresSummaryAndClearsOnDeal() {
        val g = headsUp("9♦ 10♦ J♦ Q♦ K♦", 500)
        g.seats.drop(2).forEach { it.total = 0 }
        g.settleHand(true)
        val bytes = ByteArrayOutputStream()
        ObjectOutputStream(bytes).use { it.writeObject(g) }
        val restored = ObjectInputStream(ByteArrayInputStream(bytes.toByteArray())).use { it.readObject() as PokerGame }
        assertEquals("SPLIT", restored.summaryField("Summary"))
        assertEquals(0, restored.completedNet()!!)
        assertEquals(0, restored.seats[0].expression)
        assertEquals(restored.board.toSet(), restored.winningFive())
        restored.startHand()
        assertNull(restored.completedNet())
        assertTrue(restored.winningFive().isEmpty())
    }

    @Test fun foldSettlesWithoutRevealingCards() {
        val g = PokerGame(Random(6))
        g.sit(500, 0)
        g.startHand()
        assertTrue(g.act(PokerAction.RAISE, 100))
        repeat(3) { assertTrue(g.act(PokerAction.FOLD)) }
        assertEquals(15, g.completedNet()!!)
        assertTrue(g.winningFive().isEmpty())
        assertFalse(g.showdown)
        assertEquals(515, g.cashOut())
        g.sit(500, 0)
        assertNull(g.completedNet())
    }

    @Test fun foldedBetsDoNotSplitOddChipsTwice() {
        val result = settlePokerPots(listOf(10, 10, 1, 2), listOf(false, false, true, true),
            List(4) { PokerRank(2L, "Tie") }, 0)
        assertEquals(listOf(11, 12, 0, 0), result.paid)
        assertEquals(1, result.pots.size)
    }

    @Test fun sidePotAndUncalledAmountAreSeparate() {
        val result = settlePokerPots(listOf(500, 100, 250, 50), listOf(false, false, false, true),
            listOf(2L, 4L, 1L, 5L).map { PokerRank(it, "Rank") }, 1)
        assertEquals(listOf(550, 350, 0, 0), result.paid)
        assertEquals(listOf(250, 0, 0, 0), result.returned)
        assertEquals(listOf(350, 300), result.pots.map { it.amount })
    }

    @Test fun highTierDecisionDoesNotInspectOtherHandsOrDeck() {
        fun prepare() = PokerGame(Random(6)).apply { sit(500, 0); startHand(); act(PokerAction.CALL) }
        val a = prepare()
        val b = prepare()
        b.seats[0].hole = cards("A♠ A♣")
        b.deck.reverse()
        assertEquals(a.planBot(7).invoke(), b.planBot(7).invoke())
    }
}
