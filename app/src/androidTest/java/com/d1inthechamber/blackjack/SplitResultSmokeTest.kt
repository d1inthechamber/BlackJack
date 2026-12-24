package com.d1inthechamber.blackjack

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SplitResultSmokeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun mixedSplitShowsTheLossAfterDoublingTheSecondHand() {
        val model = ViewModelProvider(rule.activity)[BlackjackViewModel::class.java]
        rule.runOnUiThread { model.startNew() }
        val previousRoom = model.room
        try {
            // Split nines against 18. Stand on 19 and double 12 into 17.
            val cards = listOf(Card("9","♥"), Card("10","♠"), Card("9","♦"), Card("8","♣"),
                Card("K","♠"), Card("3","♣"), Card("5","♥"))
            rule.runOnUiThread {
                model.selectRoom(RoomStyle.VEGAS)
                model.game = BlackjackState(Deck(singlePack() + singlePack() + cards.reversed())).apply {
                    addBet(25)
                    beginDeal()
                    repeat(4) { dealNextCard() }
                    split()
                    stand()
                }
            }
            rule.onNodeWithText("BLACKJACK").performScrollTo().performClick()
            rule.onNodeWithTag("cartoon-dealer").assertIsDisplayed()
            // The sprite sheet is decoded by a background worker.
            Thread.sleep(500)
            rule.waitForIdle()
            rule.onNodeWithText("DOUBLE").assertIsEnabled()
            // Hold the result on screen while UiAutomation captures the actual window.
            rule.mainClock.autoAdvance = false
            rule.onNodeWithText("DOUBLE").performClick()
            rule.mainClock.advanceTimeByFrame()
            rule.mainClock.advanceTimeBy(2450)
            rule.waitForIdle()
            rule.onNodeWithText("975 CHIPS").assertIsDisplayed()
            rule.onNode(hasText("ROUND NET  -25 CHIPS") and hasText("1 WIN · 1 LOSS")).assertIsDisplayed()

            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            clearLauncherDialog()
            assertTrue(automation.rootInActiveWindow?.findAccessibilityNodeInfosByText("isn't responding")?.isEmpty() != false)
            val file = File(rule.activity.getExternalFilesDir(null), "chaos-split-result.png")
            val bitmap = requireNotNull(automation.takeScreenshot())
            try {
                file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                bitmap.recycle()
            }
            automation.executeShellCommand("cp ${file.absolutePath} /sdcard/Download/${file.name}").use { pipe ->
                FileInputStream(pipe.fileDescriptor).use { it.readBytes() }
            }
        } finally {
            rule.mainClock.autoAdvance = true
            rule.runOnUiThread { model.startNew(); model.selectRoom(previousRoom) }
        }
    }
}
