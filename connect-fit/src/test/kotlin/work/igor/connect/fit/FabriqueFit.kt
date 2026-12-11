/*  Igor Connect : fabrique de fichiers FIT pour les essais, avec l'encodeur repris de Gadgetbridge (FitFile).
    Les aides de la nuit brute (nightHeartRate, night, halfOf, rawRow) sont reprises de
    app/src/test/java/nodomain/freeyourgadget/gadgetbridge/devices/garmin/GarminRawSleepFitImportTest.kt
    (Gadgetbridge, commit 87c7c32, Copyright (C) 2026 Manuel Marcatili), modifiées pour Igor Connect.

    Ce fichier est sous licence GNU Affero General Public License, version 3 ou ultérieure (voir connect-fit/LICENSE).
    Toutes les valeurs sont inventées. */
package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.Event
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.EventType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.SleepLevel
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.AbstractFitSleepDataRaw
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileId
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLap
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.AbstractFitMonitoring
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitMonitoringHrData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRecord
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRespirationRate
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSession
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepAssessment
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepDataInfo
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSleepLevel
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSpo2Data
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.AbstractFitStressLevel
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.NativeFITMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitRecordDataBuilder
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.HrvStatus
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.Sport
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitBattery
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitHrvStatusSummary
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitHrvValue
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLength
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitMaxMetData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitMetricRecovery
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitPhysiologicalMetrics
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitSolarCharge
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitTrainingLoad
import nodomain.freeyourgadget.gadgetbridge.util.sleep.SleepMinute
import nodomain.freeyourgadget.gadgetbridge.util.sleep.SleepMinuteKind
import java.time.Instant
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Des fichiers FIT comme la montre les écrit, fabriqués en mémoire. */
object FabriqueFit {
    /** Un numéro de série inventé. */
    const val SERIE = 3_900_000_001L

    // ---------- La course : 30 min, une mesure par seconde, positions, altitude, pouls, cadence, 3 tours ----------

    val DEBUT_COURSE: Instant = Instant.parse("2026-05-10T07:00:00Z")
    const val DUREE_COURSE = 1_800
    const val LAT0 = 44.5
    const val LON0 = 4.25

    /** 3 m/s vers le nord-est. */
    fun lat(i: Int): Double = LAT0 + i * 0.000_02
    fun lon(i: Int): Double = LON0 + i * 0.000_015
    fun alt(i: Int): Double = 300.0 + 20.0 * sin(i * 2 * PI / DUREE_COURSE)

    /** Le pouls monte doucement, avec une pointe à 187 à la quinzième minute. */
    fun bpm(i: Int): Int = if (i == 900) 187 else 120 + i / 40

    /** La cadence de la montre (par jambe, tours par minute). */
    fun cadence(i: Int): Int = 84 + i % 3

    val POULS_MAX_COURSE: Int = (0 until DUREE_COURSE).maxOf(::bpm)

    fun course(): ByteArray {
        val debut = DEBUT_COURSE.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.ACTIVITY, debut)
        r += FitEvent.Builder().setTimestamp(debut).setEvent(Event.TIMER).setEventType(EventType.START).build(1)
        for (i in 0 until DUREE_COURSE) {
            r += FitRecord.Builder()
                .setTimestamp(debut + i)
                .setPositionLat(lat(i))
                .setPositionLong(lon(i))
                .setEnhancedAltitude(alt(i))
                .setHeartRate(bpm(i))
                .setCadence(cadence(i))
                .setDistance(i * 3.0)
                .setEnhancedSpeed(3.0)
                .setTemperature(17)
                .build(2)
        }
        for (tour in 0 until 3) {
            r += FitLap.Builder()
                .setTimestamp(debut + (tour + 1) * 600L)
                .setStartTime(debut + tour * 600L)
                .setTotalElapsedTime(600.0)
                .setTotalTimerTime(600.0)
                .setTotalDistance(1_800.0)
                .build(3)
        }
        r += FitSession.Builder()
            .setTimestamp(debut + DUREE_COURSE)
            .setStartTime(debut)
            .setSport(1)
            .setSubSport(0)
            .setTotalElapsedTime(DUREE_COURSE.toDouble())
            .setTotalTimerTime(DUREE_COURSE.toDouble())
            .setTotalDistance(5_400.0)
            .setTotalAscent(21)
            .setTotalDescent(19)
            .setTotalCalories(410)
            .setAvgHeartRate(141)
            .setMaxHeartRate(POULS_MAX_COURSE)
            .setAvgCadence(85)
            .setNumLaps(3)
            .build(4)
        return FitFile(r).outgoingMessage
    }

    // ---------- Une séance en salle : ni position ni distance, résumé minimal ----------

    val DEBUT_SALLE: Instant = Instant.parse("2026-05-12T17:30:00Z")
    const val DUREE_SALLE = 1_200

    fun bpmSalle(i: Int): Int = 95 + (i * 7) % 50

    fun salle(): ByteArray {
        val debut = DEBUT_SALLE.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.ACTIVITY, debut)
        for (i in 0 until DUREE_SALLE step 2) {
            r += FitRecord.Builder().setTimestamp(debut + i).setHeartRate(bpmSalle(i)).build(1)
        }
        r += FitSession.Builder()
            .setTimestamp(debut + DUREE_SALLE)
            .setStartTime(debut)
            .setSport(10) // entraînement
            .setSubSport(20) // musculation
            .setTotalElapsedTime(DUREE_SALLE.toDouble())
            .setTotalCalories(180)
            .build(2)
        return FitFile(r).outgoingMessage
    }

    // ---------- Une séance d'un autre profil (tactique, jeux, aperçu santé…) : une session, quelques points ----------

    val DEBUT_PROFIL: Instant = Instant.parse("2026-05-14T09:00:00Z")

    fun profil(sport: Int, sousSport: Int, nom: String?, duree: Int = 600, positions: Boolean = true): ByteArray {
        val debut = DEBUT_PROFIL.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.ACTIVITY, debut)
        for (i in 0 until duree step 10) {
            val b = FitRecord.Builder().setTimestamp(debut + i).setHeartRate(90 + i % 20)
            if (positions) b.setPositionLat(lat(i)).setPositionLong(lon(i))
            r += b.build(1)
        }
        val session = FitSession.Builder()
            .setTimestamp(debut + duree)
            .setStartTime(debut)
            .setSport(sport)
            .setSubSport(sousSport)
            .setTotalElapsedTime(duree.toDouble())
        if (nom != null) session.setSportProfileName(nom)
        r += session.build(2)
        return FitFile(r).outgoingMessage
    }

    // ---------- « Naviguer » quelques secondes, puis une course : deux sessions dans un fichier ----------

    val DEBUT_DEUX: Instant = Instant.parse("2026-05-16T06:00:00Z")
    const val NAVIGUER_S = 20
    const val COURSE_DEUX_S = 1_500

    fun deuxSessions(): ByteArray {
        val debut = DEBUT_DEUX.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.ACTIVITY, debut)
        for (i in 0 until NAVIGUER_S + COURSE_DEUX_S step 5) {
            r += FitRecord.Builder().setTimestamp(debut + i).setPositionLat(lat(i)).setPositionLong(lon(i)).setHeartRate(140).build(1)
        }
        r += FitSession.Builder()
            .setTimestamp(debut + NAVIGUER_S).setStartTime(debut).setSport(0).setSubSport(50).setSportProfileName("Naviguer")
            .setTotalElapsedTime(NAVIGUER_S.toDouble()).setTotalDistance(30.0).setAvgHeartRate(100).setMaxHeartRate(110).setTotalCalories(2)
            .build(2)
        r += FitSession.Builder()
            .setTimestamp(debut + NAVIGUER_S + COURSE_DEUX_S).setStartTime(debut + NAVIGUER_S).setSport(1).setSubSport(0)
            .setSportProfileName("Course à pied").setTotalElapsedTime(COURSE_DEUX_S.toDouble()).setTotalDistance(4_500.0)
            .setTotalAscent(12).setAvgHeartRate(150).setMaxHeartRate(171).setTotalCalories(350)
            .build(2)
        return FitFile(r).outgoingMessage
    }

    // ---------- Un suivi avec des activités détectées seules (Move IQ) ----------

    /** 2026-05-20 10:00 à Paris (UTC+2). */
    val DEBUT_DETECTE: Instant = Instant.parse("2026-05-20T08:00:00Z")

    /**
     * Une marche de 23 min (deux fois, comme dans deux fichiers qui se chevauchent), une course de 41 min le soir, une
     * marche de 4 min (trop courte), un moment « sédentaire » (type 8) et un générique (0), jamais montrés.
     */
    fun suiviDetections(): ByteArray {
        val debut = DEBUT_DETECTE.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.MONITOR, debut)
        r += AbstractFitMonitoring.Builder().setTimestamp(debut).setActivityType(6).setCycles(100.0).setHeartRate(80).build(1)
        // L'Instinct 2 écrit la durée dans le champ court (data16) ; d'autres montres dans « data ».
        fun detection(t: Long, type: Int, minutes: Long, court: Boolean = true) = FitEvent.Builder().setTimestamp(t + 900 + minutes * 60)
            .setEvent(Event.AUTO_ACTIVITY_DETECT).setEventType(EventType.MARKER).setActivityType(type).setStartTimestamp(t)
            .let { if (court) it.setData16(minutes.toInt()) else it.setData(minutes) }
            .build(2)
        r += detection(debut + 600, 6, 23)
        r += detection(debut + 600, 6, 23)
        r += detection(debut + 9 * 3_600, 1, 41, court = false)
        r += detection(debut + 3 * 3_600, 6, 4)
        r += detection(debut + 4 * 3_600, 8, 120)
        r += detection(debut + 5 * 3_600, 0, 30)
        return FitFile(r).outgoingMessage
    }

    // ---------- Un jour de suivi : de 20 h à 2 h (heure de Paris), donc deux jours locaux, enregistrements mélangés ----------

    /** 2026-05-10 20:00 à Paris (UTC+2). */
    val DEBUT_JOUR: Instant = Instant.parse("2026-05-10T18:00:00Z")
    const val MINUTES_JOUR = 6 * 60

    fun jour(): ByteArray {
        val debut = DEBUT_JOUR.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.MONITOR, debut)
        val suivi = mutableListOf<RecordData>()
        var pas = 4_000.0
        for (m in 0 until MINUTES_JOUR step 15) {
            val t = debut + m * 60L
            // Le compteur de la montre repart de zéro à minuit (heure locale).
            if (m == 4 * 60) pas = 0.0
            pas += 30.0
            suivi += AbstractFitMonitoring.Builder()
                .setTimestamp(t)
                .setActivityType(6) // marche
                .setCycles(pas / 2) // la montre compte des cycles : deux pas
                .setActiveCalories((pas / 40).roundToInt())
                .setHeartRate(60 + m % 7)
                .build(1)
        }
        for (m in 0 until MINUTES_JOUR step 3) {
            suivi += AbstractFitStressLevel.Builder()
                .setStressLevelTime(debut + m * 60L)
                .setStressLevelValue(20 + m % 30)
                .setBodyEnergy(80 - m / 10)
                .build(2)
        }
        for (h in 0 until 6) {
            suivi += FitSpo2Data.Builder().setTimestamp(debut + h * 3_600L + 300).setReadingSpo2(96).setMode(3).build(3)
            suivi += FitRespirationRate.Builder().setTimestamp(debut + h * 3_600L + 600).setRespirationRate(14.5f).build(4)
        }
        suivi += FitMonitoringHrData.Builder().setTimestamp(debut + 60).setRestingHeartRate(54).setCurrentDayRestingHeartRate(53)
            .build(5)
        suivi += FitMonitoringHrData.Builder().setTimestamp(debut + 5 * 3_600L).setCurrentDayRestingHeartRate(51).build(5)
        // Dans un ordre mélangé (mais toujours le même) : le Lecteur doit trier.
        r += suivi.shuffled(kotlin.random.Random(7))
        return FitFile(r).outgoingMessage
    }

    // ---------- Une nuit avec les stades de la montre ----------

    val COUCHER: Instant = Instant.parse("2026-05-10T21:00:00Z")
    val LEVER: Instant = Instant.parse("2026-05-11T05:00:00Z")

    /** Chaque stade porte l'heure de la FIN de la période qu'il couvre (comme Garmin, voir Gadgetbridge). */
    val STADES: List<Pair<Instant, SleepLevel>> = listOf(
        COUCHER.plusSeconds(20 * 60) to SleepLevel.AWAKE,
        COUCHER.plusSeconds(90 * 60) to SleepLevel.LIGHT,
        COUCHER.plusSeconds(150 * 60) to SleepLevel.DEEP,
        COUCHER.plusSeconds(200 * 60) to SleepLevel.REM,
        COUCHER.plusSeconds(210 * 60) to SleepLevel.UNMEASURABLE,
        COUCHER.plusSeconds(300 * 60) to SleepLevel.LIGHT,
        COUCHER.plusSeconds(360 * 60) to SleepLevel.LIGHT,
        COUCHER.plusSeconds(420 * 60) to SleepLevel.REM,
        LEVER to SleepLevel.AWAKE,
    )

    fun nuit(): ByteArray {
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.SLEEP, COUCHER.epochSecond)
        r += FitEvent.Builder().setTimestamp(COUCHER.epochSecond).setEvent(Event.DETECT_SLEEP).setEventType(EventType.START)
            .build(1)
        for ((t, niveau) in STADES) {
            r += FitSleepLevel.Builder().setTimestamp(t.epochSecond).setSleepLevel(niveau).build(2)
        }
        r += FitEvent.Builder().setTimestamp(LEVER.epochSecond).setEvent(Event.DETECT_SLEEP).setEventType(EventType.STOP)
            .build(1)
        r += FitSleepAssessment.Builder().setOverallSleepScore(78).build(3)
        return FitFile(r).outgoingMessage
    }

    // ---------- Une nuit sans stades : les données brutes de chaque minute (montre qui ne classe pas le sommeil) ----------

    val COUCHER_BRUT: Instant = Instant.parse("2026-03-04T20:30:00Z")

    /** Le pouls d'une nuit, en quarts de battement, qu'un demi-flottant porte exactement (repris de Gadgetbridge). */
    private fun nightHeartRate(index: Int): Float {
        val settling = if (index < 60) (60 - index) / 8f else 0f
        val raw = 52f + settling + 4f * sin(2 * PI * index / 90.0).toFloat() + ((index * 7) % 3 - 1) * 0.5f
        return (raw * 4).roundToInt() / 4f
    }

    /** Trente minutes agitées, [asleep] minutes endormi, puis une heure agitée, depuis [start] (repris de Gadgetbridge). */
    fun minutesNuitBrute(start: Instant = COUCHER_BRUT, asleep: Int = 450): List<SleepMinute> =
        (0 until 30 + asleep + 60).map { i ->
            val time = start.plusSeconds(60L * i)
            if (i < 30 || i >= 30 + asleep) {
                SleepMinute(time, SleepMinuteKind.RAW, movement = 8f + (i * 5) % 8, heartRate = 64f)
            } else {
                SleepMinute(time, SleepMinuteKind.RAW, movement = 0f, heartRate = nightHeartRate(i - 30))
            }
        }

    /** Demi-précision IEEE 754, tronquée ; les valeurs employées ici sont exactes (repris de Gadgetbridge). */
    private fun halfOf(value: Float): Int {
        val bits = java.lang.Float.floatToIntBits(value)
        val sign = (bits ushr 16) and 0x8000
        if (value == 0f) return sign
        val exponent = ((bits ushr 23) and 0xFF) - 127 + 15
        require(exponent in 1..30) { "$value is out of the half range used here" }
        return sign or (exponent shl 10) or ((bits and 0x7FFFFF) ushr 13)
    }

    /** Les vingt octets d'une ligne brute : dix demi-flottants, le mouvement en 8, le pouls en 9 (repris de Gadgetbridge). */
    private fun rawRow(movement: Float, heartRate: Float?): Array<Any?> {
        val halves = IntArray(10)
        halves[0] = halfOf(1f)
        halves[8] = halfOf(movement)
        halves[9] = halfOf(heartRate ?: 0f)
        return halves.flatMap { listOf(it and 0xFF, (it ushr 8) and 0xFF) }.toTypedArray()
    }

    fun nuitBrute(minutes: List<SleepMinute> = minutesNuitBrute()): ByteArray {
        val start = minutes.first().time.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.SLEEP, start)
        r += FitSleepDataInfo.Builder().setTimestamp(start).setSampleLength(60).setLocalTimestamp(start + 7_200).build(1)
        for ((_, _, movement, heartRate) in minutes) {
            r += AbstractFitSleepDataRaw.Builder().setFieldByNumber(0, *rawRow(movement, heartRate)).build(2)
        }
        return FitFile(r).outgoingMessage
    }

    // ---------- La montre complète : une séance avec ses mesures (Training Effect, puissance, solaire…) ----------

    val DEBUT_MESURES: Instant = Instant.parse("2026-06-02T06:30:00Z")
    const val DUREE_MESURES = 1_200

    fun puissance(i: Int): Int = 180 + i % 60

    /**
     * Une séance de 20 min : pouls et puissance chaque seconde ; la session porte (si donnés) le Training Effect, la
     * puissance, les longueurs et le solaire ; [physio] ajoute PHYSIOLOGICAL_METRICS (VO2max, récupération en minutes) ;
     * [longueursActives] / [longueursRepos] : des messages LENGTH. Les valeurs aberrantes passent telles quelles.
     */
    fun seanceMesures(
        sport: Int = 1,
        sousSport: Int = 0,
        te: Float? = 3.4f,
        teAnaerobie: Float? = 1.2f,
        puissanceSession: Boolean = true,
        puissanceFlux: Boolean = true,
        longueursSession: Int? = null,
        longueursActives: Int = 0,
        longueursRepos: Int = 0,
        solaire: Float? = 42.5f,
        gainS: Long? = 300,
        physio: Boolean = true,
        teAerobiePhysio: Float? = null,
        vo2max: Double? = 48.0,
        recuperationMin: Int? = 1_500,
    ): ByteArray {
        val debut = DEBUT_MESURES.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.ACTIVITY, debut)
        for (i in 0 until DUREE_MESURES) {
            val b = FitRecord.Builder().setTimestamp(debut + i).setHeartRate(130 + i % 10)
            if (puissanceFlux) b.setPower(puissance(i))
            r += b.build(1)
        }
        for (k in 0 until longueursActives + longueursRepos) {
            r += FitLength.Builder().setTimestamp(debut + k * 40L + 40).setStartTime(debut + k * 40L).setTotalElapsedTime(40.0)
                .setLengthType(if (k < longueursActives) 1 else 0).build(2)
        }
        if (physio) {
            val p = FitPhysiologicalMetrics.Builder().setTimestamp(debut + DUREE_MESURES)
            vo2max?.let { p.setMetMax(it) }
            recuperationMin?.let { p.setRecoveryTime(it) }
            teAerobiePhysio?.let { p.setAerobicEffect(it) }
            r += p.build(3)
        }
        val s = FitSession.Builder()
            .setTimestamp(debut + DUREE_MESURES)
            .setStartTime(debut)
            .setSport(sport)
            .setSubSport(sousSport)
            .setTotalElapsedTime(DUREE_MESURES.toDouble())
            .setTotalTimerTime(DUREE_MESURES.toDouble())
        te?.let { s.setTotalTrainingEffect(it) }
        teAnaerobie?.let { s.setTotalAnaerobicTrainingEffect(it) }
        if (puissanceSession) s.setAvgPower(205).setMaxPower(410)
        longueursSession?.let { s.setNumActiveLengths(it) }
        solaire?.let { s.setSolarIntensity(it) }
        gainS?.let { s.setBatteryGain(it) }
        r += s.build(4)
        return FitFile(r).outgoingMessage
    }

    // ---------- Un multisport : 2 ou 3 sessions à la suite ----------

    val DEBUT_MULTI: Instant = Instant.parse("2026-06-07T07:00:00Z")

    /** Les étapes : sport, sous-sport, durée (s), distance (m), pouls moyen. La deuxième est la plus longue. */
    val ETAPES_MULTI: List<List<Number>> = listOf(
        listOf(5, 17, 900, 1_500.0, 128),
        listOf(2, 0, 2_400, 40_000.0, 141),
        listOf(1, 0, 1_500, 10_000.0, 156),
    )

    fun multisport(n: Int): ByteArray {
        val debut = DEBUT_MULTI.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.ACTIVITY, debut)
        val etapes = ETAPES_MULTI.take(n)
        val total = etapes.sumOf { it[2].toInt() }
        for (i in 0 until total step 30) r += FitRecord.Builder().setTimestamp(debut + i).setHeartRate(140).build(1)
        var t = debut
        // Les sessions sont écrites dans le désordre (la dernière d'abord) : le Lecteur les remet dans l'ordre.
        val sessions = etapes.map { e ->
            val duree = e[2].toInt()
            val s = FitSession.Builder().setTimestamp(t + duree).setStartTime(t).setSport(e[0].toInt()).setSubSport(e[1].toInt())
                .setTotalElapsedTime(duree.toDouble()).setTotalDistance(e[3].toDouble()).setAvgHeartRate(e[4].toInt())
                .setMaxHeartRate(e[4].toInt() + 20).build(2)
            t += duree
            s
        }
        r += sessions.reversed()
        return FitFile(r).outgoingMessage
    }

    // ---------- Un suivi complet : cumuls, température, solaire, batterie ----------

    /** 2026-06-10 08:00 à Paris (UTC+2) : tout le fichier tient dans la journée. */
    val DEBUT_SUIVI_COMPLET: Instant = Instant.parse("2026-06-10T06:00:00Z")

    /**
     * Huit heures de suivi, un relevé tous les quarts d'heure : distance cumulée par type d'activité (marche, puis
     * course), montée et descente cumulées du jour, minutes d'intensité de chaque relevé (1 modérée, et 2 soutenues
     * pendant la course), températures de 18 à 31 °C ; [solaires] relevés solaires (intensité [intensite], gain de
     * 60 000 ms) et [batteries] relevés de batterie (de 90 % en descendant, ou [pourcentBatterie]).
     */
    fun suiviComplet(
        solaires: Int = 32,
        intensite: (Int) -> Float = { 10f + it % 50 },
        batteries: Int = 8,
        pourcentBatterie: ((Int) -> Int)? = null,
        inconnu: Boolean = false,
    ): ByteArray {
        val debut = DEBUT_SUIVI_COMPLET.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.MONITOR, debut)
        for (q in 0 until 32) {
            val t = debut + q * 900L
            val course = q >= 24
            val b = AbstractFitMonitoring.Builder().setTimestamp(t)
                .setActivityType(if (course) 1 else 6)
                .setDistance(if (course) (q - 23) * 500.0 else (q + 1) * 100.0)
                .setTotalAscent(q * 5.0)
                .setTotalDescent(q * 3.0)
                .setModerateActivityMinutes(1)
                .setTemperatureMin(18f + q % 5)
                .setTemperatureMax(25f + q % 7)
            if (course) b.setVigorousActivityMinutes(2)
            r += b.build(1)
        }
        for (k in 0 until solaires) {
            r += FitSolarCharge.Builder().setTimestamp(debut + k * 20L).setPercent(intensite(k)).setGain(60_000).build(2)
        }
        for (k in 0 until batteries) {
            r += FitBattery.Builder().setTimestamp(debut + k * 60L).setCapacity(pourcentBatterie?.invoke(k) ?: (90 - k)).build(3)
        }
        if (inconnu) r += messageInconnu(NUMERO_INCONNU, debut + 60)
        return FitFile(r).outgoingMessage
    }

    // ---------- Les fichiers METRICS (44) et HRV (68) ----------

    /** 2026-06-11 07:00 à Paris. */
    val QUAND_METRIQUES: Instant = Instant.parse("2026-06-11T05:00:00Z")

    fun metriques(
        vo2: Float? = 52.3f,
        vo2Velo: Float? = 55.1f,
        ageForme: Int? = 34,
        aigue: Int? = 420,
        chronique: Int? = 380,
        recuperationMin: Int? = 1_500,
    ): ByteArray {
        val t = QUAND_METRIQUES.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.METRICS, t)
        if (vo2 != null || ageForme != null) {
            val m = FitMaxMetData.Builder().setUpdateTime(t).setSport(Sport.RUNNING)
            vo2?.let { m.setVo2Max(it) }
            ageForme?.let { m.setFitnessAge(it) }
            r += m.build(1)
        }
        vo2Velo?.let { r += FitMaxMetData.Builder().setUpdateTime(t).setSport(Sport.CYCLING).setVo2Max(it).build(1) }
        if (aigue != null || chronique != null) {
            val c = FitTrainingLoad.Builder().setTimestamp(t)
            aigue?.let { c.setTrainingLoadAcute(it) }
            chronique?.let { c.setTrainingLoadChronic(it) }
            r += c.build(2)
        }
        recuperationMin?.let { r += FitMetricRecovery.Builder().setRecoveryMinutes(it).setRecoveryStart(t - 3_600).build(3) }
        return FitFile(r).outgoingMessage
    }

    /**
     * Un METRICS fabriqué qui couvre [jours] dates, une charge par jour, centrées sur sa création (QUAND_METRIQUES) :
     * de quoi vérifier que le Lecteur ne tire pas des milliers de jours d'un seul fichier.
     */
    fun metriquesEtalees(jours: Int): ByteArray {
        val t = QUAND_METRIQUES.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.METRICS, t)
        for (k in 0 until jours) {
            r += FitTrainingLoad.Builder().setTimestamp(t + (k - jours / 2) * 86_400L).setTrainingLoadAcute(100 + k % 50).build(2)
        }
        return FitFile(r).outgoingMessage
    }

    /** Un HRV fabriqué qui couvre [jours] dates, un résumé par jour, centrées sur sa création (QUAND_VFC). */
    fun vfcEtalee(jours: Int): ByteArray {
        val t = QUAND_VFC.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.HRV_STATUS, t)
        for (k in 0 until jours) {
            r += FitHrvStatusSummary.Builder().setTimestamp(t + (k - jours / 2) * 86_400L).setLastNightAverage(40f + k % 20).build(2)
        }
        return FitFile(r).outgoingMessage
    }

    /** 2026-06-12 06:30 à Paris. */
    val QUAND_VFC: Instant = Instant.parse("2026-06-12T04:30:00Z")

    fun vfc(
        statut: HrvStatus? = HrvStatus.BALANCED,
        moyenne: Float? = 48f,
        max5: Float? = 71f,
        basse: Float? = 42f,
        haute: Float? = 55f,
    ): ByteArray {
        val t = QUAND_VFC.epochSecond
        val r = mutableListOf<RecordData>()
        r += fileId(FileType.FILETYPE.HRV_STATUS, t)
        for (k in 0 until 10) r += FitHrvValue.Builder().setTimestamp(t - 8 * 3_600 + k * 300L).setValue(40f + k).build(1)
        val s = FitHrvStatusSummary.Builder().setTimestamp(t).setWeeklyAverage(47f).setBaselineLowUpper(38f)
        statut?.let { s.setStatus(it) }
        moyenne?.let { s.setLastNightAverage(it) }
        max5?.let { s.setLastNight5MinHigh(it) }
        basse?.let { s.setBaselineBalancedLower(it) }
        haute?.let { s.setBaselineBalancedUpper(it) }
        r += s.build(2)
        return FitFile(r).outgoingMessage
    }

    // ---------- Un message inconnu du profil FIT ----------

    /** Un numéro de message propre au fabricant, absent du profil. */
    const val NUMERO_INCONNU = 65_281

    /**
     * Un message que le profil ne connaît pas, avec les champs de HRV_VALUE. Le constructeur de NativeFITMessage n'est
     * pas public : on y passe par la réflexion, dans les essais seulement.
     */
    fun messageInconnu(numero: Int, t: Long): RecordData {
        val modele = NativeFITMessage.KNOWN_MESSAGES.getValue(371)
        val c = NativeFITMessage::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType, String::class.java, List::class.java)
        c.isAccessible = true
        val message = c.newInstance(numero, "INCONNU", modele.fieldDefinitionPrimitives)
        return FitRecordDataBuilder(message).setFieldByNumber(0, 50f).setFieldByNumber(253, t).build(9)
    }

    // ---------- Commun ----------

    private fun fileId(type: FileType.FILETYPE, cree: Long): RecordData = FitFileId.Builder()
        .setType(type)
        .setManufacturer(1)
        .setProduct(4_000)
        .setSerialNumber(SERIE)
        .setTimeCreated(cree)
        .build(0)
}
