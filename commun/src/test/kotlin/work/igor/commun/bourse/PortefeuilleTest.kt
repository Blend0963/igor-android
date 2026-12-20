package work.igor.commun.bourse

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

class PortefeuilleTest {
    private val corps = """{"ok":true,"portefeuille":{"lignes":[
        {"valeur":"Air Liquide","parts":42.5,"prixUnitaire":112.64,"investi":4787.2,"valeurActuelle":5812.3,"plusValue":1025.1,"plusValuePct":21.41,"jourPct":-0.85,"devise":"EUR"},
        {"valeur":"Nvidia","parts":3,"prixUnitaire":90,"investi":270,"valeurActuelle":null,"plusValue":null,"plusValuePct":null,"jourPct":null,"devise":null},
        {"valeur":"","parts":1,"prixUnitaire":1,"investi":1}],
        "total":{"investi":4787.2,"valeur":5812.3,"plusValue":1025.1,"plusValuePct":21.41,"jourPct":-0.85},"manquantes":1,"devise":"EUR"}}"""

    @Test fun lit_lignes_total_et_manquantes() {
        val p = LecturePortefeuille.portefeuille(corps)!!
        assertEquals(2, p.lignes.size)
        assertEquals(42.5, p.lignes[0].parts, 0.0)
        assertEquals(1025.1, p.lignes[0].plusValue!!, 1e-9)
        assertNull(p.lignes[1].valeurActuelle)
        assertEquals(5812.3, p.total!!.valeur, 1e-9)
        assertEquals(1, p.manquantes)
        assertEquals("EUR", p.devise)
    }

    @Test fun sans_total_ni_ligne() {
        val p = LecturePortefeuille.portefeuille("""{"ok":true,"portefeuille":{"lignes":[],"total":null,"manquantes":0,"devise":"EUR"}}""")!!
        assertTrue(p.lignes.isEmpty()); assertNull(p.total)
        assertNull(LecturePortefeuille.portefeuille("pas du json"))
    }

    @Test fun enregistre_envoie_les_lignes_et_refuse_les_nombres_faux() = runBlocking {
        var envoye: String? = null
        val porte = object : Porte {
            override suspend fun appel(methode: String, chemin: String, corps: ByteArray?): Answer {
                envoye = "$methode $chemin ${corps?.decodeToString()}"
                return Answer(200, this@PortefeuilleTest.corps)
            }
        }
        ClientBourse(porte).enregistrePortefeuille(listOf(LignePortefeuille("Air Liquide", 42.5, 112.64)))
        assertEquals("""PUT /site/app/bourse/portefeuille {"lignes":[{"valeur":"Air Liquide","parts":42.5,"prixUnitaire":112.64}]}""", envoye)
        val faux = runCatching { ClientBourse(porte).enregistrePortefeuille(listOf(LignePortefeuille("X", 0.0, 1.0))) }.exceptionOrNull()
        assertTrue(faux is SiteException)
    }

    @Test fun un_403_dit_que_le_portefeuille_est_au_proprietaire() = runBlocking {
        val porte = object : Porte { override suspend fun appel(methode: String, chemin: String, corps: ByteArray?) = Answer(403, """{"ok":false,"error":"réservé au propriétaire d'Igor"}""") }
        val e = runCatching { ClientBourse(porte).portefeuille() }.exceptionOrNull() as SiteException
        assertEquals(403, e.status)
    }
}
