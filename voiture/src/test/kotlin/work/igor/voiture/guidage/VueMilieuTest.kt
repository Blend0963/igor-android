package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.guidage.ChoixItineraire
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.OffreItineraires
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.RadarTrame
import work.igor.commun.guidage.RouteTrame
import work.igor.commun.guidage.SortePoint

/** Le milieu : ce que le moment demande, par priorité, et combien de temps. */
class VueMilieuTest {
    private val t0 = 9_000_000L
    private val offre = OffreItineraires(777, listOf(
        ChoixItineraire(38, 21.7, "Le plus rapide", peageEur = 3.4, totalEur = 6.1, zfe = true, meteo = "pluie vers 18 h"),
        ChoixItineraire(65, 30.0, "", bouchonsMin = 6, peageEur = 2.0, estime = true)))
    private fun entree(t: Long, trame: work.igor.commun.guidage.TrameGuidage? = null, recue: Long = t, enMarche: Boolean = true, sansTel: RadarTrame? = null) =
        EntreeMilieu(t, trame, recue, enMarche = enMarche, radarSansTelephone = sansTel)

    @Test fun `by default the trip under way, the parked car its last trip`() {
        val m = VueMilieu()
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t0)).milieu)
        val arret = VueMilieu()
        arret.mesure(MesuresMoteur(0.0), t0)
        assertEquals(Milieu.DernierTrajet, arret.vue(entree(t0, enMarche = false)).milieu)
    }

    @Test fun `routes over junction over radar`() {
        val m = VueMilieu()
        m.mesure(MesuresMoteur(50.0), t0)
        val tout = Trames.guidee(1).copy(itineraires = offre, jonction = JonctionTrame("rond_point", 300, sortie = 2), radar = RadarTrame(200, "Radar fixe", 50))
        assertTrue(m.vue(entree(t0, tout)).milieu is Milieu.Itineraires)
        assertTrue(m.vue(entree(t0, tout.copy(itineraires = null))).milieu is Milieu.Jonction)
        assertTrue(m.vue(entree(t0 + 2000, tout.copy(itineraires = null, jonction = null))).milieu is Milieu.Radar)
    }

    @Test fun `a calm view stays eight seconds, an urgent one comes at once`() {
        val m = VueMilieu()
        m.mesure(MesuresMoteur(0.0), t0)
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t0)).milieu)
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t0 + 3000, enMarche = false)).milieu)
        val radar = m.vue(entree(t0 + 4000, Trames.battement(1).copy(radar = RadarTrame(300, "Radar fixe", 80))))
        assertTrue(radar.milieu is Milieu.Radar); assertTrue(radar.change); assertEquals(120, radar.fonduMs)
        // Le radar passé : la vue calme revient tout de suite (le radar ne se tient pas).
        val apres = m.vue(entree(t0 + 5000, Trames.battement(2), enMarche = false))
        assertEquals(Milieu.DernierTrajet, apres.milieu); assertEquals(200, apres.fonduMs)
        assertEquals(Milieu.DernierTrajet, m.vue(entree(t0 + 6000)).milieu)
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t0 + 13_500)).milieu)
    }

    @Test fun `the routes offered, their words, the countdown, the choice`() {
        val m = VueMilieu()
        val tr = Trames.battement(1).copy(destination = Trames.MAISON, itineraires = offre)
        val v = (m.vue(entree(t0, tr)).milieu as Milieu.Itineraires).vue
        assertEquals("itinéraires vers Maison", v.titre); assertEquals("sans choix, le premier est pris dans 25 s", v.note)
        assertEquals(VueOption("38 min", "Le plus rapide", "22 km · péage 3,40 € · ZFE · total 6,10 € · pluie vers 18 h", "fluide", true, true), v.options[0])
        assertEquals(VueOption("1 h 05", "itinéraire 2", "30 km · péage ≈ 2,00 €", "+6 min", false, false), v.options[1])
        assertEquals("sans choix, le premier est pris dans 15 s", (m.vue(entree(t0 + 10_000, tr.copy(seq = 2))).milieu as Milieu.Itineraires).vue.note)
        assertNull(m.choisit(5, tr, t0 + 11_000))
        // Cinq choix au plus (le téléphone en envoie cinq) ; un péage sans prix connu se dit quand même.
        val cinq = OffreItineraires(778, (1..5).map { ChoixItineraire(30 + it, 20.0, "Choix $it", peage = it == 5) })
        val v5 = (VueMilieu().vue(entree(t0, Trames.battement(1).copy(destination = Trames.MAISON, itineraires = cinq))).milieu as Milieu.Itineraires).vue
        assertEquals(5, v5.options.size)
        assertEquals("20 km · péage", v5.options[4].detail); assertEquals("20 km", v5.options[3].detail)
        assertEquals(GesteTrajet.Choisir(777, 1), m.choisit(1, tr, t0 + 11_000))
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t0 + 12_000, tr.copy(seq = 3))).milieu)
    }

    @Test fun `an offer is worth forty seconds from when it was first seen here`() {
        val m = VueMilieu()
        val tr = Trames.battement(1).copy(itineraires = offre)
        assertTrue(m.vue(entree(t0, tr)).milieu is Milieu.Itineraires)
        assertEquals(0, (m.vue(entree(t0 + 39_000, tr)).milieu as Milieu.Itineraires).vue.resteS)
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t0 + 41_000, tr)).milieu)
        assertNull(m.choisit(0, tr, t0 + 41_000))
    }

    @Test fun `the radar, amber at the limit, red above, the bar filling`() {
        val m = VueMilieu()
        m.mesure(MesuresMoteur(92.0), t0)
        fun radar(r: RadarTrame, limiteRoute: Int? = null) = (m.vue(entree(t0, Trames.battement(1).copy(radar = r, route = RouteTrame(limite = limiteRoute)))).milieu as Milieu.Radar).vue
        val rouge = radar(RadarTrame(420, "Radar fixe", 80))
        assertEquals(PanneauRadar.Limite, rouge.panneau); assertEquals(80, rouge.limite); assertEquals("Radar fixe", rouge.quoi); assertEquals("400 m", rouge.distance)
        assertEquals("92 km/h · ralentissez de 12 km/h", rouge.message); assertEquals(NiveauRadar.Rouge, rouge.niveau); assertEquals(1 - 420 / 1000.0, rouge.barre, 1e-9); assertNull(rouge.note)
        val conforme = radar(RadarTrame(420, "Radar fixe", 110))
        assertEquals("92 km/h · vitesse conforme", conforme.message); assertEquals(NiveauRadar.Ambre, conforme.niveau)
        // Sans limite du radar : celle de la route ; sans aucune : « ? » et la vitesse seule.
        // La limite au radar est inconnue : celle de la route où l'on roule n'est pas la sienne.
        assertNull(radar(RadarTrame(420, "Radar tronçon"), 90).limite)
        radar(RadarTrame(420, "Radar tronçon")).let { assertNull(it.limite); assertEquals("92 km/h", it.message); assertEquals(NiveauRadar.Ambre, it.niveau) }
        radar(RadarTrame(100, "Radar feu rouge", sansVitesse = true)).let { assertEquals(PanneauRadar.Feu, it.panneau); assertEquals("arrêtez-vous au rouge", it.message); assertNull(it.limite) }
        radar(RadarTrame(100, "Passage à niveau", sansVitesse = true)).let { assertEquals(PanneauRadar.PassageANiveau, it.panneau); assertEquals("ne vous engagez pas si ça sonne", it.message) }
        val lent = VueMilieu(); lent.mesure(MesuresMoteur(50.0), t0)
        assertEquals(1 - 420 / 500.0, (lent.vue(entree(t0, Trames.battement(1).copy(radar = RadarTrame(420, "Radar fixe", 80)))).milieu as Milieu.Radar).vue.barre, 1e-9)
    }

    @Test fun `without the phone the radar is marked rough`() {
        val m = VueMilieu()
        m.mesure(MesuresMoteur(60.0), t0)
        val v = (m.vue(entree(t0, sansTel = RadarTrame(300, "Radar fixe"))).milieu as Milieu.Radar).vue
        assertEquals("Radar fixe · environ", v.quoi); assertEquals("≈ 300 m", v.distance); assertEquals("sans téléphone : position de l'autoradio, moins précise", v.note)
        // Le téléphone vivant : c'est lui qui dit, pas la liste.
        assertEquals(Milieu.TrajetEnCours, VueMilieu().vue(entree(t0, Trames.battement(1), sansTel = RadarTrame(300, "Radar fixe"))).milieu)
    }

    @Test fun `junction sketches off in the settings - the radar or the trip instead, the frieze stays, nothing held for the column`() {
        val m = VueMilieu(); m.mesure(MesuresMoteur(50.0), t0)
        val j = Trames.guidee(1).copy(jonction = JonctionTrame("rond_point", 300, sortie = 2))
        val v = m.vue(EntreeMilieu(t0, j, t0, croquisCarrefours = false))
        assertEquals(Milieu.TrajetEnCours, v.milieu); assertFalse(v.friseCachee); assertNull(m.jonction)
        // Un radar en même temps : le radar.
        assertTrue(m.vue(EntreeMilieu(t0 + 1000, j.copy(seq = 2, radar = RadarTrame(200, "Radar fixe", 50)), t0 + 1000, croquisCarrefours = false)).milieu is Milieu.Radar)
        // Rallumés : le croquis revient.
        val n = VueMilieu(); n.mesure(MesuresMoteur(50.0), t0)
        assertTrue(n.vue(EntreeMilieu(t0, j, t0)).milieu is Milieu.Jonction)
    }

    @Test fun `the junction shows from 800 m, 1500 m above 70, and is held until the car is through`() {
        fun trame(seq: Long, m: Int, modele: String = "carrefour") = Trames.guidee(seq).copy(jonction = JonctionTrame(modele, m))
        val ville = VueMilieu(); ville.mesure(MesuresMoteur(50.0), t0)
        assertEquals(Milieu.TrajetEnCours, ville.vue(entree(t0, trame(1, 900))).milieu)
        val v = ville.vue(entree(t0 + 1000, trame(2, 700)))
        assertTrue(v.milieu is Milieu.Jonction); assertTrue(v.friseCachee); assertEquals(700.0, ville.jonction!!.m, 1e-9)
        val route = VueMilieu(); route.mesure(MesuresMoteur(90.0), t0)
        assertTrue(route.vue(entree(t0, trame(1, 1400))).milieu is Milieu.Jonction)
        // La distance prolongée à la vitesse : 4 s à 90 km/h, 100 m.
        route.vue(entree(t0 + 4000, trame(1, 1400), recue = t0))
        assertEquals(1300.0, route.jonction!!.m, 1e-9)
        // Le téléphone se tait : tenue, prolongée, jusqu'à 70 m après (100 m pour un rond-point).
        val tenue = VueMilieu(); tenue.mesure(MesuresMoteur(36.0), t0)
        tenue.vue(entree(t0, trame(1, 100)))
        tenue.vue(entree(t0 + 15_000, null, recue = t0))
        assertEquals(-50.0, tenue.jonction!!.m, 1e-9)
        tenue.vue(entree(t0 + 18_000, null, recue = t0))
        assertNull(tenue.jonction)
        val rond = VueMilieu(); rond.mesure(MesuresMoteur(36.0), t0)
        rond.vue(entree(t0, trame(1, 100, "rond_point")))
        rond.vue(entree(t0 + 18_000, null, recue = t0))
        assertEquals(-80.0, rond.jonction!!.m, 1e-9)
        // Une nouvelle trame sans jonction la lâche tout de suite.
        rond.vue(entree(t0 + 19_000, Trames.guidee(2), recue = t0 + 19_000))
        assertNull(rond.jonction)
    }

    private fun tire(m: VueMilieu, depuis: Long, de: Double, charge: Double? = 95.0, turbo: Double = 1.2): Long {
        var t = depuis; var v = de
        repeat(10) { m.mesure(MesuresMoteur(v, regime = 3800.0, charge = charge, turboBar = turbo), t); t += 500; v += 4.0 }
        return t - 500
    }

    @Test fun `a radar interrupts the engine view at once, a short pull never makes the screen beat`() {
        val m = VueMilieu(); var t = tire(m, t0, 60.0)
        assertTrue(m.vue(entree(t)).milieu is Milieu.Moteur)
        // L'alerte n'attend pas la fin de la vue moteur.
        assertTrue(m.vue(entree(t + 500, sansTel = RadarTrame(300, "Radar fixe"))).milieu is Milieu.Radar)
        // Une poussée d'une seconde ou deux : la vue s'ouvre une fois, tient, et ne bat pas.
        val n = VueMilieu(); t = tire(n, t0, 60.0); var changements = 0; var avant = n.vue(entree(t)).milieu::class
        val fin = t + 18_000
        while (t < fin) { t += 500; n.mesure(MesuresMoteur(96.0, regime = if ((t / 1000) % 4 < 2) 3600.0 else 1900.0, charge = if ((t / 1000) % 4 < 2) 95.0 else 15.0, turboBar = 0.4), t); val c = n.vue(entree(t)).milieu::class; if (c != avant) changements++; avant = c }
        assertTrue("ouverte une fois, fermée une fois : $changements", changements <= 1)
    }

    @Test fun `a real pull opens the engine view, held while it lasts, then closed`() {
        val m = VueMilieu()
        var t = tire(m, t0, 60.0)
        val v = m.vue(entree(t))
        assertTrue(v.milieu is Milieu.Moteur)
        val vue = (v.milieu as Milieu.Moteur).vue
        assertEquals("accélération · dépassement", vue.titre); assertEquals(3800, vue.regime); assertEquals(ZoneRegime.Ambre, vue.zone)
        assertEquals(listOf("turbo", "charge", "accélération"), vue.barres.map { it.nom }); assertEquals("1,2 bar", vue.barres[0].valeur); assertEquals("95 %", vue.barres[1].valeur)
        // Le calme revenu : tenue 8 s au moins, fermée après 4 s de calme.
        val debut = t
        while (t < debut + 7_000) { t += 500; m.mesure(MesuresMoteur(96.0, regime = 2000.0, charge = 20.0, turboBar = 0.1), t); m.vue(entree(t)) }
        assertTrue(m.vue(entree(t)).milieu is Milieu.Moteur)
        while (t < debut + 16_000) { t += 500; m.mesure(MesuresMoteur(96.0, regime = 2000.0, charge = 20.0, turboBar = 0.1), t); m.vue(entree(t)) }
        assertEquals(Milieu.TrajetEnCours, m.vue(entree(t)).milieu)

        // Fermée, puis une nouvelle accélération : elle revient, sans attendre.
        t = tire(m, t + 5_000, 60.0)
        assertTrue(m.vue(entree(t)).milieu is Milieu.Moteur)
    }

    @Test fun `why it pulls, a brisk start does not open it`() {
        val peage = VueMilieu()
        val t = tire(peage, t0, 20.0)
        val tr = Trames.battement(1).copy(devant = listOf(PointDevant(SortePoint.Peage, -200, "péage")))
        assertEquals("accélération · sortie de péage", (peage.vue(entree(t, tr)).milieu as Milieu.Moteur).vue.titre)
        val depart = VueMilieu()
        assertEquals("accélération · démarrage", (depart.vue(entree(tire(depart, t0, 5.0))).milieu as Milieu.Moteur).vue.titre)
        val relance = VueMilieu()
        assertEquals("accélération · relance", (relance.vue(entree(tire(relance, t0, 30.0))).milieu as Milieu.Moteur).vue.titre)
        // Pied léger : la charge basse, même en gagnant de la vitesse.
        val doux = VueMilieu()
        assertEquals(Milieu.TrajetEnCours, doux.vue(entree(tire(doux, t0, 30.0, charge = 40.0, turbo = 0.2))).milieu)
    }

    /**
     * Un relevé toutes les 650 ms (8 mesures rapides sur la ligne K de la 407), suivant un profil de conduite :
     * (durée en s, accélération en m/s², charge) ; la vue est demandée à chaque relevé. Rend l'instant où le moteur
     * s'est montré, ou null.
     */
    private fun conduit(m: VueMilieu, de: Double, profil: List<Triple<Double, Double, Double?>>, turbo: Boolean = false): Long? {
        var t = t0; var v = de
        for ((duree, acc, charge) in profil) {
            val fin = t + (duree * 1000).toLong()
            while (t < fin) {
                t += 650; v = (v + acc * 3.6 * 0.65).coerceAtLeast(0.0)
                val tb = if (turbo && charge != null) (charge - 30) / 50 else null
                m.mesure(MesuresMoteur(v, regime = 2500.0, charge = charge, turboBar = tb), t)
                if (m.vue(entree(t)).milieu is Milieu.Moteur) return t - t0
            }
        }
        return null
    }

    // Pied au plancher sur un diesel : 2e, passage (embrayage, charge au plus bas), 3e, passage, 4e.
    private val plancher = listOf(Triple(3.5, 2.4, 82.0), Triple(0.8, -0.3, 5.0), Triple(5.0, 1.5, 80.0), Triple(0.8, -0.3, 5.0), Triple(8.0, 1.0, 80.0))

    @Test fun `full throttle out of a toll, 15 to 130 with the gear changes, opens the engine view within seconds`() {
        val ms = conduit(VueMilieu(), 15.0, plancher)
        assertNotNull("le moteur doit se montrer", ms); assertTrue("trop tard : $ms ms", ms!! <= 6_000)
        // Le turbo seul (sans la charge), ou ni l'un ni l'autre : la vitesse gagnée suffit, un peu plus tard.
        assertNotNull(conduit(VueMilieu(), 15.0, plancher.map { Triple(it.first, it.second, null) }, turbo = false).also { assertTrue((it ?: 0) <= 12_000) })
    }

    @Test fun `an ordinary start does not open it, even with the diesel's high load at low revs`() {
        // 0 à 50 en une dizaine de secondes, charge haute au décollage puis moyenne.
        val ordinaire = listOf(Triple(3.0, 1.6, 85.0), Triple(0.8, -0.3, 5.0), Triple(4.0, 1.3, 65.0), Triple(0.8, -0.3, 5.0), Triple(6.0, 0.7, 50.0))
        assertNull(conduit(VueMilieu(), 0.0, ordinaire))
        assertNull(conduit(VueMilieu(), 0.0, ordinaire.map { Triple(it.first, it.second, null) }))
        // Rouler au pas puis repartir dans un bouchon ou un village.
        assertNull(conduit(VueMilieu(), 10.0, listOf(Triple(4.0, 1.2, 70.0), Triple(0.8, -0.3, 5.0), Triple(5.0, 0.8, 55.0))))
        // Une insertion normale sur l'autoroute : 50 à 110 en 20 s, pied moyen.
        assertNull(conduit(VueMilieu(), 50.0, listOf(Triple(20.0, 0.85, 60.0))))
    }

    /** Roule à [de] km/h pied léger 3 s, puis pied au plancher : le temps (ms) entre le plancher et la vue moteur, ou null. */
    private fun plancherDirect(de: Double, charge: Double, turbo: Double?, acc: Double, duree: Double = 4.0): Long? {
        val m = VueMilieu()
        var t = t0; var v = de
        repeat(5) { t += 650; m.mesure(MesuresMoteur(v, regime = 2200.0, charge = 40.0, turboBar = turbo?.let { 0.3 }), t); m.vue(entree(t)) }
        val debut = t
        while (t - debut < duree * 1000) {
            t += 650; v += acc * 3.6 * 0.65
            m.mesure(MesuresMoteur(v, regime = 2600.0, charge = charge, turboBar = turbo), t)
            if (m.vue(entree(t)).milieu is Milieu.Moteur) return t - debut
        }
        return null
    }

    @Test fun `foot to the floor while rolling opens it at once`() {
        // Retour de route : « il faudrait que ça s'active plus rapidement, pied au plancher direct ».
        val ms = plancherDirect(60.0, charge = 98.0, turbo = 1.2, acc = 1.2)
        assertNotNull("le moteur doit se montrer", ms); assertTrue("trop tard : $ms ms", ms!! <= 1_500)
        // Sans capteur de turbo, la charge au plancher suffit aussi.
        assertTrue((plancherDirect(60.0, charge = 98.0, turbo = null, acc = 1.2) ?: Long.MAX_VALUE) <= 1_500)
        // Pied moyen (charge 70) : pas d'ouverture immédiate.
        assertTrue((plancherDirect(60.0, charge = 70.0, turbo = 0.6, acc = 0.6, duree = 1.5) ?: Long.MAX_VALUE) > 1_500)
    }

    @Test fun `a single high-load reading is not the floor`() {
        val m = VueMilieu()
        var t = t0
        repeat(5) { t += 650; m.mesure(MesuresMoteur(60.0, regime = 2200.0, charge = 40.0), t) }
        t += 650; m.mesure(MesuresMoteur(61.0, regime = 2300.0, charge = 98.0), t)
        t += 650; m.mesure(MesuresMoteur(61.5, regime = 2300.0, charge = 45.0), t)
        assertFalse(m.vue(entree(t)).milieu is Milieu.Moteur)
    }

    // ── Retour du 1er janvier 2027 : « elle s'ouvre toute seule, et jamais quand j'accélère fort en roulant » ──────

    @Test fun `climbing at a steady speed, engine fully loaded, never opens it`() {
        for (v in listOf(50.0, 90.0, 130.0)) {
            assertNull("côte à $v", conduit(VueMilieu(), v, listOf(Triple(30.0, 0.0, 98.0)), turbo = true))
            assertNull("reprise molle à $v", conduit(VueMilieu(), v, listOf(Triple(20.0, 0.25, 96.0)), turbo = true))
        }
        // La vitesse lue au km/h près qui hésite entre deux valeurs.
        val m = VueMilieu(); var t = t0
        repeat(60) { i -> t += 650; m.mesure(MesuresMoteur(if (i % 3 == 0) 111.0 else 110.0, regime = 2300.0, charge = 97.0, turboBar = 1.1), t); assertFalse(m.vue(entree(t)).milieu is Milieu.Moteur) }
    }

    @Test fun `already rolling, a hard pull opens it within three seconds at any speed`() {
        // Ce qu'un diesel de cette taille donne vraiment, pied au fond, à chaque allure.
        for ((v, acc) in listOf(40.0 to 2.0, 70.0 to 1.5, 90.0 to 1.1, 110.0 to 0.9, 125.0 to 0.8)) for (charge in listOf(98.0, 82.0)) {
            val m = VueMilieu()
            val ms = conduit(m, v, listOf(Triple(4.0, 0.0, 35.0), Triple(4.0, acc, charge)))
            assertNotNull("$v km/h, charge $charge", ms); assertTrue("$v km/h, charge $charge : ${ms!! - 4_000} ms", ms - 4_000 <= 3_300)
        }
    }

    @Test fun `a gentle pull at speed does not open it`() {
        for (v in listOf(50.0, 90.0, 110.0)) assertNull("$v", conduit(VueMilieu(), v, listOf(Triple(4.0, 0.0, 35.0), Triple(10.0, 0.45, 65.0))))
    }

    @Test fun `while guided too, but never when a turn is near`() {
        val m = VueMilieu(); val t = tire(m, t0, 60.0)
        val loin = Trames.guidee(1).let { it.copy(virage = it.virage!!.copy(m = 3_000), jonction = null, radar = null, devant = emptyList()) }
        assertTrue(m.vue(entree(t, loin)).milieu is Milieu.Moteur)
        assertFalse(m.vue(entree(t, loin.copy(seq = 2, virage = loin.virage!!.copy(m = 500)))).milieu is Milieu.Moteur)
    }

    @Test fun `a hard launch from a standstill opens it`() {
        assertNotNull(conduit(VueMilieu(), 0.0, listOf(Triple(4.0, 3.0, 92.0), Triple(0.8, -0.3, 5.0), Triple(5.0, 1.8, 90.0))))
    }

    @Test fun `the rolling start is timed up to a hundred`() {
        val m = VueMilieu()
        var t = t0; var v = 40.0
        while (v < 104) { m.mesure(MesuresMoteur(v), t); t += 500; v += 4.0 }
        val l = m.dernierLance!!
        assertEquals(40, l.de); assertEquals(7.5, l.s, 1e-6)
    }

    @Test fun `the consumption curve, a point every ten seconds, fifteen minutes kept`() {
        val m = VueMilieu()
        assertEquals("consommation", m.titreConso())
        for (i in 0 until 2000) m.mesure(MesuresMoteur(50.0, consoL100 = if (i == 0) 45.0 else 5.5), t0 + i * 500L)
        assertEquals(90, m.courbeConso.size); assertEquals(5.5, m.courbeConso.last(), 0.0); assertEquals("consommation · 15 dernières minutes", m.titreConso())
        val court = VueMilieu(); court.mesure(MesuresMoteur(50.0, consoL100 = 45.0), t0)
        assertEquals(listOf(30.0), court.courbeConso)
        assertEquals("conduite souple", VueMilieu.styleDeConduite(85.0)); assertEquals("conduite dynamique", VueMilieu.styleDeConduite(60.0)); assertEquals("conduite sportive", VueMilieu.styleDeConduite(40.0)); assertEquals("", VueMilieu.styleDeConduite(null))
    }

    @Test fun `the official list around the head unit, in a cone ahead, above 15`() {
        val r = RadarsAutour()
        val ici = PointGeo(48.0, 2.0)
        assertTrue(r.doitDemander(t0, ici)); assertFalse(r.doitDemander(t0 + 30_000, ici))
        assertTrue(r.doitDemander(t0 + 30_000, PointGeo(48.03, 2.0))); assertTrue(r.doitDemander(t0 + 100_000, PointGeo(48.03, 2.0)))
        assertNull(r.devant(ici, 0.0, 50.0))
        r.recus(listOf(Radar("a", PointGeo(48.005, 2.0), "Radar fixe", false), Radar("b", PointGeo(48.002, 2.0), "Radar feu rouge", false), Radar("c", PointGeo(48.0, 2.003), "Radar fixe", false)))
        val d = r.devant(ici, 0.0, 50.0)!!
        assertEquals("Radar feu rouge", d.quoi); assertTrue(d.sansVitesse); assertEquals(222.0, d.m.toDouble(), 2.0)
        assertNull(r.devant(ici, 180.0, 50.0)); assertNull(r.devant(ici, 0.0, 10.0)); assertNull(r.devant(ici, null, 50.0))
        assertNotNull(r.devant(ici, 90.0, 50.0))
    }
}
