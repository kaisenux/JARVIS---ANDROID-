package com.kaisen.jarvis

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class JarvisAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { super.onServiceConnected(); active = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (active === this) active = null
        return super.onUnbind(intent)
    }
    override fun onDestroy() { if (active === this) active = null; super.onDestroy() }

    companion object {
        @Volatile private var active: JarvisAccessibilityService? = null
        const val BACK = "back"
        const val HOME = "home"
        const val NOTIFICATIONS = "notifications"
        const val QUICK_SETTINGS = "quick_settings"
        fun connected() = active != null
        fun approved(action: String): Boolean {
            val service = active ?: return false
            val global = when (action) {
                BACK -> GLOBAL_ACTION_BACK
                HOME -> GLOBAL_ACTION_HOME
                NOTIFICATIONS -> GLOBAL_ACTION_NOTIFICATIONS
                QUICK_SETTINGS -> GLOBAL_ACTION_QUICK_SETTINGS
                else -> return false
            }
            return service.performGlobalAction(global)
        }
    }
}
