package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import work.igor.commun.DeviceRules
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Igor, assistant d'Android (plan 7, lot A8) : ce que le manifeste promet, lu tel qu'il est écrit. */
class AssistantManifesteTest {
    private val ns = "http://schemas.android.com/apk/res/android"
    private fun doc(path: String) = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(path))
    private val manifest = doc("src/main/AndroidManifest.xml")
    private fun elements(tag: String) = manifest.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun named(tag: String, name: String) = elements(tag).single { it.getAttributeNS(ns, "name") == name }
    private fun Element.attr(a: String) = getAttributeNS(ns, a)
    private fun Element.children(tag: String) = getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun Element.names(tag: String) = children(tag).map { it.attr("name") }

    @Test fun `an invisible exported activity answers the assist and voice command intents`() {
        val a = named("activity", ".AssistActivity")
        assertEquals("true", a.attr("exported"))
        assertEquals("true", a.attr("excludeFromRecents"))
        assertEquals("true", a.attr("noHistory"))
        assertEquals("@android:style/Theme.NoDisplay", a.attr("theme"))
        val filters = a.children("intent-filter")
        assertEquals(setOf("android.intent.action.ASSIST", "android.intent.action.VOICE_COMMAND"), filters.flatMap { it.names("action") }.toSet())
        // Chaque filtre a la catégorie DEFAULT (sans elle, une intention implicite ne le trouve pas) et aucune donnée.
        for (f in filters) {
            assertEquals(listOf("android.intent.category.DEFAULT"), f.names("category"))
            assertTrue(f.children("data").isEmpty())
        }
        // Jamais avant le déverrouillage : elle lit l'appairage.
        assertEquals("", a.attr("directBootAware"))
    }

    @Test fun `the panel itself stays closed to other applications`() {
        val ask = named("activity", ".AskActivity")
        assertEquals("false", ask.attr("exported"))
        assertTrue(ask.children("intent-filter").isEmpty())
        // Aucun autre composant ne répond à ces deux intentions.
        val answering = elements("intent-filter").filter { f -> f.names("action").any { it.endsWith(".ASSIST") || it.endsWith(".VOICE_COMMAND") } }
        assertTrue(answering.all { (it.parentNode as Element).attr("name") == ".AssistActivity" })
    }

    @Test fun `the assist activity passes nothing of the received intent on`() {
        val src = File("src/main/kotlin/work/igor/telephone/AssistActivity.kt").readText()
        // Ni lecture de l'intention reçue, ni paramètre posé sur celle qui ouvre le volet.
        for (mot in listOf("getIntent", "intent.", "intent?", "putExtra", "putExtras", "setData", "setAction", "fillIn", "setClipData", "onNewIntent"))
            assertFalse(mot, src.contains(mot))
        assertTrue(src.contains("finish()"))
    }

    @Test fun `it opens the panel for a paired device whose role talks, and for nothing else`() {
        assertTrue(AssistActivity.ouvre(appaire = true, role = DeviceRules.PHONE))
        assertTrue(AssistActivity.ouvre(appaire = true, role = DeviceRules.CAR))
        // Le rôle pas encore connu : comme le geste de l'assistant aujourd'hui, le volet s'ouvre.
        assertTrue(AssistActivity.ouvre(appaire = true, role = null))
        assertFalse(AssistActivity.ouvre(appaire = true, role = DeviceRules.TABLET))
        assertFalse(AssistActivity.ouvre(appaire = false, role = DeviceRules.PHONE))
        assertFalse(AssistActivity.ouvre(appaire = false, role = null))
    }

    @Test fun `it listens at once only for the system, a home screen or Igor itself, else it waits for a touch`() {
        val lanceurs = setOf("com.android.launcher3", "com.exemple.lanceur")
        fun aussitot(r: String?) = AssistActivity.ecouteAussitot(r, "work.igor.telephone", lanceurs)
        assertTrue(aussitot("android"))
        assertTrue(aussitot("com.android.systemui"))
        assertTrue(aussitot("com.exemple.lanceur"))
        assertTrue(aussitot("work.igor.telephone"))
        assertFalse(aussitot("com.exemple.automatisation"))
        assertFalse(aussitot(null))
        assertFalse(aussitot(""))
    }

    @Test fun `the three assistant services may start before the first unlock, and only they`() {
        for (s in listOf(".IgorVoiceService", ".IgorSessionService", ".IgorRecognitionService"))
            assertEquals(s, "true", named("service", s).attr("directBootAware"))
        val aware = (elements("service") + elements("activity") + elements("receiver") + elements("application")).filter { it.attr("directBootAware") == "true" }
        assertEquals(3, aware.size)
        // Ce qu'ils font avant le déverrouillage ne touche à aucun stockage : ni préférences ni magasin dans Assistant.kt,
        // sauf derrière la garde « déverrouillé ».
        val src = File("src/main/kotlin/work/igor/telephone/Assistant.kt").readText()
        assertFalse(src.contains("Store("))
        assertFalse(src.contains("getSharedPreferences"))
        assertTrue(src.contains("isUserUnlocked"))
    }

    @Test fun `the voice service keeps Android's permission and names the settings screen`() {
        val s = named("service", ".IgorVoiceService")
        assertEquals("android.permission.BIND_VOICE_INTERACTION", s.attr("permission"))
        assertEquals("android.permission.BIND_VOICE_INTERACTION", named("service", ".IgorSessionService").attr("permission"))
        val x = doc("src/main/res/xml/interaction_service.xml").documentElement
        assertEquals("work.igor.telephone.MainActivity", x.attr("settingsActivity"))
        assertEquals("true", x.attr("supportsAssist"))
        assertEquals("false", x.attr("supportsLaunchVoiceAssistFromKeyguard"))
        assertEquals("true", named("activity", ".MainActivity").attr("exported"))
    }

    @Test fun `nothing writes Android's protected settings, and the reminder's receiver is the application's own`() {
        val perms = elements("uses-permission").map { it.attr("name") }
        assertFalse(perms.contains("android.permission.WRITE_SECURE_SETTINGS"))
        assertEquals(perms.size, perms.toSet().size)
        val r = named("receiver", ".AssistantRappelReceiver")
        assertEquals("false", r.attr("exported"))
        assertTrue(r.children("intent-filter").isEmpty())
    }
}
