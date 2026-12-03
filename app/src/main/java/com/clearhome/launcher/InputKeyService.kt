package com.clearhome.launcher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Catches the remote's Input button before the TV's own Input bar can, and opens
 * Clear Home's Inputs panel instead. Turned on under Settings > Accessibility > Clear Home Input button.
 */
class InputKeyService : AccessibilityService() {

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_TV_INPUT) return false
        if (event.action == KeyEvent.ACTION_UP) {
            val intent = Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_INPUTS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(intent) }
        }
        // Swallow both the press and the release so the TV's own Input bar doesn't appear.
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    // Android keeps this service running, so it also keeps Clear Home's Screen Mirroring receiver available.
    override fun onServiceConnected() {
        super.onServiceConnected()
        com.clearhome.launcher.mirror.MirrorReceiver.start(this)
    }
}
