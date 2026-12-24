package com.d1inthechamber.blackjack

import org.junit.Assert.*
import org.junit.Test

class SmartHintTest {
    private fun empty(draw: Int = 1) = SolitaireGame(draw).apply {
        stock.clear()
        waste.clear()
        columns.forEach { it.clear() }
        hidden.fill(0)
    }

    private fun applyPlan(game: SolitaireGame, steps: List<SolitaireStep>) {
        for (step in steps) {
            when (step) {
                is SolitaireStep.Move -> assertTrue(game.move(step.pick, step.dest))
                SolitaireStep.Stock -> assertTrue(game.draw())
            }
        }
    }

    @Test fun reverseFoundationToRevealWithoutSuggestingAnImmediateUndo() {
        val g = empty()
        g.foundations[0].addAll(listOf(Card("A","♣"), Card("2","♣"), Card("3","♣")))
        g.columns[1].add(Card("4","♥"))
        g.columns[0].addAll(listOf(Card("5","♠"), Card("2","♥")))
        g.hidden[0] = 1
        val before = g.snapshot()
        val advice = solitaireAdvice(before, 1)
        assertEquals(before, g.snapshot())
        assertFalse(g.canUndo)
        assertEquals(listOf(
            SolitaireStep.Move(SolitairePick(7, 2), 1),
            SolitaireStep.Move(SolitairePick(0, 1), 1)
        ), advice.steps)
        applyPlan(g, advice.steps)
        assertEquals(0, g.hidden[0])
    }

    @Test fun drawThreeHintsRecycleThenDrawOnlyExposedCards() {
        val g = empty(3)
        g.waste.addAll(listOf(Card("5","♠"), Card("3","♥"), Card("A","♠"), Card("6","♣")))
        val advice = solitaireAdvice(g.snapshot(), 3)
        assertEquals(listOf(SolitaireStep.Stock, SolitaireStep.Stock,
            SolitaireStep.Move(SolitairePick(-1, 2), 7)), advice.steps)
        applyPlan(g, advice.steps)
        assertEquals(Card("A","♠"), g.foundations[0].single())
    }

    @Test fun noHintForReversibleLoopsOrUnreachableWaste() {
        val g = empty(3)
        g.columns[0].add(Card("4","♥"))
        g.foundations[0].addAll(listOf(Card("A","♣"), Card("2","♣"), Card("3","♣")))
        g.stock.addAll(listOf(Card("8","♥"), Card("A","♦"), Card("7","♣")))
        val result = solitaireAdvice(g.snapshot(), 3)
        assertEquals(SolitaireProgress.BLOCKED, result.progress)
        assertTrue(result.steps.isEmpty())
        assertTrue(solitaireAdvice(g.snapshot(), 3, 1).steps.isEmpty())
    }

    @Test fun revealBeatsAnUnrelatedDrawAndAnEntireKingStackShuffle() {
        val g = empty()
        g.columns[0].addAll(listOf(Card("K","♠"), Card("Q","♥")))
        g.columns[1].addAll(listOf(Card("3","♠"), Card("J","♣"), Card("10","♦")))
        g.hidden[1] = 1
        g.stock.add(Card("A","♦"))
        val hint = solitaireAdvice(g.snapshot(), 1)
        assertEquals(SolitaireStep.Move(SolitairePick(1, 1), 0), hint.steps.single())
        applyPlan(g, hint.steps)
        assertEquals(0, g.hidden[1])
    }

    @Test fun diceBounceAtDifferentTimesAndSettleWithoutAJump() {
        for (i in 0..1) {
            var previous = 0f
            for (n in 0..1000) {
                val flight = dieFlight(n / 1000f, i)
                assertTrue(flight.travel >= previous)
                assertTrue(flight.lift in 0f..1.00001f)
                previous = flight.travel
            }
            assertEquals(0f, dieFlight(0f, i).travel, .0001f)
            assertEquals(1f, dieFlight(1f, i).travel, .0001f)
            assertEquals(0f, dieFlight(1f, i).lift, .0001f)
            assertTrue(dieFlight(.94f, i).lift < dieFlight(.72f, i).lift)
        }
        assertEquals(0f, dieFlight(.55f, 0).lift, .0001f)
        assertTrue(dieFlight(.55f, 1).lift > 0f)
    }
}
