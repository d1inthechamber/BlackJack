package com.d1inthechamber.blackjack

import org.junit.Assert.*
import org.junit.Test

class SlotRevealTest {
    @Test fun aSpinShowsOnlyTheStakeUntilTheReelsStop() {
        for (payout in listOf(0, 20, 50, 80, 150, 300, 600)) {
            val settled = 990.5 + payout
            assertEquals(990.5,slotDisplayBank(settled,payout,true),0.0)
            assertEquals(settled,slotDisplayBank(settled,payout,false),0.0)
        }
    }
    @Test fun highlightsOnlyTheWinningSymbols() {
        fun marked(vararg reels: Int) = reels.indices.filter { winningReel(reels.toList(),it) }
        assertEquals(listOf(0,2),marked(0,2,0))
        assertEquals(listOf(0,1,2),marked(4,4,4))
        assertTrue(marked(1,0,1).isEmpty())
    }
}
