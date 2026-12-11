package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.SiteException
import java.time.LocalDate

/** L'agenda (`/site/app/agenda`) : réponses écrites à la main, données inventées. */
class ClientAgendaTest {
    private val h = 1_797_000_000_000L
    private val u = "0b6c3c1e-2f5a-4c39-9d7e-0a1b2c3d4e5f"

    private val calendriers = """{"fuseau":"Europe/Paris","calendriers":[
        {"id":"c-maison","nom":"Maison","couleur":"#B48CE0","sorte":"local","ecriture":true,"montre":true,"defaut":true},
        {"id":"c-perso","nom":"Personnel","couleur":"#4FC3D9","sorte":"nextcloud","ecriture":true,"montre":true,"defaut":false},
        {"id":"c-anniv","nom":"Anniversaires","couleur":"rouge;","sorte":"autre","ecriture":false,"montre":false,"defaut":false},
        {"nom":"sans id"}
    ],"synchro":{"etat":"erreur","a":$h,"erreur":"identifiants refusés"}}"""

    @Test fun `calendars are read with the house time zone and the sync state`() = runTest {
        val p = FaussePorte(200 to calendriers)
        val a = ClientAgenda(p).calendriers()
        assertEquals("/site/app/agenda/calendriers", p.appels[0].second)
        assertEquals("Europe/Paris", a.fuseau)
        assertEquals(listOf("c-maison", "c-perso", "c-anniv"), a.calendriers.map { it.id })
        assertTrue(a.calendriers[0].defaut)
        assertEquals(SorteCalendrier.NEXTCLOUD, a.calendriers[1].sorte)
        // Une couleur folle : la couleur sourde ; une sorte inconnue : locale.
        assertEquals(0xFF9A948AL, a.calendriers[2].couleur)
        assertEquals(SorteCalendrier.LOCAL, a.calendriers[2].sorte)
        assertFalse(a.calendriers[2].ecriture)
        assertEquals(Synchro("erreur", h, "identifiants refusés"), a.synchro)
    }

    @Test fun `an unknown time zone falls back to null`() = runTest {
        val a = ClientAgenda(FaussePorte(200 to """{"fuseau":"Lune/Base","calendriers":[]}""")).calendriers()
        assertNull(a.fuseau)
        assertNull(a.synchro)
    }

    @Test fun `events of a period, read tolerantly`() = runTest {
        val p = FaussePorte(200 to """{"fuseau":"Europe/Paris","occurrences":[
            {"id":"${u}_$h","evenement":"$u","calendrier":"c-perso","titre":"Piscine","debut":$h,"fin":${h + 3_600_000},"journee":false,"recurrent":true,"enAttente":true,"lectureSeule":false,"lieu":"Centre","alerteMin":10},
            {"id":"$u","evenement":"$u","calendrier":"c-maison","titre":"Anniversaire","debut":$h,"fin":${h + 86_400_000},"journee":true,"recurrent":false,"enAttente":false,"lectureSeule":true},
            {"id":"../x","titre":"mauvais","debut":$h,"fin":$h},
            {"id":"y","titre":"à l'envers","debut":${h + 10},"fin":$h}
        ]}""")
        val l = ClientAgenda(p).evenements(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20))
        assertEquals("/site/app/agenda/evenements?de=2026-12-14&a=2026-12-20", p.appels[0].second)
        assertEquals(2, l.size)
        assertEquals("Piscine", l[0].titre)
        assertTrue(l[0].recurrent && l[0].enAttente)
        assertEquals("Centre", l[0].lieu)
        assertEquals(10, l[0].alerteMin)
        assertTrue(l[1].journee && l[1].lectureSeule)
    }

    @Test fun `adding sends house-time strings, nothing empty`() = runTest {
        val p = FaussePorte(200 to """{"occurrence":{"id":"$u","evenement":"$u","calendrier":"c-maison","titre":"Dentiste","debut":$h,"fin":${h + 3_600_000},"journee":false}}""")
        val o = ClientAgenda(p).ajoute(NouvelEvenement("  Dentiste ", "2026-12-14T15:00", "2026-12-14T16:00", lieu = " ", calendrier = "c-maison", repetition = FrequenceAgenda.SEMAINE, alerteMin = 30))
        assertEquals("Dentiste", o?.titre)
        assertEquals("POST", p.appels[0].first)
        assertEquals("/site/app/agenda/evenements", p.appels[0].second)
        val c = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals("Dentiste", c["titre"]!!.jsonPrimitive.content)
        assertEquals("2026-12-14T15:00", c["debut"]!!.jsonPrimitive.content)
        assertEquals("false", c["journee"]!!.jsonPrimitive.content)
        assertFalse(c.containsKey("lieu"))
        assertEquals("semaine", c["repetition"]!!.jsonObject["frequence"]!!.jsonPrimitive.content)
        assertEquals("30", c["alerteMin"]!!.jsonPrimitive.content)
    }

    @Test fun `nothing leaves without a title or with a bad date`() = runTest {
        val p = FaussePorte()
        for (n in listOf(NouvelEvenement(" ", "2026-12-14T15:00"), NouvelEvenement("x", "demain"), NouvelEvenement("x", "2026-12-14T15:00", "2026-12-14T14:00"))) {
            try {
                ClientAgenda(p).ajoute(n)
                fail("refus attendu")
            } catch (e: SiteException) {
                assertEquals(0, e.status)
            }
        }
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `changing and deleting say which dates`() = runTest {
        val p = FaussePorte(200 to """{"occurrence":{"id":"$u","evenement":"$u","calendrier":"c","titre":"Piscine","debut":$h,"fin":${h + 1}}}""", 200 to """{"ok":true}""", 404 to """{"error":"événement inconnu"}""")
        val c = ClientAgenda(p)
        c.modifie("${u}_$h", ChangementEvenement(debut = "2026-12-14T19:00", fin = "2026-12-14T20:00", alerteMin = null, sansAlerte = true), Portee.SUIVANTES)
        assertEquals("PATCH", p.appels[0].first)
        assertEquals("/site/app/agenda/evenements/${u}_$h", p.appels[0].second)
        val corps = Json.parseToJsonElement(p.appels[0].third!!).jsonObject
        assertEquals("suivantes", corps["portee"]!!.jsonPrimitive.content)
        assertEquals("null", corps["alerteMin"].toString())
        assertFalse(corps.containsKey("titre"))
        c.supprime("${u}_$h", Portee.CELLE_CI)
        assertEquals("/site/app/agenda/evenements/${u}_$h?portee=celle_ci", p.appels[1].second)
        try {
            c.supprime(u, Portee.SERIE)
            fail()
        } catch (e: SiteException) {
            assertEquals("Cet événement n'existe plus.", e.message)
        }
        try {
            c.supprime("../../x", Portee.SERIE)
            fail()
        } catch (e: SiteException) {
            assertEquals(0, e.status)
        }
    }

    @Test fun `syncing now`() = runTest {
        val p = FaussePorte(200 to """{"ok":true,"synchro":{"etat":"ok","a":$h}}""")
        assertEquals(Synchro("ok", h, null), ClientAgenda(p).synchronise())
        assertEquals("POST" to "/site/app/agenda/synchro", p.appels[0].first to p.appels[0].second)
    }
}
