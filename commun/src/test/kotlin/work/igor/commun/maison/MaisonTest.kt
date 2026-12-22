package work.igor.commun.maison

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.DeviceMessage
import work.igor.commun.Event
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.SseParser

/** La sourdine, le mode invité et l'alarme vus du téléphone (plan du lot « la maison qui écoute », A3 et A4). */
class MaisonTest {
    private fun o(s: String) = Json.parseToJsonElement(s) as JsonObject

    private fun message(data: String): DeviceMessage? {
        val p = SseParser()
        p.feed("event: message")
        p.feed("data: $data")
        return (p.feed("") as? Event.Message)?.message
    }

    @Test fun `l etat de la maison lu par l application`() {
        val e = MaisonWire.etat(o("""{"sourdine":{"active":true,"jusqu_a":1766000000000,"cause":"bouton"},"invite":true,"seul":false}"""))
        assertEquals(EtatMaison(Sourdine(1_766_000_000_000L, CauseSourdine.Bouton), true), e)
        assertEquals(EtatMaison(null, false), MaisonWire.etat(o("""{"sourdine":null,"invite":false}""")))
        // Une sourdine sans fin (« toujours ») ; une cause inconnue reste une sourdine.
        assertEquals(Sourdine(null, CauseSourdine.Voix), MaisonWire.etat(o("""{"sourdine":{"active":true,"jusqu_a":null,"cause":"voix"}}""")).sourdine)
        assertEquals(CauseSourdine.Autre, MaisonWire.etat(o("""{"sourdine":{"active":true,"cause":"???"}}""")).sourdine?.cause)
        // Illisible : rien d'actif (jamais une sourdine ni un mode invité inventés).
        assertEquals(EtatMaison(null, false), MaisonWire.etat(o("""{"sourdine":"oui","invite":"true"}""")))
        assertEquals(EtatMaison(null, false), MaisonWire.etat(o("""{"sourdine":{"active":false}}""")))
    }

    @Test fun `les corps envoyes`() {
        assertEquals("""{"actif":false}""", String(MaisonWire.corpsInvite(false)))
        assertEquals("""{"active":true,"duree":"1h"}""", String(MaisonWire.corpsSourdine(true, DureeSourdine.UneHeure)))
        assertEquals("""{"active":false}""", String(MaisonWire.corpsSourdine(false, null)))
    }

    @Test fun `le client parle aux routes du telephone et rend l etat`() = runBlocking {
        val appels = mutableListOf<Triple<String, String, String?>>()
        val porte = Porte { m, p, b ->
            appels += Triple(m, p, b?.let(::String))
            Answer(200, """{"ok":true,"sourdine":null,"invite":false}""")
        }
        val c = ClientMaison(porte)
        assertEquals(EtatMaison(null, false), c.invite(false))
        assertEquals(EtatMaison(null, false), c.sourdine(false))
        c.etat()
        assertEquals(listOf(
            Triple("POST", "/site/app/igor/invite", """{"actif":false}"""),
            Triple("POST", "/site/app/igor/sourdine", """{"active":false}"""),
            Triple("GET", "/site/app/igor/maison", null),
        ), appels)
    }

    @Test fun `un refus devient une erreur en mots`() = runBlocking {
        val c = ClientMaison { _, _, _ -> Answer(403, """{"error":"seul_le_telephone"}""") }
        val e = runCatching { c.invite(false) }.exceptionOrNull() as SiteException
        assertEquals(403, e.status)
    }

    @Test fun `l alarme arrive par le chemin des messages`() {
        val m = message("""{"id":"a1","kind":"alarme","titre":"Alarme : intrusion au salon","heure":"22:41","at":5,"photos":["/site/app/igor/cliche?c=1&j=abc","https://igor.exemple/site/app/igor/cliche?c=2&j=abc","/site/app/igor/cliche?c=3&j=abc","/site/app/igor/cliche?c=4"]}""")!!
        val a = m.maison as MessageMaison.Alarme
        assertEquals("Alarme : intrusion au salon", a.titre)
        assertEquals("22:41", a.heure)
        // Trois au plus, l'adresse complète ramenée à son chemin (la porte signée ne parle qu'au site appairé).
        assertEquals(listOf("/site/app/igor/cliche?c=1&j=abc", "/site/app/igor/cliche?c=2&j=abc", "/site/app/igor/cliche?c=3&j=abc"), a.photos)
        assertEquals("Alarme : intrusion au salon", m.title)
        // `type` est lu comme `kind` ; sans titre, un titre sûr ; sans photo, aucune.
        val b = message("""{"id":"a2","type":"alarme"}""")!!.maison as MessageMaison.Alarme
        assertEquals(MaisonWire.TITRE_ALARME, b.titre)
        assertTrue(b.photos.isEmpty())
    }

    @Test fun `les adresses de photo hors du site ou mal formees sont ecartees`() {
        for (p in listOf("http://igor.exemple/site/app/igor/cliche?c=1", "/site/autre/x", "/site/app/../secret", "javascript:alert(1)", "/site/app/igor/cliche?c=1#x", "/site/app/igor/cliche?c= 1", "")) {
            assertNull(p, MaisonWire.cheminPhoto(p))
        }
        assertEquals("/site/app/igor/cliche?c=1", MaisonWire.cheminPhoto("https://igor.exemple:8443/site/app/igor/cliche?c=1"))
    }

    @Test fun `les messages tels que le coeur les envoie (kind notification, type, champs a plat)`() {
        val a = message("""{"id":"c1","kind":"notification","type":"alarme","titre":"Alarme","heure":"03:12","photos":["https://igor.exemple/site/app/alarme-photo/ab-1?e=1&s=f0"]}""")!!.maison as MessageMaison.Alarme
        assertEquals(listOf("/site/app/alarme-photo/ab-1?e=1&s=f0"), a.photos)
        assertEquals(MessageMaison.Sourdine(Sourdine(null, CauseSourdine.Cle)),
            message("""{"id":"c2","kind":"notification","type":"sourdine","active":true,"jusqu_a":null,"cause":"cle"}""")!!.maison)
        assertEquals(MessageMaison.Sourdine(null),
            message("""{"id":"c3","kind":"notification","type":"sourdine","active":false,"jusqu_a":null,"cause":null}""")!!.maison)
        assertEquals(MessageMaison.Invite(true), message("""{"id":"c4","kind":"notification","type":"invite","actif":true}""")!!.maison)
    }

    @Test fun `la sourdine et le mode invite arrivent aussi par les messages`() {
        val s = message("""{"id":"s1","kind":"sourdine","sourdine":{"active":true,"jusqu_a":null,"cause":"cle"}}""")!!.maison
        assertEquals(MessageMaison.Sourdine(Sourdine(null, CauseSourdine.Cle)), s)
        assertEquals(MessageMaison.Sourdine(null), message("""{"id":"s2","kind":"sourdine","sourdine":null}""")!!.maison)
        assertEquals(MessageMaison.Invite(true), message("""{"id":"i1","kind":"invite","actif":true}""")!!.maison)
        assertEquals(MessageMaison.Invite(false), message("""{"id":"i2","kind":"invite","actif":"non"}""")!!.maison)
        // Une notification ordinaire n'en est pas une.
        assertNull(message("""{"id":"n1","kind":"notification","title":"T","text":"x"}""")!!.maison)
    }

    @Test fun `les mots des notifications`() {
        assertEquals("Igor est en sourdine", Phrases.titreSourdine)
        assertEquals("Jusqu'à 7:00 · mis au bouton", Phrases.detailSourdine(Sourdine(0L, CauseSourdine.Bouton), "7:00"))
        assertEquals("Jusqu'au prochain réveil · dit à la voix", Phrases.detailSourdine(Sourdine(null, CauseSourdine.Voix), null))
        assertEquals("Depuis le retrait de la clé", Phrases.detailSourdine(Sourdine(null, CauseSourdine.Cle), null))
        assertEquals("Mode invité actif", Phrases.titreInvite)
        assertFalse(Phrases.detailInvite.isBlank())
    }
}
