package work.igor.commun

import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

/** « Overpass de la maison » (croquis 157, planche C) : les mêmes mots que la page du site (reglages-overpass.js). */
class EtatOverpassTest {
    private val corps = """{"ok":true,"repond":true,"ms":412,"donnees_du":"2026-12-21T07:45:00Z",
        "part_maison":{"maison":97,"miroir":2,"tomtom":1},"pays":["france"],
        "disque":{"utilise_go":61.5,"libre_go":80,"total_go":140},"construction":null,"adresse":"http://10.0.0.1"}"""
    private val jour = LocalDate.of(2026, 12, 21)

    @Test fun luEtDitCommeLaPlanche() {
        val e = OverpassWire.lire(corps)!!
        val p = OverpassWire.presente(e, jour)
        assertEquals(listOf(
            LigneOverpass("État", "Répond · 0,4 s", TonOverpass.OK),
            LigneOverpass("Données d'OpenStreetMap", "du 21 déc. 2026"),
            LigneOverpass("Pays", "France"),
            LigneOverpass("Recherches servies par la maison", "97 % (7 jours)"),
        ), p.lignes)
        assertEquals(DisqueOverpass("62 Go sur 140 Go", 44, 44, manque = false), p.disque)
        assertNull(p.note)
    }

    @Test fun neRepondPasEtConstruction() {
        val e = OverpassWire.lire(corps.replace("\"repond\":true", "\"repond\":false").replace("\"construction\":null", "\"construction\":{\"depuis\":\"2026-12-21T07:45\"}"))!!
        val p = OverpassWire.presente(e, jour)
        assertEquals(LigneOverpass("État", "Ne répond pas", TonOverpass.KO), p.lignes[0])
        assertEquals("Les recherches passent par les serveurs publics en attendant.", p.note)
        assertEquals("commencée à 07:45", p.lignes.first { it.libelle == "Construction en cours" }.valeur)
        assertFalse(p.lignes.any { it.libelle == "Données d'OpenStreetMap" })
        val hier = OverpassWire.lire(corps.replace("\"construction\":null", "\"construction\":{\"depuis\":\"2026-12-20T23:10\"}"))!!
        assertEquals("commencée le 20 déc. 2026 à 23:10", OverpassWire.presente(hier, jour).lignes.first { it.libelle == "Construction en cours" }.valeur)
    }

    @Test fun pasRegleEtValeursFausses() {
        val e = OverpassWire.lire("""{"ok":true,"repond":null,"ms":-3,"donnees_du":"<x>","part_maison":{"maison":1},"pays":"france",
            "disque":{"utilise_go":"beaucoup"},"construction":{"depuis":"demain"}}""")!!
        assertEquals(EtatOverpass(null, null, null, null, emptyList(), null, null), e)
        val p = OverpassWire.presente(e, jour)
        assertEquals(listOf(LigneOverpass("État", "Pas réglé", TonOverpass.SOURD)), p.lignes)
        assertNull(p.disque)
        assertNull(OverpassWire.lire("""{"ok":false}"""))
        assertNull(OverpassWire.lire("pas du json"))
    }

    @Test fun disquePleinPaysEtAucuneRecherche() {
        val plein = OverpassWire.lire(corps.replace("\"utilise_go\":61.5", "\"utilise_go\":90"))!!
        assertTrue(OverpassWire.presente(plein, jour).disque!!.manque)
        val rien = OverpassWire.lire(corps.replace("\"maison\":97,\"miroir\":2,\"tomtom\":1", "\"maison\":0,\"miroir\":0,\"tomtom\":0"))!!
        assertEquals("aucune recherche ces 7 jours", OverpassWire.presente(rien, jour).lignes.last().valeur)
        assertEquals(listOf("Belgique", "Royaume-Uni", "Ile de france"), listOf("belgium", "united-kingdom", "ile-de-france").map(OverpassWire::nomPays))
    }
}
