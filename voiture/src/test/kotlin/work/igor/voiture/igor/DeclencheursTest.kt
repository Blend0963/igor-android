package work.igor.voiture.igor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Trajet

/** Les déclencheurs locaux du croquis 69 : seuils, une fois, s'aggrave, regroupé. Rien d'inventé sur la vraie voiture. */
class DeclencheursTest {
    private val t0 = 1_765_472_400_000L
    private val min = 60_000L
    private fun e(a: Long = t0, v: Double? = 80.0, eau: Double? = 90.0, tension: Double? = 14.1, moteur: Boolean = true, codes: List<CodeDefaut>? = emptyList(),
                  trajet: Trajet? = null, autonomie: Double? = null, stations: List<StationRoute>? = null, pluie: PluieRoute? = null,
                  echeances: List<EcheanceIgor> = emptyList(), minute: Int = 8 * 60, jour: Long = 20_000) =
        EntreeIgor(maintenant = a, minuteDuJour = minute, jour = jour, moteurTourne = moteur, vitesseKmh = v, eauC = eau, tensionV = tension, codes = codes,
            trajet = trajet, autonomieKm = autonomie, stations = stations, pluie = pluie, echeances = echeances)

    private fun trajet(id: Long, actif: Boolean = true, km: Double = 27.4, creux: Double? = 10.2, zero100: Double? = null, pause: Boolean = false, fin: Long = id + 34 * min) = Trajet(
        id = id, active = actif, startMs = id, endMs = fin, distanceKm = km, drivingSeconds = 1800.0, idleSeconds = 200.0, maxSpeedKmh = 110.0, maxRpm = 3200.0,
        maxCoolantC = 92.0, fuelLitres = km * 0.057, harshAccelerations = 0, harshBrakings = 1, overRevs = 0, coldOverRevs = 0, crankVoltage = creux,
        zeroTo100Seconds = zero100, eightyTo120Seconds = null, fuelRateLh = null, fuelL100 = null, paused = pause,
    )

    private fun Declencheurs.tout(vararg l: EntreeIgor): List<MessageIgor> = l.flatMap { observe(it, ReglagesIgor()) }

    // ── Défaut moteur ──
    @Test fun `un defaut deja la au premier releve n'est pas nouveau, un code qui apparait l'est, une seule fois`() {
        val d = Declencheurs()
        assertTrue(d.tout(e(codes = listOf(CodeDefaut("P1351", "préchauffage")))).none { it.cle.startsWith("defaut") })
        val l = d.tout(e(a = t0 + min, codes = listOf(CodeDefaut("P1351", "préchauffage"), CodeDefaut("P0401", "recirculation des gaz : débit insuffisant"))))
        val m = l.single { it.cle.startsWith("defaut") }
        assertEquals(Urgence.Alerte, m.urgence)
        // Une bulle et la voix : la carte du croquis 245 montre le code. Aucun avis sur la conduite.
        assertEquals(Forme.Bulle, m.forme)
        assertFalse(m.grave)
        assertFalse((m.titre + m.phrase + m.lignes.joinToString { it.toString() }).contains("ouvez continuer"))
        assertTrue(m.titre.contains("P0401"))
        assertTrue(d.tout(e(a = t0 + 2 * min, codes = listOf(CodeDefaut("P0401", "x")))).none { it.cle.startsWith("defaut") })
    }

    @Test fun `un defaut grave dit de s'arreter`() {
        val d = Declencheurs()
        d.tout(e(codes = emptyList()))
        val m = d.tout(e(a = t0 + min, codes = listOf(CodeDefaut("P0302", "ratés d'allumage cylindre 2")))).single()
        assertTrue(m.grave)
        assertTrue(m.phrase!!.contains("Arrêtez-vous"))
        assertTrue(Declencheurs.estGrave("P0217"))
        assertFalse(Declencheurs.estGrave("P0401"))
    }

    // ── Eau ──
    @Test fun `l'eau au-dessus de 105 et en hausse, redite seulement a plus 5`() {
        val d = Declencheurs()
        // 104 puis 106 en une minute : en hausse au-dessus de 105.
        assertTrue(d.tout(e(eau = 104.0)).isEmpty())
        val m = d.tout(e(a = t0 + min, eau = 106.0)).single()
        assertEquals(Urgence.Alerte, m.urgence)
        assertTrue(m.grave)
        assertTrue(m.phrase!!.contains("106 degrés"))
        // Stable à 106, puis 108 : rien ; 111 : redit.
        assertTrue(d.tout(e(a = t0 + 2 * min, eau = 106.0), e(a = t0 + 3 * min, eau = 108.0)).isEmpty())
        val r = d.tout(e(a = t0 + 4 * min, eau = 111.0)).single()
        assertTrue(r.phrase!!.contains("111"))
    }

    @Test fun `105 stable ne dit rien, 115 dit toujours, 118 dit de s'arreter maintenant`() {
        val d = Declencheurs()
        assertTrue(d.tout(e(eau = 107.0), e(a = t0 + min, eau = 107.0)).isEmpty())
        val m = d.tout(e(a = t0 + 2 * min, eau = 115.0)).single()
        assertTrue(m.phrase!!.contains("115"))
        val n = Declencheurs().tout(e(eau = 118.0)).single()
        assertTrue(n.phrase!!.contains("Arrêtez-vous maintenant"))
    }

    // ── Tension de charge ──
    @Test fun `la batterie qui ne charge plus, apres une minute, une fois`() {
        val d = Declencheurs()
        assertTrue(d.tout(e(tension = 12.4), e(a = t0 + 30_000, tension = 12.4)).isEmpty())
        val m = d.tout(e(a = t0 + 61_000, tension = 12.4)).single()
        assertEquals(Urgence.Alerte, m.urgence)
        assertFalse(m.grave)
        assertTrue(d.tout(e(a = t0 + 5 * min, tension = 12.3)).isEmpty())
        // Moteur arrêté : 12,4 V est normal.
        val a = Declencheurs()
        assertTrue(a.tout(e(tension = 12.4, moteur = false, v = 0.0), e(a = t0 + 2 * min, tension = 12.4, moteur = false, v = 0.0)).isEmpty())
    }

    // ── Bilan du matin ──
    @Test fun `bilan du matin seulement s'il y a quelque chose a dire`() {
        val d = Declencheurs()
        // Trois démarrages normaux : rien à dire, pas de bilan.
        for (i in 0 until 3) {
            val id = t0 + i * 86_400_000L
            assertTrue(d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id), jour = 20_000L + i)).none { it.cle.startsWith("matin") })
        }
        // Un démarrage faible (9,1 V contre 10,2 V d'habitude) : un bilan, à l'arrêt.
        val id = t0 + 3 * 86_400_000L
        val m = d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id, creux = 9.1), jour = 20_003)).single { it.cle.startsWith("matin") }
        assertEquals(Forme.Encart, m.forme)
        assertTrue(m.aLArret)
        assertTrue(m.lignes.any { it.picto == PictoIgor.Batterie && it.texte.contains("9,1 V") && it.texte.contains("10,2 V") })
    }

    @Test fun `l'echeance d'entretien entre dans le bilan, une fois par jour`() {
        val d = Declencheurs()
        val ech = listOf(EcheanceIgor("Vidange", resteKm = 900.0, resteJours = null), EcheanceIgor("Contrôle technique", resteKm = null, resteJours = 200.0))
        val m = d.tout(e(a = t0 + 20_000, v = 0.0, trajet = trajet(t0), echeances = ech)).single { it.cle.startsWith("matin") }
        val l = m.lignes.single { it.picto == PictoIgor.Entretien }
        assertTrue(l.texte.contains("Vidange") && l.texte.contains("900 km"))
        // Une batterie normale s'ajoute seulement quand il y a déjà quelque chose à dire.
        assertTrue(m.lignes.none { it.picto == PictoIgor.Batterie })
        // Deuxième démarrage du même jour : rien.
        val id2 = t0 + 3_600_000L
        assertTrue(d.tout(e(a = id2 + 20_000, v = 0.0, trajet = trajet(id2), echeances = ech)).none { it.cle.startsWith("matin") })
    }

    @Test fun `plus tard sur l'entretien le repousse d'une semaine`() {
        val d = Declencheurs()
        val ech = listOf(EcheanceIgor("Vidange", 900.0, null))
        d.tout(e(a = t0 + 20_000, v = 0.0, trajet = trajet(t0), echeances = ech, jour = 20_000))
        d.reporteEntretien(20_000)
        for (j in 1..6) {
            val id = t0 + j * 86_400_000L
            assertTrue(d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id), echeances = ech, jour = 20_000L + j)).none { it.cle.startsWith("matin") })
        }
        val id = t0 + 7 * 86_400_000L
        assertTrue(d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id), echeances = ech, jour = 20_007)).any { it.cle.startsWith("matin") })
    }

    @Test fun `au troisieme demarrage faible de la semaine, c'est redit`() {
        val d = Declencheurs()
        for (i in 0 until 3) { val id = t0 + i * 86_400_000L; d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id), jour = 20_000L + i)) }
        val bilans = (3 until 6).map { i ->
            val id = t0 + i * 86_400_000L
            d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id, creux = 9.0), jour = 20_000L + i)).firstOrNull { it.cle.startsWith("matin") }
        }
        // Dit au premier, tu au deuxième, redit au troisième.
        assertNotNull(bilans[0])
        assertNull(bilans[1])
        val dernier = bilans[2]!!
        assertTrue(dernier.lignes.any { it.texte.contains("Troisième démarrage faible") })
        assertEquals(Urgence.Conseil, dernier.urgence)
    }

    @Test fun `la pluie au demarrage entre dans le bilan, en roulant c'est une bulle, une fois par averse`() {
        val d = Declencheurs()
        val p = PluieRoute("averse-1", "18:05", 16.0)
        val m = d.tout(e(a = t0 + 20_000, v = 0.0, trajet = trajet(t0), pluie = p)).single { it.cle.startsWith("matin") }
        assertTrue(m.lignes.any { it.picto == PictoIgor.Pluie })
        assertTrue(d.tout(e(a = t0 + 5 * min, trajet = trajet(t0), pluie = p)).isEmpty())
        val b = d.tout(e(a = t0 + 6 * min, trajet = trajet(t0), pluie = PluieRoute("averse-2", "18:40", 30.0))).single()
        assertEquals(Forme.Bulle, b.forme)
        assertEquals(Urgence.Info, b.urgence)
        assertNull("une information ne parle pas", b.phrase)
        assertEquals("Pluie sur votre trajet vers 18:40", b.titre)
    }

    @Test fun `en bavard, tout est pret quand il n'y a rien`() {
        val d = Declencheurs()
        val m = d.observe(e(a = t0 + 20_000, v = 0.0, trajet = trajet(t0)), ReglagesIgor(NiveauIgor.Bavard)).single()
        assertEquals("Tout est prêt.", m.titre)
        assertEquals(Forme.Bulle, m.forme)
    }

    // ── Pause et carburant ──
    @Test fun `pause apres 2 h sans arret de 15 min, deux fois au plus, a 30 min d'ecart`() {
        val d = Declencheurs()
        d.tout(e(a = t0))
        // Un arrêt de 10 min ne remet pas à zéro.
        d.tout(e(a = t0 + 50 * min, v = 0.0), e(a = t0 + 60 * min, v = 0.0), e(a = t0 + 61 * min))
        assertTrue(d.tout(e(a = t0 + 119 * min)).isEmpty())
        val p = d.tout(e(a = t0 + 120 * min)).single()
        assertEquals(Urgence.Conseil, p.urgence)
        assertEquals(Forme.Encart, p.forme)
        assertTrue(d.tout(e(a = t0 + 140 * min)).isEmpty())
        assertEquals(1, d.tout(e(a = t0 + 150 * min)).size)
        assertTrue(d.tout(e(a = t0 + 200 * min), e(a = t0 + 300 * min)).isEmpty())
    }

    @Test fun `un arret de 15 min remet le compteur de pause a zero`() {
        val d = Declencheurs()
        d.tout(e(a = t0), e(a = t0 + 60 * min, v = 0.0), e(a = t0 + 76 * min))
        assertTrue(d.tout(e(a = t0 + 125 * min)).isEmpty())
        assertEquals(1, d.tout(e(a = t0 + 196 * min)).size)
    }

    private val stations = listOf(
        StationRoute("Aire de la Vallée", 1.689, 5.0, 0.0, 48.84, 2.34),
        StationRoute("Relais du Pont", 1.649, 12.0, 4.0, 48.85, 2.35),
        StationRoute("Station du Bourg", 1.599, 20.0, 9.0, 48.86, 2.36),
    )

    @Test fun `carburant bas, la moins chere sur la route selon le detour accepte`() {
        val sur = Declencheurs().observe(e(autonomie = 95.0, stations = stations), ReglagesIgor()).single()
        assertEquals("Aire de la Vallée", sur.station!!.nom)
        assertEquals(listOf(ActionIgor.GuiderStation, ActionIgor.PlusTard), sur.actions)
        assertTrue(sur.pied.contains("95 km"))
        val cinq = Declencheurs().observe(e(autonomie = 95.0, stations = stations), ReglagesIgor().avecDetour(5)).single()
        assertEquals("Relais du Pont", cinq.station!!.nom)
        val dix = Declencheurs().observe(e(autonomie = 95.0, stations = stations), ReglagesIgor().avecDetour(10)).single()
        assertEquals("Station du Bourg", dix.station!!.nom)
    }

    @Test fun `carburant bas sans reseau, seulement l'autonomie, une fois`() {
        val d = Declencheurs()
        val m = d.tout(e(autonomie = 95.0, stations = null)).single()
        assertNull(m.station)
        assertTrue(m.titre.contains("95 km"))
        assertTrue(d.tout(e(a = t0 + min, autonomie = 90.0)).isEmpty())
        assertTrue(Declencheurs().tout(e(autonomie = 150.0)).isEmpty())
    }

    @Test fun `pause et plein reunis quand une aire convient`() {
        val d = Declencheurs()
        d.tout(e(a = t0))
        val m = d.tout(e(a = t0 + 120 * min, autonomie = 95.0, stations = stations)).single()
        assertTrue(m.titre.contains("pause et plein"))
        assertEquals(ActionIgor.GuiderAire, m.actions.first())
        // Le carburant est dit avec : il ne revient pas seul.
        assertTrue(d.tout(e(a = t0 + 121 * min, autonomie = 90.0, stations = stations)).isEmpty())
    }

    // ── 0-100 et bilan d'arrivée ──
    @Test fun `le 0-100 fait, une bulle`() {
        val d = Declencheurs()
        d.tout(e(trajet = trajet(t0)))
        val m = d.tout(e(a = t0 + min, trajet = trajet(t0, zero100 = 9.8))).single()
        assertEquals("0-100 en 9,8 s", m.titre)
        assertEquals(Forme.Bulle, m.forme)
        assertTrue(d.tout(e(a = t0 + 2 * min, trajet = trajet(t0, zero100 = 9.8))).isEmpty())
    }

    @Test fun `le bilan d'arrivee, une phrase, pas sous 3 km`() {
        val d = Declencheurs()
        d.tout(e(trajet = trajet(t0)))
        val m = d.tout(e(a = t0 + 34 * min, v = 0.0, moteur = false, trajet = trajet(t0, actif = true, pause = true, zero100 = 9.8))).single { it.cle.startsWith("arrivee") }
        assertEquals(SorteIgor.Bilan, m.sorte)
        assertEquals(Forme.Encart, m.forme)
        assertTrue(m.toutDeSuite)
        assertTrue(m.phrase!!.contains("5,7 litres aux cent"))
        assertTrue(m.phrase!!.contains("0 à 100 en 9,8 secondes"))
        assertEquals(listOf(ActionIgor.VoirCarnet, ActionIgor.Fermer), m.actions)
        // Une seule fois par trajet.
        assertTrue(d.tout(e(a = t0 + 40 * min, v = 0.0, moteur = false, trajet = trajet(t0, actif = false))).none { it.cle.startsWith("arrivee") })
        // Sous 3 km : rien.
        val c = Declencheurs()
        c.tout(e(trajet = trajet(t0, km = 2.0)))
        assertTrue(c.tout(e(a = t0 + 5 * min, v = 0.0, moteur = false, trajet = trajet(t0, actif = false, km = 2.0))).isEmpty())
    }

    // ── Mémoire ──
    @Test fun `la memoire garde les demarrages et les codes dits`() {
        val d = Declencheurs()
        for (i in 0 until 3) { val id = t0 + i * 86_400_000L; d.tout(e(a = id + 20_000, v = 0.0, trajet = trajet(id), jour = 20_000L + i)) }
        d.tout(e(codes = emptyList()), e(a = t0 + min, codes = listOf(CodeDefaut("P0401", "x"))))
        val r = Declencheurs(MemoireIgor.lit(d.memoire.ecrit()))
        assertEquals(d.memoire, r.memoire)
        // Le code déjà dit ne revient pas après un redémarrage de l'application.
        r.tout(e(codes = emptyList()))
        assertTrue(r.tout(e(a = t0 + min, codes = listOf(CodeDefaut("P0401", "x")))).isEmpty())
        assertNotNull(MemoireIgor.lit("abîmé"))
    }
}
