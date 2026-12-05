package work.igor.voiture.igor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La discrétion et la présentation : virage, appel, cadence, nuit, voix ou écrit par sorte, bulle, encart, alerte. */
class IgorRouteTest {
    private val t0 = 1_765_472_400_000L
    private val s = 1_000L
    private val min = 60_000L

    /** Une entrée sans rien qui déclenche : seuls les messages posés à la main passent. */
    private fun e(a: Long, v: Double = 80.0, virage: Double? = null, consigne: Boolean = false, appel: Boolean = false, minute: Int = 10 * 60) =
        EntreeIgor(maintenant = a, minuteDuJour = minute, jour = 20_000, moteurTourne = true, vitesseKmh = v, eauC = 90.0, tensionV = 14.1,
            guidage = GuidageIgor(actif = virage != null, distanceVirageM = virage, consigneEnCours = consigne), appel = appel)

    private fun conseil(cle: String, a: Long = t0, phrase: String? = "Conseil $cle", forme: Forme = Forme.Encart, aLArret: Boolean = false) =
        MessageIgor(cle, Urgence.Conseil, SorteIgor.Conseil, forme, "Titre $cle", phrase = phrase, actions = listOf(ActionIgor.Compris), cree = a, expire = a + 30 * min, aLArret = aLArret)
    private fun info(cle: String, a: Long = t0) = MessageIgor(cle, Urgence.Info, SorteIgor.Maison, Forme.Bulle, "Info $cle", cree = a, expire = a + 30 * min)
    private fun alerte(cle: String, a: Long = t0, grave: Boolean = true) =
        MessageIgor(cle, Urgence.Alerte, SorteIgor.Alerte, Forme.Alerte, "Alerte $cle", phrase = "Attention $cle", actions = listOf(ActionIgor.JaiCompris), cree = a, expire = a + 30 * min, grave = grave)

    @Test fun `un conseil sort en encart et se dit, une seule fois`() {
        val r = IgorRoute()
        r.ajoute(conseil("a"))
        val o = r.avance(e(t0))
        assertEquals("a", o.encart?.cle)
        assertEquals("Conseil a", o.aDire?.texte)
        assertTrue(o.parle)
        assertNull("la phrase n'est rendue qu'une fois", r.avance(e(t0 + s)).aDire)
        // Jamais deux fois : la même clé reposée n'est pas reprise.
        r.ajoute(conseil("a", t0 + 2 * s))
        assertFalse(r.enAttente().any { it.cle == "a" })
    }

    @Test fun `ecrit seulement , affiche, rien de dit`() {
        val r = IgorRoute(ReglagesIgor().avec(SorteIgor.Conseil, Rendu.Ecrit))
        r.ajoute(conseil("a"))
        val o = r.avance(e(t0))
        assertNotNull(o.encart)
        assertNull(o.aDire)
        assertFalse(o.parle)
    }

    @Test fun `ecrit seulement , une alerte grave parle quand meme, une alerte ordinaire non`() {
        // Décision d'assemblage (bloc p8) : « arrêtez-vous » se dit toujours, même réglé sur « écrit seulement ».
        val r = IgorRoute(ReglagesIgor().avec(SorteIgor.Alerte, Rendu.Ecrit))
        r.ajoute(alerte("grave"))
        assertEquals("Attention grave", r.avance(e(t0)).aDire?.texte)
        val r2 = IgorRoute(ReglagesIgor().avec(SorteIgor.Alerte, Rendu.Ecrit))
        r2.ajoute(alerte("simple", grave = false))
        val o = r2.avance(e(t0))
        assertNotNull(o.encart)
        assertNull(o.aDire)
    }

    @Test fun `rien a moins de 500 m d'un virage ni pendant une consigne`() {
        val r = IgorRoute()
        r.ajoute(conseil("a"))
        assertNull(r.avance(e(t0, virage = 420.0)).encart)
        assertNull(r.avance(e(t0 + 20 * s, virage = 900.0, consigne = true)).encart)
        assertEquals("a", r.avance(e(t0 + 40 * s, virage = 900.0)).encart?.cle)
    }

    @Test fun `une alerte attend la fin de la consigne, 10 s au plus`() {
        val r = IgorRoute()
        r.ajoute(alerte("eau"))
        assertNull(r.avance(e(t0, virage = 300.0)).encart)
        assertNull(r.avance(e(t0 + 9 * s, virage = 200.0)).encart)
        val o = r.avance(e(t0 + 10 * s, virage = 100.0))
        assertEquals("eau", o.encart?.cle)
        assertEquals("Attention eau", o.aDire?.texte)
        assertTrue(o.bandeauRougi)
    }

    @Test fun `pendant un appel , muet , l'alerte grave s'affiche sans voix et se dit apres`() {
        val r = IgorRoute()
        r.ajoute(conseil("c"))
        r.ajoute(alerte("eau"))
        val o = r.avance(e(t0, appel = true))
        assertEquals("eau", o.encart?.cle)
        assertNull(o.aDire)
        assertFalse(o.parle)
        // Le conseil attend la fin de l'appel.
        assertTrue(r.enAttente().any { it.cle == "c" })
        val apres = r.avance(e(t0 + 30 * s))
        assertEquals("Attention eau", apres.aDire?.texte)
    }

    @Test fun `normal , un message toutes les 5 min au plus, les alertes passent`() {
        val r = IgorRoute(ReglagesIgor().avec(SorteIgor.Conseil, Rendu.Ecrit))
        r.ajoute(conseil("a")); r.ajoute(conseil("b"))
        assertEquals("a", r.avance(e(t0)).encart?.cle)
        r.action("a", ActionIgor.Compris, t0 + 5 * s)
        assertNull(r.avance(e(t0 + 2 * min)).encart)
        r.ajoute(alerte("x", t0 + 2 * min))
        assertEquals("x", r.avance(e(t0 + 2 * min + s)).encart?.cle)
        r.action("x", ActionIgor.JaiCompris, t0 + 3 * min)
        assertNull(r.avance(e(t0 + 4 * min)).encart)
        assertEquals("b", r.avance(e(t0 + 5 * min)).encart?.cle)
    }

    @Test fun `bavard , une minute suffit , discret , seulement les alertes et l'arrivee`() {
        val b = IgorRoute(ReglagesIgor(NiveauIgor.Bavard))
        b.ajoute(conseil("a")); b.ajoute(conseil("b"))
        b.avance(e(t0)); b.action("a", ActionIgor.Compris, t0 + s)
        assertEquals("b", b.avance(e(t0 + min)).encart?.cle)

        val d = IgorRoute(ReglagesIgor(NiveauIgor.Discret))
        d.ajoute(conseil("a"))
        assertTrue(d.enAttente().isEmpty())
        d.ajoute(conseil("arrivee:1").copy(sorte = SorteIgor.Bilan, arrivee = true))
        d.ajoute(alerte("x"))
        assertEquals(2, d.enAttente().size)
    }

    @Test fun `silence de nuit , ecrit seulement, sauf les alertes`() {
        val r = IgorRoute(ReglagesIgor(nuit = true))
        r.ajoute(conseil("a"))
        val o = r.avance(e(t0, minute = 23 * 60 + 30))
        assertNotNull(o.encart)
        assertNull(o.aDire)
        r.action("a", ActionIgor.Compris, t0 + s)
        r.ajoute(alerte("x", t0 + s))
        assertEquals("Attention x", r.avance(e(t0 + 2 * s, minute = 23 * 60 + 30)).aDire?.texte)
        // Réglage éteint : la nuit ne change rien.
        val j = IgorRoute()
        j.ajoute(conseil("a"))
        assertNotNull(j.avance(e(t0, minute = 2 * 60)).aDire)
        assertTrue(IgorRoute.nuit(5 * 60 + 59))
        assertFalse(IgorRoute.nuit(6 * 60))
        assertTrue(IgorRoute.nuit(23 * 60))
        assertFalse(IgorRoute.nuit(22 * 60 + 59))
    }

    @Test fun `la bulle se range apres 8 s dans l'oeil, qui garde le point de couleur`() {
        val r = IgorRoute()
        r.ajoute(info("colis"))
        val o = r.avance(e(t0))
        assertEquals("colis", o.bulle?.cle)
        assertNull(o.aDire)
        assertEquals(Urgence.Info, o.pointNonLu)
        val p = r.avance(e(t0 + 8 * s))
        assertNull(p.bulle)
        assertEquals(Urgence.Info, p.pointNonLu)
        // Touché, l'œil la rend en encart ; lue, le point s'éteint.
        r.toucheOeil(t0 + 9 * s)
        val q = r.avance(e(t0 + 9 * s))
        assertEquals("colis", q.encart?.cle)
        r.action("colis", ActionIgor.Fermer, t0 + 10 * s)
        assertNull(r.avance(e(t0 + 11 * s)).pointNonLu)
    }

    @Test fun `l'encart se range apres 30 s sans reponse, l'alerte reste`() {
        val r = IgorRoute()
        r.ajoute(conseil("a"))
        assertEquals(1f, r.avance(e(t0)).encartReste!!, 0.01f)
        assertEquals(0.5f, r.avance(e(t0 + 15 * s)).encartReste!!, 0.01f)
        val o = r.avance(e(t0 + 30 * s))
        assertNull(o.encart)
        assertEquals(Urgence.Conseil, o.pointNonLu)

        val a = IgorRoute()
        a.ajoute(alerte("eau"))
        a.avance(e(t0))
        val p = a.avance(e(t0 + 10 * min))
        assertEquals("eau", p.encart?.cle)
        assertNull(p.encartReste)
    }

    @Test fun `plus tard redonne le message a l'arret suivant`() {
        val r = IgorRoute()
        r.ajoute(conseil("plein"))
        r.avance(e(t0))
        assertNull(r.action("plein", ActionIgor.PlusTard, t0 + s))
        assertNull(r.avance(e(t0 + 10 * min)).encart)
        r.avance(e(t0 + 11 * min, v = 0.0))
        assertNull("à l'arrêt depuis moins de 5 s", r.avance(e(t0 + 11 * min + 4 * s, v = 0.0)).encart)
        assertEquals("plein", r.avance(e(t0 + 11 * min + 5 * s, v = 0.0)).encart?.cle)
    }

    @Test fun `guider rend l'action et la station a l'hote`() {
        val r = IgorRoute()
        val st = StationRoute("Aire de la Vallée", 1.689, 5.0, 0.0, 48.84, 2.34)
        r.ajoute(conseil("plein").copy(actions = listOf(ActionIgor.GuiderStation, ActionIgor.PlusTard), station = st))
        r.avance(e(t0))
        val g = r.action("plein", ActionIgor.GuiderStation, t0 + s)!!
        assertEquals(ActionIgor.GuiderStation, g.action)
        assertEquals(st, g.station)
        assertNull(r.avance(e(t0 + 2 * s)).encart)
    }

    @Test fun `un message perime est jete sans etre dit`() {
        val r = IgorRoute()
        r.ajoute(conseil("a").copy(expire = t0 + 10 * s))
        r.avance(e(t0, virage = 100.0))
        val o = r.avance(e(t0 + 11 * s))
        assertNull(o.encart)
        assertTrue(r.enAttente().isEmpty())
    }

    @Test fun `les sous-titres suivent le reglage`() {
        val r = IgorRoute(ReglagesIgor(sousTitres = true))
        r.ajoute(alerte("eau"))
        assertEquals("« Attention eau »", r.avance(e(t0)).sousTitre)
        val n = IgorRoute()
        n.ajoute(alerte("eau"))
        assertNull(n.avance(e(t0)).sousTitre)
    }

    @Test fun `la voix finie, l'oeil se calme`() {
        val r = IgorRoute()
        r.ajoute(alerte("eau"))
        assertTrue(r.avance(e(t0)).parle)
        r.voixFinie(t0 + 3 * s)
        val o = r.avance(e(t0 + 4 * s))
        assertFalse(o.parle)
        assertFalse(o.bandeauRougi)
        assertEquals("eau", o.encart?.cle)
    }

    @Test fun `l'alerte passe devant un conseil affiche`() {
        val r = IgorRoute(ReglagesIgor().avec(SorteIgor.Conseil, Rendu.Ecrit))
        r.ajoute(conseil("a"))
        r.avance(e(t0))
        r.ajoute(alerte("eau", t0 + s))
        assertEquals("eau", r.avance(e(t0 + 2 * s)).encart?.cle)
    }

    @Test fun `a l'arret seulement attend 5 s de vitesse nulle`() {
        val r = IgorRoute()
        r.ajoute(conseil("m", aLArret = true))
        assertNull(r.avance(e(t0)).encart)
        r.avance(e(t0 + s, v = 0.0))
        assertEquals("m", r.avance(e(t0 + 6 * s, v = 0.0)).encart?.cle)
    }

    @Test fun `un message du site passe par la meme discretion`() {
        val r = IgorRoute()
        val m = MessagesSite.lit("""{"id":"x1","a":$t0,"sorte":"sonnette","titre":"On sonne à la porte","texte":"","urgence":"info","expire":${t0 + 600_000}}""")!!
        assertTrue(r.recoit(m, t0))
        assertNull(r.avance(e(t0, virage = 200.0)).bulle)
        assertEquals("site:x1", r.avance(e(t0 + 30 * s)).bulle?.cle)
        // Le même message relevé deux fois n'est pas repris.
        assertFalse(r.recoit(m, t0 + 31 * s))
    }

    @Test fun `vingt messages en attente au plus, les alertes gardées d'abord, oublier efface la mémoire`() {
        val r = IgorRoute()
        repeat(30) { r.ajoute(conseil("c$it", t0 + it)) }
        r.ajoute(alerte("a1"))
        assertEquals(IgorRoute.GARDES_MAX, r.enAttente().size)
        assertTrue(r.enAttente().any { it.cle == "a1" })
        assertTrue("les plus anciens partent", r.enAttente().none { it.cle == "c0" })
        val m = IgorRoute(memoire = MemoireIgor(creux = listOf(11.2)))
        m.oublieMemoire()
        assertEquals(MemoireIgor(), m.memoire)
    }
}
