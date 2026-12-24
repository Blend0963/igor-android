package work.igor.telephone.page205

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.bourse.LigneCalculee
import work.igor.commun.bourse.PointBourse
import work.igor.commun.bourse.Portefeuille
import work.igor.commun.bourse.SerieBourse
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.TypePhase
import java.time.LocalDate

/** Les règles des pages du croquis 205, sans écran. */
class PagesSuiteTest {
    private val z = PageEssai.zone
    private fun le(j: Int, h: Int, m: Int = 0) = PageEssai.le(j, h, m)

    @Test fun `la nuit se dessine en marches, sans deborder`() {
        val n = Nuit("n", 0, 100, listOf(Phase(50, 120, TypePhase.Profond), Phase(0, 50, TypePhase.Eveil)))
        assertEquals(listOf(Triple(0f, .5f, 0), Triple(.5f, 1f, 3)), marchesNuit(n))
        assertEquals(emptyList<Triple<Float, Float, Int>>(), marchesNuit(Nuit("n", 5, 5, n.phases)))
        assertEquals("6 h 00", dureeNuit(21_600)); assertEquals("0 h 05", dureeNuit(300))
    }

    @Test fun `une note dit quand elle a change`() {
        val m = le(23, 19, 32)
        assertEquals("ce matin", quandModifiee(le(23, 9), m, z)); assertEquals("cet après-midi", quandModifiee(le(23, 15), m, z))
        assertEquals("ce soir", quandModifiee(le(23, 19), m, z)); assertEquals("hier", quandModifiee(le(22, 9), m, z))
        assertEquals("lundi", quandModifiee(le(21, 9), m, z)); assertEquals("le 3 déc.", quandModifiee(le(3, 9), m, z))
        assertEquals("9/14", boutDeNote(PageEssai.notes.notes!![3], m, z)); assertEquals("9 choses sur 14", sousDeNote(PageEssai.notes.notes!![3]))
    }

    @Test fun `les jours et les rendez-vous se disent simplement`() {
        val j = LocalDate.of(2026, 12, 23)
        assertEquals("Aujourd'hui", nomDuJour(j, j)); assertEquals("Demain", nomDuJour(j.plusDays(1), j)); assertEquals("Vendredi 25 décembre", nomDuJour(j.plusDays(2), j))
        val o = PageEssai.agenda.occurrences!![3]
        assertEquals("jusqu'à 10:00 · Cabinet du centre", detailRendezVous(o, z)); assertEquals("09:15", debutRendezVous(o, z)); assertEquals("jour", debutRendezVous(o.copy(journee = true), z))
        assertEquals("hier", quandOperation("22/12/2026", j)); assertEquals("lundi", quandOperation("21/12/2026", j)); assertEquals("1 décembre", quandOperation("01/12/2026", j)); assertEquals("?", quandOperation("?", j))
    }

    private fun ligne(n: String, parts: Double, devise: String? = "EUR") = LigneCalculee(n, parts, 1.0, parts, parts, 0.0, 0.0, 0.0, devise)
    private fun serie(n: String, vararg p: Pair<Long, Double>, devise: String = "EUR") = n to SerieBourse(n, devise, 1.0, null, true, "mois", p.map { PointBourse(it.first, it.second, it.second, it.second, it.second) })

    @Test fun `la courbe du portefeuille additionne les parts aux cours connus`() {
        val p = Portefeuille(listOf(ligne("A", 2.0), ligne("B", 1.0)), null, 0, "EUR")
        val c = CourbePortefeuille.calcule(p, mapOf(serie("A", 1L to 10.0, 3L to 12.0), serie("B", 2L to 5.0, 4L to 6.0)))!!
        assertEquals(listOf(2L to 25.0, 3L to 29.0, 4L to 30.0), c.map { it.t to it.c })
        // Une courbe manque, ou deux monnaies : rien n'est inventé.
        assertNull(CourbePortefeuille.calcule(p, mapOf(serie("A", 1L to 10.0, 3L to 12.0))))
        assertNull(CourbePortefeuille.calcule(p.copy(lignes = listOf(ligne("A", 2.0), ligne("B", 1.0, "USD"))), mapOf(serie("A", 1L to 1.0, 2L to 1.0), serie("B", 1L to 1.0, 2L to 1.0))))
        assertEquals("+ 1,2 %", pourcent(1.24)); assertEquals("− 0,4 %", pourcent(-0.4))
    }

    @Test fun `un rappel dit quand il sonne et ou`() {
        val m = PageEssai.maintenant
        fun r(q: Long, rep: work.igor.commun.coeur.Repete? = null) = work.igor.commun.coeur.Rappel("r", "x", q, rep, emptyList(), work.igor.commun.coeur.EtatRappel.ACTIF, null, false)
        assertEquals("Ce soir à 21 h, dans 1 h 28", quandSonne(r(le(23, 21)), m, z)); assertEquals("Demain à 10 h 30, dans 14 h 58", quandSonne(r(le(24, 10, 30)), m, z))
        assertEquals("Samedi à 9 h", quandSonne(r(le(26, 9)), m, z)); assertEquals("Ce soir à 19 h 40, dans 8 min", quandSonne(r(le(23, 19, 40)), m, z))
        assertEquals("tous les samedis", jourDeRappel(r(le(26, 9), work.igor.commun.coeur.Repete(work.igor.commun.coeur.Frequence.SEMAINE, listOf(6))), m, z))
        assertEquals("tous les lundis, mercredis", jourDeRappel(r(le(26, 9), work.igor.commun.coeur.Repete(work.igor.commun.coeur.Frequence.SEMAINE, listOf(3, 1))), m, z))
        assertEquals("Igor le dira à voix haute à la maison et vos téléphones sonneront.", ouSonne(listOf(work.igor.commun.coeur.Ou.TELEPHONE, work.igor.commun.coeur.Ou.MAISON)))
    }

    @Test fun `une reponse se lit sans ses signes`() {
        assertEquals("Titre\n• un **deux**\nlien", motsSimples("## Titre\n\n- un **deux**\n|---|---|\n[lien](https://exemple.fr)"))
    }

    @Test fun `seul un fait de la semaine pas encore confirme passe en grand`() {
        val m = PageEssai.maintenant
        fun f(id: String, j: Int) = work.igor.commun.coeur.Fait(id, id, "preference", 1.0, le(j, 9), null, null)
        val l = listOf(f("vieux", 2), f("a", 20), f("b", 22))
        assertEquals("b", faitNouveau(l, emptySet(), m)?.id); assertEquals("a", faitNouveau(l, setOf("b"), m)?.id); assertNull(faitNouveau(l, setOf("a", "b"), m))
    }

    @Test fun `les couts du mois en cours s'arretent a aujourd'hui`() {
        val d = work.igor.commun.coeur.CoutsMois("2026-12", 1.0, null, emptyList(), emptyList(), listOf(work.igor.commun.coeur.CoutJour("2026-12-02", .5), work.igor.commun.coeur.CoutJour("2026-12-23", .25)), emptyList())
        val b = barresDuMois(d, PageEssai.maintenant, z)
        assertEquals(23, b.size); assertEquals(1f, b[1]); assertEquals(.5f, b[22]); assertEquals(30, barresDuMois(d.copy(mois = "2026-11"), PageEssai.maintenant, z).size)
    }

    @Test fun `l'arc du jour connait les heures passees par demain`() {
        val m = PageEssai.maintenant
        val h = (0..30).map { work.igor.commun.meteo.HeureMeteo(le(23, 19) + it * 3_600_000L, it.toDouble(), 3, false, if (it == 0) 20 else 0, null) }
        assertEquals("19 h · pluie 20 %", phraseDeLHeure(heureDeLArc(h, 19, m, z)!!, m, z)); assertEquals("demain 7 h · couvert", phraseDeLHeure(heureDeLArc(h, 7, m, z)!!, m, z))
        assertNull(heureDeLArc(h.take(3), 7, m, z))
        fun p(min: Int, mm: Double) = work.igor.commun.meteo.Pluie15(m + min * 60_000L, mm)
        assertEquals("pluie dans 15 min", phraseDePluie(listOf(p(0, 0.0), p(15, .4)), m)); assertEquals("il pleut", phraseDePluie(listOf(p(-5, .4)), m)); assertEquals("pas de pluie", phraseDePluie(listOf(p(0, 0.0)), m))
    }

    @Test fun `un message dit depuis quand, et se nomme sans titre`() {
        val m = PageEssai.maintenant
        fun n(q: Long, t: String = "x", c: String = "") = work.igor.commun.SentRow("17:30", t, c, "", q)
        assertEquals("Il y a cinq minutes", ilYA(n(m - 5 * 60_000L), m, z)); assertEquals("À 17:30", ilYA(n(le(23, 17, 30)), m, z)); assertEquals("Hier à 22:10", ilYA(n(le(22, 22, 10)), m, z))
        assertEquals("Bonjour", titreDe(n(m, "", "**Bonjour**\nla suite")))
    }

    @Test fun `un titre frais dit depuis combien de temps`() {
        val m = PageEssai.maintenant; fun q(t: Long) = java.time.Instant.ofEpochMilli(t).toString()
        assertEquals("il y a une heure", quandParu(q(m - 62 * 60_000L), m, z)); assertEquals("il y a 3 heures", quandParu(q(m - 200 * 60_000L), m, z))
        assertEquals("hier 08:00", quandParu(q(le(22, 8)), m, z)); assertNull(quandParu(null, m, z))
        assertEquals("18:40", heureDuFil(le(23, 18, 40), m, z)); assertEquals("lundi", heureDuFil(le(21, 9), m, z))
    }
}
