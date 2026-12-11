/*  Igor Connect : les fichiers FIT qui partent à la montre pour les points (Locations) et les réglages (alarmes,
    profil). Écrit pour Igor à partir des faits lus dans Gadgetbridge (commit 00d8747 : WaypointHelper
    .generateFitLocationFile, GarminSupport.onSetAlarms, GarminSettingsCustomizer) : quels messages, dans quel ordre,
    quels champs ; le code n'en est pas copié. Les classes des messages FIT (FitFileId, FitLocation…) sont celles du
    profil FIT déjà reprises dans ce module.

    Ce fichier est sous licence GNU Affero General Public License, version 3 ou ultérieure (voir connect-fit/LICENSE). */
package work.igor.connect.fit

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.FitFile
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.AlarmLabel
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.AlarmMode
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.DisplayMeasure
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums.Tone
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitAlarmSettings
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitDeviceSettings
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileCreator
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitFileId
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitLocation
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.messages.FitUserProfile
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.PointMontre
import work.igor.connect.contrat.SonAlarme
import java.time.LocalTime
import kotlin.math.abs

/** L'en-tête commun : file_id (Garmin, produit « Connect » 65534, comme Gadgetbridge) puis file_creator. */
private fun entete(type: FileType.FILETYPE, maintenantS: Long): List<RecordData> = listOf(
    FitFileId.Builder().apply {
        setType(type)
        setManufacturer(1)
        setProduct(65534)
        setTimeCreated(maintenantS)
        setSerialNumber(1L)
        setNumber(1)
        setProductName("Igor")
    }.build(0x00),
    FitFileCreator.Builder().apply { setSoftwareVersion(1) }.build(0x01),
)

/** L'écart admis à la relecture : le FIT garde les angles en demi-cercles (≈ 1e-7°). */
private const val ECART_RELU = 1e-5

/** Les points sur la montre : un fichier FIT de type Locations (128/8), un message `location` (29) par point. */
object PointsFit {
    fun construis(points: List<PointMontre>, maintenantS: Long): ByteArray {
        require(points.isNotEmpty())
        val r = ArrayList<RecordData>(points.size + 2)
        r += entete(FileType.FILETYPE.LOCATION, maintenantS)
        points.forEachIndexed { i, p ->
            r += FitLocation.Builder().apply {
                setTimestamp(maintenantS)
                setName(p.nom)
                setPositionLat(p.lat)
                setPositionLong(p.lon)
                p.alt?.let { setAltitude(it.toFloat()) }
                setMessageIndex(i)
            }.build(0x02)
        }
        return FitFile(r).outgoingMessage
    }

    /** Le fichier se relit-il comme voulu ? Type Locations, autant de points, chacun à sa place et avec son nom. */
    fun relis(octets: ByteArray, points: List<PointMontre>): Boolean = try {
        val f = FitFile.parseIncoming(octets)
        val lus = f.records.filterIsInstance<FitLocation>()
        f.fileType == FileType.FILETYPE.LOCATION && lus.size == points.size && lus.zip(points).all { (l, p) ->
            val la = l.positionLat; val lo = l.positionLong
            l.name == p.nom && la != null && lo != null && abs(la - p.lat) <= ECART_RELU && abs(lo - p.lon) <= ECART_RELU
        }
    } catch (_: Exception) {
        false
    }
}

/** Le profil gardé sur le téléphone : âge, taille (cm), poids (kg), [femme] (null : non dit). Unités : métriques. */
data class ProfilFit(val age: Int?, val tailleCm: Int?, val poidsKg: Double?, val femme: Boolean?)

/**
 * Les réglages de la montre : un fichier FIT de type Settings (128/2). Les alarmes comme Gadgetbridge : un message
 * `alarm_settings` par alarme (heure, répétition, son, étiquette, index), puis un `device_settings` qui en reprend les
 * heures (minutes depuis minuit), le mode (personnalisé), l'état et la répétition. Répétition : lundi = 1 … dimanche =
 * 64, 128 pour « une seule fois ». Le profil (`user_profile`, unités métriques) n'est mis que si [profil] est donné :
 * l'envoi en est éteint (voir FonctionsMontre.PROFIL_VERS_MONTRE).
 */
object ReglagesFit {
    const val UNE_FOIS = 128L

    fun repetition(a: AlarmeMontre): Long = if (a.jours and 0x7F == 0) UNE_FOIS else (a.jours and 0x7F).toLong()

    fun ton(son: String): Tone = when (son) {
        SonAlarme.SONNE -> Tone.SOUND
        SonAlarme.VIBRE -> Tone.VIBRATION
        else -> Tone.SOUND_AND_VIBRATION
    }

    fun construis(alarmes: List<AlarmeMontre>, profil: ProfilFit?, maintenantS: Long): ByteArray {
        require(alarmes.isNotEmpty() || profil != null)
        val r = ArrayList<RecordData>(alarmes.size + 4)
        r += entete(FileType.FILETYPE.SETTINGS, maintenantS)
        if (profil != null) {
            r += FitUserProfile.Builder().apply {
                profil.age?.let { setAge(it) }
                profil.tailleCm?.let { setHeight(it / 100f) }
                profil.poidsKg?.let { setWeight(it.toFloat()) }
                profil.femme?.let { setGender(if (it) 0 else 1) } // FIT : 0 femme, 1 homme
                setDistSetting(DisplayMeasure.metric)
                setSpeedSetting(DisplayMeasure.metric)
                setElevSetting(DisplayMeasure.metric)
                setWeightSetting(DisplayMeasure.metric)
                setHeightSetting(DisplayMeasure.metric)
                setTemperatureSetting(DisplayMeasure.metric)
            }.build(0x02)
        }
        alarmes.forEachIndexed { i, a ->
            r += FitAlarmSettings.Builder().apply {
                setTime(LocalTime.of(a.heure, a.minute))
                setRepeat(repetition(a))
                setEnabled(a.active)
                setSound(ton(a.son))
                setBacklight(true)
                setTimeCreated(maintenantS)
                setSnooze(0)
                setLabel(AlarmLabel.NONE)
                setMessageIndex(i)
            }.build(0x03)
        }
        if (alarmes.isNotEmpty()) {
            r += FitDeviceSettings.Builder().apply {
                setAlarmsTime(alarmes.map { it.heure * 60 + it.minute }.toTypedArray())
                setAlarmsMode(alarmes.map { AlarmMode.CUSTOM.num }.toTypedArray())
                setAlarmsEnabled(alarmes.map { if (it.active) 1 else 0 }.toTypedArray())
                setAlarmsRepeat(alarmes.map { repetition(it) }.toTypedArray())
            }.build(0x04)
        }
        return FitFile(r).outgoingMessage
    }

    /** Le fichier se relit-il comme voulu ? Type Settings, une alarme par alarme voulue, chacune à son heure. */
    fun relis(octets: ByteArray, alarmes: List<AlarmeMontre>): Boolean = try {
        val f = FitFile.parseIncoming(octets)
        val lues = f.records.filterIsInstance<FitAlarmSettings>()
        f.fileType == FileType.FILETYPE.SETTINGS && lues.size == alarmes.size && lues.zip(alarmes).all { (l, a) ->
            l.time == LocalTime.of(a.heure, a.minute) && l.repeat == repetition(a) && l.enabled == a.active
        }
    } catch (_: Exception) {
        false
    }
}
