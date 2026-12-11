package work.igor.commun.meteo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le résumé du téléphone envoyé au site (conception « widget vivant v2 ») : jamais de texte, bornes du contrat. */
class ResumeTelephoneTest {
    private val base = ResumeTelephone(batterie = 64, enCharge = false, casque = true, agendaPose = true, messages = emptyList(), position = null)

    private fun corps(r: ResumeTelephone) = Json.parseToJsonElement(ResumeTelephone.corps(r)) as JsonObject

    @Test fun `le corps suit le contrat, sans position quand il n y en a pas`() {
        val o = corps(base.copy(messages = listOf(MessagesResumes("WhatsApp", "Léa", 2), MessagesResumes("Messages", "Marc", 1))))
        assertEquals(setOf("v", "batterie", "enCharge", "casque", "agendaPose", "messages"), o.keys)
        assertEquals("1", o["v"]!!.jsonPrimitive.content)
        assertEquals("64", o["batterie"]!!.jsonPrimitive.content)
        assertEquals("true", o["casque"]!!.jsonPrimitive.content)
        val m = (o["messages"] as JsonArray)[0] as JsonObject
        assertEquals(setOf("app", "de", "n"), m.keys)
        assertEquals("Léa", m["de"]!!.jsonPrimitive.content)
        assertEquals("2", m["n"]!!.jsonPrimitive.content)
    }

    @Test fun `la position part arrondie au centieme, et seulement si elle est plausible`() {
        val o = corps(base.copy(position = 48.856613 to 2.352222))
        val p = o["position"] as JsonObject
        assertEquals("48.86", p["lat"]!!.jsonPrimitive.content)
        assertEquals("2.35", p["lon"]!!.jsonPrimitive.content)
        assertFalse(p["lat"]!!.jsonPrimitive.isString)
        assertFalse(ResumeTelephone.corps(base.copy(position = 48.856613 to 2.352222)).contains("48.8566"))
        assertNull(corps(base.copy(position = 120.0 to 2.0))["position"])
        assertNull(corps(base.copy(position = Double.NaN to 2.0))["position"])
    }

    @Test fun `bornes, batterie de 0 a 100, cinq expediteurs au plus, n de 1 a 99, textes coupes`() {
        val l = (1..8).map { MessagesResumes("A".repeat(50), "P".repeat(60), it * 30) }
        val o = corps(base.copy(batterie = 140, messages = l))
        assertEquals("100", o["batterie"]!!.jsonPrimitive.content)
        val a = o["messages"] as JsonArray
        assertEquals(5, a.size)
        val m = a[4] as JsonObject
        assertEquals(30, m["app"]!!.jsonPrimitive.content.length)
        assertEquals(40, m["de"]!!.jsonPrimitive.content.length)
        assertEquals("99", m["n"]!!.jsonPrimitive.content)
        assertEquals("0", corps(base.copy(batterie = -3))["batterie"]!!.jsonPrimitive.content)
        assertEquals(0, (corps(base.copy(messages = listOf(MessagesResumes("X", "Y", 0))))["messages"] as JsonArray).size)
    }

    @Test fun `on envoie au premier releve, au changement notable, ou toutes les 5 minutes`() {
        assertTrue(ResumeTelephone.aEnvoyer(null, base, null))
        assertFalse(ResumeTelephone.aEnvoyer(base, base, 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base, base, 5 * 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base, base.copy(enCharge = true), 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base, base.copy(casque = false), 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base, base.copy(agendaPose = false), 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base, base.copy(messages = listOf(MessagesResumes("SMS", "Léa", 1))), 60_000))
        // La batterie : un pour cent de moins n'est pas un changement ; cinq, ou passer sous 20 %, oui.
        assertFalse(ResumeTelephone.aEnvoyer(base, base.copy(batterie = 63), 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base, base.copy(batterie = 59), 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base.copy(batterie = 20), base.copy(batterie = 19), 60_000))
        assertTrue(ResumeTelephone.aEnvoyer(base.copy(batterie = 15), base.copy(batterie = 14), 60_000))
        // Jamais plus d'une fois par minute, même au changement.
        assertFalse(ResumeTelephone.aEnvoyer(base, base.copy(enCharge = true), 20_000))
    }

    @Test fun `les messageries connues seulement`() {
        for (p in listOf("com.google.android.apps.messaging", "com.whatsapp", "org.thoughtcrime.securesms", "org.telegram.messenger", "com.samsung.android.messaging", "com.android.mms"))
            assertTrue(p, ResumeMessages.messagerie(p))
        for (p in listOf("com.google.android.gm", "com.android.systemui", "work.igor.telephone", "com.deezer.android.app"))
            assertFalse(p, ResumeMessages.messagerie(p))
    }

    @Test fun `le prenom seulement, jamais un numero`() {
        assertEquals("Léa", ResumeMessages.prenom("Léa Martin"))
        assertEquals("Léa", ResumeMessages.prenom("Léa (2 messages)"))
        assertEquals("Jean-Marc", ResumeMessages.prenom("  Jean-Marc Dupont "))
        assertEquals("Léa", ResumeMessages.prenom("Famille : Léa"))
        assertEquals(ResumeMessages.INCONNU, ResumeMessages.prenom("+33 6 12 34 56 78"))
        assertEquals(ResumeMessages.INCONNU, ResumeMessages.prenom("0612345678"))
        assertEquals(ResumeMessages.INCONNU, ResumeMessages.prenom(""))
        assertEquals(ResumeMessages.INCONNU, ResumeMessages.prenom(null))
        assertEquals(40, ResumeMessages.prenom("A".repeat(80)).length)
    }

    @Test fun `la table en memoire compte par application et prenom, oublie ce qui est retire`() {
        val t = TableResumeMessages()
        t.poste("k1", "WhatsApp", "Léa", 2, 1_000)
        t.poste("k2", "Messages", "Marc", 1, 2_000)
        t.poste("k3", "WhatsApp", "Léa", 1, 3_000)
        assertEquals(listOf(MessagesResumes("WhatsApp", "Léa", 3), MessagesResumes("Messages", "Marc", 1)), t.liste())
        t.poste("k1", "WhatsApp", "Léa", 4, 4_000)
        assertEquals(MessagesResumes("WhatsApp", "Léa", 5), t.liste()[0])
        t.retire("k1"); t.retire("k3")
        assertEquals(listOf(MessagesResumes("Messages", "Marc", 1)), t.liste())
        repeat(9) { t.poste("x$it", "SMS", "P$it", 1, 10_000L + it) }
        assertEquals(5, t.liste().size)
        assertEquals("P8", t.liste()[0].de)
        t.oublie()
        assertTrue(t.liste().isEmpty())
    }

    @Test fun `la reponse du site - envoye, site trop ancien (on arrete), ou on reessaie plus tard`() {
        assertEquals(SuiteResume.ENVOYE, ResumeTelephone.suite(200))
        assertEquals(SuiteResume.ENVOYE, ResumeTelephone.suite(204))
        // 404 (site plus ancien), 401 et 403 (plus le droit) : on arrête jusqu'au prochain démarrage.
        for (s in listOf(401, 403, 404)) assertEquals(s.toString(), SuiteResume.ARRETER, ResumeTelephone.suite(s))
        for (s in listOf(400, 429, 500, 502, 503)) assertEquals(s.toString(), SuiteResume.REESSAYER, ResumeTelephone.suite(s))
    }

    @Test fun `une position qui ne bouge qu au dela du centieme n est pas un changement notable`() {
        val a = base.copy(position = 48.85661 to 2.35222)
        assertFalse(ResumeTelephone.aEnvoyer(a, a.copy(position = 48.85839 to 2.35349), 2 * 60_000L))
        assertTrue(ResumeTelephone.aEnvoyer(a, a.copy(position = 48.87 to 2.35222), 2 * 60_000L))
        assertTrue(ResumeTelephone.aEnvoyer(a, a.copy(position = null), 2 * 60_000L))
    }

    @Test fun `une adresse e-mail n est jamais un prenom, Instagram n est pas une messagerie retenue`() {
        assertEquals(ResumeMessages.INCONNU, ResumeMessages.prenom("lea.martin@exemple.fr"))
        assertEquals(ResumeMessages.INCONNU, ResumeMessages.prenom("Groupe : lea@exemple.fr"))
        assertFalse(ResumeMessages.messagerie("com.instagram.android.direct"))
    }

    @Test fun `le resume part du telephone seulement, jamais en mode mur`() {
        assertTrue(ResumeTelephone.permis("telephone", avecVues = false))
        assertFalse(ResumeTelephone.permis("telephone", avecVues = true))
        for (r in listOf("tablette", "autoradio", null)) assertFalse(r.toString(), ResumeTelephone.permis(r, avecVues = false))
    }
}
