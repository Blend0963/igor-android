package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les pistes de ski d'igor-geo (croquis 148) : lecture, couleurs, mots, dessin ; et les sentiers sans raster. */
class PistesTest {
    private val tuile = Json.parseToJsonElement(
        """
        {"ok":true,"pending":false,"geojson":{"type":"FeatureCollection","features":[
          {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[6.1,45.1],[6.11,45.11]]]},
           "properties":{"id":"w1","sorte":"alpin","niveau":"rouge","couleur":"#D7372F","nom":"La Combe"}},
          {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[6.12,45.1],[6.12,45.14]]]},
           "properties":{"id":"w4","sorte":"remontee","remontee":"telesiege","niveau":"","couleur":"#3A3A40","nom":"TSD des Essais"}},
          {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[6.13,45.1],[6.13,45.12]]]},
           "properties":{"id":"w9","sorte":"inconnue","niveau":"","couleur":"javascript:x","nom":""}}
        ]}}
        """.trimIndent(),
    )

    @Test fun `lecture d'un carré de pistes`() {
        val t = Lecture.pistes(tuile)
        assertFalse(t.enAttente)
        assertEquals(listOf("w1", "w4"), t.pistes.map { it.id })
        val p = t.pistes[0]
        assertEquals(Piste.Sorte.ALPIN, p.sorte)
        assertEquals(Piste.Niveau.ROUGE, p.niveau)
        assertEquals(PointGeo(45.1, 6.1), p.traces[0][0])
        assertEquals(Piste.Sorte.REMONTEE, t.pistes[1].sorte)
        assertEquals("telesiege", t.pistes[1].remontee)
    }

    @Test fun `en attente sans données`() {
        val t = Lecture.pistes(Json.parseToJsonElement("""{"ok":false,"pending":true,"geojson":null}"""))
        assertTrue(t.enAttente)
        assertTrue(t.pistes.isEmpty())
    }

    @Test fun `couleurs françaises fixées par l'application, jamais celles du serveur`() {
        assertEquals("#2E9B4E", Pistes.couleur(Piste.Sorte.ALPIN, Piste.Niveau.VERT))
        assertEquals("#2E6FD8", Pistes.couleur(Piste.Sorte.ALPIN, Piste.Niveau.BLEU))
        assertEquals("#D7372F", Pistes.couleur(Piste.Sorte.FOND, Piste.Niveau.ROUGE))
        assertEquals("#1B1B1F", Pistes.couleur(Piste.Sorte.ALPIN, Piste.Niveau.NOIR))
        assertEquals("#E8833A", Pistes.couleur(Piste.Sorte.RANDO, Piste.Niveau.AUCUN))
        assertEquals("#3A3A40", Pistes.couleur(Piste.Sorte.REMONTEE, Piste.Niveau.AUCUN))
        assertEquals("#8A8F98", Pistes.couleur(Piste.Sorte.ALPIN, Piste.Niveau.AUCUN))
    }

    @Test fun `les mots d'une piste`() {
        val t = Lecture.pistes(tuile).pistes
        assertEquals("Piste rouge · ski alpin", Pistes.sousTitre(t[0]))
        assertEquals("Télésiège", Pistes.sousTitre(t[1]))
        assertEquals("La Combe", Pistes.titre(t[0]))
        assertEquals("Piste sans nom", Pistes.titre(t[0].copy(nom = "")))
    }

    @Test fun `la remontée en pointillé, liseré blanc sous une piste noire`() {
        val t = Lecture.pistes(tuile).pistes
        assertTrue(Pistes.pointillee(t[1]))
        assertFalse(Pistes.pointillee(t[0]))
        assertEquals("#FFFFFF", Pistes.lisere(t[0].copy(niveau = Piste.Niveau.NOIR)))
        assertNull(Pistes.texte(t[0], 12.0))
        assertEquals("La Combe", Pistes.texte(t[0], 14.0))
    }

    @Test fun `le calque Pistes se garde et se relit`() {
        val r = ReglagesCarte().avec(Calque.PISTES, true)
        assertTrue(Calque.PISTES in ReglagesCarte.lis(r.enTexte()).calques)
    }

    @Test fun `plus de couche raster de Waymarked Trails, les sentiers sont vectoriels`() {
        assertFalse(SentiersWaymarked.visible(calqueSentiers = true, themeRandonnee = true))
        assertEquals("Sentiers et pistes : données © OpenStreetMap", SentiersWaymarked.ATTRIBUTION)
    }
}
