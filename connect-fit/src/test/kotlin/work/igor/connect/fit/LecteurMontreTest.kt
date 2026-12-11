package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.HrvStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Wire
import java.time.ZoneId

/** La montre complète : les mesures de séance, le suivi complet, METRICS, HRV et les messages inconnus. Fichiers fabriqués. */
class LecteurMontreTest {
    private val paris = ZoneId.of("Europe/Paris")

    private fun lire(octets: ByteArray) = Lecteur.lire(octets, FabriqueFit.SERIE, paris)

    private fun seance(octets: ByteArray): Seance = (lire(octets) as Lu.UneSeance).seance

    private fun jours(octets: ByteArray): List<Jour> = (lire(octets) as Lu.UnJour).jours

    private fun jour(octets: ByteArray): Jour = jours(octets).single()

    // ---------- La séance ----------

    @Test
    fun `le Training Effect de la session est lu`() {
        val s = seance(FabriqueFit.seanceMesures())
        assertEquals(3.4, s.teAerobie!!, 0.001)
        assertEquals(1.2, s.teAnaerobie!!, 0.001)
    }

    @Test
    fun `sans TE dans la session, celui de PHYSIOLOGICAL_METRICS sert`() {
        val s = seance(FabriqueFit.seanceMesures(te = null, teAerobiePhysio = 2.7f))
        assertEquals(2.7, s.teAerobie!!, 0.001)
    }

    @Test
    fun `un TE hors de 0 a 5 est ecarte`() {
        val s = seance(FabriqueFit.seanceMesures(te = 7.5f, teAnaerobie = 5.5f))
        assertNull(s.teAerobie)
        assertNull(s.teAnaerobie)
        val bord = seance(FabriqueFit.seanceMesures(te = 5.0f, teAnaerobie = 0.0f))
        assertEquals(5.0, bord.teAerobie!!, 0.001)
        assertEquals(0.0, bord.teAnaerobie!!, 0.001)
    }

    @Test
    fun `la VO2max de la seance est lue et bornee`() {
        assertEquals(48.0, seance(FabriqueFit.seanceMesures()).vo2max!!, 0.01)
        assertNull(seance(FabriqueFit.seanceMesures(vo2max = 150.0)).vo2max)
        assertNull(seance(FabriqueFit.seanceMesures(vo2max = 5.0)).vo2max)
    }

    @Test
    fun `la recuperation est donnee en heures`() {
        assertEquals(25, seance(FabriqueFit.seanceMesures(recuperationMin = 1_500)).recuperationH)
        assertEquals(0, seance(FabriqueFit.seanceMesures(recuperationMin = 0)).recuperationH)
        assertNull(seance(FabriqueFit.seanceMesures(recuperationMin = 20_000)).recuperationH)
    }

    @Test
    fun `la puissance de la session et le flux de puissance`() {
        val s = seance(FabriqueFit.seanceMesures())
        assertEquals(205, s.puissanceMoy)
        assertEquals(410, s.puissanceMax)
        assertEquals(s.flux.t.size, s.flux.puissance.size)
        assertTrue(s.flux.valide())
        assertEquals(FabriqueFit.puissance(10), s.flux.puissance[10])
    }

    @Test
    fun `sans puissance dans la session, le flux la donne`() {
        val s = seance(FabriqueFit.seanceMesures(puissanceSession = false))
        val attendu = (0 until FabriqueFit.DUREE_MESURES).map(FabriqueFit::puissance)
        assertEquals(attendu.average(), s.puissanceMoy!!.toDouble(), 1.0)
        assertEquals(attendu.max(), s.puissanceMax)
    }

    @Test
    fun `les longueurs actives sont comptees, les pauses non`() {
        assertEquals(12, seance(FabriqueFit.seanceMesures(sport = 5, sousSport = 17, longueursActives = 12, longueursRepos = 3)).longueurs)
    }

    @Test
    fun `sans messages LENGTH, le total de la session sert`() {
        assertEquals(40, seance(FabriqueFit.seanceMesures(sport = 5, sousSport = 17, longueursSession = 40)).longueurs)
        assertNull(seance(FabriqueFit.seanceMesures()).longueurs)
    }

    @Test
    fun `le solaire de la seance est lu`() {
        val s = seance(FabriqueFit.seanceMesures())
        assertEquals(42.5, s.solaireIntensite!!, 0.01)
        assertEquals(300, s.gainBatterieS)
    }

    @Test
    fun `une intensite solaire hors de 0 a 100 est ecartee`() {
        assertNull(seance(FabriqueFit.seanceMesures(solaire = 150f)).solaireIntensite)
        assertEquals(0.0, seance(FabriqueFit.seanceMesures(solaire = 0f)).solaireIntensite!!, 0.001)
    }

    @Test
    fun `une seance sans ces messages garde tout a null et vide`() {
        val s = seance(FabriqueFit.course())
        assertNull(s.teAerobie)
        assertNull(s.teAnaerobie)
        assertNull(s.vo2max)
        assertNull(s.recuperationH)
        assertNull(s.puissanceMoy)
        assertNull(s.puissanceMax)
        assertNull(s.longueurs)
        assertNull(s.solaireIntensite)
        assertNull(s.gainBatterieS)
        assertTrue(s.etapes.isEmpty())
        assertTrue(s.flux.puissance.isEmpty())
        val sans = seance(FabriqueFit.seanceMesures(te = null, teAnaerobie = null, puissanceSession = false, puissanceFlux = false,
            solaire = null, gainS = null, physio = false))
        assertNull(sans.teAerobie)
        assertNull(sans.vo2max)
        assertNull(sans.recuperationH)
        assertNull(sans.puissanceMoy)
        assertTrue(sans.flux.puissance.isEmpty())
    }

    @Test
    fun `une seance complete passe par le contrat`() {
        val s = seance(FabriqueFit.seanceMesures())
        assertEquals(s, Wire.decodeSeance(Wire.encode(s)))
    }

    // ---------- Le multisport ----------

    private fun verifierEtapes(n: Int) {
        val s = seance(FabriqueFit.multisport(n))
        assertEquals(n, s.etapes.size)
        var debut = FabriqueFit.DEBUT_MULTI.toEpochMilli()
        for ((i, e) in s.etapes.withIndex()) {
            val attendu = FabriqueFit.ETAPES_MULTI[i]
            assertEquals(Lecteur.sport(attendu[0].toInt(), attendu[1].toInt()), e.sport)
            assertEquals(attendu[0].toInt(), e.sportFit)
            assertEquals(attendu[1].toInt(), e.sousSportFit)
            assertEquals(debut, e.debut)
            assertEquals(attendu[2].toInt(), e.dureeS)
            assertEquals(attendu[3].toDouble(), e.distanceM!!, 0.01)
            assertEquals(attendu[4].toInt(), e.poulsMoy)
            assertTrue(e.activite != null)
            debut += attendu[2].toInt() * 1000L
        }
        // La plus longue (le vélo) donne toujours le sport de la séance ; la durée couvre toutes les étapes.
        assertEquals(Lecteur.sport(2, 0), s.sport)
        assertEquals(FabriqueFit.ETAPES_MULTI.take(n).sumOf { it[2].toInt() }, s.dureeS)
        assertEquals(s, Wire.decodeSeance(Wire.encode(s)))
    }

    @Test
    fun `un multisport a 2 sessions donne 2 etapes dans l ordre`() = verifierEtapes(2)

    @Test
    fun `un multisport a 3 sessions donne 3 etapes dans l ordre`() = verifierEtapes(3)

    @Test
    fun `Naviguer puis courir donne 2 etapes, la course gardant le sport`() {
        val s = seance(FabriqueFit.deuxSessions())
        assertEquals(2, s.etapes.size)
        assertEquals(FabriqueFit.NAVIGUER_S, s.etapes[0].dureeS)
        assertEquals("course", s.etapes[1].sport)
        assertEquals("course", s.sport)
    }

    // ---------- Le suivi complet ----------

    @Test
    fun `les cumuls du jour sont lus`() {
        val j = jour(FabriqueFit.suiviComplet())
        assertEquals("2026-06-10", j.date)
        // Distance cumulée par type : la marche finit à 2 400 m, la course à 4 000 m.
        assertEquals(6_400.0, j.distanceM!!, 0.5)
        assertEquals(155.0, j.montee!!, 0.01)
        assertEquals(93.0, j.descente!!, 0.01)
        assertEquals(32, j.minutesModerees)
        assertEquals(16, j.minutesSoutenues)
    }

    @Test
    fun `la temperature du boitier donne le minimum et le maximum`() {
        val j = jour(FabriqueFit.suiviComplet())
        assertEquals(18.0, j.tempMin!!, 0.01)
        assertEquals(31.0, j.tempMax!!, 0.01)
    }

    @Test
    fun `la recharge solaire est lue en pourcent, le gain en secondes`() {
        val j = jour(FabriqueFit.suiviComplet())
        assertEquals(32, j.solaire.size)
        val p = j.solaire.first()
        assertEquals(FabriqueFit.DEBUT_SUIVI_COMPLET.toEpochMilli(), p.t)
        assertEquals(10.0, p.intensite, 0.01)
        assertEquals(60, p.gainS)
        // Le gain est celui de chaque point (le site les additionne) : jamais un cumul, jamais des différences.
        assertTrue(j.solaire.all { it.gainS == 60 })
        assertEquals(j.solaire.sortedBy { it.t }, j.solaire)
    }

    @Test
    fun `une intensite solaire aberrante est ecartee`() {
        val j = jour(FabriqueFit.suiviComplet(solaires = 4, intensite = { if (it == 1) 150f else 20f }))
        assertEquals(3, j.solaire.size)
        assertTrue(j.solaire.all { it.intensite in 0.0..100.0 })
    }

    @Test
    fun `la batterie de la montre est lue et bornee`() {
        val j = jour(FabriqueFit.suiviComplet())
        assertEquals(8, j.batterie.size)
        assertEquals(90, j.batterie.first().pourcent)
        assertEquals(FabriqueFit.DEBUT_SUIVI_COMPLET.toEpochMilli(), j.batterie.first().t)
        val bornee = jour(FabriqueFit.suiviComplet(batteries = 3, pourcentBatterie = { if (it == 0) 150 else 50 }))
        assertEquals(listOf(50, 50), bornee.batterie.map { it.pourcent })
    }

    @Test
    fun `solaire et batterie respectent les plafonds du contrat`() {
        val j = jour(FabriqueFit.suiviComplet(solaires = Jour.MAX_SOLAIRE + 100, batteries = Jour.MAX_BATTERIE + 50,
            pourcentBatterie = { 50 }))
        assertEquals(Jour.MAX_SOLAIRE, j.solaire.size)
        assertEquals(Jour.MAX_BATTERIE, j.batterie.size)
    }

    @Test
    fun `un suivi complet passe par le contrat`() {
        val j = jour(FabriqueFit.suiviComplet())
        assertEquals(j, Wire.decodeJour(Wire.encode(j)))
    }

    @Test
    fun `un suivi sans ces messages garde les nouveaux champs a null et vides`() {
        for (j in jours(FabriqueFit.jour())) {
            assertNull(j.distanceM)
            assertNull(j.montee)
            assertNull(j.descente)
            assertNull(j.minutesModerees)
            assertNull(j.minutesSoutenues)
            assertNull(j.tempMin)
            assertNull(j.tempMax)
            assertTrue(j.solaire.isEmpty())
            assertTrue(j.batterie.isEmpty())
            assertNull(j.forme)
            assertNull(j.vfc)
        }
    }

    // ---------- METRICS (44) ----------

    @Test
    fun `METRICS donne la forme du jour, sans points`() {
        val j = jour(FabriqueFit.metriques())
        assertEquals("2026-06-11", j.date)
        assertTrue(j.points.isEmpty())
        val f = j.forme!!
        assertEquals(52.3, f.vo2max!!, 0.01)
        assertEquals(55.1, f.vo2maxVelo!!, 0.01)
        assertEquals(34, f.ageForme)
        assertEquals(420, f.chargeAigue)
        assertEquals(380, f.chargeChronique)
        assertEquals(25, f.recuperationH)
        assertNull(j.vfc)
        assertEquals(j, Wire.decodeJour(Wire.encode(j)))
    }

    @Test
    fun `METRICS ecarte une VO2max aberrante`() {
        val f = jour(FabriqueFit.metriques(vo2 = 120f, vo2Velo = 8f)).forme!!
        assertNull(f.vo2max)
        assertNull(f.vo2maxVelo)
        assertEquals(34, f.ageForme)
    }

    @Test
    fun `METRICS sans mesure est un autre fichier`() {
        val lu = lire(FabriqueFit.metriques(vo2 = null, vo2Velo = null, ageForme = null, aigue = null, chronique = null,
            recuperationMin = null))
        assertEquals(44, (lu as Lu.Autre).type)
    }

    // ---------- HRV (68) ----------

    @Test
    fun `HRV donne la VFC de la nuit, sans points`() {
        val j = jour(FabriqueFit.vfc())
        assertEquals("2026-06-12", j.date)
        assertTrue(j.points.isEmpty())
        val v = j.vfc!!
        assertEquals(48, v.moyenneNuitMs)
        assertEquals(71, v.max5MinMs)
        assertEquals(42, v.baseBasseMs)
        assertEquals(55, v.baseHauteMs)
        assertEquals("equilibre", v.statut)
        assertNull(j.forme)
        assertEquals(j, Wire.decodeJour(Wire.encode(j)))
    }

    @Test
    fun `chaque statut de la VFC a son mot`() {
        val attendus = mapOf(
            HrvStatus.BALANCED to "equilibre",
            HrvStatus.UNBALANCED to "desequilibre",
            HrvStatus.LOW to "bas",
            HrvStatus.POOR to "faible",
            HrvStatus.NONE to "aucun",
        )
        for ((statut, mot) in attendus) assertEquals(mot, jour(FabriqueFit.vfc(statut = statut)).vfc!!.statut)
        assertNull(jour(FabriqueFit.vfc(statut = null)).vfc!!.statut)
    }

    @Test
    fun `HRV sans resume est un autre fichier`() {
        val lu = lire(FabriqueFit.vfc(statut = null, moyenne = null, max5 = null, basse = null, haute = null))
        assertEquals(68, (lu as Lu.Autre).type)
    }

    // ---------- METRICS et HRV : un fichier ne donne pas des milliers de jours ----------

    @Test
    fun `METRICS etale sur des milliers de dates ne donne que 31 jours autour de sa creation`() {
        val jours = jours(FabriqueFit.metriquesEtalees(5_000))
        assertTrue("${jours.size} jours", jours.size <= 31)
        assertTrue(jours.isNotEmpty())
        val cree = FabriqueFit.QUAND_METRIQUES.atZone(paris).toLocalDate()
        jours.forEach { assertTrue(it.date, kotlin.math.abs(java.time.LocalDate.parse(it.date).toEpochDay() - cree.toEpochDay()) <= 31) }
        // Le jour de la création, lui, est toujours gardé.
        assertTrue(jours.any { it.date == cree.toString() })
    }

    @Test
    fun `HRV etale sur des milliers de dates ne donne que 31 jours autour de sa creation`() {
        val jours = jours(FabriqueFit.vfcEtalee(5_000))
        assertTrue("${jours.size} jours", jours.size <= 31)
        val cree = FabriqueFit.QUAND_VFC.atZone(paris).toLocalDate()
        jours.forEach { assertTrue(it.date, kotlin.math.abs(java.time.LocalDate.parse(it.date).toEpochDay() - cree.toEpochDay()) <= 31) }
        assertTrue(jours.any { it.date == cree.toString() })
    }

    @Test
    fun `METRICS de quelques jours autour de sa creation les garde tous`() {
        assertEquals(5, jours(FabriqueFit.metriquesEtalees(5)).size)
        assertEquals(5, jours(FabriqueFit.vfcEtalee(5)).size)
    }

    // ---------- Les messages inconnus ----------

    @Test
    fun `un message inconnu du profil est signale par son numero`() {
        val lu = lire(FabriqueFit.suiviComplet(inconnu = true))
        assertEquals(setOf(FabriqueFit.NUMERO_INCONNU), lu.inconnus)
        // Et il ne gêne pas la lecture.
        assertEquals(32, (lu as Lu.UnJour).jours.single().solaire.size)
    }

    @Test
    fun `un fichier sans message inconnu n en signale aucun`() {
        assertTrue(lire(FabriqueFit.course()).inconnus.isEmpty())
        assertTrue(lire(FabriqueFit.suiviComplet()).inconnus.isEmpty())
        assertTrue(Lu.Abime("x").inconnus.isEmpty())
    }
}
