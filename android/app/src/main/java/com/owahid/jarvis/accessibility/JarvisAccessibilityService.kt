package com.owahid.jarvis.accessibility

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view accessibilityservice.AccessibilityNodeInfo

/**
 * Jarvis Accessibility Service for lock screen and home screen interactions.
 * This service handles:
 * - Lock screen voice commands
 * - Home screen navigation
 * - App launching from home screen
 * - System controls (volume, power, etc.)
 */
class JarvisAccessibilityService : AccessibilityService() {

    private val TAG = "JarvisAccessibility"

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Handle accessibility events
    }

    override fun onBatchEvents(events: List<AccessibilityEvent>?) {
        // Handle batch events
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val eventType = event.eventType
        // Handle different event types for lock screen and home screen

        when (eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> handleViewClicked(event)
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> handleViewFocused(event)
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> handleWindowChanged(event)
        }
    }

    /** Handle view clicked events - for button presses on lock screen */
    private fun handleViewClicked(event: AccessibilityEvent?) {
        if (event == null) return
        source = event.source
        if (source != null) {
            // Look for clickable views that might be on lock screen
            traverseAndInteract(source)
        }
    }

    /** Handle view focused events */
    private fun handleViewFocused(event: AccessibilityEvent?) {
        if (event == null) return
        source = event.source
        if (source != null) {
            // Handle focus changes
        }
    }

    /** Handle window state changed events - for lock screen transitions */
    private fun handleWindowChanged(event: AccessibilityEvent?) {
        if (event == null) return
        // Check for lock screen unlock, home screen, etc.
        val packageName = event.getPackageName()
        if (packageName != null) {
            Log.d(TAG, "Window changed to: $packageName")
            // Could detect when user unlocks the screen or goes to home
        }
    }

    /** Traverse tree and interact with relevant views */
    private fun traverseAndInteract(node: AccessibilityNodeInfo?) {
        if (node == null) return

        // Check if this node is clickable and relevant
        if (node.isClickable && node.contentDescription != null) {
            val text = node.contentDescription.toString()
            // Handle specific lock screen or home screen interactions
            when (text.lowercase()) {
                "unlock" -> {
                    // Simulate unlock action
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                "home" -> {
                    // Go to home screen
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
                else -> {
                    // Click the view
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
            }
        }

        // Recurse children
        node.children?.forEach { traverseAndInteract(it) }
    }

    /** Perform actions based on user voice commands */
    fun performAction(action: String, parameters: Map<String, Any?>? = null) {
        when (action.lowerCase()) {
            "unlock screen" -> {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            "go home" -> {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            "open app" -> {
                parameters?.get("appName")?.let { appName ->
                    val packageName = ANDROID_APPS[appName.toLowerCase()] ?: appName
                    openAppByPackage(packageName)
                }
            }
            "volume up" -> {
                sendKeyEvent(24) // volume up
            }
            "volume down" -> {
                sendKeyEvent(25) // volume down
            }
            "power" -> {
                sendKeyEvent(26) // power
            }
            "take screenshot" -> {
                // This would require additional permissions and capabilities
                sendBroadcast(Intent("com.android.action.SCREEN_CAPTURE"))
            }
        }
    }

    /** Open an app by its package name */
    private fun openAppByPackage(packageName: String) {
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
            intent.addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            intent.setPackage(packageName)
            intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open app: $e")
        }
    }

    /** Send a key event to the device */
    private fun sendKeyEvent(keyCode: Int) {
        try {
            val intent = android.content.Intent(
                android.content.Intent.ACTION_KEY_EVENT,
                android.net.Uri.parse("android.keyevent://$keyCode")
            )
            intent.putExtra("android.intent.extra.KEY_CODE", keyCode)
            sendBroadcast(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send key event: $e")
        }
    }

    override fun onInterrupt() {
        // Called when accessibility service is interrupted
        Log.w(TAG, "Accessibility service interrupted")
    }

    // Android apps map - same as in tools.kt
    private val ANDROID_APPS = mapOf(
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "whatsapp" to "com.whatsapp",
        "camera" to "com.android.camera",
        "settings" to "com.android.settings",
        "maps" to "com.google.android.apps.maps",
        "gmail" to "com.google.android.gm",
        "play store" to "com.android.vending",
        "spotify" to "com.spotify.music",
        "facebook" to "com.facebook.katana",
        "instagram" to "com.instagram.android",
        "telegram" to "org.telegram.messenger",
        "messenger" to "com.facebook.orca"
    )
}