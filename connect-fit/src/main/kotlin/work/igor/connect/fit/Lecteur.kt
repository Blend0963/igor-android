/*  Igor Connect : la lecture des fichiers FIT de la montre, sans base de données.
    Réécriture de FitImporter de Gadgetbridge (commit 87c7c32,
    app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/garmin/fit/FitImporter.java) : mêmes règles
    de lecture (pas du suivi, stades et estimation du sommeil), mais le résultat est un objet du contrat d'Igor Connect.

    Ce fichier est sous licence GNU Affero General Public License, version 3 ou ultérieure (voir connect-fit/LICENSE). */
package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RawSleepStream
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.Event
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.EventType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.SleepLevel
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.exception.FitParseException
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileId
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLap
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitMonitoring
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitMonitoringHrData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRecord
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRespirationRate
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSession
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepAssessment
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepDataInfo
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepDataRaw
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepLevel
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSpo2Data
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitStressLevel
import nodomain.freeyourgadget.gadgetbridge.util.sleep.EstimatedStage
import nodomain.freeyourgadget.gadgetbridge.util.sleep.SleepStageEstimator
import work.igor.connect.contrat.Activites
import work.igor.connect.contrat.Detection
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Jour
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.Tour
import work.igor.connect.contrat.TypePhase
import work.igor.connect.contrat.Wire
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Ce que le Lecteur a tiré d'un fichier FIT. */
sealed interface Lu {
    /** Un fichier d'activité (FIT « ACTIVITY »). */
    data class UneSeance(val seance: Seance) : Lu

    /** Un fichier de suivi (FIT « MONITOR ») : un Jour par date locale qu'il touche (souvent un, deux autour de minuit). */
    data class UnJour(val jours: List<Jour>) : Lu

    /** Un fichier de sommeil (FIT « SLEEP »). */
    data class UneNuit(val nuit: Nuit) : Lu

    /** Un fichier lisible mais dont Igor ne fait rien (réglages, métriques…), ou un sommeil sans nuit. [type] : le type FIT. */
    data class Autre(val type: Int) : Lu

    /** Un fichier illisible (tronqué, CRC faux, en-tête faux) ou impossible à ranger. [raison] ne contient aucune mesure. */
    data class Abime(val raison: String) : Lu
}

/** Lit un fichier FIT de la montre et le traduit en données du contrat. Ne lève jamais d'exception. */
object Lecteur {
    private const val TYPE_ACTIVITE = 4
    private const val TYPE_SUIVI = 32
    private const val TYPE_SOMMEIL = 49

    /**
     * [numeroSerie] : celui de la montre appairée (il fait l'identifiant des séances), sinon celui du fichier.
     * [zone] : le fuseau pour les dates locales des jours de suivi.
     */
    @JvmStatic
    @JvmOverloads
    fun lire(octets: ByteArray, numeroSerie: Long?, zone: ZoneId = ZoneId.systemDefault()): Lu =
        lire(octets, numeroSerie, zone) { FitFile.parseIncoming(it) }

    /**
     * [analyser] : la lecture du FIT (remplaçable dans les essais). Toute erreur, même une `Error` (pile trop profonde,
     * mémoire épuisée sur un fichier hostile), rend un fichier abîmé : jamais un plantage qui reviendrait à chaque
     * démarrage sur le même fichier.
     */
    internal fun lire(octets: ByteArray, numeroSerie: Long?, zone: ZoneId, analyser: (ByteArray) -> FitFile): Lu {
        val fit = try {
            analyser(octets)
        } catch (e: FitParseException) {
            return Lu.Abime("fichier FIT illisible : ${e.message}")
        } catch (e: Throwable) {
            return Lu.Abime("fichier FIT illisible (${e.javaClass.simpleName})")
        }
        return try {
            traduire(fit.records, numeroSerie, zone)
        } catch (e: Throwable) {
            Lu.Abime("fichier FIT incompris (${e.javaClass.simpleName})")
        }
    }

    // Attention : RecordData a aussi un champ public computedTimestamp ; en Kotlin, « r.computedTimestamp » lit ce champ
    // et saute la règle propre à certains messages (le stress est daté par stress_level_time). D'où getComputedTimestamp().
    private fun traduire(records: List<RecordData>, numeroSerie: Long?, zone: ZoneId): Lu {
        val id = records.firstNotNullOfOrNull { it as? FitFileId } ?: return Lu.Abime("fichier FIT sans identifiant")
        val type = id.type?.subType ?: (id.getRawFieldByNumber(0) as? Number)?.toInt()
            ?: return Lu.Abime("fichier FIT sans type")
        val serie = numeroSerie ?: id.serialNumber ?: 0L
        return when (type) {
            TYPE_ACTIVITE -> seance(records, id, serie)
            TYPE_SUIVI -> Lu.UnJour(jours(records, zone))
            TYPE_SOMMEIL -> nuit(records, serie) ?: Lu.Autre(type)
            else -> Lu.Autre(type)
        }
    }

    // ---------- Les séances ----------

    /**
     * Le sport de la montre (sport et sous-sport FIT) en mot du contrat : celui du type du catalogue partagé
     * ([Activites]) ; [profil] (le nom du profil de la montre) ne sert qu'à départager.
     */
    @JvmStatic
    @JvmOverloads
    fun sport(sport: Int?, sousSport: Int?, profil: String? = null): String = Activites.sportDe(Activites.deFit(sport, sousSport, profil))

    private val SPORTS_A_PIED = setOf("course", "trail", "marche", "randonnee")

    /** Une mesure par seconde : les enregistrements d'une même seconde sont fusionnés. */
    private class Point(val t: Long) {
        var lat: Double? = null
        var lon: Double? = null
        var alt: Double? = null
        var bpm: Int? = null
        var cadence: Double? = null
        var distance: Double? = null
        var vitesse: Double? = null
        var temp: Double? = null
    }

    private fun seance(records: List<RecordData>, id: FitFileId, serie: Long): Lu {
        // Plusieurs sessions dans un fichier (« Naviguer » puis une course, un multisport) : la plus longue donne le sport,
        // les totaux sont ceux de toutes. Avant, seule la première comptait : une course lancée après « Naviguer »
        // devenait une « Activité » de quelques secondes.
        val sessions = records.filterIsInstance<FitSession>()
        val session = sessions.maxByOrNull { it.totalElapsedTime ?: 0.0 }
        val points = sortedMapOf<Long, Point>()
        for (r in records) {
            if (r !is FitRecord) continue
            val t = r.getComputedTimestamp() ?: continue
            val p = points.getOrPut(t) { Point(t) }
            val lat = r.positionLat
            val lon = r.positionLong
            if (lat != null && lon != null) {
                p.lat = lat; p.lon = lon
            }
            (r.enhancedAltitude ?: r.altitude?.toDouble())?.let { p.alt = it }
            r.heartRate?.takeIf { Pouls.valide(it) }?.let { p.bpm = it }
            r.cadence?.let { p.cadence = it + (r.fractionalCadence ?: 0f).toDouble() }
            r.distance?.let { p.distance = it }
            (r.enhancedSpeed ?: r.speed?.toDouble())?.let { p.vitesse = it }
            r.temperature?.let { p.temp = it.toDouble() }
        }
        val debutS = sessions.mapNotNull { it.startTime }.minOrNull() ?: points.keys.firstOrNull() ?: id.timeCreated
            ?: return Lu.Abime("séance sans date")
        val creeS = id.timeCreated ?: debutS
        val nomProfil = Wire.nomProfil(session?.sportProfileName)
        val activite = Activites.deFit(session?.sport, session?.subSport, nomProfil)
        val mot = Activites.sportDe(activite)
        val parJambe = if (mot in SPORTS_A_PIED) 2.0 else 1.0

        val tous = reduire(points.values.toList())
        val flux = Flux(
            t = tous.map { (it.t - debutS).toInt() },
            lat = colonne(tous) { it.lat },
            lon = colonne(tous) { it.lon },
            alt = colonne(tous) { it.alt },
            bpm = colonne(tous) { it.bpm },
            cadence = colonne(tous) { p -> p.cadence?.let { (it * parJambe).roundToInt() } },
            vitesse = colonne(tous) { it.vitesse },
            temp = colonne(tous) { it.temp },
        )

        val derniere = points.keys.lastOrNull()
        val duree = when {
            sessions.size > 1 -> sessions.mapNotNull { x -> x.startTime?.let { it + (x.totalElapsedTime ?: 0.0) } }.maxOrNull()
                ?.let { (it - debutS).roundToInt() }
            else -> session?.totalElapsedTime?.roundToInt()
        } ?: derniere?.let { (it - debutS).toInt() } ?: 0
        val altitudes = points.values.mapNotNull { it.alt }
        val bpms = points.values.mapNotNull { it.bpm }
        val cadences = points.values.mapNotNull { it.cadence }.filter { it > 0 }
        val cadenceSession = session?.avgCadence?.let { it + (session.avgFractionalCadence ?: 0f) }
        fun somme(v: (FitSession) -> Double?): Double? = sessions.mapNotNull(v).takeIf { it.isNotEmpty() }?.sum()
        // Le pouls moyen de toutes les sessions, chacune selon sa durée.
        val poulsSessions = sessions.mapNotNull { x -> x.avgHeartRate?.takeIf { Pouls.valide(it) }?.let { it to (x.totalElapsedTime ?: 0.0) } }
        val poulsMoySessions = if (poulsSessions.size > 1 && poulsSessions.sumOf { it.second } > 0)
            (poulsSessions.sumOf { it.first * it.second } / poulsSessions.sumOf { it.second }).roundToInt()
        else poulsSessions.firstOrNull()?.first

        val tours = records.filterIsInstance<FitLap>().mapNotNull { lap ->
            val debut = lap.startTime ?: return@mapNotNull null
            Tour(debut * 1000, lap.totalElapsedTime?.roundToInt() ?: 0, lap.totalDistance)
        }.sortedBy { it.debut }

        val seance = Seance(
            id = "s-$serie-$creeS",
            sport = mot,
            debut = debutS * 1000,
            dureeS = duree,
            distanceM = somme { it.totalDistance } ?: points.values.mapNotNull { it.distance }.maxOrNull() ?: distanceDesPositions(points.values),
            dPlus = somme { it.totalAscent?.toDouble() } ?: denivele(altitudes, monte = true),
            dMoins = somme { it.totalDescent?.toDouble() } ?: denivele(altitudes, monte = false),
            calories = somme { it.totalCalories?.toDouble() }?.roundToInt(),
            poulsMoy = poulsMoySessions ?: bpms.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            poulsMax = sessions.mapNotNull { it.maxHeartRate?.takeIf { b -> Pouls.valide(b) } }.maxOrNull() ?: bpms.maxOrNull(),
            cadenceMoy = (cadenceSession?.toDouble() ?: cadences.takeIf { it.isNotEmpty() }?.average())
                ?.let { (it * parJambe).roundToInt() },
            tours = tours,
            flux = flux,
            fitId = "f-$serie-$creeS",
            activite = activite,
            sportFit = session?.sport?.takeIf { it in 0..255 },
            sousSportFit = session?.subSport?.takeIf { it in 0..255 },
            nomProfil = nomProfil,
        )
        return Lu.UneSeance(seance)
    }

    /** Une colonne du flux, vide si la mesure n'existe nulle part. */
    private fun <T> colonne(points: List<Point>, mesure: (Point) -> T?): List<T?> {
        val valeurs = points.map(mesure)
        return if (valeurs.all { it == null }) emptyList() else valeurs
    }

    /** Au-delà de la borne du contrat, un point sur k (le premier et le dernier gardés). */
    private fun reduire(points: List<Point>): List<Point> {
        if (points.size <= Flux.MAX_POINTS) return points
        val pas = ceil(points.size / (Flux.MAX_POINTS - 1).toDouble()).toInt()
        val garde = points.filterIndexed { i, _ -> i % pas == 0 }.toMutableList()
        if (garde.last() !== points.last()) garde += points.last()
        return garde
    }

    private fun distanceDesPositions(points: Collection<Point>): Double? {
        val positions = points.filter { it.lat != null && it.lon != null }
        if (positions.size < 2) return null
        return positions.zipWithNext { a, b -> haversine(a.lat!!, a.lon!!, b.lat!!, b.lon!!) }.sum()
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val p1 = lat1 * PI / 180
        val p2 = lat2 * PI / 180
        val dp = p2 - p1
        val dl = (lon2 - lon1) * PI / 180
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    private fun denivele(altitudes: List<Double>, monte: Boolean): Double? {
        if (altitudes.size < 2) return null
        return altitudes.zipWithNext { a, b -> b - a }.filter { if (monte) it > 0 else it < 0 }.sumOf { kotlin.math.abs(it) }
    }

    // ---------- Les jours de suivi ----------

    private class PointBrut(val t: Long) {
        var bpm: Int? = null
        var stress: Int? = null
        var energie: Int? = null
        var spo2: Int? = null
        var respiration: Double? = null
        var pas: Int? = null
    }

    private fun jours(records: List<RecordData>, zone: ZoneId): List<Jour> {
        // Les relevés du suivi se suivent dans le fichier : leurs heures courtes (timestamp_16) se lisent dans cet ordre.
        val suivis = mutableListOf<Pair<Long, FitMonitoring>>()
        var dernier: Long? = null
        for (r in records) {
            if (r !is FitMonitoring) continue
            val t = if (r.timestamp16 != null && dernier != null) r.computeTimestamp(dernier) else r.getComputedTimestamp() ?: dernier
            if (t == null) continue
            suivis += t to r
            dernier = t
        }

        val parMinute = sortedMapOf<Long, PointBrut>()
        fun point(tS: Long) = parMinute.getOrPut(tS / 60 * 60_000) { PointBrut(tS / 60 * 60_000) }
        val repos = mutableMapOf<LocalDate, Int>()
        val pasDuJour = mutableMapOf<LocalDate, Int>()
        val caloriesDuJour = mutableMapOf<LocalDate, Int>()

        // Comme Gadgetbridge : la montre donne des cumuls par type d'activité ; le total est leur somme. Ils repartent
        // de zéro chaque jour (local).
        val cyclesParType = mutableMapOf<Int, Double>()
        val caloriesParType = mutableMapOf<Int, Int>()
        var jourCourant: LocalDate? = null
        for ((t, m) in suivis.sortedBy { it.first }) {
            val date = Instant.ofEpochSecond(t).atZone(zone).toLocalDate()
            if (date != jourCourant) {
                cyclesParType.clear(); caloriesParType.clear(); jourCourant = date
            }
            val activite = m.computedActivityType.orElse(-1)
            m.heartRate?.takeIf { Pouls.valide(it) }?.let { point(t).bpm = it }
            m.cycles?.let {
                cyclesParType[activite] = it
                val pas = (cyclesParType.values.sum() * 2).roundToInt()
                point(t).pas = pas
                pasDuJour[date] = maxOf(pasDuJour[date] ?: 0, pas)
            }
            m.activeCalories?.let {
                caloriesParType[activite] = it
                caloriesDuJour[date] = maxOf(caloriesDuJour[date] ?: 0, caloriesParType.values.sum())
            }
        }
        // Les activités détectées seules par la montre (Move IQ) : un événement « auto_activity_detect » par activité,
        // avec son début, son type (activity_type FIT) et sa durée en minutes. Une même détection relue (deux fichiers)
        // ne compte qu'une fois ; trop courte, elle n'est pas gardée.
        val detections = mutableMapOf<Pair<Long, String>, Int>()
        for (r in records) {
            if (r !is FitEvent || r.event != Event.AUTO_ACTIVITY_DETECT) continue
            val type = Activites.deDetection(r.activityType) ?: continue
            val debut = r.startTimestamp ?: continue
            // La durée (minutes) : le champ « data », que l'Instinct 2 écrit en 16 bits (lu alors dans data16).
            val minutes = r.data ?: r.data16?.toLong() ?: continue
            if (minutes <= 0 || minutes > Detection.DUREE_MAX_S / 60) continue
            val dureeS = (minutes * 60).toInt()
            if (dureeS < Detection.DUREE_MIN_S) continue
            val cle = debut to type
            detections[cle] = maxOf(detections[cle] ?: 0, dureeS)
        }
        val detectionsParJour = detections.entries
            .map { (k, d) -> Detection(k.first * 1000, d, k.second) }
            .sortedBy { it.debut }
            .groupBy { Instant.ofEpochMilli(it.debut).atZone(zone).toLocalDate() }
        for (r in records) {
            val t = r.getComputedTimestamp() ?: continue
            when (r) {
                is FitStressLevel -> {
                    r.stressLevelValue?.takeIf { it >= 0 }?.let { point(t).stress = it }
                    r.bodyEnergy?.let { point(t).energie = it }
                }
                is FitSpo2Data -> r.readingSpo2?.takeIf { it > 0 }?.let { point(t).spo2 = it }
                is FitRespirationRate -> r.respirationRate?.takeIf { it > 0 }?.let { point(t).respiration = it.toDouble() }
                is FitMonitoringHrData -> {
                    // Comme Gadgetbridge : la valeur du jour d'abord, c'est celle que la montre affiche.
                    val valeur = r.currentDayRestingHeartRate ?: r.restingHeartRate
                    if (valeur != null && Pouls.valide(valeur)) repos[Instant.ofEpochSecond(t).atZone(zone).toLocalDate()] = valeur
                }
                else -> Unit
            }
        }

        val parJour = parMinute.values.groupBy { Instant.ofEpochMilli(it.t).atZone(zone).toLocalDate() }
        val dates = (parJour.keys + repos.keys + detectionsParJour.keys).toSortedSet()
        return dates.map { date ->
            Jour(
                date = date.toString(),
                points = (parJour[date] ?: emptyList()).take(Jour.MAX_POINTS).map {
                    PointJour(it.t, it.bpm, it.stress, it.energie, it.spo2, it.respiration, it.pas)
                },
                repos = repos[date],
                pas = pasDuJour[date],
                calories = caloriesDuJour[date],
                detections = (detectionsParJour[date] ?: emptyList()).take(Jour.MAX_DETECTIONS),
            )
        }
    }

    // ---------- Les nuits ----------

    private fun nuit(records: List<RecordData>, serie: Long): Lu? {
        val stades = mutableListOf<Pair<Long, SleepLevel>>()
        var debutEvt: Long? = null
        var finEvt: Long? = null
        var score: Int? = null
        // Le flux brut d'une montre qui ne classe pas le sommeil (#4048 de Gadgetbridge), lu dans l'ordre du fichier.
        val brut = RawSleepStream()
        for (r in records) {
            val t = r.getComputedTimestamp()
            when (r) {
                is FitSleepDataInfo -> brut.onInfo(t, r.sampleLength)
                is FitSleepDataRaw -> brut.onRaw(r.heartRate, r.movement)
                is FitSleepLevel -> {
                    val niveau = r.sleepLevel ?: continue
                    if (t != null) stades += t to niveau
                    brut.onLevel(t, niveau.num)
                }
                is FitEvent -> if (r.event == Event.DETECT_SLEEP && t != null) {
                    when (r.eventType) {
                        EventType.START -> if (debutEvt == null) debutEvt = t
                        EventType.STOP -> finEvt = t
                        else -> Unit
                    }
                }
                is FitSleepAssessment -> r.overallSleepScore?.let { score = it }
                else -> Unit
            }
        }

        // Comme Gadgetbridge : seulement éveillé ou sans mesure, ce ne sont pas de vrais stades.
        val vraisStades = stades.any { it.second != SleepLevel.AWAKE && it.second != SleepLevel.UNMEASURABLE }
        if (vraisStades) {
            stades.sortBy { it.first }
            val debutS = debutEvt ?: (stades.first().first - 60)
            val finS = finEvt ?: stades.last().first
            // Chaque stade porte l'heure de la fin de la période qu'il couvre.
            val phases = mutableListOf<Phase>()
            var avant = debutS
            for ((t, niveau) in stades) {
                val de = maxOf(avant, debutS)
                val a = minOf(t, finS)
                val type = typePhase(niveau)
                if (type != null && a > de) ajouter(phases, Phase(de * 1000, a * 1000, type))
                avant = maxOf(avant, t)
            }
            if (phases.isEmpty()) return null
            return Lu.UneNuit(Nuit("n-$serie-$debutS", debutS * 1000, finS * 1000, phases, score))
        }

        if (brut.rawCount == 0) return null
        val estimee = SleepStageEstimator.estimate(brut.minutes()) ?: return null
        val phases = mutableListOf<Phase>()
        for (s in estimee.stages) {
            val type = when (s.stage) {
                EstimatedStage.AWAKE -> TypePhase.Eveil
                EstimatedStage.LIGHT -> TypePhase.Leger
                EstimatedStage.DEEP -> TypePhase.Profond
                EstimatedStage.REM -> TypePhase.Paradoxal
                EstimatedStage.UNKNOWN -> null
            } ?: continue
            if (s.end > s.start) ajouter(phases, Phase(s.start.toEpochMilli(), s.end.toEpochMilli(), type))
        }
        if (phases.isEmpty()) return null
        val debutS = estimee.onset.epochSecond
        return Lu.UneNuit(Nuit("n-$serie-$debutS", estimee.onset.toEpochMilli(), estimee.end.toEpochMilli(), phases, score))
    }

    private fun typePhase(niveau: SleepLevel): TypePhase? = when (niveau) {
        SleepLevel.AWAKE -> TypePhase.Eveil
        SleepLevel.LIGHT -> TypePhase.Leger
        SleepLevel.DEEP -> TypePhase.Profond
        SleepLevel.REM -> TypePhase.Paradoxal
        SleepLevel.UNMEASURABLE -> null
    }

    /** Ajoute une phase, fusionnée avec la précédente si elles se touchent et sont du même type. */
    private fun ajouter(phases: MutableList<Phase>, p: Phase) {
        val derniere = phases.lastOrNull()
        if (derniere != null && derniere.type == p.type && derniere.fin == p.debut) {
            phases[phases.size - 1] = derniere.copy(fin = p.fin)
        } else {
            phases += p
        }
    }
}
