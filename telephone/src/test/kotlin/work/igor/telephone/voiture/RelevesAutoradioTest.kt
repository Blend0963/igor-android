package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.voiture.CodeVu
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Memoire
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet
import work.igor.voiture.ecrans.CarteNotee

/** La carte d'un code apparu ou d'un moment noté (croquis 245), et ce que « oublier » efface. */
class RelevesAutoradioTest {
    @get:Rule val dossier = TemporaryFolder()
    private val h = object : Horloge { var t = 0L; override fun maintenant() = 1_790_000_000_000 + t; override fun ecoule() = t }
    private val cles = HashMap<String, String>()
    private val memoire = object : Memoire {
        override fun lit(cle: String) = cles[cle]
        override fun ecrit(cle: String, valeur: String?) { if (valeur == null) cles.remove(cle) else cles[cle] = valeur }
    }
    private val r by lazy { RelevesAutoradio(dossier.root, memoire, h) { null } }
    private fun roule() = r.seconde(EtatVoiture.ARRET.copy(
        trajet = Trajet(1_790_000_000_000, true, 1_790_000_000_000, h.maintenant(), 1.0, 1.0, 0.0, 1.0, 1.0, null, 0.0, 0, 0, 0, 0, null, null, null, null, null),
        mesures = mapOf(0x0C to Mesure(0x0C, 900.0, h.maintenant())),
    ))
    private fun code(c: String = "P0299", figee: Map<String, Double> = emptyMap()) = CodeVu(h.maintenant(), c, "Suralimentation insuffisante (turbo)", false, figee)

    @Test fun `un code apparu, une carte, une seule fois`() {
        roule()
        r.code(code())
        val c = r.carte.value!!
        assertEquals("Suralimentation insuffisante (turbo)" to "P0299 · mesures enregistrées", c.titre to c.sous)
        assertTrue(c.code)
        r.montree(c.cle)
        assertNull(r.carte.value)
        r.code(code(figee = mapOf("0C" to 2310.0)))
        assertNull(r.carte.value)
    }

    @Test fun `un moment, dit enregistre seulement s'il l'est`() {
        r.moment("vibre en accélérant")
        assertEquals("« Vibre en accélérant »" to "noté", r.carte.value!!.let { it.titre to it.sous })
        r.montree(r.carte.value!!.cle)
        roule(); h.t += 500
        r.moment("vibre en accélérant")
        assertEquals("noté · mesures enregistrées", r.carte.value!!.sous)
    }

    @Test fun `l'une apres l'autre, et une carte retenue finit par ceder`() {
        r.code(code()); h.t += 10; r.code(code("P0401"))
        assertEquals("P0299", r.carte.value!!.sous)
        r.montree("autre"); assertEquals("P0299", r.carte.value!!.sous)
        r.montree(r.carte.value!!.cle); assertEquals("P0401", r.carte.value!!.sous)
        h.t += CarteNotee.VIE_MS; r.tic()
        assertNull(r.carte.value)
    }

    @Test fun `oublier efface les releves, la carte et le numero de serie`() {
        roule(); r.moment("bruit"); cles["obd.serie"] = "VF3ABC12345678901"
        assertTrue(dossier.root.listFiles()!!.isNotEmpty())
        r.oublie()
        assertTrue(dossier.root.listFiles()!!.isEmpty()); assertNull(r.carte.value); assertTrue("obd.serie" !in cles)
    }
}
