package com.d1inthechamber.blackjack

import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class UpgradeSmokeTest {
    @Test fun walletAndActivePotRestoreFromTheSameAtomicSnapshot() {
        val application=ApplicationProvider.getApplicationContext<android.app.Application>()
        val model=BlackjackViewModel(application)
        model.startNew()
        assertTrue(model.beginCrapsHand())
        val beforeRoll=BlackjackViewModel(application)
        assertEquals(975.0,beforeRoll.game.bankroll,0.0)
        assertEquals(50,beforeRoll.craps.centerPot)
        assertTrue(beforeRoll.craps.active)
        assertTrue(beforeRoll.beginCrapsHand())
        assertEquals(975.0,beforeRoll.game.bankroll,0.0)
        beforeRoll.shootCraps(3,4)
        val paid=BlackjackViewModel(application)
        assertEquals(1025.0,paid.game.bankroll,0.0)
        assertEquals(CrapsWinner.PLAYER,paid.craps.winner)
        paid.shootCraps(3,4)
        assertEquals(1025.0,paid.game.bankroll,0.0)
        paid.finishCrapsCollection()
        val collected=BlackjackViewModel(application)
        assertEquals(0,collected.craps.centerPot)
        assertEquals(1025.0,collected.game.bankroll,0.0)
    }

    @Test fun suppliedAtlasesDecodeWithUsableTransparency() {
        val context=ApplicationProvider.getApplicationContext<android.app.Application>()
        for(id in listOf(R.drawable.craps_hands,R.drawable.craps_banknote,R.drawable.slot_symbols)) {
            val bitmap=android.graphics.BitmapFactory.decodeResource(context.resources,id)
            assertNotNull(bitmap)
            assertTrue(bitmap.hasAlpha())
            assertTrue(android.graphics.Color.alpha(bitmap.getPixel(0,0))<8)
            val alphaSamples=(0 until bitmap.height step 8).sumOf { y ->
                (0 until bitmap.width step 8).count { x -> android.graphics.Color.alpha(bitmap.getPixel(x,y))>200 }
            }
            assertTrue("Artwork must contain real visible pixels",alphaSamples>1000)
            bitmap.recycle()
        }
    }

    @Test fun v32CasinoArchiveLoadsWithDefaultSidecarGame() {
        val application=ApplicationProvider.getApplicationContext<android.app.Application>()
        val files=application.filesDir
        listOf("casino-chaos-session-v2.bin","casino-chaos-session-v2.bin.bak","casino-chaos-session-v2.bin.new").forEach {
            File(files,it).delete()
        }
        listOf("casino-chaos-craps-v1.bin","casino-chaos-craps-v1.bin.bak","casino-chaos-craps-v1.bin.new").forEach{
            File(files,it).delete()
        }
        val blackjack=BlackjackState().also{it.bankroll=713.5;it.addBet(25)}
        val casino=CasinoState().also{it.lastGame="POKER";it.slots.spins=9}
        CasinoStore(application).save(blackjack,casino)

        val upgraded=BlackjackViewModel(application)

        assertEquals(713.5,upgraded.game.bankroll,0.0)
        assertEquals(25,upgraded.game.bet)
        assertEquals("POKER",upgraded.casino.lastGame)
        assertEquals(9,upgraded.casino.slots.spins)
        assertEquals(25,upgraded.craps.bet)
        assertEquals(0,upgraded.craps.rolls)
        assertFalse(upgraded.craps.active)
    }

    @Test fun careerRestoresItsWalletAndCreditsEachSettledRoundExactlyOnce() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val initial = BlackjackViewModel(app)
        initial.startNew()
        val previousRoom = initial.room
        try {
            initial.selectRoom(RoomStyle.PUNK)
            // Model a pre-career session. Use three identical naturals to distinguish
            // a genuinely new result from repeated saves of the same settled round.
            val natural = listOf(Card("A", "♥"), Card("10", "♣"), Card("K", "♠"), Card("8", "♦"))
            val shoe = singlePack() + singlePack() + (natural + natural + natural).reversed()
            val game = BlackjackState(Deck(shoe)).also { it.bankroll = 713.5 }
            val casino = CasinoState().also { it.slots = SlotsGame(java.util.Random(17)) }
            val store = CasinoStore(app)
            store.save(game, casino, CrapsGame())
            assertNull(requireNotNull(store.loadSession()).profile)

            fun deal(model: BlackjackViewModel) {
                model.game.newRound()
                model.game.addBet(25)
                model.game.beginDeal()
                assertFalse(model.canChangeMode)
                val mode = model.profile.active
                model.toggleCareer()
                assertEquals(mode, model.profile.active)
                repeat(4) { model.game.dealNextCard() }
                assertTrue(model.game.finished)
                assertEquals(37.5, requireNotNull(model.game.lastRound).net, 0.0)
            }

            val first = BlackjackViewModel(app)
            assertEquals(FloorProfile(), first.profile)
            assertEquals(713.5, first.game.bankroll, 0.0)
            first.toggleCareer()
            first.selectRoom(RoomStyle.GREEN)
            assertEquals(RoomStyle.VEGAS, first.room)
            deal(first)
            first.nextVenue()
            assertEquals(1, first.careerTier)
            first.save()
            val resumed = BlackjackViewModel(app)
            resumed.game.clearBet()
            resumed.save()
            assertEquals(751.0, resumed.game.bankroll, 0.0)
            assertEquals(1, resumed.profile.tables.getValue("BLACKJACK").rounds)
            assertEquals(mapOf("BLACKJACK" to 1), resumed.profile.marks)

            resumed.toggleCareer()
            assertEquals(RoomStyle.PUNK, resumed.room)
            deal(resumed)
            val back = BlackjackViewModel(app)
            assertEquals(0, back.careerTier)
            assertEquals(788.5, back.game.bankroll, 0.0)
            assertEquals(2, back.profile.tables.getValue("BLACKJACK").rounds)
            assertEquals(mapOf("BLACKJACK" to 1), back.profile.marks)
            back.toggleCareer()
            assertEquals(RoomStyle.VEGAS, back.room)
            deal(back)
            assertEquals(826.0, back.game.bankroll, 0.0)
            assertEquals(3, back.profile.tables.getValue("BLACKJACK").rounds)
            assertTrue(back.profile.cleared)
            back.nextVenue()

            val second = BlackjackViewModel(app)
            assertEquals(2, second.careerTier)
            assertEquals(RoomStyle.CARNIVAL, second.room)
            assertTrue(second.profile.marks.isEmpty())
            second.shootCraps(3, 4)
            assertFalse(second.canChangeMode)
            val paid = BlackjackViewModel(app)
            paid.shootCraps(3, 4)
            paid.finishCrapsCollection()
            assertEquals(851.0, paid.game.bankroll, 0.0)
            assertEquals(1, paid.profile.tables.getValue("CRAPS").rounds)
            var expected = 851.0
            repeat(4) {
                paid.change {
                    val slots = paid.casino.slots
                    paid.game.bankroll -= slots.bet
                    paid.game.bankroll += slots.spin()
                    expected += slots.returned - slots.bet
                }
                paid.save()
            }
            val finalModel = BlackjackViewModel(app)
            assertEquals(expected, finalModel.game.bankroll, 0.0)
            assertEquals(4, finalModel.profile.tables.getValue("SLOTS").rounds)
            assertEquals(mapOf("CRAPS" to 1, "SLOTS" to 4), finalModel.profile.marks)
            assertTrue(finalModel.profile.cleared)
            finalModel.toggleCareer()
            assertEquals(RoomStyle.PUNK, finalModel.room)
        } finally {
            val reset = BlackjackViewModel(app)
            reset.startNew()
            reset.selectRoom(previousRoom)
            CasinoStore.flush()
        }
    }
}
