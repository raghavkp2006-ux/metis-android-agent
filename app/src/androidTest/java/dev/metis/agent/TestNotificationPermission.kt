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
        // Start a fresh accessibility session after earlier screenshot and log tests.
        val automation = requireNotNull(
            instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        )
        val info = requireNotNull(automation.serviceInfo)
        val previousFlags = info.flags
        try {
            info.flags = previousFlags or AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
            instrumentation.runOnMainSync { host.requestPermissions(arrayOf(permission), 1) }
            val deadline = SystemClock.elapsedRealtime() + GRANT_TIMEOUT_MS
            var clicked = false
            var status = "waiting for dialog"
            while (!granted() && SystemClock.elapsedRealtime() < deadline) {
                if (!clicked) clicked = automation.allowTestNotifications(label) { status = it }
                SystemClock.sleep(POLL_MS)
            }
            check(granted()) {
                "POST_NOTIFICATIONS denied for ${TestSafety.TARGET}. " +
                    "Allow button clicked: $clicked ($status). Check the notification dialog and device policy."
            }
        } finally {
            info.flags = previousFlags
            automation.serviceInfo = info
            instrumentation.getUiAutomation(0)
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

private fun UiAutomation.allowTestNotifications(label: String, report: (String) -> Unit): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) clearCache()
    val root = windows.firstOrNull { it.isFocused }?.root ?: rootInActiveWindow ?: return false
    report("waiting for permission controller")
    if (root.packageName?.toString() !in controllers) return false
    val nodes = root.walkDialog().toList()
    report("checking app label in ${nodes.size} nodes")
    if (nodes.none { it.text?.contains(label) == true }) return false
    report("looking for Allow")
    val button = nodes.singleOrNull {
        it.isEnabled && it.isClickable && it.isVisibleToUser &&
            (it.viewIdResourceName in allowIds || it.text?.toString() == "Allow")
    } ?: return false
    report("performing Allow click")
    return button.performAction(AccessibilityNodeInfo.ACTION_CLICK)
}

private val controllers = setOf("com.android.permissioncontroller", "com.google.android.permissioncontroller")
private val allowIds = controllers.map { "$it:id/permission_allow_button" }

private fun AccessibilityNodeInfo.walkDialog(): Sequence<AccessibilityNodeInfo> = sequence {
    yield(this@walkDialog)
    for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.walkDialog()) }
}
