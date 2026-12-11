package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Portion
import work.igor.commun.explorer.Troncon
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.guidage.SortePoint

/** Le mode dégradé : l'autoradio reprend le trajet sur son propre GPS. */
class ModeDegradeTest {
    private val t0 = 9_000_000L
    /** Plein nord sur 20 pas (0,001° : 111 m environ), puis plein est sur 10. */
    private val trace: List<PointGeo> = (0..20).map { PointGeo(48.0 + it * 0.001, 2.0) } + (1..10).map { PointGeo(48.02, 2.0 + it * 0.0015) }
    private val pas = 111.19
    private val itineraire = Itineraire(trace, 3340.0, 300.0, 120.0, null, "car", "tomtom",
        listOf(Etape(0.0, trace[0], "DEPART", "Partez", "", emptyList(), "", ""),
            Etape(20 * pas, trace[20], "TURN_RIGHT", "Tournez à droite sur Rue Neuve", "Rue Neuve", emptyList(), "", ""),
            Etape(3340.0, trace.last(), "ARRIVE", "Arrivée", "", emptyList(), "", "")),
        bouchons = listOf(Troncon(5, 8, 2, 120, "JAM"), Troncon(22, 24, 1, 20, "SLOW")), peages = listOf(Portion(10, 12)))
    private fun releve(i: Int, t: Long, est: Double = 0.0) = Releve(PointGeo(trace[i].lat, trace[i].lon + est), 0.0, 13.9, 5.0, t)

    private fun lance(m: ModeDegrade, t: Long = t0): PasRelais {
        val p = m.pas(Trames.MAISON, releve(0, t), 50.0, t)
        m.itineraireRecu(p.demandes.single() as DemandeRelais.Itineraire, itineraire, t + 500)
        return p
    }
    private fun trame(p: PasRelais) = (p.etat as EtatRelais.Guide).trame

    @Test fun `the route is asked once per destination, from two seconds ahead, with the heading`() {
        val m = ModeDegrade()
        val p = lance(m)
        assertEquals(EtatRelais.Calcule, p.etat)
        val d = p.demandes.single() as DemandeRelais.Itineraire
        assertEquals(PointGeo(48.9, 2.3), d.vers); assertEquals(0, d.cap); assertEquals(Trames.MAISON, d.pour)
        // 50 km/h : 13,9 m/s, 27,8 m devant.
        assertEquals(48.0 + 27.78 / pas * 0.001, d.de.lat, 2e-6)
        val suite = m.pas(Trames.MAISON, releve(0, t0), 50.0, t0 + 1000)
        assertTrue(suite.etat is EtatRelais.Guide); assertTrue(suite.demandes.none { it is DemandeRelais.Itineraire })
        // À l'arrêt : du point même, sans cap.
        val arret = ModeDegrade().pas(Trames.MAISON, releve(0, t0), 0.0, t0).demandes.single() as DemandeRelais.Itineraire
        assertEquals(trace[0], arret.de); assertNull(arret.cap)
    }

    @Test fun `taking over is said once, far from the turn it says go on`() {
        val m = ModeDegrade(); lance(m)
        val p = m.pas(Trames.MAISON, releve(0, t0 + 1000), 50.0, t0 + 1000)
        assertEquals(listOf(PhraseRelais("Le téléphone ne guide plus. Je reprends le guidage vers Maison.", SorteRelais.Reprise)), p.phrases)
        val t = trame(p)
        assertTrue(t.guide); assertEquals("tout-droit", t.virage!!.picto); assertEquals("Continuez", t.virage!!.texte); assertTrue(t.virage!!.continuez)
        assertEquals(20 * pas, t.virage!!.m.toDouble(), 3.0); assertNull(t.virage!!.rue)
        assertEquals(3340.0, t.reste!!.m.toDouble(), 10.0); assertEquals(300.0, t.reste!!.s.toDouble(), 2.0); assertEquals(2, t.reste!!.bouchonsMin)
        assertEquals((t0 + 1000 + t.reste!!.s * 1000L).toDouble(), t.reste!!.arrivee.toDouble(), 1000.0)
        assertEquals(Trames.MAISON, t.destination)
        assertTrue(m.pas(Trames.MAISON, releve(0, t0 + 1000), 50.0, t0 + 2000).phrases.isEmpty())
        // La colonne la montre comme celle du téléphone, avec « ≈ ».
        val v = EtatGuidage(Trames.UTC).also { it.recoit(Trames.guidee(1), t0 - 60_000) }.vue(Ambiance(t0 + 1000, relais = p.etat))
        assertEquals(EtatColonne.Degrade, v.etat); assertTrue(v.virage!!.approx); assertEquals("2,2 km", v.virage!!.distance)
    }

    @Test fun `the words come a little earlier, then the turn alone`() {
        val m = ModeDegrade(); lance(m)
        m.pas(Trames.MAISON, releve(0, t0 + 1000), 50.0, t0 + 1000)
        // À 778 m, à 50 km/h (plus de 12 m/s) : « Dans 800 mètres ».
        val loin = m.pas(Trames.MAISON, releve(13, t0 + 2000), 50.0, t0 + 2000)
        assertEquals(listOf(PhraseRelais("Dans 800 mètres, tournez à droite", SorteRelais.Virage)), loin.phrases)
        assertTrue(trame(loin).virage!!.continuez)
        assertTrue(m.pas(Trames.MAISON, releve(14, t0 + 3000), 50.0, t0 + 3000).phrases.isEmpty())
        // À 111 m (moins de 150 m) : la consigne seule ; le virage est dévoilé (194 m à cette vitesse).
        val pres = m.pas(Trames.MAISON, releve(19, t0 + 4000), 50.0, t0 + 4000)
        assertEquals(listOf(PhraseRelais("Tournez à droite", SorteRelais.Virage)), pres.phrases)
        val v = trame(pres).virage!!
        assertEquals("tourner-droite", v.picto); assertEquals("Tournez à droite", v.texte); assertFalse(v.continuez); assertEquals("Rue Neuve", v.rue)
        assertTrue(m.pas(Trames.MAISON, releve(19, t0 + 4000), 50.0, t0 + 5000).phrases.isEmpty())
        assertEquals("800 mètres", ModeDegrade.dite(778.0)); assertEquals("1,5 kilomètre", ModeDegrade.dite(1500.0)); assertEquals("2 kilomètres", ModeDegrade.dite(2040.0))
        assertEquals(194.6, ModeDegrade.devoile(13.9), 1e-6); assertEquals(150.0, ModeDegrade.devoile(5.0), 0.0); assertEquals(300.0, ModeDegrade.devoile(25.0), 0.0); assertEquals(600.0, ModeDegrade.devoile(40.0), 0.0)
    }

    @Test fun `between two fixes the car goes on with the OBD speed, ten seconds at most`() {
        val m = ModeDegrade(); lance(m)
        val r = releve(2, t0 + 1000)
        val a0 = trame(m.pas(Trames.MAISON, r, 36.0, t0 + 1000)).reste!!.m
        assertEquals(a0 - 40.0, trame(m.pas(Trames.MAISON, r, 36.0, t0 + 5000)).reste!!.m.toDouble(), 1.5)
        assertEquals(a0 - 100.0, trame(m.pas(Trames.MAISON, r, 36.0, t0 + 31_000)).reste!!.m.toDouble(), 1.5)
        // Sans vitesse OBD : celle du relevé (13,9 m/s).
        assertEquals(a0 - 55.6, trame(m.pas(Trames.MAISON, r, null, t0 + 5000)).reste!!.m.toDouble(), 1.5)
    }

    @Test fun `off the route twice in a row, a new route, once a minute at most`() {
        val m = ModeDegrade(); lance(m)
        m.pas(Trames.MAISON, releve(2, t0 + 1000, est = 0.003), 50.0, t0 + 1000)
        val tot = m.pas(Trames.MAISON, releve(3, t0 + 2000, est = 0.003), 50.0, t0 + 2000)
        assertTrue(tot.demandes.none { it is DemandeRelais.Itineraire })
        // Un relevé revenu sur la route remet le compte à zéro.
        m.pas(Trames.MAISON, releve(4, t0 + 3000), 50.0, t0 + 3000)
        m.pas(Trames.MAISON, releve(5, t0 + 61_000, est = 0.003), 50.0, t0 + 61_000)
        assertTrue(m.pas(Trames.MAISON, releve(5, t0 + 61_000, est = 0.003), 50.0, t0 + 62_000).demandes.none { it is DemandeRelais.Itineraire })
        // Le deuxième relevé de suite hors de la route ; la demande part au pas suivant.
        assertTrue(m.pas(Trames.MAISON, releve(6, t0 + 63_000, est = 0.003), 50.0, t0 + 63_000).demandes.none { it is DemandeRelais.Itineraire })
        val redemande = m.pas(Trames.MAISON, releve(6, t0 + 63_000, est = 0.003), 50.0, t0 + 64_000)
        assertEquals(1, redemande.demandes.count { it is DemandeRelais.Itineraire })
        // En attendant, il guide toujours ; un échec du nouvel itinéraire garde l'ancien.
        assertTrue(redemande.etat is EtatRelais.Guide)
        m.itineraireRecu(redemande.demandes.first { it is DemandeRelais.Itineraire } as DemandeRelais.Itineraire, null, t0 + 64_000)
        assertTrue(m.pas(Trames.MAISON, releve(6, t0 + 63_000, est = 0.003), 50.0, t0 + 65_000).etat is EtatRelais.Guide)
    }

    @Test fun `what lies ahead, official radars along the route, jams, both toll gates`() {
        val m = ModeDegrade(); lance(m)
        val p = m.pas(Trames.MAISON, releve(1, t0 + 1000), 100.0, t0 + 1000)
        val d = p.demandes.single() as DemandeRelais.Radars
        assertEquals(trace[1], d.autour); assertEquals(20, d.rayonKm)
        assertNull(trame(p).radar)
        m.radarsRecus(listOf(Radar("a", PointGeo(48.004, 2.0001), "Radar fixe", false), Radar("b", PointGeo(48.006, 2.002), "Radar fixe", false),
            Radar("c", PointGeo(48.019, 2.0), "Radar feu rouge", false)))
        val t = trame(m.pas(Trames.MAISON, releve(1, t0 + 1000), 100.0, t0 + 1000))
        assertEquals("Radar fixe", t.radar!!.quoi); assertEquals(3 * pas, t.radar!!.m.toDouble(), 3.0); assertFalse(t.radar!!.sansVitesse)
        assertEquals(listOf(SortePoint.Radar, SortePoint.Bouchon, SortePoint.Peage, SortePoint.Peage, SortePoint.Radar, SortePoint.Bouchon), t.devant.map { it.t })
        val bouchon = t.devant[1]
        assertEquals("+2 min", bouchon.nom); assertEquals(2, bouchon.niveau); assertEquals(3 * pas, bouchon.long!!.toDouble(), 3.0); assertEquals(4 * pas, bouchon.m.toDouble(), 3.0)
        assertEquals("ralenti", t.devant.last().nom); assertEquals(1, t.devant.last().niveau)
        // Pas redemandés avant 8 km.
        assertTrue(m.pas(Trames.MAISON, releve(9, t0 + 2000), 100.0, t0 + 2000).demandes.isEmpty())
        // Le péage qu'on vient de passer reste (pour « sortie de péage ») ; le bouchon où l'on est commence ici.
        val apres = trame(m.pas(Trames.MAISON, releve(13, t0 + 3000), 30.0, t0 + 3000))
        assertEquals(listOf(-3 * pas, -pas), apres.devant.filter { it.t == SortePoint.Peage }.map { it.m.toDouble() }.also { assertEquals(2, it.size) }.map { Math.round(it / pas) * pas })
        val dedans = trame(m.pas(Trames.MAISON, releve(6, t0 + 4000), 30.0, t0 + 4000)).devant.first { it.t == SortePoint.Bouchon }
        assertEquals(0, dedans.m); assertEquals(2 * pas, dedans.long!!.toDouble(), 3.0)
        // La frise la lit telle quelle.
        assertNotNull(Frise.vue(t, t0, t0, 100.0, Trames.UTC, degrade = true))
    }

    @Test fun `arrived within forty metres, said, ended, the destination emptied`() {
        val m = ModeDegrade(); lance(m)
        m.pas(Trames.MAISON, releve(0, t0 + 1000), 20.0, t0 + 1000)
        val avant = m.pas(Trames.MAISON, releve(29, t0 + 2000), 20.0, t0 + 2000)
        assertEquals("arrivee", trame(avant).virage!!.picto); assertEquals("Maison", trame(avant).virage!!.texte); assertFalse(avant.arrive)
        val fin = m.pas(Trames.MAISON, releve(30, t0 + 3000), 20.0, t0 + 3000)
        assertTrue(fin.arrive); assertEquals(EtatRelais.Inactif, fin.etat); assertFalse(m.actif)
        assertEquals(listOf(PhraseRelais("Vous êtes arrivé, Maison", SorteRelais.Arrivee)), fin.phrases)
        // La même destination encore demandée (l'hôte ne l'a pas encore vidée) : rien ne repart.
        assertEquals(PasRelais(EtatRelais.Inactif), m.pas(Trames.MAISON, releve(30, t0 + 4000), 20.0, t0 + 4000))
        assertEquals(PasRelais(EtatRelais.Inactif), m.pas(null, null, null, t0 + 5000))
    }

    @Test fun `no fix or no route, the trip stays cut, and a new destination starts again`() {
        val m = ModeDegrade()
        assertEquals(EtatRelais.Echec, m.pas(Trames.MAISON, null, 50.0, t0).etat)
        val n = ModeDegrade()
        val p = n.pas(Trames.MAISON, releve(0, t0), 50.0, t0)
        assertEquals(EtatRelais.Calcule, n.pas(Trames.MAISON, releve(0, t0), 50.0, t0 + 1000).etat)
        n.itineraireRecu(p.demandes.single() as DemandeRelais.Itineraire, null, t0 + 2000)
        assertEquals(EtatRelais.Echec, n.pas(Trames.MAISON, releve(0, t0), 50.0, t0 + 3000).etat)
        val autre = Trames.MAISON.copy(nom = "Gare")
        val q = n.pas(autre, releve(0, t0), 50.0, t0 + 4000)
        assertEquals(EtatRelais.Calcule, q.etat)
        // Une réponse pour l'ancienne destination est ignorée.
        n.itineraireRecu(p.demandes.single() as DemandeRelais.Itineraire, itineraire, t0 + 5000)
        assertFalse(n.actif)
        n.itineraireRecu(q.demandes.single() as DemandeRelais.Itineraire, itineraire, t0 + 5000)
        assertTrue(n.actif)
        // Le téléphone revenu : le relais s'arrête.
        n.pas(null, releve(0, t0), 50.0, t0 + 6000)
        assertFalse(n.actif)
    }

    @Test fun `the requests go through the services given`() = runTest {
        val m = ModeDegrade()
        var demandes = 0
        val services = object : ServicesRelais {
            override suspend fun itineraire(d: DemandeRelais.Itineraire): Itineraire { demandes++; return itineraire }
            override suspend fun radars(d: DemandeRelais.Radars): List<Radar>? { demandes++; throw IllegalStateException("réseau") }
        }
        m.sert(m.pas(Trames.MAISON, releve(0, t0), 50.0, t0), services) { t0 + 500 }
        assertTrue(m.actif)
        m.sert(m.pas(Trames.MAISON, releve(0, t0), 50.0, t0 + 1000), services) { t0 + 1500 }
        assertEquals(2, demandes)
        assertTrue(m.pas(Trames.MAISON, releve(0, t0), 50.0, t0 + 2000).etat is EtatRelais.Guide)
    }
}
