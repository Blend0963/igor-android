package work.igor.liaison

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Le manifeste de Liaison, lu tel qu'il est écrit : sa permission de signature, et Liaison la demande elle-même. */
class ManifesteTest {
    private val ns = "http://schemas.android.com/apk/res/android"
    private val manifeste = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        .parse(File("src/main/AndroidManifest.xml"))
    private fun elements(tag: String) = manifeste.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }

    @Test fun laPermissionEstDeSignature() {
        val p = elements("permission").single { it.getAttributeNS(ns, "name") == "work.igor.permission.LIAISON" }
        assertEquals("signature", p.getAttributeNS(ns, "protectionLevel"))
    }

    @Test fun liaisonDemandeSaProprePermission() {
        // L'application Igor n'envoie l'ordre qu'à un récepteur qui a la permission (receiverPermission).
        assertTrue(elements("uses-permission").any { it.getAttributeNS(ns, "name") == "work.igor.permission.LIAISON" })
    }

    @Test fun leRecepteurExigeLaPermission() {
        val r = elements("receiver").single { it.getAttributeNS(ns, "name") == ".Recepteur" }
        assertEquals("work.igor.permission.LIAISON", r.getAttributeNS(ns, "permission"))
    }
}
