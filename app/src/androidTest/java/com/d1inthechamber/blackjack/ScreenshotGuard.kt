package com.d1inthechamber.blackjack

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import java.io.FileInputStream

// Android 16 emulators sometimes show an OS warning during startup or a display resize.
// Recover only those two known components. Never dismiss a game failure.
internal fun clearLauncherDialog() {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    repeat(5) {
        val root = automation.rootInActiveWindow ?: return
        val message = root.findAccessibilityNodeInfosByText("responding")
            .firstOrNull { it.text?.contains("responding", ignoreCase = true) == true } ?: return
        val title = message.text.toString()
        val choice = when {
            title.contains("System UI", ignoreCase = true) -> "Wait"
            title.contains("Quickstep", ignoreCase = true) -> "Close app"
            else -> error("Unexpected Android dialog: $title")
        }
        val action = root.findAccessibilityNodeInfosByText(choice).firstOrNull()
            ?: error("Missing $choice in $title")
        var target: AccessibilityNodeInfo? = action
        while (target != null && !target.isClickable) target = target.parent
        if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) != true) {
            val bounds = Rect()
            action.getBoundsInScreen(bounds)
            automation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}").use { pipe ->
                FileInputStream(pipe.fileDescriptor).use { it.readBytes() }
            }
        }
        Thread.sleep(650)
    }
    check(automation.rootInActiveWindow?.findAccessibilityNodeInfosByText("responding").isNullOrEmpty()) {
        "Emulator dialog remains over the game"
    }
}
