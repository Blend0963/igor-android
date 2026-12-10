/*  Igor Connect : le fichier FIT d'un parcours, à envoyer à la montre.
    Réécriture de GpxRouteFileConverter et GpxTurnDetector de Gadgetbridge (commit 87c7c32,
    app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/garmin/fit/GpxRouteFileConverter.java et
    app/src/main/java/nodomain/freeyourgadget/gadgetbridge/util/gpx/GpxTurnDetector.java) : mêmes enregistrements, dans
    le même ordre, mêmes seuils de virage ; les points arrivent en tableaux (contrat d'Igor Connect) et le fichier est
    relu avant tout envoi.

    Ce fichier est sous licence GNU Affero General Public License, version 3 ou ultérieure (voir connect-fit/LICENSE). */
package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.CoursePoint
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.Event
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.EventType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitCourse
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitCoursePoint
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileCreator
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileId
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLap
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitRecord
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object ParcoursFit {
    /** La vitesse supposée (m/s), pour les heures des points : celle de Gadgetbridge, une marche. */
    private const val VITESSE = 1.4
    /** Sport générique (GarminSport.GENERIC). */
    private const val SPORT = 0
    /** L'écart admis à la relecture : le FIT garde les angles en demi-cercles (≈ 1e-7°). */
    private const val ECART_RELU = 1e-5

    fun construis(nom: String, lat: DoubleArray, lon: DoubleArray, ele: DoubleArray, virages: Boolean, maintenantS: Long): ByteArray {
        require(lat.size >= 2 && lat.size == lon.size && lon.size == ele.size)
        val n = lat.size
        val distances = DoubleArray(n)
        val heures = LongArray(n)
        var montee = 0.0; var descente = 0.0
        var t = maintenantS
        heures[0] = t
        var eAvant = Double.NaN
        for (i in 0 until n) {
            if (i > 0) {
                val d = haversine(lat[i - 1], lon[i - 1], lat[i], lon[i])
                distances[i] = distances[i - 1] + d
                t += (d / VITESSE).toLong()
                heures[i] = t
            }
            if (!ele[i].isNaN()) {
                if (!eAvant.isNaN()) { if (ele[i] > eAvant) montee += ele[i] - eAvant else descente += eAvant - ele[i] }
                eAvant = ele[i]
            }
        }

        val records = ArrayList<RecordData>(n + 16)
        records += FitFileId.Builder().apply {
            setType(FileType.FILETYPE.COURSES)
            setManufacturer(1)
            setProduct(65534)
            setTimeCreated(maintenantS)
            setSerialNumber(1L)
            setNumber(1)
            setProductName("Igor")
        }.build(0x00)
        records += FitFileCreator.Builder().apply { setSoftwareVersion(1) }.build(0x01)
        records += FitCourse.Builder().apply { setSport(SPORT); setName(nom) }.build(0x02)
        records += FitLap.Builder().apply {
            setStartPositionLat(lat[0]); setStartPositionLong(lon[0])
            setEndPositionLat(lat[n - 1]); setEndPositionLong(lon[n - 1])
            setTimestamp(maintenantS)
            setMessageIndex(0)
            setStartTime(maintenantS)
            setSport(SPORT)
            setTotalDistance(distances[n - 1])
            setTotalAscent(Math.round(montee).toInt())
            setTotalDescent(Math.round(descente).toInt())
            setTotalElapsedTime((t - maintenantS).toDouble())
            setTotalTimerTime((t - maintenantS).toDouble())
        }.build(0x03)
        records += evenement(maintenantS, EventType.START)
        for (i in 0 until n) {
            records += FitRecord.Builder().apply {
                setTimestamp(heures[i])
                setPositionLat(lat[i]); setPositionLong(lon[i])
                setDistance(distances[i])
                if (!ele[i].isNaN()) setAltitude(ele[i].toFloat())
            }.build(0x05)
        }
        // L'arrêt après les points : sinon certaines montres se figent (Gadgetbridge).
        records += evenement(t, EventType.STOP_DISABLE_ALL)
        if (virages) {
            var k = 0
            for ((i, type) in virages(lat, lon, distances)) {
                records += FitCoursePoint.Builder().apply {
                    setTimestamp(heures[i])
                    setPositionLat(lat[i]); setPositionLong(lon[i])
                    setDistance(distances[i])
                    setType(type)
                    setMessageIndex(k++)
                }.build(0x06)
            }
        }
        return FitFile(records).outgoingMessage
    }

    private fun evenement(t: Long, type: EventType): RecordData = FitEvent.Builder().apply {
        setTimestamp(t)
        setEvent(Event.TIMER)
        setEventGroup(0)
        setEventType(type)
    }.build(0x04)

    /**
     * Le fichier se relit-il comme le parcours voulu ? Somme de contrôle, type parcours, un cours, autant de points que
     * voulu et chacun à sa place, l'arrêt après le dernier point. Un fichier que nous ne savons pas relire ne part pas.
     */
    fun relis(octets: ByteArray, lat: DoubleArray, lon: DoubleArray): Boolean = try {
        if (octets.size < 16 || lat.size != lon.size || lat.size < 2 || !crcJuste(octets)) false
        else {
            val f = FitFile.parseIncoming(octets)
            val r = f.records
            val points = r.filterIsInstance<FitRecord>()
            val dernier = r.indexOfLast { it is FitRecord }
            val stop = r.indexOfFirst { it is FitEvent && it.eventType == EventType.STOP_DISABLE_ALL }
            f.fileType == FileType.FILETYPE.COURSES &&
                r.count { it is FitCourse } == 1 &&
                points.size == lat.size &&
                stop > dernier &&
                points.withIndex().all { (i, p) ->
                    val la = p.positionLat; val lo = p.positionLong
                    la != null && lo != null && abs(la - lat[i]) <= ECART_RELU && abs(lo - lon[i]) <= ECART_RELU
                }
        }
    } catch (_: Exception) {
        false
    }

    /** La somme de contrôle de fin du FIT (CRC-16 du protocole FIT) sur tout ce qui la précède. */
    private fun crcJuste(o: ByteArray): Boolean {
        val n = o.size - 2
        var crc = 0
        for (i in 0 until n) crc = crcOctet(crc, o[i].toInt() and 0xFF)
        val lu = (o[n].toInt() and 0xFF) or ((o[n + 1].toInt() and 0xFF) shl 8)
        return crc == lu
    }

    private val TABLE = intArrayOf(0x0000, 0xCC01, 0xD801, 0x1400, 0xF001, 0x3C00, 0x2800, 0xE401, 0xA001, 0x6C00, 0x7800, 0xB401, 0x5000, 0x9C01, 0x8801, 0x4400)

    private fun crcOctet(c: Int, b: Int): Int {
        var crc = c
        var tmp = TABLE[crc and 0xF]
        crc = (crc shr 4) and 0x0FFF
        crc = crc xor tmp xor TABLE[b and 0xF]
        tmp = TABLE[crc and 0xF]
        crc = (crc shr 4) and 0x0FFF
        return crc xor tmp xor TABLE[(b shr 4) and 0xF]
    }

    /**
     * Les virages, comme GpxTurnDetector de Gadgetbridge : on avance par pas de plus de 5 m ; un changement de cap de
     * 30° ou plus, pris en moins de 25 m, est un virage ; « tout droit » n'est jamais ajouté.
     */
    internal fun virages(lat: DoubleArray, lon: DoubleArray, distances: DoubleArray): List<Pair<Int, CoursePoint>> {
        val r = mutableListOf<Pair<Int, CoursePoint>>()
        var avant = -1
        var tournant = -1
        var capAvant = Double.NaN
        for (p in lat.indices) {
            if (avant >= 0 && distances[p] - distances[avant] > 5) {
                if (tournant < 0) tournant = avant
                val dTour = distances[p] - distances[tournant]
                val cap = Math.round(cap(lat[tournant], lon[tournant], lat[p], lon[p])).toDouble()
                val angle = (cap - capAvant + 360) % 360
                val tourne = angle >= 10 && angle <= 350 && dTour < 25
                if (!tourne) {
                    sorte(angle)?.let { r += tournant to it }
                    capAvant = cap
                    tournant = -1
                }
            }
            avant = p
        }
        return r
    }

    private fun sorte(angle: Double): CoursePoint? {
        if (angle.isNaN() || angle < 30 || angle > 330) return null
        return when {
            angle < 60 -> CoursePoint.SLIGHT_RIGHT
            angle < 120 -> CoursePoint.RIGHT
            angle < 150 -> CoursePoint.SHARP_RIGHT
            angle <= 210 -> CoursePoint.U_TURN
            angle <= 240 -> CoursePoint.SHARP_LEFT
            angle <= 300 -> CoursePoint.LEFT
            else -> CoursePoint.SLIGHT_LEFT
        }
    }

    private fun cap(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val f1 = Math.toRadians(la1); val f2 = Math.toRadians(la2); val dl = Math.toRadians(lo2 - lo1)
        val y = sin(dl) * cos(f2)
        val x = cos(f1) * sin(f2) - sin(f1) * cos(f2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    private fun haversine(la1: Double, lo1: Double, la2: Double, lo2: Double): Double {
        val f1 = Math.toRadians(la1); val f2 = Math.toRadians(la2)
        val df = f2 - f1; val dl = Math.toRadians(lo2 - lo1)
        val a = sin(df / 2) * sin(df / 2) + cos(f1) * cos(f2) * sin(dl / 2) * sin(dl / 2)
        return 2 * 6_371_000.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
