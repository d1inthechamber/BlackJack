package com.d1inthechamber.blackjack

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PokerResultSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun riverCheckShowsWinnerAndTheFiveWinningCards() {
        val model = ViewModelProvider(rule.activity)[BlackjackViewModel::class.java]
        rule.runOnUiThread { model.startNew() }
        rule.onNodeWithText("POKER").performScrollTo().performClick()
        rule.onNodeWithTag("poker-buyin").performClick()
        rule.onNodeWithTag("poker-deal").performClick()
        fun cards(s: String) = s.split(" ").map { Card(it.dropLast(1), it.takeLast(1)) }

        // Four players have put in 50 each. Three rivals checked the river.
        // The final action comes from the real CHECK button, including normal
        // hand evaluation, payout, highlights, reactions and the result panel.
        rule.runOnIdle {
            model.change {
                val g = model.casino.poker
                val holes = listOf("A♦ K♦", "Q♠ Q♥", "6♣ 6♥", "A♠ K♣")
                g.board = cards("10♦ 2♣ J♦ 6♠ Q♦").toMutableList()
                g.seats.forEachIndexed { i, seat ->
                    seat.hole = cards(holes[i])
                    seat.stack = 450
                    seat.total = 50
                    seat.streetBet = 0
                    seat.acted = i != 0
                    seat.lastAction = if (i == 0) "" else "Check"
                }
                g.street = 3
                g.button = 0
                g.actor = 0
                g.currentBet = 0
                g.message = "River • You to act"
            }
        }
        rule.onNodeWithTag("poker-call").assertTextEquals("CHECK").performClick()
        rule.onNodeWithTag("poker-pot").assertIsDisplayed().assertTextEquals("You  ·  Straight flush")
        rule.onNodeWithTag("poker-result").assertIsDisplayed().assertTextContains("NET +150", substring = true)
        rule.runOnIdle {
            val g = model.casino.poker
            assertTrue(g.showdown)
            assertEquals(650, g.seats.first().stack)
            assertEquals(cards("10♦ J♦ Q♦ K♦ A♦").toSet(), g.winningFive())
        }
        rule.waitUntil(15000) {
            rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ready"))
                .fetchSemanticsNodes().size == 3
        }
        rule.mainClock.advanceTimeBy(1200)
        rule.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        clearLauncherDialog()
        Thread.sleep(800)
        val image = requireNotNull(automation.takeScreenshot())
        val file = File(rule.activity.getExternalFilesDir(null), "chaos-poker-result.png")
        try {
            file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
        automation.executeShellCommand("cp ${file.absolutePath} /sdcard/Download/chaos-poker-result.png").use { fd ->
            FileInputStream(fd.fileDescriptor).use { it.readBytes() }
        }
        rule.onNodeWithTag("poker-result").performClick()
        rule.onNodeWithText("Main pot winning five\nA♦   K♦   10♦   J♦   Q♦").assertIsDisplayed()
    }
}
