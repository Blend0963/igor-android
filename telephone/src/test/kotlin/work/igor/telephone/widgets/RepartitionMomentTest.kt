package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.explorer.FavoriTransport
import work.igor.commun.explorer.Pastille
import work.igor.commun.explorer.PointGeo
import work.igor.commun.meteo.ActionMoment
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMoment
import work.igor.commun.meteo.LieuMeteoMoment
import work.igor.commun.meteo.MeteoMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase
import work.igor.commun.meteo.VigilanceMoment

/** Croquis 187, proposition 1 : Igor répartit la place du widget selon le moment ; croquis 186 : une composition par taille. Pur. */
class RepartitionMomentTest {
    private val meteo = MeteoMoment(10.0, "Couvert", LieuMeteoMoment.ICI, (0 until 12).map { HeureMoment((15 + it) % 24, 10.0 - it / 4, 0.0, 3, it < 3) }, 12.0, null)
    private fun moment(niveau: NiveauMoment, id: String = "m", sujet: String = "journee") =
        Moment(id, niveau, sujet, "Une phrase d'Igor.", null, "Igor", 1_000, listOf(ActionMoment("Demander à Igor", OuvreMoment.Demander)))
    private fun case(id: String, ton: TonCase = TonCase.CALME, type: TypeCase = TypeCase.MAISON, large: Boolean = false) =
        CaseMoment(id, type, ton, id, "texte", large, 0, null)
    private fun valeur(n: String) = PageBande(n, "1 €", "+1 %", true, emptyList(), n)
    private val bourse = listOf("A", "B", "C", "D").map(::valeur)
    private fun transports(n: Int) = BandeFavoris.Bande("Gare", PointGeo(48.0, 2.0), "à 180 m", List(n) {
        BandeFavoris.LigneFavori(FavoriTransport("Gare", 48.0, 2.0, "Bus", "$it", "Mairie", "#3F7FBF"), Pastille("$it", "#3F7FBF", "#FFFFFF", true),
            BandeFavoris.Passage("4 min", true, false, 4), null)
    }, 0, null, true)

    private fun entree(tete: Moment? = moment(NiveauMoment.JOURNEE), heure: Int = 15, travail: Boolean = true, autres: List<Moment> = emptyList(),
                       meteo: MeteoMoment? = this.meteo, cases: List<CaseMoment> = emptyList(), bourse: List<PageBande> = this.bourse,
                       transports: BandeFavoris.Bande? = null, comptes: ComptesAffiches? = null, musique: MusiqueAffichee? = null) =
        EntreeVivant(tete, "Une phrase d'Igor.", autres, meteo, cases, bourse, transports, heure, travail, comptes, musique)
    private fun plan(e: EntreeVivant, l: Float = 346f, h: Float = 428f, lignes: Int = 3) = CompositionVivant.de(e, l, h) { _, _, t -> if (t > 17f) lignes + 1 else lignes }
    private inline fun <reified T : BlocVivant> PlanMoment.un(): Pose<T>? = poses.firstOrNull { it.bloc is T }?.let { @Suppress("UNCHECKED_CAST") (it as Pose<T>) }

    /** Rien ne sort du widget, rien ne se recouvre, rien n'est vide en bas. */
    private fun verifie(p: PlanMoment, l: Float, h: Float) {
        for (x in p.poses) {
            assertTrue("$x", x.x >= 15.9f && x.x + x.l <= l - 15.9f && x.y >= 15.9f && x.y + x.h <= h - 15.9f && x.h > 0)
        }
        for (a in p.poses) for (b in p.poses) if (a !== b)
            assertTrue("$a / $b", a.x + a.l <= b.x + .1f || b.x + b.l <= a.x + .1f || a.y + a.h <= b.y + .1f || b.y + b.h <= a.y + .1f)
        assertEquals("rempli jusqu'en bas", h - 16f, p.poses.maxOf { it.y + it.h }, 1f)
    }

    @Test fun `le moment - urgence, matin de travail pres d un arret, soir, sinon calme`() {
        assertEquals(MomentWidget.CALME, MomentWidget.de(entree()))
        assertEquals(MomentWidget.CALME, MomentWidget.de(entree(heure = 7)))
        assertEquals(MomentWidget.MATIN, MomentWidget.de(entree(heure = 7, transports = transports(2))))
        assertEquals(MomentWidget.CALME, MomentWidget.de(entree(heure = 7, travail = false, transports = transports(2))))
        assertEquals(MomentWidget.CALME, MomentWidget.de(entree(heure = 15, transports = transports(2))))
        assertEquals(MomentWidget.SOIR, MomentWidget.de(entree(heure = 21)))
        assertEquals(MomentWidget.URGENCE, MomentWidget.de(entree(tete = moment(NiveauMoment.SECURITE), heure = 7, transports = transports(2))))
        assertEquals(MomentWidget.URGENCE, MomentWidget.de(entree(tete = moment(NiveauMoment.ALERTE), heure = 21)))
    }

    @Test fun `au calme en 4 x 4, la meteo en grand puis la Bourse en liste`() {
        val p = plan(entree())
        assertTrue(p.un<BlocVivant.MeteoGrande>() != null)
        assertTrue(p.un<BlocVivant.Bourse>()!!.bloc.valeurs.size >= 3)
        assertTrue(p.un<BlocVivant.MeteoGrande>()!!.h > p.un<BlocVivant.Bourse>()!!.h)
        verifie(p, 346f, 428f)
    }

    @Test fun `au calme, un depart au moins se montre pres d un arret`() {
        val p = plan(entree(transports = transports(3)), lignes = 2)
        assertTrue(p.un<BlocVivant.MeteoGrande>() != null)
        assertTrue(p.un<BlocVivant.Transports>()!!.bloc.lignes.isNotEmpty())
        assertTrue(p.un<BlocVivant.Bourse>()!!.bloc.valeurs.size >= 2)
    }

    @Test fun `le matin, les transports prennent la grande place, la meteo devient une ligne`() {
        val p = plan(entree(heure = 7, transports = transports(3)), lignes = 1)
        assertEquals(3, p.un<BlocVivant.TransportsGrand>()!!.bloc.lignes.size)
        assertTrue(p.un<BlocVivant.MeteoMince>() != null && p.un<BlocVivant.MeteoGrande>() == null)
        assertTrue(p.un<BlocVivant.TransportsGrand>()!!.y < p.un<BlocVivant.MeteoMince>()!!.y)
        verifie(p, 346f, 428f)
    }

    @Test fun `une urgence passe devant tout, a la place de la phrase, avec ses boutons`() {
        val v = meteo.copy(vigilance = VigilanceMoment(CouleurVigilance.JAUNE, "Vent violent"))
        val p = plan(entree(tete = moment(NiveauMoment.SECURITE, sujet = "maison"), meteo = v, transports = transports(2)))
        val u = p.un<BlocVivant.Urgence>()!!
        assertTrue(p.un<BlocVivant.Phrase>() == null)
        assertEquals(listOf("Voir la maison", "Demander à Igor"), u.bloc.boutons.map { it.label })
        assertTrue(p.poses.filter { it.bloc !is BlocVivant.Urgence && it.bloc !is BlocVivant.EnTete }.all { it.y > u.y })
        assertTrue("la vigilance reste dite", p.un<BlocVivant.Alerte>() != null)
        verifie(p, 346f, 428f)
    }

    @Test fun `une vigilance ne se dit qu une fois`() {
        val v = meteo.copy(vigilance = VigilanceMoment(CouleurVigilance.JAUNE, "Vent violent"))
        val c = listOf(case("vigilance", TonCase.SAVOIR, TypeCase.VIGILANCE))
        val dite = moment(NiveauMoment.SAVOIR, "vigilance", "meteo")
        // La grande météo la porte : ni ligne ni case.
        val p = plan(entree(meteo = v, cases = c, autres = listOf(dite)))
        assertTrue(p.un<BlocVivant.MeteoGrande>() != null && p.un<BlocVivant.Alerte>() == null && p.un<BlocVivant.Cases>() == null)
        // La météo en une ligne ne la porte pas : une ligne d'alerte.
        val m = plan(entree(meteo = v, cases = c, autres = listOf(dite), heure = 7, transports = transports(1)), lignes = 1)
        assertEquals(1, m.poses.count { it.bloc is BlocVivant.Alerte })
    }

    @Test fun `les autres alertes de la maison ont leur ligne, sans doubler une case`() {
        val p = plan(entree(autres = listOf(moment(NiveauMoment.ALERTE, "porte", "maison"), moment(NiveauMoment.SAVOIR, "piles", "maison")),
            cases = listOf(case("piles", TonCase.SAVOIR, TypeCase.PILES))), h = 540f)
        assertEquals(1, p.poses.count { it.bloc is BlocVivant.Alerte })
        assertEquals("piles", p.un<BlocVivant.Cases>()!!.bloc.cases.single().id)
    }

    @Test fun `une case a savoir passe avant la Bourse quand la place manque`() {
        val p = plan(entree(cases = listOf(case("calme"), case("piles", TonCase.SAVOIR, TypeCase.PILES))), h = 345f)
        assertTrue(p.un<BlocVivant.Bourse>() == null)
        assertTrue("piles" in p.un<BlocVivant.Cases>()!!.bloc.cases.map { it.id })
    }

    @Test fun `le soir, les cases viennent sous la phrase`() {
        val p = plan(entree(heure = 21, cases = listOf(case("a"), case("b"))), lignes = 1)
        assertTrue(p.un<BlocVivant.Cases>()!!.y < (p.un<BlocVivant.MeteoMince>()?.y ?: p.un<BlocVivant.MeteoGrande>()!!.y))
        assertTrue(p.un<BlocVivant.Bourse>() != null)
        verifie(p, 346f, 428f)
    }

    private val deux = work.igor.commun.ComptesCourants(listOf("Personnel" to 1840.0, "Commun" to 1400.0))

    @Test fun `les comptes, cote a cote quand il y a la place, sinon en une ligne, avant la Bourse`() {
        val p = plan(entree(comptes = ComptesAffiches(deux, false)), lignes = 1)
        assertTrue(p.un<BlocVivant.Comptes>()!!.bloc.detail)
        assertEquals(2, p.un<BlocVivant.Bourse>()!!.bloc.valeurs.size)
        assertTrue(p.un<BlocVivant.MeteoGrande>()!!.y < p.un<BlocVivant.Comptes>()!!.y && p.un<BlocVivant.Comptes>()!!.y < p.un<BlocVivant.Bourse>()!!.y)
        assertFalse(plan(entree(comptes = ComptesAffiches(deux, false)), h = 330f, lignes = 2).un<BlocVivant.Comptes>()!!.bloc.detail)
        // Masqués, ou un seul compte : la ligne suffit.
        assertFalse(plan(entree(comptes = ComptesAffiches(deux, true)), h = 700f).un<BlocVivant.Comptes>()!!.bloc.detail)
        assertFalse(plan(entree(comptes = ComptesAffiches(work.igor.commun.ComptesCourants(deux.comptes.take(1)), false)), h = 700f).un<BlocVivant.Comptes>()!!.bloc.detail)
    }

    @Test fun `le soir aussi, un depart se montre avant la Bourse`() {
        val p = plan(entree(heure = 21, transports = transports(2)), lignes = 1)
        assertTrue(p.un<BlocVivant.Transports>() != null)
    }

    @Test fun `en 4 x 2, la meteo nue porte la phrase`() {
        val p = plan(entree(), h = 176f)
        assertTrue(p.un<BlocVivant.MeteoNue>()!!.bloc.heures)
        assertTrue(p.un<BlocVivant.Bourse>() == null && p.un<BlocVivant.Phrase>() == null)
        verifie(p, 346f, 176f)
        assertFalse(plan(entree(), h = 112f).un<BlocVivant.MeteoNue>()!!.bloc.heures)
    }

    @Test fun `large, deux colonnes`() {
        val p = plan(entree(cases = listOf(case("a"), case("b"))), l = 620f, h = 286f)
        assertTrue(p.un<BlocVivant.Bourse>()!!.x > p.un<BlocVivant.MeteoGrande>()!!.x + p.un<BlocVivant.MeteoGrande>()!!.l)
        verifie(p, 620f, 286f)
    }

    @Test fun `aucune taille ne deborde ni ne laisse de vide, a chaque moment`() {
        val v = meteo.copy(vigilance = VigilanceMoment(CouleurVigilance.ORANGE, "Vent violent"))
        val cs = listOf(case("tv", TonCase.LOISIRS, TypeCase.MEDIA, large = true), case("b"), case("piles", TonCase.SAVOIR, TypeCase.PILES))
        for (l in listOf(250f, 300f, 346f, 392f, 520f, 700f)) for (h in listOf(110f, 150f, 176f, 200f, 230f, 276f, 330f, 428f, 540f, 700f)) for (lignes in 1..4)
            for (e in listOf(entree(), entree(bourse = emptyList()), entree(meteo = null, cases = cs), entree(meteo = v, heure = 7, transports = transports(3), cases = cs),
                entree(tete = moment(NiveauMoment.ALERTE, sujet = "maison"), meteo = v, transports = transports(2), cases = cs), entree(heure = 21, cases = cs),
                entree(comptes = ComptesAffiches(deux, false), cases = cs, transports = transports(3)), entree(heure = 21, comptes = ComptesAffiches(deux, true), transports = transports(1)),
                entree(tete = null, meteo = null, bourse = emptyList()))) {
                val p = plan(e, l, h, lignes)
                try { verifie(p, l, h) } catch (x: AssertionError) { throw AssertionError("$l × $h, $lignes lignes, ${MomentWidget.de(e)} : ${x.message}") }
            }
    }

    // — La météo —

    @Test fun `la frise ne rate pas une heure de pluie entre deux colonnes`() {
        val h = (7..18).map { HeureMoment(it, 9.0, if (it == 12) 2.4 else 0.0, if (it == 12) 63 else 3) }
        val f = FriseMeteo.colonnes(h, 6)
        assertEquals(listOf(7, 9, 11, 13, 15, 17), f.map { it.h })
        assertEquals(2.4, f[2].pluie, 1e-9); assertEquals(63, f[2].code)
    }

    @Test fun `la ligne de meteo dit la pluie qui vient, et demain matin le soir`() {
        val pluie = meteo.copy(heures = (7..18).map { HeureMoment(it, 8.0, if (it in 11..15) 1.0 else 0.0, 3) })
        assertEquals("Pluie dès 11 h", LigneMeteo.de(pluie, 7).titre)
        assertEquals("Couvert", LigneMeteo.de(meteo, 15).titre)
        val soir = meteo.copy(heures = (0 until 12).map { HeureMoment((21 + it) % 24, 12.0 - it, 0.0, 2, it > 9) })
        val d = LigneMeteo.de(soir, 21)
        assertEquals("Demain matin", d.titre); assertEquals(1.0, d.t!!, 1e-9)
        assertEquals("↑ 12° ↓ 1°", LigneMeteo.bornes(soir))
    }

    // — Croquis 243 : la carte Musique —
    private val musique = MusiqueAffichee("media_player.auto", work.igor.voiture.musique.GenreEnceinte.Voiture, "Autoradio", false, true, "Les Marées lentes", "Nora Vasseur", 232, 84)

    @Test fun `la musique vient sous la phrase, la meteo en une ligne, la Bourse reste dessous`() {
        val p = plan(entree(musique = musique), lignes = 2)
        verifie(p, 346f, 428f)
        assertEquals(listOf(BlocVivant.EnTete::class, BlocVivant.Phrase::class, BlocVivant.Musique::class, BlocVivant.MeteoMince::class, BlocVivant.Bourse::class), p.poses.map { it.bloc::class })
        assertTrue(p.un<BlocVivant.Bourse>()!!.bloc.valeurs.size >= 3)
        val q = plan(entree(musique = musique), h = 276f, lignes = 2)
        verifie(q, 346f, 276f)
        assertEquals(listOf(BlocVivant.EnTete::class, BlocVivant.Phrase::class, BlocVivant.Musique::class, BlocVivant.MeteoMince::class), q.poses.map { it.bloc::class })
    }

    @Test fun `en 4 x 2 la musique prend la place, sauf d une urgence`() {
        assertEquals(musique, plan(entree(musique = musique), h = 176f).un<BlocVivant.MusiqueNue>()!!.bloc.m)
        assertEquals(musique, plan(entree(heure = 7, transports = transports(2), musique = musique), h = 176f).un<BlocVivant.MusiqueNue>()!!.bloc.m)
        val u = plan(entree(moment(NiveauMoment.SECURITE, sujet = "maison"), musique = musique), h = 176f)
        assertEquals(null, u.un<BlocVivant.MusiqueNue>()); assertTrue(u.un<BlocVivant.Urgence>() != null)
    }

    @Test fun `la musique tient a toutes les tailles, a tout moment`() {
        for (l in listOf(250f, 346f, 420f, 570f, 660f)) for (h in 176..620 step 12) for (heure in listOf(7, 15, 21)) for (t in listOf(moment(NiveauMoment.JOURNEE), moment(NiveauMoment.SECURITE, sujet = "maison"))) {
            val p = plan(entree(t, heure, cases = List(3) { case("c$it") }, transports = transports(2), musique = musique), l, h.toFloat(), 2)
            verifie(p, l, h.toFloat())
            if (t.niveau == NiveauMoment.JOURNEE) assertTrue("$l x $h à $heure h", p.un<BlocVivant.Musique>() != null || p.un<BlocVivant.MusiqueNue>() != null)
        }
    }
}
