package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.util.sleep.EstimatedStage
import nodomain.freeyourgadget.gadgetbridge.util.sleep.SleepStageEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.TypePhase
import work.igor.connect.contrat.Wire
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

class LecteurTest {
    private val paris = ZoneId.of("Europe/Paris")

    private fun lire(octets: ByteArray, serie: Long? = FabriqueFit.SERIE) = Lecteur.lire(octets, serie, paris)

    private fun seance(octets: ByteArray) = (lire(octets) as Lu.UneSeance).seance

    private fun ressource(nom: String): ByteArray = javaClass.getResourceAsStream("/fit/$nom")!!.readBytes()

    // ---------- Une course ----------

    @Test
    fun `la course rend une seance complete`() {
        val s = seance(FabriqueFit.course())
        val debut = FabriqueFit.DEBUT_COURSE.epochSecond
        assertEquals("s-${FabriqueFit.SERIE}-$debut", s.id)
        assertEquals("f-${FabriqueFit.SERIE}-$debut", s.fitId)
        assertEquals("course", s.sport)
        assertEquals(debut * 1000, s.debut)
        assertEquals(FabriqueFit.DUREE_COURSE, s.dureeS)
        assertEquals(5_400.0, s.distanceM!!, 0.01)
        assertEquals(21.0, s.dPlus!!, 0.01)
        assertEquals(19.0, s.dMoins!!, 0.01)
        assertEquals(410, s.calories)
        assertEquals(141, s.poulsMoy)
        assertEquals(FabriqueFit.POULS_MAX_COURSE, s.poulsMax)
        assertEquals(187, s.poulsMax)
        // La cadence d'une course se dit en pas par minute : le double de celle de la montre (par jambe).
        assertEquals(170, s.cadenceMoy)
    }

    @Test
    fun `la course a 1800 points et des colonnes de meme longueur`() {
        val f = seance(FabriqueFit.course()).flux
        assertTrue("${f.t.size} points", abs(f.t.size - 1_800) <= 1)
        assertTrue(f.valide())
        assertEquals(f.t.size, f.lat.size)
        assertEquals(f.t.size, f.alt.size)
        assertEquals(f.t.size, f.bpm.size)
        assertEquals(f.t.size, f.cadence.size)
        assertEquals(f.t.size, f.vitesse.size)
        assertEquals(f.t.size, f.temp.size)
        assertEquals(0, f.t.first())
        assertEquals(f.t, f.t.sorted())
        assertEquals(187, f.bpm.filterNotNull().max())
        assertEquals(FabriqueFit.cadence(0) * 2, f.cadence[0]) // tours de jambe → pas
        assertEquals(3.0, f.vitesse[10]!!, 0.01)
        assertEquals(17.0, f.temp[10]!!, 0.01)
    }

    @Test
    fun `les positions de la course sont en degres au millionieme pres`() {
        val f = seance(FabriqueFit.course()).flux
        for (i in listOf(0, 1, 450, 900, 1_799)) {
            val k = f.t.indexOf(i)
            assertEquals(FabriqueFit.lat(i), f.lat[k]!!, 1e-6)
            assertEquals(FabriqueFit.lon(i), f.lon[k]!!, 1e-6)
            assertEquals(FabriqueFit.alt(i), f.alt[k]!!, 0.2) // le FIT garde l altitude à 0,2 m près
        }
    }

    @Test
    fun `la course a 3 tours`() {
        val tours = seance(FabriqueFit.course()).tours
        assertEquals(3, tours.size)
        val debut = FabriqueFit.DEBUT_COURSE.toEpochMilli()
        assertEquals(listOf(debut, debut + 600_000, debut + 1_200_000), tours.map { it.debut })
        assertTrue(tours.all { it.dureeS == 600 && it.distanceM == 1_800.0 })
    }

    @Test
    fun `la course passe par le contrat`() {
        val s = seance(FabriqueFit.course())
        assertEquals(s, Wire.decodeSeance(Wire.encode(s)))
    }

    @Test
    fun `sans numero de serie donne celui du fichier sert`() {
        val s = (Lecteur.lire(FabriqueFit.course(), null, paris) as Lu.UneSeance).seance
        assertEquals("s-${FabriqueFit.SERIE}-${FabriqueFit.DEBUT_COURSE.epochSecond}", s.id)
    }

    @Test
    fun `le numero de serie donne fait l identifiant`() {
        val s = (Lecteur.lire(FabriqueFit.course(), 42L, paris) as Lu.UneSeance).seance
        assertEquals("s-42-${FabriqueFit.DEBUT_COURSE.epochSecond}", s.id)
    }

    // ---------- Une séance en salle ----------

    @Test
    fun `la seance en salle n a ni position ni distance`() {
        val s = seance(FabriqueFit.salle())
        assertEquals("salle", s.sport)
        assertTrue(s.flux.lat.isEmpty())
        assertTrue(s.flux.lon.isEmpty())
        assertTrue(s.flux.alt.isEmpty())
        assertNull(s.distanceM)
        assertNull(s.dPlus)
        assertEquals(FabriqueFit.DUREE_SALLE, s.dureeS)
        assertEquals(FabriqueFit.DUREE_SALLE / 2, s.flux.t.size)
        assertEquals(s.flux.t.size, s.flux.bpm.size)
        assertTrue(s.flux.valide())
        // Sans résumé de pouls dans la session : calculé depuis les mesures.
        val attendu = (0 until FabriqueFit.DUREE_SALLE step 2).map(FabriqueFit::bpmSalle)
        assertEquals(attendu.max(), s.poulsMax)
        assertEquals(attendu.average().toInt().toDouble(), s.poulsMoy!!.toDouble(), 1.0)
        assertEquals(180, s.calories)
        assertTrue(s.tours.isEmpty())
    }

    // ---------- Les sports ----------

    @Test
    fun `les sports de la montre deviennent les mots du contrat`() {
        assertEquals("course", Lecteur.sport(1, 0))
        assertEquals("course", Lecteur.sport(1, 1)) // tapis
        assertEquals("trail", Lecteur.sport(1, 3))
        assertEquals("velo", Lecteur.sport(2, 7))
        assertEquals("vtt", Lecteur.sport(2, 8))
        assertEquals("natation", Lecteur.sport(5, 17))
        assertEquals("marche", Lecteur.sport(11, 0))
        assertEquals("randonnee", Lecteur.sport(17, 0))
        assertEquals("salle", Lecteur.sport(10, 20))
        assertEquals("salle", Lecteur.sport(4, 15))
        assertEquals("autre", Lecteur.sport(25, 0))
        assertEquals("autre", Lecteur.sport(null, null))
    }

    @Test
    fun `chaque profil de la montre garde son type, son sport et son nom bruts`() {
        val cas = listOf(
            Triple(45, 0, "Tactique") to "tactique",
            Triple(63, 77, "Jeux") to "jeux",
            Triple(60, 0, "Aperçu santé") to "apercu_sante",
            Triple(0, 64, "Calcul de zone") to "calcul_zone",
            Triple(23, 0, "Bateau") to "bateau",
            Triple(8, 22, "Squash match - Player 1") to "squash",
            Triple(17, 0, "Randonnée") to "randonnee",
            Triple(250, 9, null) to "autre",
        )
        for ((p, attendu) in cas) {
            val s = seance(FabriqueFit.profil(p.first, p.second, p.third))
            assertEquals(p.toString(), attendu, s.activite)
            assertEquals(p.first, s.sportFit)
            assertEquals(p.second, s.sousSportFit)
            assertEquals(p.third, s.nomProfil)
            assertEquals(work.igor.connect.contrat.Activites.sportDe(attendu), s.sport)
            // Et le contrat les transporte.
            assertEquals(s, Wire.decodeSeance(Wire.encode(s)))
        }
        assertEquals("randonnee", seance(FabriqueFit.profil(17, 0, "Randonnée")).sport)
    }

    @Test
    fun `une course lancee apres Naviguer reste une course entiere`() {
        val s = seance(FabriqueFit.deuxSessions())
        assertEquals("course", s.activite)
        assertEquals("course", s.sport)
        assertEquals(1, s.sportFit)
        assertEquals(FabriqueFit.DEBUT_DEUX.epochSecond * 1000, s.debut)
        assertEquals(FabriqueFit.NAVIGUER_S + FabriqueFit.COURSE_DEUX_S, s.dureeS)
        assertEquals(4_530.0, s.distanceM!!, 0.01)
        assertEquals(352, s.calories)
        assertEquals(171, s.poulsMax)
        // Le pouls moyen de toute la sortie, chaque session selon sa durée.
        assertEquals(((100 * 20 + 150 * 1500) / 1520.0).roundToInt(), s.poulsMoy)
    }

    @Test
    fun `les activites detectees seules vont dans le jour, a part`() {
        val jours = (lire(FabriqueFit.suiviDetections()) as Lu.UnJour).jours
        val d = jours.single { it.date == "2026-05-20" }.detections
        val t0 = FabriqueFit.DEBUT_DETECTE.epochSecond
        assertEquals(
            listOf(
                work.igor.connect.contrat.Detection((t0 + 600) * 1000, 23 * 60, "marche"),
                work.igor.connect.contrat.Detection((t0 + 9 * 3_600) * 1000, 41 * 60, "course"),
            ),
            d,
        )
        assertEquals(jours.single { it.date == "2026-05-20" }, Wire.decodeJour(Wire.encode(jours.single { it.date == "2026-05-20" })))
    }

    // ---------- Un jour de suivi ----------

    @Test
    fun `le jour de suivi rend deux jours locaux aux points tries`() {
        val jours = (lire(FabriqueFit.jour()) as Lu.UnJour).jours
        assertEquals(listOf("2026-05-10", "2026-05-11"), jours.map { it.date })
        for (j in jours) {
            assertTrue(j.points.isNotEmpty())
            assertEquals(j.points.map { it.t }, j.points.map { it.t }.sorted())
            assertEquals("un point par minute au plus", j.points.size, j.points.map { it.t }.toSet().size)
            assertTrue(j.points.size <= 2_000)
            assertNotNull(Wire.decodeJour(Wire.encode(j)))
        }
        val (soir, nuit) = jours
        // Le cumul des pas : 16 relevés le soir (4 000 + 16 × 30), puis le compteur repart à minuit (8 relevés).
        assertEquals(4_480, soir.pas)
        assertEquals(240, nuit.pas)
        assertEquals(53, soir.repos)
        assertEquals(51, nuit.repos)
        assertEquals(112, soir.calories)
        val premier = soir.points.first()
        assertEquals(FabriqueFit.DEBUT_JOUR.toEpochMilli(), premier.t)
        assertEquals(60, premier.bpm)
        assertEquals(20, premier.stress)
        assertEquals(80, premier.energie)
        assertEquals(4_030, premier.pas)
        assertTrue(soir.points.any { it.spo2 == 96 })
        assertTrue(soir.points.any { it.respiration == 14.5 })
        // Les points d'un jour sont dans ce jour, à l'heure de Paris.
        for (p in nuit.points) {
            assertEquals("2026-05-11", Instant.ofEpochMilli(p.t).atZone(paris).toLocalDate().toString())
        }
    }

    // ---------- Les nuits ----------

    private fun sansChevauchement(phases: List<Phase>) {
        assertTrue(phases.isNotEmpty())
        for (p in phases) assertTrue("$p", p.debut < p.fin)
        for ((a, b) in phases.zipWithNext()) assertTrue("$a puis $b", a.fin <= b.debut)
    }

    @Test
    fun `la nuit rend les phases de la montre sans chevauchement`() {
        val nuit = (lire(FabriqueFit.nuit()) as Lu.UneNuit).nuit
        val coucher = FabriqueFit.COUCHER.toEpochMilli()
        assertEquals(coucher, nuit.debut)
        assertEquals(FabriqueFit.LEVER.toEpochMilli(), nuit.fin)
        assertEquals(78, nuit.score)
        assertEquals("n-${FabriqueFit.SERIE}-${FabriqueFit.COUCHER.epochSecond}", nuit.id)
        sansChevauchement(nuit.phases)
        val min = 60_000L
        assertEquals(
            listOf(
                Phase(coucher, coucher + 20 * min, TypePhase.Eveil),
                Phase(coucher + 20 * min, coucher + 90 * min, TypePhase.Leger),
                Phase(coucher + 90 * min, coucher + 150 * min, TypePhase.Profond),
                Phase(coucher + 150 * min, coucher + 200 * min, TypePhase.Paradoxal),
                // 200 à 210 : pas de mesure (rien) ; deux stades légers de suite ne font qu'une phase.
                Phase(coucher + 210 * min, coucher + 360 * min, TypePhase.Leger),
                Phase(coucher + 360 * min, coucher + 420 * min, TypePhase.Paradoxal),
                Phase(coucher + 420 * min, coucher + 480 * min, TypePhase.Eveil),
            ),
            nuit.phases,
        )
        assertNotNull(Wire.decodeNuit(Wire.encode(nuit)))
    }

    @Test
    fun `une nuit sans stades est estimee depuis les donnees brutes`() {
        val minutes = FabriqueFit.minutesNuitBrute()
        val nuit = (lire(FabriqueFit.nuitBrute(minutes)) as Lu.UneNuit).nuit
        val attendu = SleepStageEstimator.estimate(minutes)!!
        assertEquals(attendu.onset.toEpochMilli(), nuit.debut)
        assertEquals(attendu.end.toEpochMilli(), nuit.fin)
        sansChevauchement(nuit.phases)
        val sansInconnu = attendu.stages.filter { it.stage != EstimatedStage.UNKNOWN }
        assertEquals(sansInconnu.first().start.toEpochMilli(), nuit.phases.first().debut)
        assertTrue(nuit.phases.any { it.type == TypePhase.Profond || it.type == TypePhase.Leger })
        assertNull(nuit.score)
    }

    @Test
    fun `une nuit trop courte pour estimer est mise de cote comme autre`() {
        val lu = lire(FabriqueFit.nuitBrute(FabriqueFit.minutesNuitBrute(asleep = 20)))
        assertEquals(Lu.Autre(49), lu)
    }

    // ---------- Les fichiers abîmés ----------

    @Test
    fun `un fichier tronque de moitie est abime`() {
        val octets = FabriqueFit.course()
        assertTrue(lire(octets.copyOf(octets.size / 2)) is Lu.Abime)
    }

    @Test
    fun `un CRC faux est abime`() {
        val octets = FabriqueFit.salle()
        octets[octets.size - 1] = (octets[octets.size - 1].toInt() xor 0x5A).toByte()
        assertTrue(lire(octets) is Lu.Abime)
    }

    @Test
    fun `un en-tete faux est abime`() {
        val octets = FabriqueFit.salle()
        octets[8] = 'X'.code.toByte() // la signature « .FIT »
        assertTrue(lire(octets) is Lu.Abime)
        assertTrue(lire(byteArrayOf(5, 0, 0)) is Lu.Abime)
    }

    @Test
    fun `des octets quelconques ne levent jamais d exception`() {
        val r = kotlin.random.Random(11)
        val course = FabriqueFit.course()
        repeat(300) {
            val octets = if (it % 2 == 0) r.nextBytes(r.nextInt(0, 400)) else course.copyOf(r.nextInt(0, course.size))
            lire(octets) // ni exception ni plantage
        }
        assertTrue(lire(ByteArray(0)) is Lu.Abime)
    }

    @Test
    fun `l identifiant d un fichier abime ne contient aucune valeur`() {
        val raison = (lire(FabriqueFit.course().copyOf(500)) as Lu.Abime).raison
        assertTrue(raison, raison.isNotBlank())
        assertTrue(raison, raison.length < 200)
    }

    // ---------- Les petits fichiers publics (fitdecode, cités par les essais de Gadgetbridge) ----------

    @Test
    fun `Settings2 de fitdecode se lit comme dans Gadgetbridge`() {
        val octets = ressource("Settings2.fit")
        assertEquals(ressource("Settings2.txt").decodeToString().trim(), texte(FitFile.parseIncoming(octets)))
        assertEquals(Lu.Autre(2), lire(octets)) // un fichier de réglages
    }

    @Test
    fun `DeveloperData de fitdecode se lit sans exception`() {
        val octets = ressource("DeveloperData.fit")
        assertEquals(ressource("DeveloperData.txt").decodeToString().trim(), texte(FitFile.parseIncoming(octets)))
        // Une activité sans aucune date : impossible à ranger, mise de côté.
        assertTrue(lire(octets) is Lu.Abime)
    }

    /** Comme les essais de Gadgetbridge (GarminSupportTest). */
    private fun texte(fit: FitFile) = fit.toString().replace("}, Fit", "},\nFit").replace("}, RecordData{", "},\nRecordData{")

    @Test
    fun `une Error pendant la lecture rend un fichier abime, jamais un plantage`() {
        val lu = Lecteur.lire(FabriqueFit.salle(), null, java.time.ZoneOffset.UTC) { throw StackOverflowError() }
        assertTrue(lu is Lu.Abime)
        val lu2 = Lecteur.lire(FabriqueFit.salle(), null, java.time.ZoneOffset.UTC) { throw OutOfMemoryError() }
        assertTrue(lu2 is Lu.Abime)
    }
}
