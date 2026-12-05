package work.igor.voiture.android

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Ce que le manifeste de la voiture promet (plan 7, lot A3), lu tel qu'il est écrit. */
class ManifesteVoitureTest {
    private val ns = "http://schemas.android.com/apk/res/android"
    private fun doc(path: String) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(path))
    private val manifeste = doc("src/main/AndroidManifest.xml")
    private fun elements(tag: String) = manifeste.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun nomme(tag: String, nom: String) = elements(tag).single { it.getAttributeNS(ns, "name") == nom }
    private fun Element.attr(a: String) = getAttributeNS(ns, a)
    private fun Element.noms(tag: String) = getElementsByTagName(tag).let { l -> (0 until l.length).map { (l.item(it) as Element).attr("name") } }
    private fun Element.filtres() = getElementsByTagName("intent-filter").let { l -> (0 until l.length).map { l.item(it) as Element } }
    private val permissions get() = elements("uses-permission").associate { it.attr("name") to it }
    private val ordres = setOf("work.igor.action.DEMARRER", "work.igor.action.ARRETER")

    @Test fun `the car's service is the application's own, of the connected device type`() {
        val s = nomme("service", ".ServiceVoiture")
        assertEquals("false", s.attr("exported"))
        assertEquals("connectedDevice", s.attr("foregroundServiceType"))
        assertTrue(s.filtres().isEmpty())
        assertTrue(permissions.containsKey("android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE"))
    }

    @Test fun `the start safety net answers Android only`() {
        val s = nomme("service", ".AutoStartJobService")
        assertEquals("android.permission.BIND_JOB_SERVICE", s.attr("permission"))
        assertTrue(s.filtres().isEmpty())
        // Deux services, pas un de plus ; un seul est ouvert, et seulement au planificateur d'Android.
        assertEquals(setOf(".ServiceVoiture", ".AutoStartJobService"), elements("service").map { it.attr("name") }.toSet())
    }

    @Test fun `the exported receiver knows start and stop, nothing else`() {
        val r = nomme("receiver", ".OrdreReceiver")
        assertEquals("true", r.attr("exported"))
        assertEquals(ordres, r.noms("action").toSet())
        assertEquals(2, r.noms("action").size)
        assertTrue(r.getElementsByTagName("data").length == 0)
    }

    @Test fun `the unseen activity, the same two orders and the USB GPS plugged in`() {
        val a = nomme("activity", ".OrdreActivity")
        assertEquals("true", a.attr("exported"))
        assertEquals("@android:style/Theme.NoDisplay", a.attr("theme"))
        assertEquals("true", a.attr("excludeFromRecents"))
        assertEquals("true", a.attr("noHistory"))
        assertEquals(ordres + "android.hardware.usb.action.USB_DEVICE_ATTACHED", a.noms("action").toSet())
        // Les ordres se lancent par une intention ordinaire (Tasker, MacroDroid) : catégorie DEFAULT, rien d'autre.
        val filtreOrdres = a.filtres().single { it.noms("action").toSet() == ordres }
        assertEquals(listOf("android.intent.category.DEFAULT"), filtreOrdres.noms("category"))
        val meta = a.getElementsByTagName("meta-data").item(0) as Element
        assertEquals("android.hardware.usb.action.USB_DEVICE_ATTACHED", meta.attr("name"))
        assertEquals("@xml/usb_gps_devices", meta.attr("resource"))
        assertTrue(File("src/main/res/xml/usb_gps_devices.xml").isFile)
        // Une seule activité dans ce module : aucun écran ici.
        assertEquals(1, elements("activity").size)
    }

    @Test fun `the boot receiver listens to the start broadcasts only`() {
        val r = nomme("receiver", ".DemarrageReceiver")
        assertEquals(
            setOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.LOCKED_BOOT_COMPLETED", "android.intent.action.QUICKBOOT_POWERON",
                "com.htc.intent.action.QUICKBOOT_POWERON", "android.intent.action.MY_PACKAGE_REPLACED"),
            r.noms("action").toSet(),
        )
        assertFalse(r.noms("action").any { it.startsWith("work.igor") })
        assertEquals(setOf(".DemarrageReceiver", ".OrdreReceiver"), elements("receiver").map { it.attr("name") }.toSet())
    }

    @Test fun `the permissions, Bluetooth and the service, none for location`() {
        val p = permissions
        assertEquals(
            setOf("BLUETOOTH", "BLUETOOTH_ADMIN", "BLUETOOTH_CONNECT", "BLUETOOTH_SCAN", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_CONNECTED_DEVICE",
                "RECEIVE_BOOT_COMPLETED", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS").map { "android.permission.$it" }.toSet(),
            p.keys,
        )
        assertEquals(p.size, elements("uses-permission").size)
        // Les deux anciennes ne valent que jusqu'à Android 11 (API 30).
        assertEquals("30", p.getValue("android.permission.BLUETOOTH").attr("maxSdkVersion"))
        assertEquals("30", p.getValue("android.permission.BLUETOOTH_ADMIN").attr("maxSdkVersion"))
        // La recherche d'adaptateurs ne sert jamais à situer l'appareil.
        assertEquals("neverForLocation", p.getValue("android.permission.BLUETOOTH_SCAN").attr("usesPermissionFlags"))
        assertFalse(p.keys.any { it.contains("LOCATION") })
        assertFalse(p.keys.any { it.contains("INTERNET") || it.contains("NETWORK") })
    }

    @Test fun `neither Bluetooth nor USB is required to install the application`() {
        for (f in listOf("android.hardware.bluetooth", "android.hardware.usb.host")) assertEquals(f, "false", nomme("uses-feature", f).attr("required"))
    }

    @Test fun `nothing else is open to other applications`() {
        val ouverts = (elements("service") + elements("receiver") + elements("activity") + elements("provider")).filter { it.attr("exported") == "true" }.map { it.attr("name") }.toSet()
        assertEquals(setOf(".AutoStartJobService", ".OrdreReceiver", ".OrdreActivity", ".DemarrageReceiver"), ouverts)
        // Chaque composant dit s'il est ouvert ou non.
        for (e in elements("service") + elements("receiver") + elements("activity")) assertTrue(e.attr("name"), e.attr("exported") in setOf("true", "false"))
    }
}
