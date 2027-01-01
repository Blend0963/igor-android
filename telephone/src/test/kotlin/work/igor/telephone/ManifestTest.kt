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
        // specialUse for the link; location, asked at run time only when the position is on and allowed; mediaPlayback, only while the phone holds a music track.
        assertEquals(setOf("specialUse", "location", "mediaPlayback"), s.attr("foregroundServiceType").split('|').toSet())
        assertTrue(s.names("property").contains("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
        val perms = elements("uses-permission").map { it.attr("name") }
        for (p in listOf("FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE", "FOREGROUND_SERVICE_LOCATION", "FOREGROUND_SERVICE_MEDIA_PLAYBACK", "RECEIVE_BOOT_COMPLETED", "POST_NOTIFICATIONS", "WAKE_LOCK"))
            assertTrue(p, perms.contains("android.permission.$p"))
    }

    @Test fun `the administration answers Android only, and asks for nothing but locking the screen`() {
        val r = named("receiver", ".IgorAdminReceiver")
        assertEquals("android.permission.BIND_DEVICE_ADMIN", r.attr("permission"))
        val policies = doc("src/main/res/xml/administration.xml").getElementsByTagName("uses-policies").item(0) as Element
        val asked = (0 until policies.childNodes.length).mapNotNull { (policies.childNodes.item(it) as? Element)?.tagName }
        assertEquals(listOf("force-lock"), asked)
    }

    /**
     * Le clavier : sans mode, Android choisit lui-même et décale toute la fenêtre (adjustPan) ; avec l'écran bord à bord
     * (Android 15, cible 36) et imePadding, la barre de saisie montait deux fois et le haut passait sous la barre d'état.
     * Toute activité qui a un champ de saisie demande adjustResize (la page se raccourcit, imePadding la place au-dessus du clavier).
     */
    @Test fun `every activity with a text field resizes above the keyboard, none pans`() {
        for (a in listOf(".MainActivity", ".AskActivity", ".DisarmActivity", ".actions.CarPhoneActivity", ".musique.MusiqueActivity"))
            assertEquals(a, "adjustResize", named("activity", a).attr("windowSoftInputMode"))
        assertFalse(elements("activity").any { it.attr("windowSoftInputMode").contains("adjustPan") })
    }

    @Test fun `« Musique » est une application a part, avec sa propre place dans les recentes`() {
        val a = named("activity", ".musique.MusiqueActivity")
        assertEquals("Musique", a.attr("label")); assertEquals("@mipmap/ic_musique", a.attr("icon")); assertTrue(File("src/main/res/mipmap-anydpi-v26/ic_musique.xml").exists())
        assertTrue(a.names("category").contains("android.intent.category.LAUNCHER"))
        assertEquals("singleTask", a.attr("launchMode")); assertTrue(a.attr("taskAffinity").isNotEmpty()); assertEquals("", named("activity", ".MainActivity").attr("taskAffinity"))
    }

    /** La connexion permanente, et la musique du téléphone quand cette connexion est éteinte ; aucun autre. */
    private val typedServices = mapOf(".ConnectionService" to "specialUse|location|mediaPlayback", ".musique.ServiceEnceinte" to "mediaPlayback")

    @Test fun `the phone's music service is private`() {
        assertEquals("false", named("service", ".musique.ServiceEnceinte").attr("exported"))
        assertEquals("false", named("receiver", ".musique.GestesMusique").attr("exported"))
    }

    @Test fun `the music widget and its buttons are private, on the home screen only`() {
        val r = named("receiver", ".widgets.MusiqueReceiver")
        assertEquals("false", r.attr("exported")); assertEquals(listOf("android.appwidget.action.APPWIDGET_UPDATE"), r.names("action"))
        val g = named("receiver", ".widgets.GestesMusiqueAccueil")
        assertEquals("false", g.attr("exported")); assertTrue(g.names("action").isEmpty())
        val w = doc("src/main/res/xml/widget_musique.xml").documentElement
        assertEquals("home_screen", w.attr("widgetCategory")); assertEquals("horizontal|vertical", w.attr("resizeMode"))
        assertTrue(WidgetData.PREFS_OUBLIEES.contains(work.igor.telephone.widgets.MusiqueAccueil.PREFS))
    }

    @Test fun `one start with the phone, one connection service`() {
        assertEquals(1, elements("receiver").count { r -> r.names("action").contains("android.intent.action.BOOT_COMPLETED") })
        assertEquals(typedServices, elements("service").filter { it.attr("foregroundServiceType").isNotEmpty() }.associate { it.attr("name") to it.attr("foregroundServiceType") })
        val perms = elements("uses-permission").map { it.attr("name") }
        assertEquals(perms.size, perms.toSet().size)
    }

    @Test fun `the start with the phone listens to the system's broadcasts only`() {
        val r = named("receiver", ".BootReceiver")
        val actions = r.names("action")
        assertEquals(setOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED"), actions.toSet())
        assertFalse(actions.any { it.startsWith("work.igor") })
    }

    @Test fun `the phone's capabilities, their permissions, asked only when turned on`() {
        val perms = elements("uses-permission").map { it.attr("name") }
        for (p in listOf("android.permission.READ_CONTACTS", "android.permission.CALL_PHONE", "android.permission.ANSWER_PHONE_CALLS",
            "android.permission.READ_PHONE_STATE", "android.permission.READ_CALL_LOG", "android.permission.SEND_SMS", "android.permission.READ_SMS",
            "android.permission.READ_CALENDAR", "android.permission.WRITE_CALENDAR", "com.android.alarm.permission.SET_ALARM",
            "android.permission.ACCESS_NOTIFICATION_POLICY", "android.permission.BLUETOOTH_CONNECT"))
            assertTrue(p, perms.contains(p))
        // A tablet or a car radio without telephony still installs it.
        assertEquals("false", named("uses-feature", "android.hardware.telephony").attr("required"))
    }

    @Test fun `the dock asks to open Explorer by itself, once, and adds no service`() {
        val perms = elements("uses-permission").map { it.attr("name") }
        assertEquals(1, perms.count { it == "android.permission.SYSTEM_ALERT_WINDOW" })
        // Le trajet s'enregistre dans la connexion permanente (type location déjà déclaré) : aucun autre service.
        assertEquals(typedServices, elements("service").filter { it.attr("foregroundServiceType").isNotEmpty() }.associate { it.attr("name") to it.attr("foregroundServiceType") })
    }

    @Test fun `the notification listener answers Android only`() {
        val s = named("service", ".actions.IgorNotificationListener")
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", s.attr("permission"))
        assertEquals(listOf("android.service.notification.NotificationListenerService"), s.names("action"))
    }

    @Test fun `the CAN test reads the screen only when started, and answers Android only`() {
        val s = named("service", ".voiture.LectureCanService")
        // Éteint ici puis allumé par le test, Android 10 ne le verrait jamais : « Aucun service installé » (autoradio, 1er janvier).
        assertEquals("", s.attr("enabled")); assertEquals("android.permission.BIND_ACCESSIBILITY_SERVICE", s.attr("permission"))
    }

    @Test fun `sharing with Igor takes text or pictures, the rest stays inside the application`() {
        val share = named("activity", ".actions.ShareActivity")
        assertEquals(setOf("android.intent.action.SEND", "android.intent.action.SEND_MULTIPLE"), share.names("action").toSet())
        val mimes = share.getElementsByTagName("data").let { l -> (0 until l.length).map { (l.item(it) as Element).attr("mimeType") } }
        assertEquals(setOf("text/plain", "image/*"), mimes.toSet())
        // La photo prise pour Igor passe par un fichier du cache, prêté à l'appareil photo seulement le temps de la prise.
        val photos = named("provider", "androidx.core.content.FileProvider")
        assertEquals("false", photos.attr("exported"))
        assertEquals("true", photos.attr("grantUriPermissions"))
        assertFalse(elements("uses-permission").any { it.attr("name") == "android.permission.CAMERA" })
        for (a in listOf(".actions.AbilitiesActivity", ".actions.CarPhoneActivity", ".AskActivity")) assertEquals(a, "false", named("activity", a).attr("exported"))
        assertEquals("false", named("receiver", ".actions.CopyReceiver").attr("exported"))
    }

    /** Le texte d'une chaîne `@string/…` d'un module (res/values/strings.xml), ou la valeur telle quelle. */
    private fun texte(module: String, valeur: String): String {
        if (!valeur.startsWith("@string/")) return valeur
        val l = doc("$module/src/main/res/values/strings.xml").getElementsByTagName("string")
        return (0 until l.length).map { l.item(it) as Element }.single { it.getAttribute("name") == valeur.removePrefix("@string/") }.textContent
    }

    @Test fun `the Liaison permission is declared by both applications, the same way, so the installation order no longer matters`() {
        val liaison = doc("../liaison/src/main/AndroidManifest.xml").getElementsByTagName("permission").let { l -> (0 until l.length).map { l.item(it) as Element } }
            .single { it.getAttributeNS(ns, "name") == "work.igor.permission.LIAISON" }
        val ici = named("permission", "work.igor.permission.LIAISON")
        assertEquals("signature", ici.attr("protectionLevel"))
        for (a in listOf("protectionLevel", "label")) assertEquals(a, liaison.getAttributeNS(ns, a), ici.attr(a))
        assertEquals(texte("../liaison", liaison.getAttributeNS(ns, "description")), texte(".", ici.attr("description")))
        assertTrue(elements("uses-permission").any { it.attr("name") == "work.igor.permission.LIAISON" })
    }

    @Test fun `orders to Liaison only reach a receiver holding the Liaison permission`() {
        val source = File("src/main/kotlin/work/igor/telephone/socle/Liaison.kt").readText()
        assertTrue(Regex("""sendOrderedBroadcast\(\s*i\s*,\s*LiaisonContrat\.PERMISSION\s*,""").containsMatchIn(source))
    }

    @Test fun `the widgets are Igor's new family, the old ones are gone, none is exported`() {
        val r = elements("receiver").map { it.attr("name") }
        for (w in listOf(".widgets.VivantReceiver", ".widgets.VivantLoisirsReceiver", ".widgets.MeteoReceiver", ".widgets.MaisonReceiver", ".AgendaReceiver"))
            assertEquals(w, "false", named("receiver", w).attr("exported"))
        for (w in listOf(".ParlerReceiver", ".EtatReceiver", ".LampesReceiver", ".GrandReceiver", ".PageReceiver")) assertFalse(w, r.contains(w))
        // Le widget vivant v2 retire Loisirs, Météo et Maison : leurs récepteurs restent, cachés de la liste, pour dire
        // « posez le widget Igor » ; le choix du lieu de l'ancien widget Météo n'existe plus.
        assertFalse(elements("activity").any { it.attr("name") == ".widgets.MeteoWidgetConfig" })
        val vivant = doc("src/main/res/xml/widget_vivant.xml").documentElement
        assertEquals("4", vivant.getAttributeNS(ns, "targetCellWidth"))
        assertEquals("4", vivant.getAttributeNS(ns, "targetCellHeight"))
        val retire = doc("src/main/res/xml/widget_retire.xml").documentElement
        assertTrue(retire.getAttributeNS(ns, "widgetFeatures").contains("hide_from_picker"))
        for (w in listOf(".widgets.VivantLoisirsReceiver", ".widgets.MeteoReceiver", ".widgets.MaisonReceiver")) {
            val m = named("receiver", w).getElementsByTagName("meta-data").item(0) as org.w3c.dom.Element
            assertEquals(w, "@xml/widget_retire", m.getAttributeNS(ns, "resource"))
        }
        for (f in listOf("widget_meteo.xml", "widget_maison.xml", "widget_vivant_loisirs.xml")) assertFalse(f, File("src/main/res/xml/$f").exists())
    }
}
