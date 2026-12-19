package work.igor.telephone.montre

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Charge
import work.igor.commun.montre.EtatFileMontre
import work.igor.commun.montre.JourResume
import work.igor.commun.montre.JourSemaine
import work.igor.commun.montre.NuitResume
import work.igor.commun.montre.Passage
import work.igor.commun.montre.ValeurRecord
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.Meteo
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.Objectifs
import work.igor.commun.montre.Portion
import work.igor.commun.montre.Record
import work.igor.commun.montre.ReglagesMontre
import work.igor.commun.montre.ReglagesSite
import work.igor.commun.montre.ResumeMontre
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Tour
import work.igor.connect.contrat.TypePhase
import work.igor.telephone.coeur.PageCoeur
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * La montre dans l'application (croquis 84) : des données inventées, un lieu inventé (un point au hasard des Alpes,
 * aucune adresse), aucune valeur de personne réelle.
 */
object MaquetteMontre {
    val zone: ZoneId = ZoneId.of("Europe/Paris")
    /** Le samedi 5 décembre 2026, 15:40, heure de Paris. */
    val h: Long = ZonedDateTime.of(2026, 12, 5, 15, 40, 0, 0, zone).toInstant().toEpochMilli()
    private const val MIN = 60_000L
    val aujourdhui: LocalDate = LocalDate.of(2026, 12, 5)

    val appairee = EtatMontre(installee = true, liee = true, connectee = true, nom = "Instinct 2", batterie = 64,
        derniereSynchro = h - 12 * MIN, direct = true, file = EtatFileMontre(0, 0, h - 12 * MIN, null))
    val aPreparer = EtatMontre(installee = true, liee = true)
    val absente = EtatMontre()

    private fun debutJour(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    /** La journée : un point toutes les 3 minutes jusqu'à maintenant. */
    private val points: List<PointJour> = run {
        val d0 = debutJour(aujourdhui)
        (0 until ((h - d0) / (3 * MIN)).toInt()).map { i ->
            val t = d0 + i * 3 * MIN
            val heure = i * 3 / 60.0
            val eveille = heure >= 7.2
            val bpm = if (!eveille) 52 + (4 * sin(i / 7.0)).toInt() else 66 + (9 * sin(i / 5.0)).toInt() + if (heure in 10.0..11.0) 70 else 0
            PointJour(t, bpm = bpm, stress = if (eveille) (30 + 18 * sin(i / 11.0)).toInt() else 12,
                energie = (if (eveille) 92 - (heure - 7) * 4 else 40 + heure * 7).toInt().coerceIn(5, 100), spo2 = if (eveille) 97 else 95 + (2 * sin(i / 9.0)).toInt(), pas = if (eveille) 40 else 0)
        }
    }

    private fun jour(d: LocalDate, k: Int) = JourResume(
        date = d.toString(), repos = 51 + k % 4, pas = 5_200 + (k * 1_337) % 6_000, calories = 2_100 + (k * 97) % 500,
        bpmMin = 48 + k % 3, bpmMax = 120 + (k * 13) % 50, bpmMoy = 68, stressMoy = 25 + (k * 7) % 20,
        energieMin = 12, energieMax = 90, energieFin = 40 + (k * 11) % 50, spo2Moy = 96, spo2Min = 91, respirationMoy = 14.0,
    )

    private fun nuit(d: LocalDate, k: Int): NuitResume {
        val debut = debutJour(d) - (50 + k % 3 * 10) * MIN
        val sortes = listOf(TypePhase.Leger, TypePhase.Profond, TypePhase.Leger, TypePhase.Paradoxal, TypePhase.Eveil)
        val longueurs = listOf(22, 40, 18, 16, 3)
        val phases = mutableListOf<Phase>()
        var t = debut
        repeat(4) { cycle ->
            sortes.forEachIndexed { j, s ->
                val l = (longueurs[j] + if (s == TypePhase.Profond) -cycle * 8 else if (s == TypePhase.Paradoxal) cycle * 4 else 0).coerceAtLeast(3) * MIN
                phases += Phase(t, t + l, s); t += l
            }
        }
        // Les durées comme le site les compte (minutes par phase).
        val minutes = TypePhase.entries.associateWith { ty -> phases.filter { it.type == ty }.sumOf { ((it.fin - it.debut) / MIN).toInt() } }
        return NuitResume(Nuit("n-$k", debut, t, phases, score = 70 + (k * 7) % 25), minutes.filterKeys { it != TypePhase.Eveil }.values.sum(), minutes)
    }

    val resume: ResumeMontre = run {
        val jours = (29 downTo 0).map { k -> aujourdhui.minusDays(k.toLong()).let { jour(it, k) } }
            .let { it.dropLast(1) + it.last().copy(points = points, pas = 6_240) }
        val nuits = (29 downTo 0).map { k -> nuit(aujourdhui.minusDays(k.toLong()), k) }
        val semaine = jours.takeLast(7).zip(nuits.takeLast(7)) { j, n -> JourSemaine(j.date, j.pas, j.repos, n.dureeMin) }
        ResumeMontre(jours, nuits, Charge(j7 = 412, j28 = 1_310, ratio = 412 / (1_310 / 4.0)), Objectifs(pas = 8_000, kmSemaine = 25.0, pasFaits = 6_240, kmFaits = 16.8), semaine)
    }

    val direct: List<Pouls> = (0 until 60).map { Pouls(h - (60 - it) * 1_000L, 72 + (5 * sin(it / 6.0)).toInt(), 52) }

    /** Une boucle de course d'environ 10 km (un point par seconde), relief et pouls inventés. */
    private fun boucle(n: Int, gps: Boolean): Flux {
        val t = (0 until n).toList()
        val lat0 = 45.12; val lon0 = 5.77
        fun u(i: Int) = 2 * PI * i / n
        return Flux(
            t = t,
            lat = if (gps) t.map { lat0 + 0.012 * sin(u(it)) + 0.005 * sin(2 * u(it)) } else emptyList(),
            lon = if (gps) t.map { lon0 + 0.019 * (1 - cos(u(it))) + 0.004 * sin(3 * u(it)) - 0.003 * sin(u(it)) } else emptyList(),
            alt = t.map { 380 + 85 * sin(u(it)) + 12 * sin(7 * u(it)) },
            bpm = t.map { (128 + 22 * sin(u(it)) + 8 * sin(9 * u(it)) + if (it < 300) -(300 - it) / 6 else 0).toInt() },
            cadence = t.map { 166 + (4 * sin(it / 40.0)).toInt() },
            vitesse = t.map { 2.95 - 0.45 * cos(u(it)) + 0.12 * sin(13 * u(it)) },
        )
    }

    private val debutCourse = ZonedDateTime.of(2026, 12, 5, 9, 58, 0, 0, zone).toInstant().toEpochMilli()

    val course = Seance(
        id = "s-course-1", sport = "course", debut = debutCourse, dureeS = 3_420, distanceM = 10_412.0, dPlus = 214.0, dMoins = 209.0,
        calories = 712, poulsMoy = 141, poulsMax = 172, cadenceMoy = 166,
        tours = (0 until 10).map { Tour(debutCourse + it * 342_000L, 330 + (it * 17) % 30, 1_000.0) },
        flux = boucle(3_420, gps = true), fitId = "f-course-1",
    )

    val salle = Seance(id = "s-salle-1", sport = "salle", debut = h - 2 * 24 * 60 * MIN, dureeS = 2_700, calories = 310, poulsMoy = 112, poulsMax = 151,
        flux = boucle(2_700, gps = false).copy(cadence = emptyList(), vitesse = emptyList(), alt = emptyList()))

    private val resumeCourse = SeanceResume("s-course-1", "course", debutCourse, 3_420, 10_412.0, 214.0, 209.0, 712, 141, 172, 166,
        "f-course-1", gps = true, allureMoyS = 328, meilleurs = mapOf(1000 to 301, 5000 to 1_612, 10000 to 3_288),
        zonesS = listOf(420, 1_260, 1_080, 540, 120), zonesMax = 188, meteo = Meteo(6.0, "nuageux", 12.0, 0.0))
    val detail = SeanceDetail(course, resumeCourse, listOf(
        Portion("p-1", 1_200.0, null, null, listOf(Passage("s-course-1", 412), Passage("s-course-0", 398), Passage("s-course-9", 430)), Passage("s-course-0", 398)),
        Portion("p-2", 2_800.0, null, null, listOf(Passage("s-course-1", 905), Passage("s-course-0", 951)), Passage("s-course-1", 905)),
    ))
    val detailSalle = SeanceDetail(salle, SeanceResume("s-salle-1", "salle", salle.debut, 2_700, calories = 310, poulsMoy = 112, poulsMax = 151, gps = false))

    private fun apercu(n: Int, k: Int) = (0 until n).map { i ->
        val u = 2 * PI * i / n
        PointGeo(45.12 + 0.01 * sin(u) * (1 + k * 0.1), 5.77 + 0.018 * (1 - cos(u)) + 0.002 * cos((3 + k) * u))
    }

    val liste = ListeSeances(
        listOf(
            SeanceResume("s-course-1", "course", debutCourse, 3_420, 10_412.0, 214.0, poulsMoy = 141, gps = true, allureMoyS = 328, apercu = apercu(60, 0)),
            SeanceResume("s-velo-1", "velo", h - (24 * 60 + 300) * MIN, 5_400, 38_200.0, 420.0, poulsMoy = 128, apercu = apercu(60, 2)),
            SeanceResume("s-salle-1", "salle", h - 2 * 24 * 60 * MIN, 2_700, poulsMoy = 112, gps = false),
            SeanceResume("s-rando-1", "randonnee", h - 5 * 24 * 60 * MIN, 14_400, 15_800.0, 980.0, poulsMoy = 104, apercu = apercu(60, 4)),
            SeanceResume("s-course-0", "course", h - 8 * 24 * 60 * MIN, 2_520, 7_050.0, 88.0, poulsMoy = 138, apercu = apercu(60, 1)),
        ),
        listOf(
            Record("course", distanceM = ValeurRecord(21_100.0, "s-course-5"), temps = mapOf(5000 to ValeurRecord(1_490.0, "s-course-2"), 10000 to ValeurRecord(3_172.0, "s-course-3"))),
            Record("velo", distanceM = ValeurRecord(38_200.0, "s-velo-1"), dPlus = ValeurRecord(1_120.0, "s-velo-0")),
        ),
    )

    val site = ReglagesSite(zonesMax = 188, objectifPas = 8_000, objectifKmSemaine = 25.0)
}

private val FOLD_OPEN = DeviceConfig.PIXEL_5.copy(screenWidth = 2208, screenHeight = 1840, xdpi = 420, ydpi = 420, density = Density.create(420))

/** La page seule (dans l'application : un onglet du tableau, ou la page Montre des options). */
@Composable
internal fun Cadre(contenu: @Composable () -> Unit) {
    PageCoeur {
        Box(Modifier.weight(1f).fillMaxWidth()) { contenu() }
    }
}

class MontreShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val m = MaquetteMontre
    private val sante = DonneesSante(m.appairee, m.resume, zonesMax = 188, direct = m.direct)

    @Test fun santeAujourdhui() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Aujourdhui, {}, {}, m.h, m.zone) } }
    @Test fun santeSansSite() = paparazzi.snapshot {
        Cadre { SanteVue(sante.copy(probleme = "Pas de réseau. Voici ce qui est gardé sur le téléphone.", direct = emptyList()), OngletSante.Aujourdhui, {}, {}, m.h, m.zone) }
    }
    @Test fun santeVide() = paparazzi.snapshot { Cadre { SanteVue(DonneesSante(m.aPreparer), OngletSante.Aujourdhui, {}, {}, m.h, m.zone) } }
    @Test fun coeurDirect() = paparazzi.snapshot { Cadre { CoeurVue(sante) {} } }
    @Test fun sommeil() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Sommeil, {}, {}, m.h, m.zone) } }
    @Test fun semaine() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Semaine, {}, {}, m.h, m.zone) } }
    @Test fun sport() = paparazzi.snapshot { Cadre { SportVue(DonneesSport(m.appairee, m.liste), m.h, m.zone) {} } }
    @Test fun seance() = paparazzi.snapshot { Cadre { SeanceVue(m.detail, ModeCouleur.Effort, {}, 188, m.h, m.zone, {}, {}) } }
    @Test fun seanceAllure() = paparazzi.snapshot { Cadre { SeanceVue(m.detail, ModeCouleur.Allure, {}, 188, m.h, m.zone, {}, {}) } }
    @Test fun seanceSansGps() = paparazzi.snapshot { Cadre { SeanceVue(m.detailSalle, ModeCouleur.Effort, {}, 188, m.h, m.zone, {}, {}) } }
    @Test fun courbes() = paparazzi.snapshot { Cadre { CourbesVue(m.detail, 188, {}, curseurDepart = 0.42f) } }
    @Test fun reglagesAppairee() = paparazzi.snapshot { Cadre { MontreReglagesVue(m.appairee, ReglagesMontre(), m.site, m.h, m.zone, ActionsMontre()) } }
    @Test fun reglagesAPreparer() = paparazzi.snapshot { Cadre { MontreReglagesVue(m.aPreparer, ReglagesMontre(), null, m.h, m.zone, ActionsMontre()) } }
    // Les onglets Santé et Sport dans le tableau, en deuxième et troisième place, glissables comme les autres.
    @Test fun ongletSanteDansLeTableau() = paparazzi.snapshot {
        val b = work.igor.telephone.Maquette.board.let { it.copy(views = it.views.filter { v -> v.path in setOf("pieces", "commandes", "musique", "securite") }) }
        val pages = listOf(
            work.igor.telephone.ExtraPage(work.igor.telephone.ONGLET_SANTE, "Santé") { SanteVue(sante, OngletSante.Aujourdhui, {}, {}, m.h, m.zone) },
            work.igor.telephone.ExtraPage(work.igor.telephone.ONGLET_SPORT, "Sport") { SportVue(DonneesSport(m.appairee, m.liste), m.h, m.zone) {} },
        )
        work.igor.telephone.BoardView(b, work.igor.telephone.ONGLET_SANTE, {}, work.igor.telephone.Maquette.env, work.igor.commun.Freshness.Live,
            bottomBar = { work.igor.telephone.AskBar({}) }, extraPages = pages)
    }
    @Test fun reglagesSansConnect() = paparazzi.snapshot { Cadre { MontreReglagesVue(m.absente, ReglagesMontre(), null, m.h, m.zone, ActionsMontre()) } }
}

class MontreFoldShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(FOLD_OPEN))
    private val m = MaquetteMontre
    private val sante = DonneesSante(m.appairee, m.resume, zonesMax = 188, direct = m.direct)

    @Test fun santeAujourdhui() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Aujourdhui, {}, {}, m.h, m.zone) } }
    @Test fun seance() = paparazzi.snapshot { Cadre { SeanceVue(m.detail, ModeCouleur.Effort, {}, 188, m.h, m.zone, {}, {}) } }
    @Test fun courbes() = paparazzi.snapshot { Cadre { CourbesVue(m.detail, 188, {}, curseurDepart = 0.42f) } }
}

/** Les pages longues en entier (un écran très haut), pour relire ce qui est sous le pli. */
class MontreLonguesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 5600)))
    private val m = MaquetteMontre

    @Test fun reglagesEntier() = paparazzi.snapshot {
        Cadre {
            MontreReglagesVue(m.appairee.copy(file = EtatFileMontre(2, 1, m.h - 12 * 60_000L, work.igor.commun.montre.ArretMontre.entries.first())),
                ReglagesMontre(), m.site, m.h, m.zone, ActionsMontre(onEffacerTout = {}))
        }
    }
    @Test fun seanceEntiere() = paparazzi.snapshot { Cadre { SeanceVue(m.detail, ModeCouleur.Pente, {}, 188, m.h, m.zone, {}, {}, onEffacer = {}) } }
}
