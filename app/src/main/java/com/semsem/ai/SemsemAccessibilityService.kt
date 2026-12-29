package com.semsem.ai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional service. It does not click or type on its own: it is only here so a
 * future version can read the screen of an app the user explicitly asked about,
 * after the user approves the step inside SEMSEM AI.
 */
class SemsemAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally inactive in 1.0.0.
    }

    override fun onInterrupt() {}
}
