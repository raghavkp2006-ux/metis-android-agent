package dev.metis.agent

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.UiAutomation
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.metis.agent.testing.TestSafety

private const val GRANT_TIMEOUT_MS = 15_000L
private const val POLL_MS = 150L

/** Request only the synthetic app's notification permission, without privileged shell grants. */
internal fun requireTestNotifications(activity: Activity? = null) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val target = instrumentation.targetContext
    TestSafety.requireIsolated(target)
    val permission = Manifest.permission.POST_NOTIFICATIONS
    fun granted() = target.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    if (granted()) return

    fun request(host: Activity) {
        TestSafety.requireIsolated(host)
        val label = target.applicationInfo.loadLabel(target.packageManager).toString()
        val automation = instrumentation.uiAutomation
        val info = requireNotNull(automation.serviceInfo)
        val previousFlags = info.flags
        try {
            info.flags = previousFlags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
            instrumentation.runOnMainSync { host.requestPermissions(arrayOf(permission), 1) }
            val deadline = SystemClock.elapsedRealtime() + GRANT_TIMEOUT_MS
            var clicked = false
            while (!granted() && SystemClock.elapsedRealtime() < deadline) {
                if (!clicked) clicked = automation.allowTestNotifications(label)
                SystemClock.sleep(POLL_MS)
            }
            check(granted()) {
                "POST_NOTIFICATIONS denied for ${TestSafety.TARGET}. " +
                    "Allow button clicked: $clicked. Check the notification dialog and device policy."
            }
        } finally {
            info.flags = previousFlags
            automation.serviceInfo = info
        }
        instrumentation.waitForIdleSync()
    }

    if (activity != null) {
        request(activity)
    } else {
        ActivityScenario.launch(DesignSystemTestActivity::class.java).use { scenario ->
            lateinit var host: Activity
            scenario.onActivity { host = it }
            request(host)
        }
    }
}

private fun UiAutomation.allowTestNotifications(label: String): Boolean {
    // After other screen tests the active accessibility root can still refer to the previous activity.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) clearCache()
    val root = windows.firstOrNull { it.isFocused }?.root ?: rootInActiveWindow ?: return false
    val controller = root.packageName?.toString() ?: return false
    if (controller != "com.android.permissioncontroller" && controller != "com.google.android.permissioncontroller") {
        return false
    }
    if (root.findAccessibilityNodeInfosByText(label).none { it.isVisibleToUser }) return false
    val button = root.findAccessibilityNodeInfosByViewId("$controller:id/permission_allow_button")
        .singleOrNull { it.isVisibleToUser && it.isEnabled && it.isClickable }
    return button?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
}
