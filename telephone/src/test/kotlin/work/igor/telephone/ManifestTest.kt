package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** What the manifest promises for the permanent connection and the tablet (plan 5), read as it is written. */
class ManifestTest {
    private val ns = "http://schemas.android.com/apk/res/android"
    private fun doc(path: String) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(path))
    private val manifest = doc("src/main/AndroidManifest.xml")
    private fun elements(tag: String) = manifest.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun named(tag: String, name: String) = elements(tag).single { it.getAttributeNS(ns, "name") == name }
    private fun Element.attr(a: String) = getAttributeNS(ns, a)
    private fun Element.names(tag: String) = getElementsByTagName(tag).let { l -> (0 until l.length).map { (l.item(it) as Element).attr("name") } }

    @Test fun `the home screen alias is off until the tablet asks for it`() {
        val alias = named("activity-alias", ".Accueil")
        assertEquals("false", alias.attr("enabled"))
        assertEquals(".MainActivity", alias.attr("targetActivity"))
        assertTrue(alias.names("category").containsAll(listOf("android.intent.category.HOME", "android.intent.category.DEFAULT")))
    }

    @Test fun `the connection service is the application's own, of a type Android 14 accepts for a permanent link`() {
        val s = named("service", ".ConnectionService")
        assertEquals("false", s.attr("exported"))
        // specialUse for the link; location, asked at run time only when the position is on and allowed.
        assertEquals(setOf("specialUse", "location"), s.attr("foregroundServiceType").split('|').toSet())
        assertTrue(s.names("property").contains("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
        val perms = elements("uses-permission").map { it.attr("name") }
        for (p in listOf("FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE", "FOREGROUND_SERVICE_LOCATION", "RECEIVE_BOOT_COMPLETED", "POST_NOTIFICATIONS", "WAKE_LOCK"))
            assertTrue(p, perms.contains("android.permission.$p"))
    }

    @Test fun `the administration answers Android only, and asks for nothing but locking the screen`() {
        val r = named("receiver", ".IgorAdminReceiver")
        assertEquals("android.permission.BIND_DEVICE_ADMIN", r.attr("permission"))
        val policies = doc("src/main/res/xml/administration.xml").getElementsByTagName("uses-policies").item(0) as Element
        val asked = (0 until policies.childNodes.length).mapNotNull { (policies.childNodes.item(it) as? Element)?.tagName }
        assertEquals(listOf("force-lock"), asked)
    }

    @Test fun `one start with the phone, one connection service`() {
        assertEquals(1, elements("receiver").count { r -> r.names("action").contains("android.intent.action.BOOT_COMPLETED") })
        assertEquals(1, elements("service").count { it.attr("foregroundServiceType").isNotEmpty() })
        val perms = elements("uses-permission").map { it.attr("name") }
        assertEquals(perms.size, perms.toSet().size)
    }

    @Test fun `the start with the phone listens to the system's broadcasts only`() {
        val r = named("receiver", ".BootReceiver")
        val actions = r.names("action")
        assertEquals(setOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED"), actions.toSet())
        assertFalse(actions.any { it.startsWith("work.igor") })
    }
}
