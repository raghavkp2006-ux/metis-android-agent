package dev.metis.agent

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element

class ContactManifestPermissionTest {
    @Test fun declaredPermissionSetIsExact() {
        val manifest = readManifest("src/main/AndroidManifest.xml")
        val nodes = manifest.getElementsByTagName("uses-permission")
        val declared = (0 until nodes.length).map { index ->
            (nodes.item(index) as Element).getAttributeNS(ANDROID_NAMESPACE, "name")
        }.toSet()
        assertEquals(setOf("android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO",
            "android.permission.READ_CONTACTS", "android.permission.RECEIVE_BOOT_COMPLETED",
            "com.android.alarm.permission.SET_ALARM"), declared)
        FORBIDDEN.forEach { assertFalse(it, it in declared) }
    }

    @Test fun bootRecoveryIsPrivateAndRunsOnlyAfterUnlock() {
        val receivers = readManifest("src/main/AndroidManifest.xml").getElementsByTagName("receiver")
        val receiver = (0 until receivers.length).map { receivers.item(it) as Element }.single {
            it.getAttributeNS(ANDROID_NAMESPACE, "name") == ".platform.ReminderBootReceiver"
        }
        assertEquals("true", receiver.getAttributeNS(ANDROID_NAMESPACE, "enabled"))
        assertEquals("false", receiver.getAttributeNS(ANDROID_NAMESPACE, "exported"))
        assertFalse(receiver.getAttributeNS(ANDROID_NAMESPACE, "directBootAware").toBoolean())
        val actions = receiver.getElementsByTagName("action")
        assertEquals(1, actions.length)
        assertEquals("android.intent.action.BOOT_COMPLETED",
            (actions.item(0) as Element).getAttributeNS(ANDROID_NAMESPACE, "name"))
    }

    @Test fun syntheticDeviceVariantRemovesProviderPermission() {
        val manifest = readManifest("src/capabilityTest/AndroidManifest.xml")
        val permissions = manifest.getElementsByTagName("uses-permission")
        assertEquals(1, permissions.length)
        val removal = permissions.item(0) as Element
        assertEquals("android.permission.READ_CONTACTS", removal.getAttributeNS(ANDROID_NAMESPACE, "name"))
        assertEquals("remove", removal.getAttributeNS(TOOLS_NAMESPACE, "node"))
    }

    private fun readManifest(path: String): org.w3c.dom.Document {
        val projectDir = requireNotNull(System.getProperty("metis.projectDir"))
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        return factory.newDocumentBuilder().parse(File(projectDir, path))
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
        const val TOOLS_NAMESPACE = "http://schemas.android.com/tools"
        val FORBIDDEN = setOf("android.permission.INTERNET", "android.permission.CALL_PHONE",
            "android.permission.SEND_SMS", "android.permission.WRITE_CONTACTS")
    }
}
