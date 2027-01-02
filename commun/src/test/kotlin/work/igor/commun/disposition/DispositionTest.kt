package work.igor.commun.disposition

import java.time.ZonedDateTime
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.TileSpec

class DispositionTest {
    private val texte = """{"version":"v1","vue":"commandes","commandes":[
        {"id":"0.0","entite":"light.salon","nom":"Salon","piece":"Salon"},{"id":"0.1","entite":"light.chevet","nom":"Chevet","piece":"Chambre"},
        {"id":"0.2","entite":"fan.ventilo","nom":"Ventilateur","piece":"Salon"},{"id":"0.3","nom":null,"piece":null},{"id":"1.0","entite":"media_player.enceinte","nom":"Enceinte","piece":"Salon"},
        {"id":"1.1","entite":"scene.soiree","nom":"Soirée","piece":"Salon"},{"id":"pas un id","entite":"light.x"}],
        "pieces":[{"nom":"Chambre","vraie":true,"appareils":[{"entite":"light.chevet","nom":"Chevet"}]},
        {"nom":"Salon","vraie":true,"appareils":[{"entite":"light.lampadaire","nom":"Lampadaire"},{"entite":"switch.cachee","nom":"Prise cachée","discret":true},{"entite":"script.menage","nom":"Ménage"}]}],
        "nouveaux":[{"entite":"cover.bureau","nom":"Store du bureau","vu":1767225600000,"piece":null}],
        "ecrans":[{"tableau":"igor-tablette","vue":"maison","nom":"Tablette","borne":true,"commandes":12},{"tableau":"igor-telephone","vue":"commandes","nom":"Téléphone","borne":false,"commandes":6}]}"""
    private val d = Disposition.lis(texte)!!
    private val tablette = d.ecrans[0]

    @Test fun `lecture tolerante`() {
        assertEquals(6, d.commandes.size); assertNull(d.commandes[3].entite); assertEquals("Store du bureau", d.nouveaux[0].nom); assertTrue(tablette.borne)
        for (t in listOf("", "[]", "{}", """{"version":"v"}""")) assertNull(Disposition.lis(t))
    }

    @Test fun `groupes, pieces d'abord, scenes a la fin`() {
        assertEquals(listOf("Chambre", "Salon", "Sans pièce", "Scènes"), Brouillon(d).groupes.map { it.titre })
        assertEquals(listOf("Chambre", "Salon", null, "Salon"), Brouillon(d).groupes.map { it.piece })
    }

    @Test fun `deplacer ne touche que sa piece`() {
        val b = Brouillon(d).deplace("1.0", 0)
        assertEquals(listOf("1.0", "0.1", "0.0", "0.3", "0.2", "1.1"), b.ordre.map { it.id }); assertTrue(b.change)
        assertEquals(d.commandes, b.deplace("1.0", 99).ordre); assertEquals(b, b.deplace("9.9", 0))
    }

    @Test fun `retirer puis remettre reprend la commande d'origine`() {
        val b = Brouillon(d).retire("0.2"); assertFalse(b.affiche("fan.ventilo"))
        val r = b.ajoute("fan.ventilo", "Autre nom", "Salon")
        assertEquals("0.2", r.ordre.first { it.entite == "fan.ventilo" }.id); assertTrue(r.ajouts.isEmpty())
    }

    @Test fun `ajouter range a la fin de la piece, une seule fois`() {
        val b = Brouillon(d).ajoute("light.lampadaire", "Lampadaire", "Salon")
        assertEquals(listOf("0.0", "0.1", "0.2", "0.3", "1.0", "+light.lampadaire", "1.1"), b.ordre.map { it.id }); assertEquals(b, b.ajoute("light.lampadaire", "x", null))
    }

    @Test fun `corps, la tablette seulement si on l'a demandee`() {
        val b = Brouillon(d).ajoute("light.lampadaire", "Lampadaire", "Salon").ajoute("script.menage", "Ménage", "Salon")
        assertFalse("aussi" in b.corps()); assertTrue("""{"entite":"light.lampadaire"}""" in b.corps())
        // Un programme ne part pas sur un écran borné.
        assertTrue(""""aussi":{"igor-tablette":["light.lampadaire"]}""" in b.copy(aussi = setOf("igor-tablette")).corps())
    }

    @Test fun `recherche sans accents, appareils discrets compris`() {
        assertEquals(listOf("switch.cachee"), Brouillon(d).recherche("CACHEE").map { it.second.entite })
        assertTrue(Brouillon(d).recherche("  ").isEmpty()); assertEquals(1, Brouillon(d).recherche("chambre").size)
    }

    @Test fun `quand un appareil a ete vu`() {
        val m = ZonedDateTime.parse("2026-01-02T08:00:00+01:00[Europe/Paris]")
        fun le(t: String) = Brouillon.quand(ZonedDateTime.parse(t).toInstant().toEpochMilli(), m)
        assertEquals("hier", le("2026-01-01T23:00:00+01:00[Europe/Paris]")); assertEquals("aujourd'hui", le("2026-01-02T00:10:00+01:00[Europe/Paris]")); assertEquals("il y a 4 jours", le("2025-12-29T12:00:00+01:00[Europe/Paris]"))
    }

    @Test fun `le dessin de tous les jours, sinon le nom`() {
        val connue = TileSpec("light.salon", "Ancien", "mdi:sofa")
        assertEquals("mdi:sofa", Brouillon.dessin(d.commandes[0], mapOf("light.salon" to connue)).icon); assertEquals("Salon", Brouillon.dessin(d.commandes[0], mapOf("light.salon" to connue)).name)
        assertTrue(Brouillon.dessin(d.commandes[3], emptyMap()).alarm)
    }

    @Test fun `client, adresses et reponses`() = runBlocking {
        val appels = mutableListOf<String>(); var suite = Answer(200, texte)
        val c = ClientDisposition(Porte { m, p, _ -> appels += "$m $p"; suite })
        assertEquals("v1", c.lis("igor-telephone", "commandes")?.version); c.lis("igor-tablette", null)
        assertEquals(listOf("GET /site/app/disposition/igor-telephone?vue=commandes", "GET /site/app/disposition/igor-tablette"), appels)
        val b = Brouillon(d).ajoute("light.lampadaire", "L", "Salon").copy(aussi = setOf("igor-tablette"))
        suite = Answer(200, """{"version":"v2","ailleurs":{"igor-tablette":false}}"""); assertEquals(SuiteDisposition.Faite(listOf("Tablette")), c.enregistre("igor-telephone", b))
        suite = Answer(200, """{"version":"v2","ailleurs":{"igor-tablette":true}}"""); assertEquals(SuiteDisposition.Faite(emptyList()), c.enregistre("igor-telephone", b))
        suite = Answer(409, "{}"); assertEquals(SuiteDisposition.Changee, c.enregistre("igor-telephone", b))
        suite = Answer(502, ""); assertTrue(c.enregistre("igor-telephone", b) is SuiteDisposition.Refus); assertNull(c.lis("igor-telephone", null))
    }
}
