package com.d1inthechamber.blackjack

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.junit.Assert.*
import org.junit.Test

class CareerTest {
    @Test fun freePlayKeepsRecordsWithoutCreditingOrAdvancingTheTour() {
        val free = FloorProfile().result("BLACKJACK", 37.5).result("BLACKJACK", 25.0)
        assertEquals(2, free.tables.getValue("BLACKJACK").wins)
        assertTrue(free.marks.isEmpty())
        assertFalse(free.cleared)
        assertEquals(free, free.advance())

        val active = free.copy(active = true)
            .result("BLACKJACK", -25.0).result("BLACKJACK", 0.0)
            .result("POKER", 30.0).result("BLACKJACK", 10.0)
        assertEquals(mapOf("BLACKJACK" to 1), active.marks)
        assertEquals(active, active.advance())
        val paused = active.copy(active = false).result("BLACKJACK", 20.0)
        assertEquals(active.marks, paused.marks)
        val cleared = paused.copy(active = true).result("BLACKJACK", 10.0)
        assertTrue(cleared.cleared)
        assertEquals(5, cleared.tables.getValue("BLACKJACK").wins)
        val pausedAtExit = cleared.copy(active = false)
        assertEquals(pausedAtExit, pausedAtExit.advance())
    }

    @Test fun tourRequiresEveryGoalCapsEachCounterAndEndsAtTheLastRoom() {
        assertEquals(7, tour.size)
        var profile = FloorProfile(active = true)
        for ((stage, goals) in tour.withIndex()) {
            assertEquals(stage, profile.stage)
            assertTrue(profile.marks.isEmpty())
            for (goal in goals) {
                assertTrue(goal.game in floorGames)
                assertFalse(profile.cleared)
                assertEquals(profile, profile.advance())
                if (goal.game == "SOLITAIRE") {
                    profile = profile.reveal(goal.target + 1)
                } else {
                    // Non-winning spins count. Wins at any other table must meet its own target.
                    val net = if (goal.winsOnly) 10.0 else -10.0
                    repeat(goal.target + 1) { profile = profile.result(goal.game, net) }
                }
                assertEquals(goal.target, profile.count(goal))
            }
            assertTrue(profile.cleared)
            assertEquals(stage == tour.lastIndex, profile.champion)
            val next = profile.advance()
            assertEquals(profile.tables, next.tables)
            if (profile.champion) assertEquals(profile, next)
            profile = next
        }
        assertTrue(profile.champion)
        assertEquals(floorGames.filter { it != "SOLITAIRE" }.toSet(), profile.tables.keys)
    }

    @Test fun solitaireUsesTheBestSingleDealAndAbandonmentIsNotADraw() {
        val free = FloorProfile(stage = 3)
        assertEquals(free, free.reveal(8))
        val partial = free.copy(active = true).reveal(4).reveal(3).reveal(4)
            .result("SOLITAIRE", 0.0, abandoned = true).reveal(5)
        assertEquals(mapOf("SOLITAIRE" to 5), partial.marks)
        assertEquals(0, partial.tables.getValue("SOLITAIRE").draws)
        val complete = partial.reveal(8).result("SOLITAIRE", 100.0, moves = 98)
            .result("SOLITAIRE", 100.0, moves = 72).result("SOLITAIRE", 100.0, moves = 91)
        assertEquals(mapOf("SOLITAIRE" to 8), complete.marks)
        assertFalse(complete.cleared)
        val record = complete.tables.getValue("SOLITAIRE")
        assertEquals(72, record.fewestMoves)
        assertEquals(4, record.rounds)
        assertEquals(3, record.wins)
    }

    @Test fun statisticsAndPartialTourSurviveSerializationWithFractionalChips() {
        val profile = FloorProfile(active = true, freeRoom = "punk")
            .result("POKER", 10.0).result("POKER", 15.0)
            .result("POKER", 0.0).result("POKER", -10.0)
            .result("BLACKJACK", 37.5)
        val buffer = ByteArrayOutputStream()
        ObjectOutputStream(buffer).use { it.writeObject(profile) }
        val loaded = ObjectInputStream(ByteArrayInputStream(buffer.toByteArray())).use {
            it.readObject() as FloorProfile
        }
        assertEquals(profile, loaded)
        assertEquals(TableRecord(rounds = 4, wins = 2, draws = 1, longest = 2,
            bestWin = 15.0, balanceChange = 15.0), loaded.tables["POKER"])
        assertEquals(37.5, loaded.tables.getValue("BLACKJACK").balanceChange, 0.0)
        assertEquals(mapOf("BLACKJACK" to 1), loaded.marks)
    }
}
