// Igor Connect (AGPL-3.0, voir LICENSE) : le manifeste fusionné, tel qu'il part dans l'APK (dépendances comprises).
package work.igor.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class ManifesteTest {
    private val ns = "http://schemas.android.com/apk/res/android"
    private val fichier = File("build/intermediates/merged_manifest/debug/processDebugMainManifest/AndroidManifest.xml")
    private val manifeste by lazy {
        assertTrue("manifeste fusionné absent : lancer :connect:processDebugMainManifest", fichier.exists())
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(fichier)
    }

    private fun elements(tag: String) =
        manifeste.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun Element.a(nom: String): String = getAttributeNS(ns, nom)
    private fun permissionsDemandees() = elements("uses-permission").map { it.a("name") }

    @Test
    fun `aucune dependance n ajoute Internet`() {
        val demandees = permissionsDemandees()
        assertFalse(demandees.toString(), "android.permission.INTERNET" in demandees)
        assertFalse(demandees.toString(), "android.permission.ACCESS_NETWORK_STATE" in demandees)
    }

    @Test
    fun `la permission CONNECT est de signature, declaree et demandee`() {
        val p = elements("permission").single { it.a("name") == "work.igor.permission.CONNECT" }
        assertEquals("signature", p.a("protectionLevel"))
        assertTrue("work.igor.permission.CONNECT" in permissionsDemandees())
    }

    @Test
    fun `le service est exporte seulement avec la permission`() {
        val s = elements("service").single { it.a("name") == "work.igor.connect.ConnectService" }
        assertEquals("true", s.a("exported"))
        assertEquals("work.igor.permission.CONNECT", s.a("permission"))
        assertEquals("connectedDevice", s.a("foregroundServiceType"))
    }

    @Test
    fun `chaque composant exporte est protege, sauf l ecran de lancement`() {
        val composants = listOf("service", "receiver", "provider", "activity").flatMap { elements(it) }
        for (c in composants.filter { it.a("exported") == "true" }) {
            val nom = c.a("name")
            if (nom == "work.igor.connect.EssaiActivity") continue
            assertTrue("$nom exporté sans permission", c.a("permission").isNotEmpty())
        }
    }

    @Test
    fun `les permissions Bluetooth et de premier plan`() {
        val demandees = elements("uses-permission").associateBy { it.a("name") }
        for (p in listOf(
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.REQUEST_COMPANION_RUN_IN_BACKGROUND",
        )) assertTrue(p, p in demandees)
        assertEquals("neverForLocation", demandees.getValue("android.permission.BLUETOOTH_SCAN").a("usesPermissionFlags"))
        assertEquals("30", demandees.getValue("android.permission.BLUETOOTH").a("maxSdkVersion"))
        assertEquals("30", demandees.getValue("android.permission.BLUETOOTH_ADMIN").a("maxSdkVersion"))
    }

    @Test
    fun `demarrage et secours de la synchronisation`() {
        assertTrue("android.permission.RECEIVE_BOOT_COMPLETED" in permissionsDemandees())
        assertTrue("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" in permissionsDemandees())
        val r = elements("receiver").single { it.a("name") == "work.igor.connect.DemarrageConnect" }
        assertEquals("false", r.a("exported"))
        val j = elements("service").single { it.a("name") == "work.igor.connect.SecoursSynchro" }
        assertEquals("android.permission.BIND_JOB_SERVICE", j.a("permission"))
        assertEquals("false", j.a("exported"))
    }

    @Test
    fun `pas de sauvegarde et Igor visible`() {
        assertEquals("false", elements("application").single().a("allowBackup"))
        val paquets = elements("queries").flatMap { q ->
            q.getElementsByTagName("package").let { l -> (0 until l.length).map { (l.item(it) as Element).a("name") } }
        }
        assertTrue("work.igor.telephone" in paquets)
    }

    @Test
    fun `rien ne part dans la sauvegarde ni vers un nouveau telephone`() {
        val app = elements("application").single()
        assertEquals("false", app.a("allowBackup"))
        assertEquals("false", app.a("fullBackupContent"))
        assertEquals("@xml/aucune_sauvegarde", app.a("dataExtractionRules"))
        val regles = File("src/main/res/xml/aucune_sauvegarde.xml")
        assertTrue("règles de sauvegarde absentes", regles.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(regles)
        for (partie in listOf("cloud-backup", "device-transfer")) {
            val exclus = (doc.getElementsByTagName(partie).item(0) as Element).getElementsByTagName("exclude")
            val domaines = (0 until exclus.length).map { (exclus.item(it) as Element).getAttribute("domain") }.toSet()
            assertEquals(partie, setOf("root", "file", "database", "sharedpref", "external"), domaines)
        }
    }
}

